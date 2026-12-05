package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.drawable.Drawable
import android.view.View
import rocks.gorjan.gokixp.MainActivity

/** The resident Task Manager: the shared-state panel, open from startup. */
class TaskManagerProgram : WindowProgram() {
    override val pkg: String = "custom.taskmgr"
    override val name: String = "Task Manager"
    override val title: String = "Task Manager"
    override val widthDp: Int = 320
    override val heightDp: Int = 430
    override val resident: Boolean = true

    override fun icon(context: Context): Drawable? = PoolIcons.load(context, "game:icon_gear.png")

    override fun residentPositionDp(screenWidthDp: Int, screenHeightDp: Int): Pair<Int, Int> =
        Pair(
            ((screenWidthDp - widthDp) / 2).coerceAtLeast(8),
            (screenHeightDp - heightDp - 120).coerceAtLeast(8)
        )

    override fun buildView(activity: MainActivity): View =
        StatsView(
            activity,
            AmeState.DEFAULT_FOLLOWERS, AmeState.DEFAULT_STRESS,
            AmeState.DEFAULT_LOVE, AmeState.DEFAULT_YAMI
        )
}

/**
 * The NGO system's desktop switch (step 12): not a window of its own -
 * launching it turns the resident system back on when it is off (and opens
 * its windows), and opens or closes the three windows as a group when it
 * is already on. Its desktop icon stands on the desktop only while the
 * system is off, the way My Briefcase's icon stands for the thing itself:
 * the way back in.
 */
class NgoHubProgram : Program {
    override val pkg: String = PKG
    override val name: String = NAME

    override fun icon(context: Context): Drawable? = PoolIcons.load(context, "game:icon_ame.png")

    override fun launch(activity: MainActivity) = activity.toggleNgoSystemFromHub()

    companion object {
        const val PKG = "custom.ngo"
        const val NAME = "NGO 系统"
    }
}

/**
 * The code-written resident programs (step 8): the Task Manager, JINE and
 * the Webcam - one system around [AmeState]. MainActivity registers them
 * after the declared programs (whose rebuild clears only custom.* entries
 * it owns) and opens the resident ones at startup. Registration order is
 * also the opening order, so the Webcam ends up in front.
 */
object ResidentPrograms {
    fun all(): List<Program> = listOf(
        JineProgram(),
        TaskManagerProgram(),
        WebcamProgram()
    )
}
