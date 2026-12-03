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

/**
 * The fake Task Manager's insides. Step 8 ported the standalone app's
 * TaskManagerView layout (label over big number, a history histogram in a
 * panel on the right); the user rejected that layout in step 9 - it was
 * the Rainmeter skin's arrangement, not the game's - so the drawing now
 * follows the game's own status presentation instead:
 *
 *  - the ground is the pale body of the game's windows (windowbase_active
 *    .png: body #FFF8FF, purple #4D23CF linework, pink #F0D1F1 accents);
 *  - each stat is the game's own icon_status_* picture, its name in the
 *    game's pale blue, its value in purple - the arrangement the game
 *    itself uses for her parameters, on the stream screen's status panel
 *    and in its Task Manager window alike;
 *  - the value's bar is a single horizontal gauge in the game's graph
 *    colours (lavender #DBBEED track, blue #6EB4E1 fill, the same red
 *    #E75353 past 80) - the histogram is gone with the layout it came
 *    from. There is no ready-made Task Manager window picture in the
 *    game files to copy (only its taskbar icon); this is a composition
 *    from the game's window and status pieces, not a traced image.
 *
 * What did not change: the content (followers as one big bare number,
 * the three stats, the tapped row's explanation in the box at the
 * bottom, in her own words from the game) and the behaviour - the values
 * live in [AmeState], this view reads them for drawing and, while it is
 * on screen, ticks the drift (the standalone's rules, now in
 * AmeState.tick()) once a second. The constructor's start values only
 * seed the shared state on the very first run.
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
    private val rowHeights = FloatArray(4)
    private var selected = 0

    private val handler = Handler(Looper.getMainLooper())
    private var ticking = false
    private val ticker = object : Runnable {
        override fun run() {
            if (!ticking) return
            AmeState.tick()
            invalidate()
            handler.postDelayed(this, 1000)
        }
    }

    // Another program changed the state: redraw with the new numbers.
    private val stateListener: (String) -> Unit = { what ->
        if (what == AmeState.WHAT_STATS) invalidate()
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
    }

    private fun loadAsset(name: String): Bitmap? = try {
        context.assets.open("$ASSET_DIR/$name").use { BitmapFactory.decodeStream(it) }
    } catch (e: Exception) {
        null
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

        // Body first: the window frame is the launcher's, the inside is the game's pale body.
        fill.color = BODY
        canvas.drawRect(0f, 0f, w, h, fill)

        // The followers block at the top, set off by the purple rule the
        // game's windows draw under their title area; the three stat rows
        // under it; the explanation box anchored to the bottom, so a
        // taller window only widens the gap in between.
        val left = 14f * u
        val right = w - 14f * u
        var y = 10f * u
        rowTops[0] = y
        rowHeights[0] = 72f * u
        drawFollowers(canvas, y, u, left, right)
        y += 72f * u
        stroke.color = PURPLE
        stroke.strokeWidth = 1.5f * u
        canvas.drawLine(left, y + 3f * u, right, y + 3f * u, stroke)
        y += 6f * u
        for (i in 1 until 4) {
            rowTops[i] = y
            rowHeights[i] = 54f * u
            drawStat(canvas, i, y, u, left, right)
            y += 54f * u
        }

        // Explanation box: her own words for the tapped stat, in the style of
        // the game's hover tooltips.
        val tooltipH = 76f * u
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

    /** The followers block: her follower icon, the blue label, one big bare number. */
    private fun drawFollowers(canvas: Canvas, top: Float, u: Float, left: Float, right: Float) {
        if (selected == 0) {
            fill.color = FACE
            canvas.drawRect(6f * u, top, right + 8f * u, top + 72f * u, fill)
        }
        icons[0]?.let {
            canvas.drawBitmap(it, null, RectF(left, top + 14f * u, left + 44f * u, top + 58f * u), bmpPaint)
        }
        text.textAlign = Paint.Align.LEFT
        text.color = LABEL_BLUE
        text.textSize = 13f * u
        canvas.drawText(LABELS[0], left + 56f * u, top + 24f * u, text)
        text.color = NUMBER_PURPLE
        text.textSize = 29f * u
        canvas.drawText(
            NumberFormat.getNumberInstance(Locale.US).format(AmeState.followers),
            left + 56f * u, top + 60f * u, text
        )
    }

    /**
     * One stat row in the game's idiom: icon and blue label on the left,
     * the value at the right in purple (red past 80, as the game's graph
     * turns), and under them a single horizontal gauge - lavender track,
     * blue fill - in place of the standalone's history histogram.
     */
    private fun drawStat(canvas: Canvas, i: Int, top: Float, u: Float, left: Float, right: Float) {
        val value = when (i) {
            1 -> AmeState.stress
            2 -> AmeState.love
            else -> AmeState.yami
        }
        // The tapped row is lit, so the explanation below has a visible owner.
        if (selected == i) {
            fill.color = FACE
            canvas.drawRect(6f * u, top, right + 8f * u, top + 54f * u, fill)
        }
        icons[i]?.let {
            canvas.drawBitmap(it, null, RectF(left, top + 3f * u, left + 34f * u, top + 37f * u), bmpPaint)
        }
        text.textAlign = Paint.Align.LEFT
        text.color = LABEL_BLUE
        text.textSize = 13f * u
        canvas.drawText(LABELS[i], left + 44f * u, top + 22f * u, text)
        // The value, right-aligned like the game's counters.
        text.color = if (value > 80) RED else NUMBER_PURPLE
        text.textSize = 20f * u
        text.textAlign = Paint.Align.RIGHT
        canvas.drawText(value.toString(), right - 40f * u, top + 24f * u, text)
        text.color = GREY
        text.textSize = 11f * u
        text.textAlign = Paint.Align.LEFT
        canvas.drawText("/100", right - 36f * u, top + 24f * u, text)
        // The gauge.
        val barTop = top + 30f * u
        val barBottom = barTop + 10f * u
        val barLeft = left + 44f * u
        fill.color = HIST_BG
        canvas.drawRect(barLeft, barTop, right, barBottom, fill)
        fill.color = if (value > 80) RED else HIST_LINE
        canvas.drawRect(barLeft, barTop, barLeft + (right - barLeft) * (value / 100f), barBottom, fill)
        stroke.color = PURPLE
        stroke.strokeWidth = 1.5f * u
        canvas.drawRect(barLeft, barTop, right, barBottom, stroke)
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
                if (y >= rowTops[i] && y < rowTops[i] + rowHeights[i]) {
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

        // Colours sampled from the game's own graphics: the purple linework,
        // body and face from windowbase_active.png, the pale blue of the
        // game's labels, and the graph panel's lavender and blue from the
        // stream screen - now the gauge's track and fill.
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
    }
}
