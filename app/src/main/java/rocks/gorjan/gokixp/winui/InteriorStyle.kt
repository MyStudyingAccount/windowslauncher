package rocks.gorjan.gokixp.winui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Shader
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.view.ViewGroup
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
 *    gradient and bitmap backgrounds are left alone - they are pictures and
 *    borders, not flat interior ground - and so is white: too many
 *    functional surfaces are white, so the few white grounds that *are*
 *    interiors are claimed by name through [applyTo] from the programs
 *    themselves (the Explorer's file area, the Notepad's page).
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
