package rocks.gorjan.gokixp.winui

import android.content.Context
import android.graphics.Color
import android.util.Log
import rocks.gorjan.gokixp.MainActivity

/**
 * The style interface: window colours (and a window frame picture) that a settings
 * backup can carry, instead of being constants compiled into the app.
 *
 * Everything lives in the launcher's one preferences store, under `style_` keys, so
 * the ordinary backup / restore carries it all with no format change: the keys are
 * just more strings in the same file. A key that is absent - or whose value does not
 * parse - means "not set", and every consumer falls back to the stock Windows 98
 * colours, so a backup with no style keys in it behaves exactly like the unmodified
 * app. Only the Windows Classic shell is styled; the other shells ignore these keys.
 *
 * The values are read once into [current] by [refresh], which [rocks.gorjan.gokixp.theme.ThemeManager]
 * calls whenever it is constructed - that is, before any window is built. Importing a
 * backup recreates the activity, so a newly imported style is picked up the same way.
 */
object StylePrefs {

    private const val TAG = "StylePrefs"

    // The keys, exactly as they appear in a settings backup.
    const val KEY_TITLE_START = "style_title_start"
    const val KEY_TITLE_END = "style_title_end"
    const val KEY_TITLE_INACTIVE_START = "style_title_inactive_start"
    const val KEY_TITLE_INACTIVE_END = "style_title_inactive_end"
    const val KEY_FACE = "style_face"
    const val KEY_BORDER_DARK = "style_border_dark"
    const val KEY_TITLE_TEXT = "style_title_text"
    const val KEY_FRAME_OUTER = "style_frame_outer"
    const val KEY_FRAME_IMAGE = "style_frame_image"
    const val KEY_FRAME_SLICE = "style_frame_slice"
    const val KEY_FRAME_MODE = "style_frame_mode"
    const val KEY_FONT_FILE = "style_font_file"
    const val KEY_INTERIOR_COLOR = "style_interior_color"
    const val KEY_INTERIOR_IMAGE = "style_interior_image"

    /** The four cut distances of the frame picture, in pixels measured on the picture itself. */
    data class Slice(val left: Int, val top: Int, val right: Int, val bottom: Int)

    /**
     * One read of the style keys. A null field means that key was not set (or did not
     * parse), and the stock colour is used for that part.
     */
    data class Values(
        val titleStart: Int? = null,
        val titleEnd: Int? = null,
        val titleInactiveStart: Int? = null,
        val titleInactiveEnd: Int? = null,
        val face: Int? = null,
        val borderDark: Int? = null,
        val titleText: Int? = null,
        val frameOuter: Int? = null,
        /** File name of the frame picture, inside the imported-icons folder. */
        val frameImage: String? = null,
        val frameSlice: Slice? = null,
        /** True when the frame picture's edges repeat instead of stretching. */
        val frameTile: Boolean = false,
        /** File name of the user's font (.ttf / .otf), inside the fonts folder. */
        val fontFile: String? = null,
        /** The one colour the built-in programs' own surfaces share, when set. */
        val interiorColor: Int? = null,
        /** File name of the interior texture picture, inside the imported-icons folder. */
        val interiorImage: String? = null
    ) {
        /** Any of the four title-bar gradient stops is set. */
        val hasTitleColors: Boolean
            get() = titleStart != null || titleEnd != null ||
                titleInactiveStart != null || titleInactiveEnd != null

        /** Anything that changes the code-built window border is set. */
        val hasBorderOverrides: Boolean
            get() = face != null || borderDark != null || frameOuter != null

        val hasAny: Boolean
            get() = hasTitleColors || hasBorderOverrides || titleText != null || frameImage != null ||
                interiorColor != null || interiorImage != null

        /** Either half of the interior style (see [InteriorStyle]) is set. */
        val hasInterior: Boolean
            get() = interiorColor != null || interiorImage != null
    }

    @Volatile
    var current: Values = Values()
        private set

    /** Re-reads the style keys from the preferences store into [current]. */
    fun refresh(context: Context) {
        try {
            val prefs = context.getSharedPreferences(MainActivity.PREFS_NAME, Context.MODE_PRIVATE)
            current = Values(
                titleStart = parseColor(prefs.getString(KEY_TITLE_START, null)),
                titleEnd = parseColor(prefs.getString(KEY_TITLE_END, null)),
                titleInactiveStart = parseColor(prefs.getString(KEY_TITLE_INACTIVE_START, null)),
                titleInactiveEnd = parseColor(prefs.getString(KEY_TITLE_INACTIVE_END, null)),
                face = parseColor(prefs.getString(KEY_FACE, null)),
                borderDark = parseColor(prefs.getString(KEY_BORDER_DARK, null)),
                titleText = parseColor(prefs.getString(KEY_TITLE_TEXT, null)),
                frameOuter = parseColor(prefs.getString(KEY_FRAME_OUTER, null)),
                frameImage = prefs.getString(KEY_FRAME_IMAGE, null)?.takeIf { it.isNotBlank() },
                frameSlice = parseSlice(prefs.getString(KEY_FRAME_SLICE, null)),
                frameTile = prefs.getString(KEY_FRAME_MODE, null)?.trim()?.equals("tile", ignoreCase = true) == true,
                fontFile = prefs.getString(KEY_FONT_FILE, null)?.takeIf { it.isNotBlank() },
                interiorColor = parseColor(prefs.getString(KEY_INTERIOR_COLOR, null)),
                interiorImage = prefs.getString(KEY_INTERIOR_IMAGE, null)?.takeIf { it.isNotBlank() }
            )
        } catch (e: Exception) {
            // A value of the wrong type in the store must never take the launcher down;
            // the style simply stays unset.
            Log.w(TAG, "Could not read style keys, leaving the style unset", e)
            current = Values()
        }
    }

    /** "#RRGGBB" or "#AARRGGBB", as written in a backup. Anything else is "not set". */
    private fun parseColor(raw: String?): Int? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return try {
            Color.parseColor(text)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Ignoring unparseable style colour: $text")
            null
        }
    }

    /** "left,top,right,bottom" - four pixel counts measured on the frame picture. */
    private fun parseSlice(raw: String?): Slice? {
        val text = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val parts = text.split(",").map { it.trim().toIntOrNull() }
        if (parts.size != 4 || parts.any { it == null || it < 0 }) {
            Log.w(TAG, "Ignoring malformed style_frame_slice: $text")
            return null
        }
        return Slice(parts[0]!!, parts[1]!!, parts[2]!!, parts[3]!!)
    }
}
