package rocks.gorjan.gokixp.winui

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import java.io.File
import kotlin.math.roundToInt

/**
 * Drawables built from the style interface's values ([StylePrefs]).
 *
 * Every function here returns null - or is only called - when the relevant style
 * keys are not set, so the caller falls back to the stock XML drawable and the
 * unmodified appearance is preserved exactly. These are the runtime replacements
 * for the three pieces of Classic chrome that used to exist only as XML: the
 * title-bar gradient, and the bevelled border that windows, buttons and the Start
 * menu share.
 */
object StyleDrawables {

    // The stock stops, from windows_98_dialog_title_bar.xml and its inactive twin.
    private const val STOCK_TITLE_START = 0xFF000080.toInt()
    private const val STOCK_TITLE_END = 0xFF1084D0.toInt()
    private const val STOCK_TITLE_INACTIVE_START = 0xFF808080.toInt()
    private const val STOCK_TITLE_INACTIVE_END = 0xFFC0C0C0.toInt()

    // The stock border colours, from win98_start_menu_border.xml.
    private const val STOCK_FACE = 0xFFD3CEC7.toInt()
    private const val STOCK_BORDER_LIGHT = 0xFFFFFFFF.toInt()
    private const val STOCK_BORDER_DARK = 0xFF080808.toInt()

    /** The folder inside the app's private storage where picked images live. */
    const val IMPORTED_FILES_DIR = "imported_icons"

    /**
     * The Classic title bar as a gradient, when any title colour is set. A stop the
     * backup did not set keeps its stock colour, so setting only the active pair
     * still leaves a sensible grey gradient on inactive windows.
     */
    fun titleBarGradient(values: StylePrefs.Values, active: Boolean): GradientDrawable? {
        if (!values.hasTitleColors) return null
        val (start, end) = if (active) {
            (values.titleStart ?: STOCK_TITLE_START) to (values.titleEnd ?: STOCK_TITLE_END)
        } else {
            (values.titleInactiveStart ?: STOCK_TITLE_INACTIVE_START) to
                (values.titleInactiveEnd ?: STOCK_TITLE_INACTIVE_END)
        }
        return GradientDrawable(
            GradientDrawable.Orientation.LEFT_RIGHT,
            intArrayOf(start, end)
        )
    }

    /**
     * The border from win98_start_menu_border.xml, rebuilt in code so its colours
     * can come from the style keys: the fill is the style face, the light edge stays
     * white, the dark edge is the style's border colour. When the outer-frame key
     * is set, one more flat ring of that colour goes around the whole thing - the
     * stock XML has no layer for it, which is the only reason this is built in code.
     */
    fun classicBorderDrawable(context: Context, values: StylePrefs.Values): LayerDrawable {
        val density = context.resources.displayMetrics.density
        val line = (2 * density).roundToInt().coerceAtLeast(1)
        val face = values.face ?: STOCK_FACE
        val dark = values.borderDark ?: STOCK_BORDER_DARK
        val outer = values.frameOuter
        val shift = if (outer != null) line else 0

        fun plate(strokeColor: Int?): GradientDrawable =
            GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(face)
                if (strokeColor != null) setStroke(line, strokeColor)
            }

        val layers = mutableListOf<Drawable>()
        val insets = mutableListOf<IntArray>() // left, top, right, bottom per layer

        if (outer != null) {
            layers += GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                setColor(outer)
            }
            insets += intArrayOf(0, 0, 0, 0)
        }
        // The XML's four plates, in its order.
        layers += plate(null); insets += intArrayOf(shift, shift, shift, shift)
        layers += plate(STOCK_BORDER_LIGHT)
        insets += intArrayOf(shift, shift, shift + line, shift + line)
        layers += plate(dark)
        insets += intArrayOf(shift + line, shift + line, shift, shift)
        layers += plate(null)
        insets += intArrayOf(shift + line, shift + line, shift + line, shift + line)

        return LayerDrawable(layers.toTypedArray()).apply {
            insets.forEachIndexed { index, rect ->
                setLayerInset(index, rect[0], rect[1], rect[2], rect[3])
            }
        }
    }

    /**
     * The window frame picture named by the style keys, as a nine-patch drawable,
     * or null when no picture is set or the file cannot be read - in which case the
     * caller keeps the colour border, exactly as if the key had not been set.
     *
     * The picture lives in the imported-images folder, the same folder the icon
     * picker writes to and the full backup carries, so a frame picture travels
     * with a backup like any other picked image. With no cut distances set, each
     * side defaults to 24 of the picture's pixels (or a quarter of the picture,
     * when the picture is smaller than that).
     */
    fun frameDrawable(context: Context): NinePatchDrawable? {
        val values = StylePrefs.current
        val fileName = values.frameImage ?: return null
        val file = File(File(context.filesDir, IMPORTED_FILES_DIR), fileName)
        if (!file.isFile) return null
        val bitmap = try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            null
        } ?: return null

        val slice = values.frameSlice ?: StylePrefs.Slice(
            left = minOf(24, bitmap.width / 4),
            top = minOf(24, bitmap.height / 4),
            right = minOf(24, bitmap.width / 4),
            bottom = minOf(24, bitmap.height / 4)
        )
        return NinePatchDrawable(
            bitmap = bitmap,
            slice = slice,
            tileEdges = values.frameTile,
            centerColor = values.face ?: STOCK_FACE,
            scale = context.resources.displayMetrics.density
        )
    }
}
