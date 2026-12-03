package rocks.gorjan.gokixp.winui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import rocks.gorjan.gokixp.R
import rocks.gorjan.gokixp.theme.ThemeManager
import java.io.File

/**
 * The interior style: one colour - or one tiled picture - for the surfaces the
 * built-in programs draw *inside* their windows.
 *
 * The window frame, its title bar and its buttons belong to the style
 * interface's face; what is inside the frame was, until now, every program's
 * own business: each layout named the stock Classic grey (or white) for its
 * menu bars, toolbars and content grounds, so no one setting could move them
 * together. The two keys this class serves - style_interior_color and
 * style_interior_image, both read by [StylePrefs] - make those surfaces one
 * class: set a colour and they all take it; name a picture and they are all
 * tiled with it instead (tiling wins over the colour, and the colour is what
 * a surface gets when the picture cannot be read). Set neither and every
 * function here is a no-op, so the stock appearance is preserved exactly.
 * Like the rest of the style interface, only the Windows Classic shell is
 * styled; the callers gate on the theme.
 *
 * The picture lives in the imported-images folder, the same folder the frame
 * picture lives in, so the full backup carries it the same way. It is tiled -
 * repeated edge to edge at its own size, never stretched - by a
 * [BitmapDrawable] in [Shader.TileMode.REPEAT] on both axes.
 *
 * Two ways in, for the two kinds of program this launcher has:
 *  - [applyToTree] walks a window's content area and repaints the flat
 *    surfaces it finds there. A surface counts as an interior surface when
 *    its background is a plain [ColorDrawable] of one of the known interior
 *    colours: the stock Classic face grey, the Classic theme's window
 *    background, any Plus! menu colour (a surface a Plus! theme painted is
 *    still an interior surface), or the style face (a surface the face pass
 *    in FloatingWindowManager painted just before this one runs). Bevelled,
 *    gradient and bitmap backgrounds are left alone by this pass - they are
 *    pictures and borders, not flat interior ground - and so is white: too
 *    many functional surfaces are white, so the few white grounds that *are*
 *    interiors are claimed by name through [applyTo] from the programs
 *    themselves (the Explorer's file area, the Notepad's page).
 *  - [applyToSlicesInTree] (step 9) covers the interior surfaces that are
 *    whole pre-drawn pictures - the Explorer's toolbar/address strip,
 *    status strip and left information panel, the Notepad's status strip -
 *    which the flat pass cannot touch. Each known slice picture is
 *    recoloured pixel by pixel: a pixel's brightness relative to the
 *    Classic grey it was drawn on becomes the same brightness of the
 *    interior colour, so the drawn buttons, grooves and lettering keep
 *    their light and shade and only the hue moves. Saturated pixels (the
 *    information panel's artwork and links) are not grey ground and are
 *    left as drawn. Slices follow the interior *colour* only, never the
 *    texture - the same rule the winui palette path follows.
 *  - [applyTo] puts the interior background on one view the caller names.
 *
 * The winui-toolkit programs, which draw from [WinPalette] rather than from
 * views, are served from the palette itself - see the Classic palette's
 * styled() derivation, which lays the interior colour over the face family
 * and the window white. A palette holds colours only, so those programs get
 * the colour and not the texture; that is recorded in CHANGES.md.
 */
object InteriorStyle {

    private const val TAG = "InteriorStyle"

    /**
     * The Classic theme's window background (themes.xml, Theme.GokiXP.Classic).
     * Program layouts name it through the ?windowBackgroundColor attribute, so
     * at runtime their roots and menu bars are plain ColorDrawables of exactly
     * this colour - and it is *not* the stock face grey the Plus! walker keys
     * off, which is why those bars used to stay grey when the face moved.
     */
    private const val CLASSIC_WINDOW_BACKGROUND = 0xFFD4CEC6.toInt()

    /** Every Plus! menu colour, mirrored from MainActivity's repaintable set. */
    private val plusColors: Set<Int> by lazy {
        ThemeManager.PLUS95_THEMES.mapTo(mutableSetOf()) { it.menuColor }
    }

    // The decoded texture, cached against the file's name, size and
    // modification time - the FontHelper pattern, so a different picture
    // imported under the same name takes effect without restarting the app.
    private var cachedKey: String? = null
    private var cachedBitmap: Bitmap? = null

    /** Either interior key is set. When this is false, everything here is a no-op. */
    val isSet: Boolean
        get() = StylePrefs.current.hasInterior

    /**
     * A fresh interior background: the texture when one is set and readable,
     * else the colour, else null. Fresh on every call on purpose - a Drawable
     * carries one set of bounds, so two views must never share one instance.
     */
    fun background(context: Context): Drawable? {
        textureBitmap(context)?.let { bitmap ->
            return BitmapDrawable(context.resources, bitmap).apply {
                tileModeX = Shader.TileMode.REPEAT
                tileModeY = Shader.TileMode.REPEAT
            }
        }
        return StylePrefs.current.interiorColor?.let { ColorDrawable(it) }
    }

    /** Puts the interior background on [view]. A no-op when no interior is set. */
    fun applyTo(view: View) {
        background(view.context)?.let { view.background = it }
    }

    /**
     * Repaints the flat interior surfaces in [root]'s subtree - [root] itself
     * included - with the interior background. A no-op when no interior is
     * set, or when the texture cannot be read and no colour is set either.
     */
    fun applyToTree(root: View) {
        if (!isSet) return
        if (background(root.context) == null) return
        val stack = ArrayDeque<View>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val v = stack.removeLast()
            val bg = v.background
            if (bg is ColorDrawable && isInteriorSurface(bg.color)) {
                background(v.context)?.let { v.background = it }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
            }
        }
    }

    /** Whether [color] marks one of the flat surfaces the interior style claims. */
    private fun isInteriorSurface(color: Int): Boolean =
        color == ThemeManager.CLASSIC_GRAY ||
            color == CLASSIC_WINDOW_BACKGROUND ||
            color == StylePrefs.current.face ||
            color in plusColors

    // ---- picture slices (step 9) ----

    /**
     * The pre-drawn pictures that are interior surfaces: the Explorer's
     * toolbar/address strip (top), status strip (bottom) and information
     * panel, and the window status strip the Notepad (and only it, among
     * the Classic layouts) uses. Identified by their drawables' constant
     * states, so no layout needs ids or tags for this.
     */
    private val SLICE_RES_IDS = intArrayOf(
        R.drawable.explorer_98_top_left,
        R.drawable.explorer_98_top_middle,
        R.drawable.explorer_98_top_right,
        R.drawable.explorer_98_bottom_left,
        R.drawable.explorer_98_bottom_middle,
        R.drawable.explorer_98_bottom_right,
        R.drawable.explorer_98_middle_design,
        R.drawable.window_bottom_left,
        R.drawable.window_bottom_middle,
        R.drawable.window_bottom_right
    )

    /** The slices' constant states, resolved once per process. */
    private var sliceStates: Map<Drawable.ConstantState, Int>? = null

    /** Recoloured slice bitmaps, by resource and target colour. */
    private val recolorCache = mutableMapOf<String, Bitmap>()

    /**
     * Recolours every known picture slice used as a background in [root]'s
     * subtree, brightness-preservingly, toward the interior colour. A
     * no-op when no interior colour is set (a texture alone does not move
     * the slices - the palette precedent).
     */
    fun applyToSlicesInTree(root: View) {
        val color = StylePrefs.current.interiorColor ?: return
        val states = sliceStates ?: run {
            val map = mutableMapOf<Drawable.ConstantState, Int>()
            for (resId in SLICE_RES_IDS) {
                ContextCompat.getDrawable(root.context, resId)?.constantState?.let { map[it] = resId }
            }
            sliceStates = map
            map
        }
        if (states.isEmpty()) return
        val stack = ArrayDeque<View>()
        stack.addLast(root)
        while (stack.isNotEmpty()) {
            val v = stack.removeLast()
            val bg = v.background
            if (bg is BitmapDrawable) {
                val resId = bg.constantState?.let { states[it] }
                if (resId != null) {
                    recoloredBitmap(v.context, resId, color)?.let { bitmap ->
                        v.background = BitmapDrawable(v.resources, bitmap)
                    }
                }
            }
            if (v is ViewGroup) {
                for (i in 0 until v.childCount) stack.addLast(v.getChildAt(i))
            }
        }
    }

    /** The slice picture [resId], recoloured toward [color]; cached per pair. */
    private fun recoloredBitmap(context: Context, resId: Int, color: Int): Bitmap? {
        val key = "$resId:$color"
        recolorCache[key]?.let { return it }
        val source = try {
            BitmapFactory.decodeResource(context.resources, resId)
        } catch (e: Exception) {
            Log.w(TAG, "Could not decode slice $resId", e)
            null
        } ?: return null
        val out = remapBitmap(source, color)
        if (out !== source) source.recycle()
        recolorCache[key] = out
        return out
    }

    /**
     * The brightness-preserving recolour: each pixel's luminance, measured
     * against the Classic grey the slices were drawn on, scales the target
     * colour - the ground lands exactly on the interior colour, highlights
     * come out lighter, the drawn lettering and bevel shadows stay dark.
     * How far a pixel moves fades out as its saturation rises, so coloured
     * artwork drawn on a slice (the information panel's picture and links)
     * keeps its own colours; only the grey and near-white ground moves.
     */
    private fun remapBitmap(src: Bitmap, target: Int): Bitmap {
        val w = src.width
        val h = src.height
        if (w == 0 || h == 0) return src
        val px = IntArray(w * h)
        src.getPixels(px, 0, w, 0, 0, w, h)
        val anchor = luminance(ThemeManager.CLASSIC_GRAY)
        val tr = Color.red(target)
        val tg = Color.green(target)
        val tb = Color.blue(target)
        for (i in px.indices) {
            val c = px[i]
            val a = Color.alpha(c)
            if (a == 0) continue
            val r = Color.red(c)
            val g = Color.green(c)
            val b = Color.blue(c)
            val max = maxOf(r, g, b)
            val saturation = if (max == 0) 0f else (max - minOf(r, g, b)).toFloat() / max
            val blend = when {
                saturation <= SATURATION_FULL -> 1f
                saturation >= SATURATION_NONE -> 0f
                else -> (SATURATION_NONE - saturation) / (SATURATION_NONE - SATURATION_FULL)
            }
            if (blend == 0f) continue
            val ratio = (0.299f * r + 0.587f * g + 0.114f * b) / anchor
            val nr = (tr * ratio).toInt().coerceIn(0, 255)
            val ng = (tg * ratio).toInt().coerceIn(0, 255)
            val nb = (tb * ratio).toInt().coerceIn(0, 255)
            px[i] = Color.argb(
                a,
                r + ((nr - r) * blend).toInt(),
                g + ((ng - g) * blend).toInt(),
                b + ((nb - b) * blend).toInt()
            )
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(px, 0, w, 0, 0, w, h)
        return out
    }

    private fun luminance(color: Int): Float =
        0.299f * Color.red(color) + 0.587f * Color.green(color) + 0.114f * Color.blue(color)

    /** Saturation at or below this is grey ground: fully recoloured. */
    private const val SATURATION_FULL = 0.22f

    /** Saturation at or above this is drawn artwork: left exactly as drawn. */
    private const val SATURATION_NONE = 0.42f

    /** The texture picture named by the style keys, decoded once and cached. */
    private fun textureBitmap(context: Context): Bitmap? {
        val name = StylePrefs.current.interiorImage ?: return null
        val file = File(File(context.filesDir, StyleDrawables.IMPORTED_FILES_DIR), name)
        if (!file.isFile) return null
        val key = "${file.name}:${file.length()}:${file.lastModified()}"
        if (key == cachedKey) return cachedBitmap
        val loaded = try {
            BitmapFactory.decodeFile(file.absolutePath)
        } catch (e: Exception) {
            Log.w(TAG, "Could not load the interior texture $name", e)
            null
        }
        cachedKey = key
        cachedBitmap = loaded
        return loaded
    }
}
