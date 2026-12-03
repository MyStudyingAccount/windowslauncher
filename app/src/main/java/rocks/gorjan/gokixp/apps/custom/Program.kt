package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.drawable.Drawable
import android.util.Log
import android.view.View
import rocks.gorjan.gokixp.MainActivity

/**
 * The coarse program interface - the whole contract. A program says what it is
 * called, hands over an icon, and does whatever it wants when launched: window
 * size, content, behaviour are all the program's own business. The launcher
 * only lists it (desktop, Start menu) and calls [launch].
 *
 * [pkg] is the program's identity everywhere the launcher tracks apps: window
 * identifiers, desktop icons, pins. Declared programs use "custom.<id>";
 * built-in programs will use their existing "system.<id>" when they migrate
 * onto this interface.
 */
interface Program {
    val pkg: String
    val name: String
    fun icon(context: Context): Drawable?
    fun launch(activity: MainActivity)
}

/**
 * The common case: a program that is one content view inside a standard
 * launcher window. The window shell (frame, title bar, taskbar button,
 * focus, moving) is the launcher's; the program supplies the insides and,
 * if it cares, a reaction to the window closing.
 */
abstract class WindowProgram : Program {
    open val title: String get() = name
    open val widthDp: Int = 440
    open val heightDp: Int = 340

    /**
     * A resident program is opened by the launcher itself at startup and
     * stays part of the desktop (the step-8 system: Task Manager, JINE,
     * Webcam). Closing its window is still the user's choice; it reopens
     * on the next start and is always in the program list.
     */
    open val resident: Boolean = false

    /**
     * First-run window position (top-left corner, dp) for a resident
     * program; null centres the window. Only used while the window has
     * no saved state - once the user moves it, the saved position wins.
     */
    open fun residentPositionDp(screenWidthDp: Int, screenHeightDp: Int): Pair<Int, Int>? = null

    abstract fun buildView(activity: MainActivity): View
    open fun onWindowClosed() {}

    final override fun launch(activity: MainActivity) {
        activity.openProgramWindow(this)
    }
}

/**
 * The one registry every program lands in, however it was written. The
 * launcher reads its app list and its launch actions from here.
 *
 * Declared programs (from the custom_programs setting) own the "custom."
 * namespace: they are rebuilt from the setting on every start, so [clearDeclared]
 * runs before they are re-read. A code-written program registers itself with
 * [register]; it should do so after the declared ones are in (MainActivity's
 * initializeCustomPrograms is the current registration point).
 */
object ProgramRegistry {
    private val programs = LinkedHashMap<String, Program>()

    fun register(program: Program) {
        programs[program.pkg] = program
    }

    fun clearDeclared() {
        programs.keys.removeAll { it.startsWith(DeclaredPrograms.PREFIX) }
    }

    fun find(pkg: String): Program? = programs[pkg]

    fun all(): List<Program> = programs.values.toList()
}

/** Loads "game:<file name>" icons from the bundled pool, assets/custom_program_icons. */
object PoolIcons {
    private const val TAG = "PoolIcons"
    const val DIR = "custom_program_icons"
    const val PREFIX = "game:"

    /** True when [spec] is a well-formed pool reference (existence is checked at load). */
    fun isWellFormed(spec: String): Boolean {
        if (!spec.startsWith(PREFIX)) return false
        val file = spec.substring(PREFIX.length)
        return file.isNotBlank() && !file.contains('/') && !file.contains('\\') && !file.contains("..")
    }

    fun load(context: Context, spec: String?): Drawable? {
        if (spec == null || !isWellFormed(spec)) return null
        val file = spec.substring(PREFIX.length)
        return try {
            context.assets.open("$DIR/$file").use { Drawable.createFromStream(it, file) }
        } catch (e: Exception) {
            Log.w(TAG, "Could not load pool icon $file", e)
            null
        }
    }
}
