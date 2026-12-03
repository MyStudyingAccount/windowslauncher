package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import org.json.JSONArray
import org.json.JSONObject
import java.util.Random
import java.util.concurrent.CopyOnWriteArrayList

/** One row of the game's LineMaster table (Simplified Chinese body). */
data class JineRow(val id: String, val speaker: String, val body: String, val image: String?)

/**
 * One shown chat entry. [who] is "ame" (her message), "pi" (the player's
 * picked reply) or "stamp" (the player's stamp; [body] is then the stamp
 * key). [read] and [kidokuMs] are the game's read receipt: the player's
 * message is marked read [kidokuMs] after it was sent.
 */
data class JineEntry(
    val who: String,
    val body: String,
    val ts: Long,
    val kidokuMs: Long = 0,
    var read: Boolean = false
)

/** The extracted LineMaster data: the message flow and her stamp replies. */
object JineData {
    private const val ASSET = "jine/linemaster_cn.json"
    var flow: List<JineRow> = emptyList()
        private set
    var replies: Map<String, List<String>> = emptyMap()
        private set
    private var loaded = false

    @Synchronized
    fun load(context: Context) {
        if (loaded) return
        loaded = true
        try {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            val root = JSONObject(text)
            val flowArr = root.getJSONArray("flow")
            flow = (0 until flowArr.length()).map { i ->
                val o = flowArr.getJSONObject(i)
                JineRow(
                    id = o.getString("id"),
                    speaker = o.getString("speaker"),
                    body = o.getString("body"),
                    image = if (o.has("image")) o.getString("image") else null
                )
            }
            val repObj = root.getJSONObject("replies")
            val map = mutableMapOf<String, List<String>>()
            for (key in repObj.keys()) {
                val arr = repObj.getJSONArray(key)
                map[key] = (0 until arr.length()).map { arr.getString(it) }
            }
            replies = map
        } catch (e: Exception) {
            Log.w("JineData", "Could not load $ASSET", e)
        }
    }
}

/**
 * The JINE conversation engine - the game's JineManager with the scenario
 * replaced. In the game, story events push her messages one by one (each
 * after a typing delay of 200 ms per Chinese character), present the
 * player's written replies as options at set points, and let the player
 * send stamps she answers from a canned pool. There is no story on a
 * desktop, so the flow is simply the LineMaster table in order: her rows
 * arrive in small bursts on a timer (a change in her stats nudges the
 * next burst sooner), consecutive player rows sharing a base id are one
 * option set, and stamps can be sent whenever the window is open. Her
 * wording, the typing delay, the per-message read delay and the stamp
 * reply pools are the game's own, extracted from LineMaster.
 *
 * Progress and history live in the settings store (ame_jine_*), so the
 * conversation survives restarts. The engine only runs while the
 * launcher process lives.
 */
object JineEngine {
    private const val TAG = "JineEngine"
    private const val KEY_NEXT = "ame_jine_next"
    private const val KEY_HISTORY = "ame_jine_history"
    private const val PREFS_NAME = "taskbar_widget_prefs"

    private const val HISTORY_CAP = 300
    private const val BURST_MAX = 5
    private const val TYPING_MS_PER_CHAR = 200L
    private const val OPTION_PAUSE_MS = 3_000L

    private var appContext: Context? = null
    private val handler = Handler(Looper.getMainLooper())
    private val rnd = Random()
    private val uiListeners = CopyOnWriteArrayList<() -> Unit>()

    val history = mutableListOf<JineEntry>()

    /** Index into [JineData.flow] of the next row not yet delivered. */
    var nextIndex: Int = 0
        private set

    /** The option set currently waiting for the player's tap, if any. */
    var pendingOptions: List<JineRow>? = null
        private set

    private data class Pending(val body: String, val image: String?, val flowIndex: Int?)

    private val typingQueue = ArrayDeque<Pending>()
    private var typingCurrent: Pending? = null
    private var typingEndsAt = 0L
    private var optionsWaiting = false
    private var burstCount = 0
    private var nextBurstAt = 0L
    private var started = false

    private val tick = object : Runnable {
        override fun run() {
            step()
            handler.postDelayed(this, TICK_MS)
        }
    }

    private val statsListener: (String) -> Unit = { what ->
        if (what == AmeState.WHAT_STATS) {
            // Her numbers moved: bring the next burst closer, like the
            // game's events clustering around things happening to her.
            val now = SystemClock.uptimeMillis()
            if (nextBurstAt > now + STATS_NUDGE_MS) nextBurstAt = now + STATS_NUDGE_MS
        }
    }

    @Synchronized
    fun init(context: Context) {
        if (appContext != null) return
        val app = context.applicationContext
        appContext = app
        AmeState.init(app)
        JineData.load(app)
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        nextIndex = prefs.getInt(KEY_NEXT, 0)
        loadHistory(prefs.getString(KEY_HISTORY, null))
        // Read receipts whose delay already passed while the app was away.
        val now = System.currentTimeMillis()
        var fixed = false
        for (entry in history) {
            if (entry.who == "pi" && !entry.read && now - entry.ts >= entry.kidokuMs) {
                entry.read = true
                fixed = true
            }
        }
        if (fixed) save()
        // If the flow is parked on an option set, present it again.
        if (nextIndex < JineData.flow.size && JineData.flow[nextIndex].speaker == "pi") {
            optionsWaiting = true
        }
        nextBurstAt = SystemClock.uptimeMillis() + FIRST_BURST_DELAY_MS
        AmeState.addListener(statsListener)
        if (!started) {
            started = true
            handler.postDelayed(tick, TICK_MS)
        }
    }

    fun addUiListener(listener: () -> Unit) {
        uiListeners.addIfAbsent(listener)
    }

    fun removeUiListener(listener: () -> Unit) {
        uiListeners.remove(listener)
    }

    private fun notifyUi() {
        for (listener in uiListeners) listener()
    }

    /** True while she is "typing" the next message (tap the window to skip, as in the game). */
    fun isTyping(): Boolean = typingCurrent != null

    fun skipTyping() {
        if (typingCurrent != null) typingEndsAt = SystemClock.uptimeMillis()
    }

    // ---- the flow ----

    private fun step() {
        val now = SystemClock.uptimeMillis()
        val current = typingCurrent
        if (current != null) {
            if (now >= typingEndsAt) {
                typingCurrent = null
                appendEntry(JineEntry("ame", current.body, System.currentTimeMillis()))
                if (current.flowIndex != null) {
                    nextIndex = current.flowIndex + 1
                    save()
                }
                notifyUi()
            }
            return
        }
        val head = typingQueue.removeFirstOrNull()
        if (head != null) {
            typingCurrent = head
            typingEndsAt = now + head.body.length * TYPING_MS_PER_CHAR
            return
        }
        if (pendingOptions != null) return // parked until the player picks a reply
        if (optionsWaiting) {
            presentOptions()
            return
        }
        if (now >= nextBurstAt) deliverBurst(now)
    }

    private fun deliverBurst(now: Long) {
        val flow = JineData.flow
        var enqueued = 0
        while (nextIndex + enqueued < flow.size) {
            val row = flow[nextIndex + enqueued]
            if (row.speaker == "pi") {
                optionsWaiting = true
                break
            }
            if (enqueued >= BURST_MAX) break
            typingQueue.addLast(Pending(row.body, row.image, nextIndex + enqueued))
            enqueued++
        }
        burstCount = enqueued
        nextBurstAt = now + BURST_GAP_MIN_MS + rnd.nextInt(BURST_GAP_SPREAD_MS)
        if (nextIndex >= flow.size) {
            // The table is done; the conversation simply stops growing.
            nextBurstAt = Long.MAX_VALUE
        }
    }

    private fun optionSetAt(start: Int): List<JineRow> {
        val flow = JineData.flow
        val base = baseId(flow[start].id)
        val set = mutableListOf<JineRow>()
        var i = start
        while (i < flow.size && flow[i].speaker == "pi" && baseId(flow[i].id) == base) {
            set.add(flow[i])
            i++
        }
        return set
    }

    private fun baseId(id: String): String {
        val at = id.indexOf("_Option")
        return if (at >= 0) id.substring(0, at) else id
    }

    private fun presentOptions() {
        if (nextIndex >= JineData.flow.size) {
            optionsWaiting = false
            return
        }
        pendingOptions = optionSetAt(nextIndex)
        optionsWaiting = false
        notifyUi()
    }

    /** The player tapped one of the presented replies. */
    fun chooseOption(row: JineRow) {
        val set = pendingOptions ?: return
        pendingOptions = null
        val entry = JineEntry(
            who = "pi",
            body = row.body,
            ts = System.currentTimeMillis(),
            kidokuMs = kidokuFor(row.id)
        )
        appendEntry(entry)
        nextIndex += set.size
        save()
        notifyUi()
        // Her read receipt lands after the message's own delay.
        handler.postDelayed({
            entry.read = true
            save()
            notifyUi()
        }, entry.kidokuMs)
        // The conversation resumes after a short pause; her typing delays pace it.
        burstCount = 0
        nextBurstAt = SystemClock.uptimeMillis() + OPTION_PAUSE_MS
    }

    /**
     * The player sends a stamp. She looks at her phone (announced through
     * [AmeState], which is what her own stamp does to the webcam in the
     * game), then answers with a random line from the game's reply pool
     * for that stamp, after the usual typing delay.
     */
    fun sendStamp(key: String) {
        appendEntry(JineEntry("stamp", key, System.currentTimeMillis()))
        save()
        notifyUi()
        AmeState.pokePhone()
        val pool = JineData.replies[key].orEmpty()
        if (pool.isEmpty()) return
        val body = pool[rnd.nextInt(pool.size)]
        handler.postDelayed({
            typingQueue.addLast(Pending(body, null, null))
        }, STAMP_REPLY_DELAY_MS)
    }

    /** The game's read delays: 1 s normally, with the two ending exceptions hardcoded in its converter. */
    private fun kidokuFor(id: String): Long = when (id) {
        "Ending_Futaride_JINE005_Option004",
        "Ending_Futaride_JINE005_Option005",
        "Ending_Futaride_JINE005_Option006" -> 3_000L
        "Ending_Futaride_JINE005_Option007",
        "Ending_Futaride_JINE005_Option008",
        "Ending_Futaride_JINE005_Option009" -> 300_000L
        else -> 1_000L
    }

    // ---- history ----

    private fun appendEntry(entry: JineEntry) {
        history.add(entry)
        while (history.size > HISTORY_CAP) history.removeAt(0)
    }

    private fun loadHistory(raw: String?) {
        history.clear()
        if (raw.isNullOrBlank()) return
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                history.add(
                    JineEntry(
                        who = o.getString("who"),
                        body = o.getString("body"),
                        ts = o.optLong("ts", 0),
                        kidokuMs = o.optLong("kidoku", 0),
                        read = o.optBoolean("read", false)
                    )
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load JINE history", e)
            history.clear()
        }
    }

    private fun save() {
        val app = appContext ?: return
        val arr = JSONArray()
        for (entry in history) {
            arr.put(
                JSONObject()
                    .put("who", entry.who)
                    .put("body", entry.body)
                    .put("ts", entry.ts)
                    .put("kidoku", entry.kidokuMs)
                    .put("read", entry.read)
            )
        }
        app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putInt(KEY_NEXT, nextIndex)
            .putString(KEY_HISTORY, arr.toString())
            .apply()
    }

    private const val TICK_MS = 400L
    private const val FIRST_BURST_DELAY_MS = 6_000L
    private const val BURST_GAP_MIN_MS = 30_000L
    private const val BURST_GAP_SPREAD_MS = 30_000
    private const val STATS_NUDGE_MS = 20_000L
    private const val STAMP_REPLY_DELAY_MS = 1_200L
}
