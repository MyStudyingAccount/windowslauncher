package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import rocks.gorjan.gokixp.MainActivity
import rocks.gorjan.gokixp.winui.FontHelper

/** The JINE chat window, as a resident code-written program. */
class JineProgram : WindowProgram() {
    override val pkg: String = "custom.jine"
    override val name: String = "JINE"
    override val title: String = "JINE"
    override val widthDp: Int = 320
    override val heightDp: Int = 420
    override val resident: Boolean = true

    override fun icon(context: Context): Drawable? = PoolIcons.load(context, "game:icon_desktop_jine2.png")

    override fun residentPositionDp(screenWidthDp: Int, screenHeightDp: Int): Pair<Int, Int> =
        Pair(12, minOf(96, (screenHeightDp - heightDp - 56).coerceAtLeast(8)))

    override fun buildView(activity: MainActivity): View = JineView(activity)
}

/**
 * The chat surface: her messages on the left with her JINE avatar, the
 * player's picked replies and stamps on the right, the game's read
 * receipt （已读） under the player's messages once its delay passes.
 * Option sets appear as buttons above the bottom bar; the stamp button
 * opens the game's eight player stamps. Tapping the message area skips
 * her current typing delay, as in the game. All wording is the game's
 * own, delivered by [JineEngine]; this view only draws it.
 */
class JineView(context: Context) : LinearLayout(context) {

    private val scrollView = ScrollView(context)
    private val messages = LinearLayout(context)
    private val optionsBox = LinearLayout(context)
    private val stampStrip = HorizontalScrollView(context)
    private val stampRow = LinearLayout(context)

    private var avatar: Drawable? = null
    private val stampBitmaps = mutableMapOf<String, Bitmap?>()
    private var stampsBuilt = false

    private val uiListener: () -> Unit = { render() }

    init {
        orientation = VERTICAL
        setBackgroundColor(BODY)
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()

        avatar = PoolIcons.load(context, "game:icon_jine_ame.png")

        messages.orientation = VERTICAL
        messages.setPadding(dp(10), dp(10), dp(10), dp(10))
        // The game's own JINE window background, behind the messages.
        try {
            context.assets.open("jine/jinebg.png").use { BitmapFactory.decodeStream(it) }
        } catch (e: Exception) {
            null
        }?.let { messages.background = BitmapDrawable(resources, it) }
        scrollView.addView(messages)
        scrollView.setOnClickListener { JineEngine.skipTyping() }
        addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        optionsBox.orientation = VERTICAL
        optionsBox.setPadding(dp(10), dp(6), dp(10), dp(6))
        optionsBox.visibility = View.GONE
        addView(optionsBox)

        stampStrip.visibility = View.GONE
        stampRow.orientation = HORIZONTAL
        stampRow.setPadding(dp(6), dp(6), dp(6), dp(6))
        stampStrip.addView(stampRow)
        addView(stampStrip)

        val bottomBar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setBackgroundColor(TITLE_PINK)
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        val stampButton = Button(context).apply {
            text = "表情包"
            setOnClickListener {
                buildStamps()
                stampStrip.visibility = if (stampStrip.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            }
        }
        FontHelper.applyTo(stampButton)
        bottomBar.addView(stampButton)
        val hint = TextView(context).apply {
            text = "点消息区可以跳过她打字的等待"
            textSize = 11f
            setTextColor(PURPLE)
            setPadding(dp(10), 0, 0, 0)
            gravity = Gravity.CENTER_VERTICAL
        }
        FontHelper.applyTo(hint)
        bottomBar.addView(hint)
        addView(bottomBar)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        JineEngine.init(context)
        JineEngine.addUiListener(uiListener)
        render()
    }

    override fun onDetachedFromWindow() {
        JineEngine.removeUiListener(uiListener)
        super.onDetachedFromWindow()
    }

    private fun buildStamps() {
        if (stampsBuilt) return
        stampsBuilt = true
        val density = resources.displayMetrics.density
        val size = (52 * density).toInt()
        for (key in STAMP_KEYS) {
            val bmp = stampBitmap(key)
            val iv = ImageView(context)
            iv.layoutParams = LinearLayout.LayoutParams(size, size).apply {
                marginEnd = (6 * density).toInt()
            }
            if (bmp != null) iv.setImageBitmap(bmp)
            iv.setOnClickListener {
                JineEngine.sendStamp(key)
                stampStrip.visibility = View.GONE
            }
            stampRow.addView(iv)
        }
    }

    private fun stampBitmap(key: String): Bitmap? {
        if (key !in stampBitmaps) {
            stampBitmaps[key] = try {
                context.assets.open("jine/stamps/$key.png").use { BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                null
            }
        }
        return stampBitmaps[key]
    }

    private fun render() {
        val density = resources.displayMetrics.density
        fun dp(v: Int) = (v * density).toInt()
        messages.removeAllViews()
        for (entry in JineEngine.history) {
            when (entry.who) {
                "ame" -> messages.addView(ameRow(entry, ::dp))
                "pi" -> messages.addView(piRow(entry, ::dp))
                "stamp" -> messages.addView(stampRowView(entry, ::dp))
            }
        }
        optionsBox.removeAllViews()
        val options = JineEngine.pendingOptions
        if (options.isNullOrEmpty()) {
            optionsBox.visibility = View.GONE
        } else {
            optionsBox.visibility = View.VISIBLE
            for (row in options) {
                val button = Button(context).apply {
                    text = row.body
                    layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                        bottomMargin = dp(6)
                    }
                    setOnClickListener { JineEngine.chooseOption(row) }
                }
                FontHelper.applyTo(button)
                optionsBox.addView(button)
            }
        }
        scrollView.post { scrollView.fullScroll(View.FOCUS_DOWN) }
    }

    private fun bubble(text: String, bg: Int, dp: (Int) -> Int): TextView =
        TextView(context).apply {
            this.text = text
            textSize = 14f
            setTextColor(BODY_TEXT)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = GradientDrawable().apply {
                setColor(bg)
                cornerRadius = dp(8).toFloat()
            }
            FontHelper.applyTo(this)
        }

    private fun ameRow(entry: JineEntry, dp: (Int) -> Int): View {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.TOP
            setPadding(0, dp(3), dp(48), dp(3))
        }
        val iv = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(32), dp(32)).apply { marginEnd = dp(6) }
            scaleType = ImageView.ScaleType.CENTER_CROP
            setImageDrawable(avatar)
        }
        row.addView(iv)
        val b = bubble(entry.body, Color.WHITE, dp)
        b.maxWidth = dp(250)
        row.addView(b)
        return row
    }

    private fun piRow(entry: JineEntry, dp: (Int) -> Int): View {
        val col = LinearLayout(context).apply {
            orientation = VERTICAL
            gravity = Gravity.END
            setPadding(dp(48), dp(3), 0, dp(3))
        }
        val b = bubble(entry.body, FACE, dp)
        b.maxWidth = dp(250)
        col.addView(b)
        if (entry.read) {
            val read = TextView(context).apply {
                text = "已读"
                textSize = 10f
                setTextColor(READ_GREY)
                gravity = Gravity.END
            }
            FontHelper.applyTo(read)
            col.addView(read)
        }
        return col
    }

    private fun stampRowView(entry: JineEntry, dp: (Int) -> Int): View {
        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.END
            setPadding(dp(48), dp(3), 0, dp(3))
        }
        val iv = ImageView(context).apply {
            layoutParams = LinearLayout.LayoutParams(dp(84), dp(84))
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageBitmap(stampBitmap(entry.body))
        }
        row.addView(iv)
        return row
    }

    companion object {
        private val PURPLE = Color.rgb(0x4D, 0x23, 0xCF)
        private val TITLE_PINK = Color.rgb(0xF0, 0xD1, 0xF1)
        private val BODY = Color.rgb(0xFF, 0xF8, 0xFF)
        private val BODY_TEXT = Color.rgb(0x2A, 0x14, 0x45)
        private val FACE = Color.rgb(0xED, 0xD8, 0xEF)
        private val READ_GREY = Color.rgb(0x8A, 0x7D, 0x99)

        // The game's eight player stamps, by their reply-pool key.
        private val STAMP_KEYS = listOf("ok", "saikouka", "pien", "doudemoii", "gomen", "sibou", "love", "sorena")
    }
}
