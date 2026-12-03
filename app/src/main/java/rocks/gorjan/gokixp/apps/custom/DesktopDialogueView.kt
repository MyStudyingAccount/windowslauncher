package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.view.Gravity
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import rocks.gorjan.gokixp.winui.FontHelper

/**
 * The dialogue program's face: a small window-styled box that lives on the
 * desktop layer only. It is a child of the desktop icons container, so real
 * windows open over it and it is simply there when the desktop comes back -
 * no overlay permission, no window-system entry.
 *
 * A tap advances to the next line and stays on the last one. The frame is
 * drawn in the game's window colours (purple outline, mint band, pink title
 * strip) so it reads as one of her windows next to the launcher's own.
 */
class DesktopDialogueView(context: Context) : LinearLayout(context) {

    private val portraitView = ImageView(context)
    private val nameView = TextView(context)
    private val bodyView = TextView(context)
    private val moreView = TextView(context)

    private var lines: List<String> = emptyList()
    private var index = 0

    init {
        orientation = VERTICAL
        background = frameBackground()
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        // Title strip: portrait, name tag.
        val titleRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(TITLE_PINK)
            setPadding(dp(8), dp(5), dp(8), dp(5))
        }
        portraitView.layoutParams = LayoutParams(dp(34), dp(34))
        portraitView.scaleType = ImageView.ScaleType.CENTER_CROP
        titleRow.addView(portraitView)
        nameView.apply {
            textSize = 15f
            setTextColor(PURPLE)
            setPadding(dp(8), 0, 0, 0)
        }
        titleRow.addView(nameView)
        addView(titleRow)

        bodyView.apply {
            textSize = 14f
            setTextColor(BODY_TEXT)
            setPadding(dp(12), dp(10), dp(12), dp(4))
            minHeight = dp(64)
        }
        addView(bodyView)

        moreView.apply {
            text = "▼"
            textSize = 10f
            setTextColor(PURPLE)
            gravity = Gravity.END
            setPadding(0, 0, dp(10), dp(6))
        }
        addView(moreView)

        FontHelper.applyTo(nameView)
        FontHelper.applyTo(bodyView)

        setOnClickListener { advance() }
    }

    fun setContent(portrait: Drawable?, speaker: String, newLines: List<String>) {
        portraitView.setImageDrawable(portrait)
        portraitView.visibility = if (portrait != null) View.VISIBLE else View.GONE
        nameView.text = speaker
        lines = newLines
        index = 0
        showLine()
    }

    private fun advance() {
        if (index < lines.lastIndex) {
            index++
            showLine()
        }
    }

    private fun showLine() {
        bodyView.text = lines.getOrNull(index) ?: ""
        moreView.visibility = if (index < lines.lastIndex) View.VISIBLE else View.INVISIBLE
    }

    /** Mint band between two purple outlines, pale body inside - windowbase's layering. */
    private fun frameBackground(): Drawable {
        val density = resources.displayMetrics.density
        fun dp(v: Float) = v * density
        val outer = GradientDrawable().apply {
            setColor(CYAN)
        }
        val inner = GradientDrawable().apply {
            setColor(BODY)
            setStroke(dp(2f).toInt().coerceAtLeast(1), PURPLE)
        }
        val layer = LayerDrawable(arrayOf(outer, inner))
        val band = dp(5f).toInt()
        layer.setLayerInset(1, band, band, band, band)
        return layer
    }

    companion object {
        private val PURPLE = Color.rgb(0x4D, 0x23, 0xCF)
        private val CYAN = Color.rgb(0x90, 0xF4, 0xE4)
        private val TITLE_PINK = Color.rgb(0xF0, 0xD1, 0xF1)
        private val BODY = Color.rgb(0xFF, 0xF8, 0xFF)
        private val BODY_TEXT = Color.rgb(0x2A, 0x14, 0x45)
    }
}
