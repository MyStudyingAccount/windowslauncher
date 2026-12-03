package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import rocks.gorjan.gokixp.winui.FontHelper
import java.text.NumberFormat
import java.util.Locale
import java.util.Random

/**
 * The fake Task Manager's insides, ported from the standalone app's
 * TaskManagerView (com.windose.faketaskmgr). The standalone drew its own
 * window frame because it had no window shell; here the launcher's window
 * provides the frame, so this view draws only the content: the four stat
 * rows and the explanation box for the tapped row.
 *
 * Labels, explanations, colours and the drift rules are the standalone's,
 * unchanged. Values are invented and drift only while the view is on
 * screen (attached); nothing runs in the background.
 */
class StatsView(
    context: Context,
    followersStart: Long,
    stressStart: Int,
    affectionStart: Int,
    darknessStart: Int
) : View(context) {

    private val fill = Paint()
    private val stroke = Paint()
    private val text = Paint()
    private val bmpPaint = Paint()

    private val icons = arrayOfNulls<Bitmap>(4)
    private val rowTops = FloatArray(4)
    private var rowHeight = 0f

    private val rnd = Random()
    private var followers = followersStart
    private var stress = clamp(stressStart)
    private var affection = clamp(affectionStart)
    private var darkness = clamp(darknessStart)
    private val stressHist = mutableListOf<Int>()
    private val affectionHist = mutableListOf<Int>()
    private val darknessHist = mutableListOf<Int>()
    private var selected = 0

    private val handler = Handler(Looper.getMainLooper())
    private var ticking = false
    private val ticker = object : Runnable {
        override fun run() {
            if (!ticking) return
            step()
            invalidate()
            handler.postDelayed(this, 1000)
        }
    }

    init {
        fill.style = Paint.Style.FILL
        stroke.style = Paint.Style.STROKE
        text.isAntiAlias = false
        bmpPaint.isFilterBitmap = false
        text.typeface = FontHelper.customTypeface(context) ?: Typeface.MONOSPACE
        for (i in ICON_FILES.indices) icons[i] = loadAsset(ICON_FILES[i])
        seedHistory(stressHist, stress)
        seedHistory(affectionHist, affection)
        seedHistory(darknessHist, darkness)
    }

    private fun loadAsset(name: String): Bitmap? = try {
        context.assets.open("$ASSET_DIR/$name").use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }

    private fun seedHistory(hist: MutableList<Int>, value: Int) {
        for (i in 0 until HISTORY_LEN) hist.add(clamp(value + rnd.nextInt(7) - 3))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (!ticking) {
            ticking = true
            handler.postDelayed(ticker, 1000)
        }
    }

    override fun onDetachedFromWindow() {
        ticking = false
        handler.removeCallbacks(ticker)
        super.onDetachedFromWindow()
    }

    /** One second of plausible, entirely fake drift - the standalone's rules, unchanged. */
    private fun step() {
        // Followers only ever creep up, a few at a time.
        if (rnd.nextFloat() < 0.35f) {
            followers += 1 + rnd.nextInt(5)
        }
        // Stress creeps up more often than it falls.
        var r = rnd.nextFloat()
        if (r < 0.45f) stress++ else if (r < 0.60f) stress--
        stress = clamp(stress)
        push(stressHist, stress)
        // Affection just wobbles around the middle.
        r = rnd.nextFloat()
        if (r < 0.30f) affection++ else if (r < 0.60f) affection--
        if (affection > 70 && rnd.nextBoolean()) affection--
        if (affection < 30 && rnd.nextBoolean()) affection++
        affection = clamp(affection)
        push(affectionHist, affection)
        // Mental darkness rises slowly and rarely falls.
        r = rnd.nextFloat()
        if (r < 0.22f) darkness++ else if (r < 0.27f) darkness--
        darkness = clamp(darkness)
        push(darknessHist, darkness)
    }

    private fun push(hist: MutableList<Int>, v: Int) {
        hist.add(v)
        while (hist.size > HISTORY_LEN) hist.removeAt(0)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        val u = w / 400f // the reference window is 400 units wide

        // Body first: the window frame is the launcher's, the inside is the game's pale body.
        fill.color = BODY
        canvas.drawRect(0f, 0f, w, h, fill)

        // Stat rows fill the space above the explanation box at the bottom.
        val tooltipH = 100f * u
        val contentTop = 10f * u
        val contentBottom = h - tooltipH - 16f * u
        rowHeight = (contentBottom - contentTop) / 4f
        for (i in 0 until 4) {
            rowTops[i] = contentTop + i * rowHeight
            drawRow(canvas, i, u, w)
        }

        // Explanation box: her own words for the tapped stat, in the style of
        // the game's hover tooltips.
        val tipTop = h - tooltipH - 8f * u
        fill.color = FACE
        canvas.drawRect(15f * u, tipTop, w - 15f * u, h - 15f * u, fill)
        stroke.color = PURPLE
        stroke.strokeWidth = 2f * u
        canvas.drawRect(15f * u, tipTop, w - 15f * u, h - 15f * u, stroke)
        text.color = PURPLE
        text.textSize = 11.5f * u
        text.textAlign = Paint.Align.LEFT
        val lines = wrap(TOOLTIPS[selected], w - 46f * u, text)
        val lineH = 15.5f * u
        var ty = tipTop + 20f * u
        for (line in lines) {
            if (ty > h - 20f * u) break
            canvas.drawText(line, 23f * u, ty, text)
            ty += lineH
        }
    }

    private fun drawRow(canvas: Canvas, i: Int, u: Float, w: Float) {
        val top = rowTops[i]
        val centerY = top + rowHeight / 2f
        // The game's own chibi-Ame status icon for this stat.
        icons[i]?.let {
            canvas.drawBitmap(it, null, RectF(18f * u, centerY - 20f * u, 66f * u, centerY + 20f * u), bmpPaint)
        }
        // Label in light blue.
        text.color = LABEL_BLUE
        text.textSize = 13f * u
        text.textAlign = Paint.Align.LEFT
        canvas.drawText(LABELS[i], 79f * u, top + 24f * u, text)

        if (i == 0) {
            // Followers: one big bare number, no "/100", no graph.
            text.color = NUMBER_PURPLE
            text.textSize = 29f * u
            canvas.drawText(
                NumberFormat.getNumberInstance(Locale.US).format(followers),
                79f * u, top + 62f * u, text
            )
            return
        }
        val value = when (i) {
            1 -> stress
            2 -> affection
            else -> darkness
        }
        val hist = when (i) {
            1 -> stressHist
            2 -> affectionHist
            else -> darknessHist
        }
        // Big number, right-aligned like the reference, red when critical.
        text.color = if (value > 80) RED else NUMBER_PURPLE
        text.textSize = 22f * u
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(value.toString(), 150f * u, top + 60f * u, text)
        text.color = GREY
        text.textSize = 12f * u
        text.textAlign = Paint.Align.LEFT
        canvas.drawText("/100", 157f * u, top + 60f * u, text)
        // Histogram panel on the right.
        val panel = RectF(250f * u, centerY - 27.5f * u, 380f * u, centerY + 27.5f * u)
        fill.color = HIST_BG
        canvas.drawRect(panel, fill)
        stroke.color = PURPLE
        stroke.strokeWidth = 1.5f * u
        canvas.drawRect(panel, stroke)
        fill.color = HIST_LINE
        val barW = panel.width() / HISTORY_LEN
        for (s in hist.indices) {
            val bh = panel.height() * (hist[s] / 100f)
            canvas.drawRect(
                panel.left + s * barW, panel.bottom - bh,
                panel.left + (s + 1) * barW - 1f, panel.bottom, fill
            )
        }
    }

    private fun wrap(src: String, maxWidth: Float, p: Paint): List<String> {
        val out = mutableListOf<String>()
        var line = StringBuilder()
        for (word in src.split(" ")) {
            val trial = if (line.isEmpty()) word else "$line $word"
            if (p.measureText(trial) > maxWidth && line.isNotEmpty()) {
                out.add(line.toString())
                line = StringBuilder(word)
            } else {
                line = StringBuilder(trial)
            }
        }
        if (line.isNotEmpty()) out.add(line.toString())
        return out
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_UP) {
            val y = event.y
            for (i in 0 until 4) {
                if (y >= rowTops[i] && y < rowTops[i] + rowHeight) {
                    selected = i
                    invalidate()
                    return true
                }
            }
        }
        return true
    }

    companion object {
        private const val ASSET_DIR = "custom_program_stats"
        private const val HISTORY_LEN = 30

        // Colours sampled from the game's windowbase_active.png and the
        // Rainmeter Task Manager skin's .ini meters - the standalone's values.
        private val PURPLE = Color.rgb(0x4D, 0x23, 0xCF)
        private val NUMBER_PURPLE = Color.rgb(0x4D, 0x21, 0xCB)
        private val BODY = Color.rgb(0xFF, 0xF8, 0xFF)
        private val LABEL_BLUE = Color.rgb(0x6E, 0xB5, 0xDF)
        private val HIST_BG = Color.rgb(0xDB, 0xBE, 0xED)
        private val HIST_LINE = Color.rgb(0x6E, 0xB4, 0xE1)
        private val GREY = Color.rgb(0x98, 0x98, 0x98)
        private val RED = Color.rgb(0xE7, 0x53, 0x53)
        private val FACE = Color.rgb(0xED, 0xD8, 0xEF)

        private val LABELS = arrayOf("Followers", "Stress", "Affection", "Mental Darkness")

        // Her own explanations, quoted from the game via the Rainmeter skin's
        // "Original" (game-faithful) tooltip texts - the standalone's, verbatim.
        private val TOOLTIPS = arrayOf(
            "this shows you how many people are looking at my social media and streams. " +
                "the more people watch, the more they fulfill my need for approval! " +
                "our goal is to make this number as big as possible!",
            "this shows you how much pressure im feeling. i might start acting weird if " +
                "it gets too high, so watch out! i may even become more scared of the " +
                "internet by day...",
            "this displays how much i love you! it'd be sad if i don't love you enough, " +
                "but if i love you TOO much i might be hard to handle. so try to strike " +
                "a good balance, ok? <3",
            "this lets you know how im doing mentally. how well i cope with reality will " +
                "change depending on the numbers. it might have a bigger influence on my " +
                "future rather than my present state in the game!"
        )

        private val ICON_FILES = arrayOf(
            "icon_status_follower.png", "icon_status_stress.png",
            "icon_status_love.png", "icon_status_yami.png"
        )

        private fun clamp(v: Int): Int = maxOf(0, minOf(100, v))
    }
}
