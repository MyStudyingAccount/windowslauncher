package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import org.json.JSONObject
import rocks.gorjan.gokixp.MainActivity
import java.util.Random
import java.util.zip.ZipInputStream

/** The desktop webcam window, as a resident code-written program. */
class WebcamProgram : WindowProgram() {
    override val pkg: String = "custom.webcam"
    override val name: String = "Webcam"
    override val title: String = "Webcam"
    override val widthDp: Int = 320
    override val heightDp: Int = 240
    override val resident: Boolean = true

    override fun icon(context: Context): Drawable? = PoolIcons.load(context, "game:icon_ame.png")

    override fun residentPositionDp(screenWidthDp: Int, screenHeightDp: Int): Pair<Int, Int> =
        Pair((screenWidthDp - widthDp - 12).coerceAtLeast(8), 12)

    override fun buildView(activity: MainActivity): View = WebcamView(activity)
}

/** One extracted animation: keyframes of (start second, frame file name). */
class WebcamAnim(val loop: Boolean, val stop: Float, val frames: List<Pair<Float, String>>)

/**
 * The frame data extracted from the game's own animation bundles, packed
 * into a single zip (assets/webcam_ame.zip) because the loose folder held
 * ~780 files - too many to push through GitHub's web upload. Inside the
 * zip the layout is the old folder's: index.json and the background PNGs
 * at the root, one folder of frame PNGs per animation. The index is parsed
 * once, lazily; an animation's frames are decoded on first use and cached
 * (last few animations only), never all up front.
 */
object WebcamAnims {
    private const val ZIP = "webcam_ame.zip"
    private const val DIR_PREFIX = "webcam_ame/"
    private var index: Map<String, WebcamAnim>? = null
    private val bitmapCache = object : LinkedHashMap<String, List<Bitmap>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Bitmap>>): Boolean = size > 6
    }

    /** Raw bytes of one entry inside the zip, or null when absent/unreadable. */
    private fun readEntry(context: Context, entryName: String): ByteArray? = try {
        context.assets.open(ZIP).use { input ->
            ZipInputStream(input).use { zip ->
                var entry = zip.nextEntry
                var found: ByteArray? = null
                while (entry != null) {
                    if (entry.name == entryName) {
                        found = zip.readBytes()
                        break
                    }
                    entry = zip.nextEntry
                }
                found
            }
        }
    } catch (e: Exception) {
        Log.w("WebcamAnims", "Could not read zip entry $entryName", e)
        null
    }

    @Synchronized
    fun anim(context: Context, name: String): WebcamAnim? {
        if (index == null) {
            index = try {
                val bytes = readEntry(context, "index.json")
                    ?: throw IllegalStateException("index.json missing from $ZIP")
                val root = JSONObject(String(bytes, Charsets.UTF_8))
                val map = mutableMapOf<String, WebcamAnim>()
                for (key in root.keys()) {
                    val obj = root.getJSONObject(key)
                    val arr = obj.getJSONArray("frames")
                    val frames = (0 until arr.length()).map { i ->
                        val f = arr.getJSONArray(i)
                        f.getDouble(0).toFloat() to f.getString(1)
                    }
                    map[key] = WebcamAnim(obj.getBoolean("loop"), obj.getDouble("stop").toFloat(), frames)
                }
                map
            } catch (e: Exception) {
                Log.w("WebcamAnims", "Could not load animation index", e)
                emptyMap()
            }
        }
        return index?.get(name)
    }

    @Synchronized
    fun frames(context: Context, name: String): List<Bitmap>? {
        bitmapCache[name]?.let { return it }
        val anim = anim(context, name) ?: return null
        // One pass through the zip, decoding only this animation's frames.
        val wanted = anim.frames.map { it.second }.toSet()
        val decoded = mutableMapOf<String, Bitmap>()
        var failed = false
        try {
            context.assets.open(ZIP).use { input ->
                ZipInputStream(input).use { zip ->
                    var entry = zip.nextEntry
                    while (entry != null && !failed) {
                        val entryName = entry.name
                        if (entryName.startsWith("$name/")) {
                            val file = entryName.substring(name.length + 1)
                            if (file in wanted && file !in decoded) {
                                val bytes = zip.readBytes()
                                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                if (bmp == null) {
                                    Log.w("WebcamAnims", "Could not decode frame $entryName")
                                    failed = true
                                } else {
                                    decoded[file] = bmp
                                }
                            }
                        }
                        entry = zip.nextEntry
                    }
                }
            }
        } catch (e: Exception) {
            Log.w("WebcamAnims", "Could not load frames for $name", e)
            return null
        }
        if (failed || decoded.size < wanted.size) return null
        // bitmaps[i] belongs to frames[i]; repeated frame files share one instance.
        val bitmaps = anim.frames.map { (_, file) -> decoded[file] ?: return null }
        bitmapCache[name] = bitmaps
        return bitmaps
    }

    fun loadAssetBitmap(context: Context, path: String): Bitmap? =
        if (path.startsWith(DIR_PREFIX)) {
            // The webcam backgrounds moved into the zip with the frames.
            readEntry(context, path.substring(DIR_PREFIX.length))?.let { bytes ->
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
            }
        } else {
            try {
                context.assets.open(path).use { BitmapFactory.decodeStream(it) }
            } catch (e: Exception) {
                null
            }
        }
}

/**
 * The webcam window's insides: her room as the background (the shield
 * variants follow the follower count, as in the game), and her frame
 * animation on top. Which animation plays follows the game's WebCamManager
 * rules, ported from the decompiled source: stress / mental darkness /
 * affection pick a tier, each tier is a normal-face + happy-face pair (the
 * big "normal" pool below the thresholds), stress >= 60 swaps the pair for
 * an irritated + anxious pair, and the activity animations (phone, movie,
 * game, going out) run the same tier cascade. Tapping her is the game's
 * head-pat: she switches to the current tier's happy face for a moment.
 *
 * Desktop adaptations, kept minimal: there is no game clock or event
 * system, so activities rotate on a timer (mostly she idles), and the
 * phone-looking animation also fires when JINE activity is announced
 * through [AmeState] - in the game that is what her JINE stamp does.
 */
class WebcamView(context: Context) : FrameLayout(context) {

    private enum class Mode { FACE, ACTIVITY, ONESHOT }

    private val backgroundView = ImageView(context)
    private val girlView = ImageView(context)
    private val handler = Handler(Looper.getMainLooper())
    private val rnd = Random()

    private var running = false
    private var mode = Mode.FACE
    private var currentAnim: String = ""
    private var currentFrames: List<Bitmap> = emptyList()
    private var animStartedAt = 0L
    private var shownFrame = -1

    private var baseAnim: String = "stream_ame_idle"
    private var poolKey: String = ""
    private var nextActivityAt = 0L
    private var activityEndAt = 0L
    private var oneshotEndAt = 0L
    private var preOneshotAnim: String = ""
    private var preOneshotMode = Mode.FACE
    private var preOneshotElapsedMs = 0L

    private var backgroundForFollowers: Long = -1

    private val stateListener: (String) -> Unit = { what ->
        when (what) {
            AmeState.WHAT_STATS -> {
                refreshBackground()
                if (mode == Mode.FACE && tierPool().first != poolKey) randomizeBase()
            }
            AmeState.WHAT_PHONE -> {
                // In the game, her JINE stamp makes the webcam girl look at
                // her phone; JINE exchanges announce the same moment here.
                if (mode != Mode.ONESHOT) playOneShot(watchSpAnim(), PHONE_LOOK_MS)
            }
        }
    }

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            step()
            handler.postDelayed(this, TICK_MS)
        }
    }

    init {
        backgroundView.scaleType = ImageView.ScaleType.FIT_XY
        girlView.scaleType = ImageView.ScaleType.FIT_XY
        addView(backgroundView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        addView(girlView, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        girlView.setOnClickListener { onTap() }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        AmeState.init(context)
        refreshBackground()
        poolKey = tierPool().first
        randomizeBase()
        nextActivityAt = SystemClock.uptimeMillis() + FIRST_ACTIVITY_DELAY_MS
        AmeState.addListener(stateListener)
        running = true
        handler.post(ticker)
    }

    override fun onDetachedFromWindow() {
        running = false
        handler.removeCallbacks(ticker)
        AmeState.removeListener(stateListener)
        super.onDetachedFromWindow()
    }

    // ---- playback ----

    private fun step() {
        val now = SystemClock.uptimeMillis()
        when (mode) {
            Mode.ONESHOT -> if (now >= oneshotEndAt) {
                val back = preOneshotMode
                when {
                    back == Mode.ACTIVITY && now >= activityEndAt -> endActivity(now)
                    back == Mode.ACTIVITY || back == Mode.FACE -> {
                        mode = back
                        setAnim(preOneshotAnim, preOneshotElapsedMs)
                    }
                    else -> {
                        // Never restore into ONESHOT itself (see playOneShot):
                        // fall back to the idle face instead of freezing.
                        mode = Mode.FACE
                        setAnim(baseAnim)
                    }
                }
            }
            Mode.ACTIVITY -> if (now >= activityEndAt) endActivity(now)
            Mode.FACE -> if (now >= nextActivityAt) startActivity(now)
        }
        showFrame(now)
    }

    private fun showFrame(now: Long) {
        val anim = WebcamAnims.anim(context, currentAnim) ?: return
        if (anim.frames.isEmpty() || currentFrames.isEmpty()) return
        var elapsed = (now - animStartedAt) / 1000f
        if (elapsed >= anim.stop) {
            if (currentAnim == HANDSPINNER_FIRST) {
                // The game chains the two hand-spinner clips on exit.
                baseAnim = HANDSPINNER_SECOND
                if (mode == Mode.FACE) setAnim(baseAnim)
                return
            }
            if (anim.loop) {
                animStartedAt = now - ((elapsed % anim.stop) * 1000).toLong()
                elapsed %= anim.stop
            } else {
                elapsed = anim.stop
            }
        }
        var idx = 0
        for (i in anim.frames.indices) {
            if (anim.frames[i].first <= elapsed) idx = i else break
        }
        if (idx != shownFrame && idx < currentFrames.size) {
            shownFrame = idx
            girlView.setImageBitmap(currentFrames[idx])
        }
    }

    private fun setAnim(name: String) = setAnim(name, 0L)

    /**
     * Switches the playing clip. [startOffsetMs] resumes a clip part-way
     * through - the head-pat restore uses it, so the interrupted animation
     * continues where the tap cut it off instead of restarting.
     */
    private fun setAnim(name: String, startOffsetMs: Long) {
        val frames = WebcamAnims.frames(context, name)
        if (frames == null) {
            Log.w("WebcamView", "Animation $name unavailable")
            return
        }
        currentAnim = name
        currentFrames = frames
        animStartedAt = SystemClock.uptimeMillis() - startOffsetMs
        shownFrame = -1
        showFrame(animStartedAt + startOffsetMs)
    }

    /**
     * Plays a one-shot clip over whatever is playing and returns to it when
     * the clip's time is up. The state to return to is saved only on the
     * way INTO a one-shot: a second one-shot starting while one is already
     * playing (a second tap during the happy face, or a tap during the
     * phone look) just swaps the clip and restarts the timer. Saving the
     * pre-state unconditionally - as step 8 did - recorded ONESHOT itself
     * as the restore target, and the restore then re-entered the one-shot
     * branch every tick, restarting the clip forever: the frozen head-pat
     * the user reported.
     */
    private fun playOneShot(name: String, durationMs: Long) {
        if (mode != Mode.ONESHOT) {
            preOneshotAnim = currentAnim
            preOneshotMode = mode
            preOneshotElapsedMs = SystemClock.uptimeMillis() - animStartedAt
        }
        mode = Mode.ONESHOT
        oneshotEndAt = SystemClock.uptimeMillis() + durationMs
        setAnim(name)
    }

    // ---- behaviour (the game's WebCamManager, ported) ----

    private fun randomizeBase() {
        val (key, pool) = tierPool()
        poolKey = key
        baseAnim = pool[rnd.nextInt(pool.size)]
        if (mode == Mode.FACE) setAnim(baseAnim)
    }

    private fun startActivity(now: Long) {
        val roll = rnd.nextInt(100)
        val anim = when {
            roll < 25 -> watchSpAnim()
            roll < 45 -> movieAnim()
            roll < 65 -> gamingAnim()
            roll < 75 -> goOutAnim()
            else -> null
        }
        if (anim == null) {
            nextActivityAt = now + ACTIVITY_GAP_MS + rnd.nextInt(ACTIVITY_GAP_MS.toInt())
            return
        }
        mode = Mode.ACTIVITY
        activityEndAt = now + ACTIVITY_DURATION_MS
        nextActivityAt = activityEndAt + ACTIVITY_GAP_MS + rnd.nextInt(ACTIVITY_GAP_MS.toInt())
        setAnim(anim)
    }

    private fun endActivity(now: Long) {
        mode = Mode.FACE
        randomizeBase()
        if (nextActivityAt < now) {
            nextActivityAt = now + ACTIVITY_GAP_MS + rnd.nextInt(ACTIVITY_GAP_MS.toInt())
        }
    }

    private fun onTap() {
        // The game's head-pat (Nade): not while she is out or already melting.
        if (currentAnim.startsWith("stream_ame_out_") || currentAnim == "stream_ame_h_heart") return
        if (currentAnim.startsWith("stream_ame_hair_")) return
        playOneShot(happyAnim(), HAPPY_MS)
    }

    private fun refreshBackground() {
        val followers = AmeState.followers
        if (followers == backgroundForFollowers) return
        backgroundForFollowers = followers
        val file = when {
            followers > 1_000_000 -> "bg_stream_shield_gold.png"
            followers > 100_000 -> "bg_stream_shield_silver.png"
            else -> "bg_stream.png"
        }
        WebcamAnims.loadAssetBitmap(context, "webcam_ame/$file")?.let { backgroundView.setImageBitmap(it) }
    }

    /** GetStatusFace(): which tier she is in, and its normal/happy pair. */
    private fun tierPool(): Pair<String, Array<String>> {
        val stress = AmeState.stress
        val yami = AmeState.yami
        val love = AmeState.love
        if (yami >= 80 && love >= 80) {
            return if (stress >= 60) "yamisuki5s" to YAMISUKI5_STRESS else "yamisuki5" to YAMISUKI5
        }
        if (love >= yami) {
            if (love >= 80) return if (stress >= 60) "suki5s" to SUKI5_STRESS else "suki5" to SUKI5
            if (love >= 60) return if (stress >= 60) "suki4s" to SUKI4_STRESS else "suki4" to SUKI4
        } else {
            if (yami >= 80) return if (stress >= 60) "yami5s" to YAMI5_STRESS else "yami5" to YAMI5
            if (yami >= 60) return if (stress >= 60) "yami4s" to YAMI4_STRESS else "yami4" to YAMI4
        }
        return if (stress >= 60) "normals" to NORMAL_STRESS else "normal" to NORMAL
    }

    /** happy(): the current tier's happy face (stress does not take part). */
    private fun happyAnim(): String {
        val yami = AmeState.yami
        val love = AmeState.love
        if (yami >= 80 && love >= 80) return "stream_ame_idle_happy_g"
        if (love >= yami) {
            if (love >= 80) return "stream_ame_idle_happy_f"
            if (love >= 60) return "stream_ame_idle_happy_e"
        } else {
            if (yami >= 80) return "stream_ame_idle_happy_c"
            if (yami >= 60) return "stream_ame_idle_happy_b"
        }
        return "stream_ame_smile"
    }

    /** WatchSp(): looking at her phone, tier by tier. */
    private fun watchSpAnim(): String {
        val yami = AmeState.yami
        val love = AmeState.love
        if (yami >= 80 && love >= 80) return "stream_ame_talk_g"
        if (love >= yami) {
            if (love >= 80) return "stream_ame_talk_f"
            if (love >= 60) return "stream_ame_talk_e"
        } else {
            if (yami >= 80) return "stream_ame_talk_c"
            if (yami >= 60) return "stream_ame_talk_b"
        }
        return "stream_ame_talk_a"
    }

    /** Movie(): the no-suffix base clip below the thresholds. */
    private fun movieAnim(): String {
        val yami = AmeState.yami
        val love = AmeState.love
        if (yami >= 80 && love >= 80) return "stream_ame_movie_g"
        if (love >= yami) {
            if (love >= 80) return "stream_ame_movie_f"
            if (love >= 60) return "stream_ame_movie_e"
        } else {
            if (yami >= 80) return "stream_ame_movie_c"
            if (yami >= 60) return "stream_ame_movie_b"
        }
        return "stream_ame_movie"
    }

    /** Gaming(). */
    private fun gamingAnim(): String {
        val yami = AmeState.yami
        val love = AmeState.love
        if (yami >= 80 && love >= 80) return "stream_ame_game_g"
        if (love >= yami) {
            if (love >= 80) return "stream_ame_game_f"
            if (love >= 60) return "stream_ame_game_e"
        } else {
            if (yami >= 80) return "stream_ame_game_c"
            if (yami >= 60) return "stream_ame_game_b"
        }
        return "stream_ame_game_a"
    }

    /** GoOut(). */
    private fun goOutAnim(): String {
        val yami = AmeState.yami
        val love = AmeState.love
        if (yami >= 80 && love >= 80) return "stream_ame_out_g"
        if (love >= yami) {
            if (love >= 80) return "stream_ame_out_f"
            if (love >= 60) return "stream_ame_out_e"
        } else {
            if (yami >= 80) return "stream_ame_out_c"
            if (yami >= 60) return "stream_ame_out_b"
        }
        return "stream_ame_out_a"
    }

    companion object {
        private const val TICK_MS = 40L
        private const val FIRST_ACTIVITY_DELAY_MS = 30_000L
        private const val ACTIVITY_DURATION_MS = 22_000L
        private const val ACTIVITY_GAP_MS = 35_000L
        private const val HAPPY_MS = 2_400L
        private const val PHONE_LOOK_MS = 3_000L
        private const val HANDSPINNER_FIRST = "stream_ame_handspinner1"
        private const val HANDSPINNER_SECOND = "stream_ame_handspinner2"

        // The pools below are WebCamManager's arrays, verbatim.
        private val NORMAL = arrayOf(
            "stream_ame_handspinner1", "stream_ame_headphone", "stream_ame_idle",
            "stream_ame_nail", "stream_ame_selfie", "stream_ame_sleep",
            "stream_ame_voice_training", "stream_ame_idle_normal_a", "stream_ame_idle_happy_a"
        )
        private val NORMAL_STRESS = arrayOf("stream_ame_idle_iraira_a", "stream_ame_idle_anxiety_a")
        private val YAMI4 = arrayOf("stream_ame_idle_normal_b", "stream_ame_idle_happy_b")
        private val YAMI4_STRESS = arrayOf("stream_ame_idle_iraira_b", "stream_ame_idle_anxiety_b")
        private val YAMI5 = arrayOf("stream_ame_idle_normal_c", "stream_ame_idle_happy_c")
        private val YAMI5_STRESS = arrayOf("stream_ame_idle_iraira_c", "stream_ame_idle_anxiety_c")
        private val SUKI4 = arrayOf("stream_ame_idle_normal_e", "stream_ame_idle_happy_e")
        private val SUKI4_STRESS = arrayOf("stream_ame_idle_iraira_e", "stream_ame_idle_anxiety_e")
        private val SUKI5 = arrayOf("stream_ame_idle_normal_f", "stream_ame_idle_happy_f")
        private val SUKI5_STRESS = arrayOf("stream_ame_idle_iraira_f", "stream_ame_idle_anxiety_f")
        private val YAMISUKI5 = arrayOf("stream_ame_idle_normal_g", "stream_ame_idle_happy_g")
        private val YAMISUKI5_STRESS = arrayOf("stream_ame_idle_iraira_g", "stream_ame_idle_anxiety_g")
    }
}
