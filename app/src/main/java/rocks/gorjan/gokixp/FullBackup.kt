package rocks.gorjan.gokixp

import android.content.Context
import android.content.SharedPreferences
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Log
import com.google.gson.Gson
import rocks.gorjan.gokixp.winui.FontHelper
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * The full backup: the settings backup ([PrefsBackup]) plus every file the
 * settings point at, in one ZIP, so a backup moved to another phone restores the
 * desktop exactly as it was - no picture has to be picked again by hand.
 *
 * The ZIP holds three things:
 *
 *  - `settings.json` - the ordinary settings backup, values untouched.
 *  - `manifest.json` - the audit made concrete: for every settings key whose
 *    value names a file, what form the value takes and what happened to the file
 *    (packed into the ZIP, already bundled inside the app, covered by a whole
 *    folder below, or missing - the file could not be read, and the export went
 *    on without it).
 *  - `media/<key>.<ext>` - the file behind each single-file key (a wallpaper the
 *    user picked, the custom screensaver video), named after its key so the same
 *    key always lands in the same place, and `files/<folder>/<name>` - the whole
 *    contents of the private folders user media lives in (imported icon pictures,
 *    fonts), under their own names.
 *
 * Import is the mirror image, in a fixed order: files land first, then the
 * settings are rewritten to point at the landed files, and only then restored.
 * A key whose file was missing is taken out of the settings rather than left
 * pointing at the old phone.
 *
 * Whether an incoming file is one of these or an ordinary JSON backup is decided
 * by its first two bytes - "PK" for a ZIP - never by its name.
 */
object FullBackup {

    private const val TAG = "FullBackup"

    const val SETTINGS_ENTRY = "settings.json"
    const val MANIFEST_ENTRY = "manifest.json"
    private const val MEDIA_PREFIX = "media/"
    private const val FILES_PREFIX = "files/"

    /** Where the per-key media files land inside the app's private storage on import. */
    const val BUNDLED_MEDIA_DIR = "bundled_media"

    /** Private folders whose whole contents travel, under their own names. */
    private val TRAVELING_FOLDERS = listOf("imported_icons", FontHelper.FONTS_DIR)

    /**
     * Keys whose value names one file outside the app - a content URI from a
     * picker, in practice. Audited from the code that writes them: the five
     * per-theme wallpaper URIs and the custom screensaver video.
     */
    private val SINGLE_FILE_KEYS = listOf(
        "wallpaper_classic_uri",
        "wallpaper_xp_uri",
        "wallpaper_vista_uri",
        "wallpaper_win7_uri",
        "wallpaper_win31_uri",
        "screensaver_custom_video"
    )

    /**
     * Keys whose value names a file inside the app - an asset path. The five
     * per-theme wallpaper paths and the start-menu user's picture. These travel
     * by already being inside the app; the manifest still lists them, marked
     * bundled, so the audit in the backup is complete.
     */
    private val ASSET_PATH_KEYS = listOf(
        "wallpaper_classic_path",
        "wallpaper_xp_path",
        "wallpaper_vista_path",
        "wallpaper_win7_path",
        "wallpaper_win31_path",
        "user_icon_path"
    )

    /**
     * Keys whose file references are relative names into one of the traveling
     * folders: the five icon-mapping keys, the frame picture name and the
     * interior texture name point into imported_icons, the font name into
     * fonts. The values are already the same on every phone, so nothing is
     * rewritten on import - the folder's contents are what travels.
     */
    private val FOLDER_REFERENCE_KEYS = listOf(
        "custom_icons_98" to "imported_icons",
        "custom_icons" to "imported_icons",
        "custom_icons_vista" to "imported_icons",
        "custom_icons_7" to "imported_icons",
        "custom_icons_31" to "imported_icons",
        "style_frame_image" to "imported_icons",
        "style_interior_image" to "imported_icons",
        "style_font_file" to FontHelper.FONTS_DIR
    )

    /** The result of building a full backup: the ZIP, and the keys whose files could not be read. */
    data class Built(val bytes: ByteArray, val missingKeys: List<String>)

    /**
     * A parsed full backup, ready for import: the settings text, every other
     * entry's bytes by entry name, and the manifest's instructions - which keys
     * point at which landed file, and which keys lost their file.
     */
    data class Parsed(
        val settingsJson: String,
        val payload: Map<String, ByteArray>,
        val keyFiles: Map<String, String>,
        val missingKeys: Set<String>
    )

    /** ZIP files start with "PK"; JSON backups start with "{". Nothing else is consulted. */
    fun isZip(bytes: ByteArray): Boolean =
        bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()

    // ------------------------------------------------------------------ export

    fun build(context: Context, prefs: SharedPreferences): Built {
        val settingsJson = PrefsBackup.toJson(prefs)
        val settings = JSONObject(settingsJson)
        val manifestEntries = JSONArray()
        val missing = mutableListOf<String>()
        val zipBytes = ByteArrayOutputStream()
        ZipOutputStream(zipBytes).use { zip ->
            // Single-file keys: read the file behind each value and pack it under
            // its key's name. A file that cannot be read marks its key missing in
            // the manifest and the export carries on - one lost wallpaper must
            // not cost the whole backup.
            for (key in SINGLE_FILE_KEYS + ASSET_PATH_KEYS) {
                val value = settings.optString(key, "")
                if (value.isBlank()) continue
                val entry = JSONObject()
                entry.put("key", key)
                when {
                    value == "default" || isBundledAsset(context, value) -> {
                        entry.put("form", "bundled")
                        entry.put("status", "bundled")
                    }
                    value.startsWith("imported_icons/") || value.startsWith("fonts/") -> {
                        entry.put("form", "private_file")
                        entry.put("status", "folder")
                        entry.put("entry", "$FILES_PREFIX$value")
                    }
                    else -> {
                        val bytes = readValueBytes(context, value)
                        if (bytes != null) {
                            val entryName = "$MEDIA_PREFIX$key.${extensionFor(value, bytes)}"
                            writeEntry(zip, entryName, bytes)
                            entry.put("form", formOf(value))
                            entry.put("status", "packed")
                            entry.put("entry", entryName)
                        } else {
                            entry.put("form", formOf(value))
                            entry.put("status", "missing")
                            missing += key
                        }
                    }
                }
                manifestEntries.put(entry)
            }

            // Folder-reference keys: the folder travels whole, below.
            for ((key, folder) in FOLDER_REFERENCE_KEYS) {
                if (!settings.has(key) || settings.optString(key, "").isBlank()) continue
                val entry = JSONObject()
                entry.put("key", key)
                entry.put("form", "private_file")
                entry.put("status", "folder")
                entry.put("entry", "$FILES_PREFIX$folder/")
                manifestEntries.put(entry)
            }

            // The traveling folders themselves, every file under its own name -
            // including any file no key happens to reference today, so export and
            // import stay mirror images of the folder as it is.
            for (folder in TRAVELING_FOLDERS) {
                val dir = File(context.filesDir, folder)
                val files = dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: continue
                for (file in files) {
                    writeEntry(zip, "$FILES_PREFIX$folder/${file.name}", file.readBytes())
                }
            }

            writeEntry(zip, SETTINGS_ENTRY, settingsJson.toByteArray(Charsets.UTF_8))
            val manifest = JSONObject()
            manifest.put("format", "windows-launcher-full-backup")
            manifest.put("version", 1)
            manifest.put("entries", manifestEntries)
            writeEntry(zip, MANIFEST_ENTRY, manifest.toString().toByteArray(Charsets.UTF_8))
        }
        return Built(zipBytes.toByteArray(), missing)
    }

    private fun writeEntry(zip: ZipOutputStream, name: String, bytes: ByteArray) {
        zip.putNextEntry(ZipEntry(name))
        zip.write(bytes)
        zip.closeEntry()
    }

    private fun formOf(value: String): String = when {
        value.startsWith("content://") -> "content_uri"
        value.startsWith("file://") -> "file_uri"
        value.startsWith("/") -> "file_path"
        else -> "other"
    }

    private fun isBundledAsset(context: Context, value: String): Boolean = try {
        context.assets.open(value).close()
        true
    } catch (e: Exception) {
        false
    }

    private fun readValueBytes(context: Context, value: String): ByteArray? = try {
        when {
            value.startsWith("content://") || value.startsWith("file://") ->
                context.contentResolver.openInputStream(Uri.parse(value))?.use { it.readBytes() }
            value.startsWith("/") ->
                File(value).takeIf { it.isFile }?.readBytes()
            else -> null
        }
    } catch (e: Exception) {
        Log.w(TAG, "Could not read the file behind a settings value: $value", e)
        null
    }

    /**
     * The packed file's extension: an image's real type by content, else the
     * extension the original name carried, else "bin". It is only a name - the
     * readers decode by content - but a truthful name keeps the backup readable.
     */
    private fun extensionFor(value: String, bytes: ByteArray): String {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        when (options.outMimeType) {
            "image/png" -> return "png"
            "image/jpeg" -> return "jpg"
            "image/webp" -> return "webp"
            "image/gif" -> return "gif"
        }
        val name = value.substringAfterLast('/').substringBefore('?')
        val ext = name.substringAfterLast('.', "").lowercase()
        return if (ext.isNotEmpty() && ext.length <= 5 && ext.all { it.isLetterOrDigit() }) ext else "bin"
    }

    // ------------------------------------------------------------------ import

    /**
     * Reads a full backup's entries and its manifest. Throws before anything has
     * been touched when there is no settings entry, or the settings entry is not
     * a JSON object - a stray ZIP picked by mistake must cost nothing.
     */
    fun parse(bytes: ByteArray): Parsed {
        var settingsJson: String? = null
        var manifestJson: String? = null
        val payload = mutableMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                val name = entry.name
                // Nothing in a backup may name its way out of the private folder.
                if (name.split('/').any { it == ".." } || name.startsWith("/")) continue
                val data = zip.readBytes()
                when (name) {
                    SETTINGS_ENTRY -> settingsJson = data.toString(Charsets.UTF_8)
                    MANIFEST_ENTRY -> manifestJson = data.toString(Charsets.UTF_8)
                    else -> payload[name] = data
                }
            }
        }

        val settings = settingsJson
            ?: throw IllegalArgumentException("Full backup has no settings.json")
        val parsed = Gson().fromJson(settings, Map::class.java) as? Map<*, *>
            ?: throw IllegalArgumentException("Full backup's settings are not a JSON object")

        val keyFiles = mutableMapOf<String, String>()
        val missingKeys = mutableSetOf<String>()
        if (manifestJson != null) {
            try {
                val entries = JSONObject(manifestJson).optJSONArray("entries") ?: JSONArray()
                for (i in 0 until entries.length()) {
                    val entry = entries.optJSONObject(i) ?: continue
                    val key = entry.optString("key", "")
                    if (key.isEmpty()) continue
                    when (entry.optString("status", "")) {
                        "packed" -> {
                            val fileName = entry.optString("entry", "").substringAfterLast('/')
                            if (fileName.isNotEmpty()) keyFiles[key] = fileName
                        }
                        "missing" -> missingKeys += key
                    }
                }
            } catch (e: Exception) {
                // A backup with an unreadable manifest still restores its settings
                // and its folders; only the per-key rewiring is lost.
                Log.w(TAG, "Could not read the full backup's manifest", e)
            }
        }
        return Parsed(settings, payload, keyFiles, missingKeys)
    }
}
