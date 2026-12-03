package rocks.gorjan.gokixp.winui

import android.content.Context
import android.graphics.Typeface
import android.util.Log
import android.widget.TextView
import java.io.File

/**
 * The user's own font, from the style interface.
 *
 * The settings key style_font_file names a .ttf or .otf file in the fonts folder
 * of the app's private storage - the folder the full backup carries, so the font
 * travels with a backup the way the imported icon pictures do. When the key is
 * unset, or the file is not there or will not load, every caller gets null and
 * the launcher's theme fonts are used exactly as before.
 *
 * The one place fonts are handed out from is MainActivity's theme font getters;
 * this helper only answers "is a user font set, and what is it". The loaded
 * typeface is cached against the file's name, size and modification time, so
 * importing a different font under the same name takes effect without
 * restarting the app.
 */
object FontHelper {

    private const val TAG = "FontHelper"

    /** The private folder font files live in, next to imported_icons. */
    const val FONTS_DIR = "fonts"

    private var cachedKey: String? = null
    private var cachedTypeface: Typeface? = null

    /** The user's typeface, or null when none is set or it cannot be loaded. */
    fun customTypeface(context: Context): Typeface? {
        val name = StylePrefs.current.fontFile ?: return null
        val file = File(File(context.filesDir, FONTS_DIR), name)
        if (!file.isFile) return null
        val key = "${file.name}:${file.length()}:${file.lastModified()}"
        if (key == cachedKey) return cachedTypeface
        val loaded = try {
            Typeface.createFromFile(file)
        } catch (e: Exception) {
            Log.w(TAG, "Could not load the font file $name", e)
            null
        }
        cachedKey = key
        cachedTypeface = loaded
        return loaded
    }

    /** Puts the user's typeface on [view], keeping its bold/italic style. A no-op when none is set. */
    fun applyTo(view: TextView) {
        val custom = customTypeface(view.context) ?: return
        view.setTypeface(custom, view.typeface?.style ?: Typeface.NORMAL)
    }
}
