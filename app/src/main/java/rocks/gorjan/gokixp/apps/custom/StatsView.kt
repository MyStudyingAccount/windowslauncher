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
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import rocks.gorjan.gokixp.winui.FontHelper

/**
 * The Task Manager's insides, drawn the way the game's own Task Manager
 * window draws them (step 10; the step-9 arrangement was still the
 * stream-screen status panel's, not this window's). The game's window
 * (TaskManagerManager + one GraphManager per stat, decompiled from the
 * game in step 10) is four panels of the same shape:
 *
 *  - the followers panel: the game's follower icon, its label and the
 *    count alone - no graph, no status line;
 *  - the stress / affection / darkness panels: icon, label, the value
 *    with its "/100", a one-line status word that follows the value's
 *    band, and a history graph of thirty vertical bars, one bar added
 *    every four seconds at the value's height (of 100).
 *
 * The labels and every status word are the game's own Simplified
 * Chinese, lifted from its text table in step 10 - 粉丝 / 压力 /
 * 好感度 / 阴暗度， and the bands the game itself defines at
 * 20 / 40 / 60 / 80 (GraphManager.getTopic). When a value changes, the
 * game pops the difference (+N / -N) up in a balloon for a few seconds
 * before the status word comes back; the same happens here, the diff
 * standing where the status word stands (beside the count, for the
 * followers). The value turns the game's red - and in the game shakes -
 * at stress 80 and over, affection 0 or full, and darkness 0
 * (GraphManager.NewValue); only the colour is taken, not the shake.
 *
 * The values live in [AmeState]; while this view is on screen it ticks
 * the drift (AmeState.tick()) once a second, as before, and samples the
 * history every fourth tick, as the game does. The history itself is
 * the view's own and starts empty, like the game's. The constructor's
 * start values only seed the shared state on the very first run.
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

    // The three meters' history graphs: thirty bars each, oldest first,
    // heights as fractions of 100. The followers have no graph.
    private val history = Array(3) { FloatArray(BARS) }
    private var tickCount = 0

    // The diff balloon: what to show per stat and until when. Index 0 is
    // the followers, 1..3 the meters.
    private val prevValues = LongArray(4) { -1L }
    private val diffText = arrayOf("", "", "", "")
    private val diffUntil = LongArray(4)

    private val handler = Handler(Looper.getMainLooper())
    private var ticking = false
    private val ticker = object : Runnable {
        override fun run() {
            if (!ticking) return
            AmeState.tick()
            tickCount++
            if (tickCount % 4 == 0) sampleHistory()
            noteChanges()
            invalidate()
            handler.postDelayed(this, 1000)
        }
    }

    // Another program changed the state: note the diffs, redraw.
    private val stateListener: (String) -> Unit = { what ->
        if (what == AmeState.WHAT_STATS) {
            noteChanges()
            invalidate()
        }
    }

    init {
        fill.style = Paint.Style.FILL
        stroke.style = Paint.Style.STROKE
        text.isAntiAlias = false
        bmpPaint.isFilterBitmap = false
        text.typeface = FontHelper.customTypeface(context) ?: Typeface.MONOSPACE
        AmeState.init(context)
        AmeState.seedIfNeeded(followersStart, stressStart, affectionStart, darknessStart)
        for (i in ICON_FILES.indices) icons[i] = loadAsset(ICON_FILES[i])
        noteChanges()
    }

    private fun loadAsset(name: String): Bitmap? = try {
        context.assets.open("$ASSET_DIR/$name").use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
    }

    /** Current values in panel order: followers, stress, affection, darkness. */
    private fun values(): LongArray = longArrayOf(
        AmeState.followers,
        AmeState.stress.toLong(),
        AmeState.love.toLong(),
        AmeState.yami.toLong()
    )

    /** Records any value changes as diff balloons lasting four seconds. */
    private fun noteChanges() {
        val now = SystemClock.uptimeMillis()
        val current = values()
        for (i in 0 until 4) {
            if (prevValues[i] >= 0 && current[i] != prevValues[i]) {
                val d = current[i] - prevValues[i]
                diffText[i] = if (d > 0) "+$d" else d.toString()
                diffUntil[i] = now + 4000
            }
            prevValues[i] = current[i]
        }
    }

    /** Pushes the meters' current heights into their history graphs. */
    private fun sampleHistory() {
        val current = values()
        for (m in 0 until 3) {
            val h = history[m]
            System.arraycopy(h, 1, h, 0, BARS - 1)
            h[BARS - 1] = (current[m + 1] / 100f).coerceIn(0f, 1f)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        AmeState.addListener(stateListener)
        if (!ticking) {
            ticking = true
            handler.postDelayed(ticker, 1000)
        }
    }

    override fun onDetachedFromWindow() {
        ticking = false
        handler.removeCallbacks(ticker)
        AmeState.removeListener(stateListener)
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w == 0f || h == 0f) return
        val u = w / 320f // the reference window is 320 units wide (step 9)

        fill.color = BODY
        canvas.drawRect(0f, 0f, w, h, fill)

        val left = 14f * u
        val right = w - 14f * u
        var y = 10f * u
        drawFollowers(canvas, y, u, left, right)
        y += 56f * u
        stroke.color = PURPLE
        stroke.strokeWidth = 1.5f * u
        canvas.drawLine(left, y + 2f * u, right, y + 2f * u, stroke)
        y += 8f * u
        for (m in 0 until 3) {
            drawMeter(canvas, m, y, u, left, right)
            y += 102f * u
        }
    }

    /** The followers panel: icon, the 粉丝 label, the count - and the diff beside it while it lasts. */
    private fun drawFollowers(canvas: Canvas, top: Float, u: Float, left: Float, right: Float) {
        icons[0]?.let {
            canvas.drawBitmap(it, null, RectF(left, top + 6f * u, left + 42f * u, top + 48f * u), bmpPaint)
        }
        text.textAlign = Paint.Align.LEFT
        text.color = LABEL_BLUE
        text.textSize = 13f * u
        canvas.drawText(LABELS[0], left + 54f * u, top + 20f * u, text)
        text.color = NUMBER_PURPLE
        text.textSize = 27f * u
        canvas.drawText(AmeState.followers.toString(), left + 54f * u, top + 50f * u, text)
        if (SystemClock.uptimeMillis() < diffUntil[0]) {
            // Place the diff just past the count, measured at the count's size.
            text.textSize = 27f * u
            val countWidth = text.measureText(AmeState.followers.toString())
            text.color = if (diffText[0].startsWith("+")) HIST_LINE else RED
            text.textSize = 15f * u
            canvas.drawText(diffText[0], left + 54f * u + countWidth + 8f * u, top + 50f * u, text)
        }
    }

    /**
     * One meter panel in the game's shape: a header row (icon, label,
     * value and "/100"), the status word under it - or the diff while
     * the balloon lasts - and the thirty-bar history graph.
     */
    private fun drawMeter(canvas: Canvas, m: Int, top: Float, u: Float, left: Float, right: Float) {
        val i = m + 1
        val value = when (i) {
            1 -> AmeState.stress
            2 -> AmeState.love
            else -> AmeState.yami
        }
        icons[i]?.let {
            canvas.drawBitmap(it, null, RectF(left, top, left + 30f * u, top + 30f * u), bmpPaint)
        }
        text.textAlign = Paint.Align.LEFT
        text.color = LABEL_BLUE
        text.textSize = 13f * u
        canvas.drawText(LABELS[i], left + 40f * u, top + 20f * u, text)
        // The value, right-aligned, in the game's purple - or its red at
        // the danger points the game itself names.
        val danger = when (i) {
            1 -> value >= 80
            2 -> value == 0 || value >= 100
            else -> value == 0
        }
        text.color = if (danger) RED else NUMBER_PURPLE
        text.textSize = 20f * u
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(value.toString(), right - 38f * u, top + 21f * u, text)
        text.color = GREY
        text.textSize = 11f * u
        text.textAlign = Paint.Align.LEFT
        canvas.drawText("/100", right - 34f * u, top + 21f * u, text)

        // The status word for the value's band, or the diff balloon.
        text.textSize = 12f * u
        if (SystemClock.uptimeMillis() < diffUntil[i]) {
            text.color = if (diffText[i].startsWith("+")) HIST_LINE else RED
            canvas.drawText(diffText[i], left + 40f * u, top + 40f * u, text)
        } else {
            text.color = NUMBER_PURPLE
            canvas.drawText(TOPICS[m][bandOf(value)], left + 40f * u, top + 40f * u, text)
        }

        // The history graph: thirty bars on the lavender panel.
        val graphTop = top + 48f * u
        val graphBottom = top + 94f * u
        fill.color = HIST_BG
        canvas.drawRect(left, graphTop, right, graphBottom, fill)
        val slot = (right - left) / BARS
        val barW = slot * 0.62f
        fill.color = HIST_LINE
        for (b in 0 until BARS) {
            val bh = (graphBottom - graphTop) * history[m][b]
            if (bh <= 0f) continue
            val bx = left + slot * b + (slot - barW) / 2f
            canvas.drawRect(bx, graphBottom - bh, bx + barW, graphBottom, fill)
        }
        stroke.color = PURPLE
        stroke.strokeWidth = 1.5f * u
        canvas.drawRect(left, graphTop, right, graphBottom, stroke)
    }

    /** The game's band edges: a topic per twenty points, the last from 80 up. */
    private fun bandOf(value: Int): Int = when {
        value < 20 -> 0
        value < 40 -> 1
        value < 60 -> 2
        value < 80 -> 3
        else -> 4
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = true

    companion object {
        private const val ASSET_DIR = "custom_program_stats"
        private const val BARS = 30

        // Colours sampled from the game's own graphics: the purple
        // linework, body and face from windowbase_active.png, the pale
        // blue of the game's labels, the graph panel's lavender and
        // blue from the stream screen. The value purple and the red are
        // the exact colours GraphManager sets in the game.
        private val PURPLE = Color.rgb(0x4D, 0x23, 0xCF)
        private val NUMBER_PURPLE = Color.rgb(0x4D, 0x23, 0xCF)
        private val BODY = Color.rgb(0xFF, 0xF8, 0xFF)
        private val LABEL_BLUE = Color.rgb(0x6E, 0xB5, 0xDF)
        private val HIST_BG = Color.rgb(0xDB, 0xBE, 0xED)
        private val HIST_LINE = Color.rgb(0x6E, 0xB4, 0xE1)
        private val GREY = Color.rgb(0x98, 0x98, 0x98)
        private val RED = Color.rgb(0xE7, 0x53, 0x53)

        // The game's own Simplified Chinese labels (its text table,
        // keys Follower / Stress / Love / Yami).
        private val LABELS = arrayOf("粉丝", "压力", "好感度", "阴暗度")

        // The game's own status words per band (its text table, keys
        // Status_Stress00..80, Status_Affection00..80,
        // Status_Mental00..80), in meter order: stress, affection,
        // darkness. The followers have no status words in the game.
        private val TOPICS = arrayOf(
            arrayOf("办得到办得到办得到！", "还撑得住！", "好像有点累了", "好痛苦", "想死了"),
            arrayOf("漠不关心", "炮友", "对象", "小甜熏", "敲喜翻"),
            arrayOf("正常健康", "略有负能", "发作边缘", "正在发作", "彻底堕落")
        )

        private val ICON_FILES = arrayOf(
            "icon_status_follower.png", "icon_status_stress.png",
            "icon_status_love.png", "icon_status_yami.png"
        )
    }
}
