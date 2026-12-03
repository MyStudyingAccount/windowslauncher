package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The one shared state the resident programs (Task Manager, JINE, Webcam)
 * communicate through - the desktop counterpart of the game's StatusManager.
 * There is exactly one copy of her numbers: the Task Manager displays and
 * drifts them, the Webcam picks her expression tier from them, JINE reads
 * them. Values live in the settings store under ame_* keys, so they survive
 * restarts and travel with backups like every other setting.
 *
 * Communication is deliberately minimal: whoever changes the state says so
 * through [notifyChanged] with a short "what" tag, and every registered
 * listener decides for itself whether it cares. No event framework.
 */
object AmeState {
    /** A stat value changed (followers / stress / love / yami). */
    const val WHAT_STATS = "stats"

    /** The streaming flag flipped. */
    const val WHAT_STREAMING = "streaming"

    /** She is looking at her phone right now (JINE activity) - a moment, not a value. */
    const val WHAT_PHONE = "phone"

    private const val KEY_FOLLOWERS = "ame_followers"
    private const val KEY_STRESS = "ame_stress"
    private const val KEY_LOVE = "ame_love"
    private const val KEY_YAMI = "ame_yami"
    private const val KEY_STREAMING = "ame_streaming"
    private const val KEY_SEEDED = "ame_seeded"

    // The standalone fake Task Manager's starting values; also the first-run state.
    const val DEFAULT_FOLLOWERS = 3842L
    const val DEFAULT_STRESS = 42
    const val DEFAULT_LOVE = 55
    const val DEFAULT_YAMI = 18

    private var appContext: Context? = null
    private val listeners = CopyOnWriteArrayList<(String) -> Unit>()
    private val rnd = Random()

    var followers: Long = DEFAULT_FOLLOWERS
        private set
    var stress: Int = DEFAULT_STRESS
        private set
    var love: Int = DEFAULT_LOVE
        private set
    var yami: Int = DEFAULT_YAMI
        private set
    var streaming: Boolean = false
        private set

    /** Loads the values from the settings store. Safe to call repeatedly. */
    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        followers = prefs.getLong(KEY_FOLLOWERS, DEFAULT_FOLLOWERS)
        stress = prefs.getInt(KEY_STRESS, DEFAULT_STRESS)
        love = prefs.getInt(KEY_LOVE, DEFAULT_LOVE)
        yami = prefs.getInt(KEY_YAMI, DEFAULT_YAMI)
        streaming = prefs.getBoolean(KEY_STREAMING, false)
    }

    /**
     * First-run seeding: a stats declaration's initial values become the
     * state - but only once. After that the state is the single source and
     * declaration values no longer overwrite it.
     */
    @Synchronized
    fun seedIfNeeded(followersStart: Long, stressStart: Int, loveStart: Int, yamiStart: Int) {
        val prefs = prefs() ?: return
        if (prefs.getBoolean(KEY_SEEDED, false)) return
        followers = followersStart.coerceAtLeast(0)
        stress = clamp(stressStart)
        love = clamp(loveStart)
        yami = clamp(yamiStart)
        prefs.edit().putBoolean(KEY_SEEDED, true).apply()
        persist()
        notifyChanged(WHAT_STATS)
    }

    fun addListener(listener: (String) -> Unit) {
        listeners.addIfAbsent(listener)
    }

    fun removeListener(listener: (String) -> Unit) {
        listeners.remove(listener)
    }

    fun notifyChanged(what: String) {
        for (listener in listeners) listener(what)
    }

    fun setFollowers(value: Long) {
        val v = value.coerceAtLeast(0)
        if (v == followers) return
        followers = v
        persist()
        notifyChanged(WHAT_STATS)
    }

    fun setStress(value: Int) = setStat(KEY_STRESS, value) { stress = it }
    fun setLove(value: Int) = setStat(KEY_LOVE, value) { love = it }
    fun setYami(value: Int) = setStat(KEY_YAMI, value) { yami = it }

    private fun setStat(key: String, value: Int, apply: (Int) -> Unit) {
        val v = clamp(value)
        val old = when (key) {
            KEY_STRESS -> stress
            KEY_LOVE -> love
            else -> yami
        }
        if (v == old) return
        apply(v)
        persist()
        notifyChanged(WHAT_STATS)
    }

    fun setStreaming(on: Boolean) {
        if (on == streaming) return
        streaming = on
        persist()
        notifyChanged(WHAT_STREAMING)
    }

    /** Announces "she is looking at her phone" (a JINE exchange is happening). */
    fun pokePhone() {
        notifyChanged(WHAT_PHONE)
    }

    /**
     * One second of drift - the standalone fake Task Manager's rules,
     * unchanged, now applied to the shared state instead of a private copy:
     * followers only creep up, stress creeps up more often than it falls,
     * affection wobbles around the middle and is pulled back from the edges,
     * mental darkness rises slowly and rarely falls.
     */
    fun tick() {
        val oldStress = stress
        val oldLove = love
        val oldYami = yami
        if (rnd.nextFloat() < 0.35f) {
            followers += 1 + rnd.nextInt(5)
        }
        var r = rnd.nextFloat()
        if (r < 0.45f) stress++ else if (r < 0.60f) stress--
        stress = clamp(stress)
        r = rnd.nextFloat()
        if (r < 0.30f) love++ else if (r < 0.60f) love--
        if (love > 70 && rnd.nextBoolean()) love--
        if (love < 30 && rnd.nextBoolean()) love++
        love = clamp(love)
        r = rnd.nextFloat()
        if (r < 0.22f) yami++ else if (r < 0.27f) yami--
        yami = clamp(yami)
        persist()
        // Followers creeping up on their own is not announced every second;
        // listeners hear about the three stats that actually steer behaviour.
        if (stress != oldStress || love != oldLove || yami != oldYami) {
            notifyChanged(WHAT_STATS)
        }
    }

    private fun prefs() = appContext?.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private fun persist() {
        prefs()?.edit()
            ?.putLong(KEY_FOLLOWERS, followers)
            ?.putInt(KEY_STRESS, stress)
            ?.putInt(KEY_LOVE, love)
            ?.putInt(KEY_YAMI, yami)
            ?.putBoolean(KEY_STREAMING, streaming)
            ?.apply()
    }

    private fun clamp(v: Int): Int = maxOf(0, minOf(100, v))

    // Same store the launcher keeps everything else in (MainActivity.PREFS_NAME).
    private const val PREFS_NAME = "taskbar_widget_prefs"
}
