package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import android.widget.ScrollView
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import rocks.gorjan.gokixp.MainActivity
import rocks.gorjan.gokixp.winui.FontHelper

/** A program that came from a declaration; its icon is a pool reference. */
abstract class DeclaredProgram : Program {
    abstract val iconSpec: String?
    override fun icon(context: Context): Drawable? = PoolIcons.load(context, iconSpec)
}

/** A declared program that opens as a standard window. */
abstract class DeclaredWindowProgram : WindowProgram() {
    abstract val iconSpec: String?
    override fun icon(context: Context): Drawable? = PoolIcons.load(context, iconSpec)
}

/** type "text": a window with a title and a body of plain text. */
class TextProgram(
    override val pkg: String,
    override val name: String,
    override val iconSpec: String?,
    private val windowTitle: String,
    private val text: String
) : DeclaredWindowProgram() {
    override val title: String get() = windowTitle
    override val widthDp: Int = 440
    override val heightDp: Int = 360

    override fun buildView(activity: MainActivity): View {
        val density = activity.resources.displayMetrics.density
        val body = TextView(activity).apply {
            text = this@TextProgram.text
            textSize = 15f
            setPadding((16 * density).toInt(), (14 * density).toInt(), (16 * density).toInt(), (14 * density).toInt())
        }
        FontHelper.applyTo(body)
        return ScrollView(activity).apply { addView(body) }
    }
}

/** type "stats": the fake Task Manager panel. Initial values come from the declaration. */
class StatsProgram(
    override val pkg: String,
    override val name: String,
    override val iconSpec: String?,
    private val followers: Long,
    private val stress: Int,
    private val affection: Int,
    private val darkness: Int
) : DeclaredWindowProgram() {
    override val widthDp: Int = 400
    override val heightDp: Int = 520

    override fun buildView(activity: MainActivity): View =
        StatsView(activity, followers, stress, affection, darkness)
}

/**
 * type "dialogue": not a window at all. The program's face is a
 * [DesktopDialogueView] on the desktop layer, attached at startup when the
 * declaration says visible; launching the program (Start menu, desktop icon)
 * just makes sure the box is there.
 */
class DialogueProgram(
    override val pkg: String,
    override val name: String,
    override val iconSpec: String?,
    val portraitSpec: String?,
    val speaker: String,
    val lines: List<String>,
    val visible: Boolean
) : DeclaredProgram() {
    override fun launch(activity: MainActivity) {
        activity.showDesktopDialogue(this)
    }
}

/**
 * Reads the custom_programs setting: a JSON array of declarations, one per
 * program - {id, name, icon, type, params}. The full format is in
 * PROGRAMS-SPEC.md.
 *
 * Validation is per entry: a bad entry is skipped with a log line and never
 * takes the others (or the app) down with it. Rules: id is required,
 * lowercase letters/digits/underscore only, and must not collide with a
 * built-in (system.*) or an earlier accepted entry; name is required;
 * type must be one of the three; icon/portrait, when present, must be
 * well-formed "game:<file>" references; params fields are type-checked
 * per type.
 */
object DeclaredPrograms {
    const val KEY = "custom_programs"
    const val PREFIX = "custom."
    private const val TAG = "DeclaredPrograms"
    private val ID_RE = Regex("^[a-z0-9_]+$")

    private val TYPES = setOf("text", "stats", "dialogue")

    // The standalone fake Task Manager's starting values, used when a stats
    // declaration leaves a field out.
    private const val DEFAULT_FOLLOWERS = 3842L
    private const val DEFAULT_STRESS = 42
    private const val DEFAULT_AFFECTION = 55
    private const val DEFAULT_DARKNESS = 18

    /**
     * Used only when the setting is absent entirely: one dialogue program
     * with placeholder lines, so the feature has a face on first run. Real
     * lines are the user's to write; these are deliberately neutral.
     */
    const val DEFAULT_JSON =
        """[{"id":"jine_dialogue","name":"超天酱","icon":"game:icon_cho.png","type":"dialogue",""" +
        """"params":{"name":"超天酱","portrait":"game:icon_cho.png","visible":true,""" +
        """"lines":["这里是示例台词的第一句。","点一下对话框，就会换到下一句。","正式的台词以后写在设置文件的声明里，这里先放占位的句子。"]}}]"""

    private class Fail(reason: String) : Exception(reason)

    fun parse(raw: String?, taken: Set<String>): List<Program> {
        if (raw.isNullOrBlank()) return emptyList()
        val array = try {
            JSONArray(raw)
        } catch (e: Exception) {
            Log.w(TAG, "custom_programs is not a JSON array; no declared programs loaded", e)
            return emptyList()
        }
        val accepted = mutableListOf<Program>()
        val used = taken.toMutableSet()
        for (i in 0 until array.length()) {
            val entry = array.optJSONObject(i)
            if (entry == null) {
                Log.w(TAG, "custom_programs[$i] is not an object, skipped")
                continue
            }
            try {
                val program = parseEntry(entry, used)
                accepted.add(program)
                used.add(program.pkg)
            } catch (f: Fail) {
                Log.w(TAG, "custom_programs[$i] skipped: ${f.message}")
            } catch (e: Exception) {
                Log.w(TAG, "custom_programs[$i] skipped: unreadable entry", e)
            }
        }
        return accepted
    }

    private fun parseEntry(entry: JSONObject, used: Set<String>): Program {
        val id = reqString(entry, "id")
        if (!ID_RE.matches(id)) throw Fail("id '$id' must be lowercase letters, digits, underscore")
        val pkg = PREFIX + id
        if (pkg in used) throw Fail("id '$id' collides with an existing program")
        val name = reqString(entry, "name")
        val type = reqString(entry, "type")
        if (type !in TYPES) throw Fail("unknown type '$type'")
        val icon = optIconSpec(entry, "icon")
        val params = entry.opt("params")?.let {
            it as? JSONObject ?: throw Fail("params must be an object")
        } ?: JSONObject()

        return when (type) {
            "text" -> TextProgram(
                pkg = pkg,
                name = name,
                iconSpec = icon,
                windowTitle = optString(params, "title") ?: name,
                text = reqString(params, "text")
            )
            "stats" -> StatsProgram(
                pkg = pkg,
                name = name,
                iconSpec = icon,
                followers = optStatLong(params, "followers", DEFAULT_FOLLOWERS),
                stress = optStat(params, "stress", DEFAULT_STRESS),
                affection = optStat(params, "affection", DEFAULT_AFFECTION),
                darkness = optStat(params, "darkness", DEFAULT_DARKNESS)
            )
            else -> { // "dialogue"
                val rawLines = params.opt("lines") as? JSONArray
                    ?: throw Fail("dialogue params.lines must be an array of strings")
                if (rawLines.length() == 0) throw Fail("dialogue params.lines must not be empty")
                val lines = (0 until rawLines.length()).map { j ->
                    rawLines.opt(j) as? String ?: throw Fail("dialogue params.lines[$j] must be a string")
                }
                val visible = params.opt("visible")?.let {
                    it as? Boolean ?: throw Fail("dialogue params.visible must be a boolean")
                } ?: true
                DialogueProgram(
                    pkg = pkg,
                    name = name,
                    iconSpec = icon,
                    portraitSpec = optIconSpec(params, "portrait"),
                    speaker = optString(params, "name") ?: "超天酱",
                    lines = lines,
                    visible = visible
                )
            }
        }
    }

    private fun reqString(obj: JSONObject, key: String): String {
        val value = obj.opt(key) as? String ?: throw Fail("'$key' is required and must be a string")
        if (value.isBlank()) throw Fail("'$key' must not be blank")
        return value
    }

    /** Optional string field: absent is fine, present-but-not-a-string (or blank) fails the entry. */
    private fun optString(obj: JSONObject, key: String): String? {
        val value = obj.opt(key) ?: return null
        val s = value as? String ?: throw Fail("'$key' must be a string")
        if (s.isBlank()) throw Fail("'$key' must not be blank")
        return s
    }

    /** Optional "game:<file>" reference: absent is fine, malformed fails the entry. */
    private fun optIconSpec(obj: JSONObject, key: String): String? {
        val value = obj.opt(key) ?: return null
        val s = value as? String ?: throw Fail("'$key' must be a string")
        if (!PoolIcons.isWellFormed(s)) throw Fail("'$key' must look like \"game:<file name>\"")
        return s
    }

    /** Optional 0..100 stat: absent takes the default, present must be a JSON number. */
    private fun optStat(obj: JSONObject, key: String, default: Int): Int {
        val value = obj.opt(key) ?: return default
        val n = value as? Number ?: throw Fail("stats params.$key must be a number")
        return n.toInt().coerceIn(0, 100)
    }

    private fun optStatLong(obj: JSONObject, key: String, default: Long): Long {
        val value = obj.opt(key) ?: return default
        val n = value as? Number ?: throw Fail("stats params.$key must be a number")
        return n.toLong().coerceAtLeast(0L)
    }
}
