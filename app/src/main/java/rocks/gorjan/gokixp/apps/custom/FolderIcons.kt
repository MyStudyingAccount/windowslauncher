package rocks.gorjan.gokixp.apps.custom

import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable

/**
 * Folder icons taken from the game's own desktop icons (step 10 add-on,
 * the user's request): a folder shows a game picture chosen by its name -
 * the games folder gets the pink gamepad, the media folder the film
 * strip, the chat folder the game's chat-app icon, and so on - and every
 * other folder gets the game's own folder picture instead of the shell's
 * stock folder. Only the desktop's and the Start menu's app folders use
 * this; the Explorer's file-system folders keep the themed folder icon.
 * Pictures live in assets/folder_icons, upscaled x3 nearest-neighbour
 * from the game's 64px sprites, the same treatment as the icon pool.
 */
object FolderIcons {
    private const val DIR = "folder_icons"

    private val BY_NAME = mapOf(
        "游戏" to "game.png",
        "Games" to "game.png",
        "影音" to "movie.png",
        "Entertainment" to "movie.png",
        "社交通讯" to "chat.png",
        "视觉小说" to "text.png",
        "网络与浏览器" to "search.png",
    )
    private const val DEFAULT_FILE = "folder.png"

    private val cache = HashMap<String, Drawable>()

    /** The game picture for a folder called [name]; null only if the asset cannot be read. */
    fun forName(context: Context, name: String?): Drawable? {
        val file = BY_NAME[name?.trim()] ?: DEFAULT_FILE
        synchronized(cache) {
            cache[file]?.let { return it }
        }
        val drawable = try {
            context.assets.open("$DIR/$file").use { input ->
                BitmapDrawable(context.resources, BitmapFactory.decodeStream(input))
            }
        } catch (e: Exception) {
            null
        }
        if (drawable != null) {
            synchronized(cache) { cache[file] = drawable }
        }
        return drawable
    }
}
