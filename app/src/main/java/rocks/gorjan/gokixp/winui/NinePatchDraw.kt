package rocks.gorjan.gokixp.winui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.drawable.Drawable

/**
 * Draws one picture as a window frame, the nine-patch way.
 *
 * The picture is cut into nine pieces by four distances measured on the picture
 * itself (see [StylePrefs.Slice]): the four corners are drawn exactly as they are,
 * the four edges are drawn along the length of the window - either stretched to
 * fit, or repeated tile after tile when [tileEdges] is set - and the middle is
 * filled flat with [centerColor] rather than stretched, because the middle of a
 * frame picture is the window's own background and stretching it would smear
 * whatever pattern the picture has there.
 *
 * The cut distances are in the picture's own pixels. On screen they are multiplied
 * by [scale] (the display density), the same treatment a bitmap loaded from a file
 * gets everywhere else in Android, so a corner that is 24 pixels on the picture
 * measures 24dp on the window.
 */
class NinePatchDrawable(
    private val bitmap: Bitmap,
    private val slice: StylePrefs.Slice,
    private val tileEdges: Boolean,
    private val centerColor: Int,
    private val scale: Float
) : Drawable() {

    private val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply { isAntiAlias = false }

    /** Where the window's contents should start, in device pixels: the scaled cut distances. */
    val contentInsets: Rect = Rect(
        (slice.left * scale).toInt(),
        (slice.top * scale).toInt(),
        (slice.right * scale).toInt(),
        (slice.bottom * scale).toInt()
    )

    override fun draw(canvas: Canvas) {
        val bounds = bounds
        if (bounds.width() <= 0 || bounds.height() <= 0 || bitmap.isRecycled) return

        val srcW = bitmap.width
        val srcH = bitmap.height
        // Clamp the cuts so the two sides can never overlap on a small picture.
        val sl = slice.left.coerceIn(0, srcW)
        val sr = slice.right.coerceIn(0, srcW - sl)
        val st = slice.top.coerceIn(0, srcH)
        val sb = slice.bottom.coerceIn(0, srcH - st)

        val dl = contentInsets.left
        val dt = contentInsets.top
        val dr = contentInsets.right
        val db = contentInsets.bottom

        val left = bounds.left
        val top = bounds.top
        val right = bounds.right
        val bottom = bounds.bottom

        // Middle first: the flat fill everything else is a frame around.
        if (right - dr > left + dl && bottom - db > top + dt) {
            val fill = Paint().apply { color = centerColor; style = Paint.Style.FILL }
            canvas.drawRect(
                (left + dl).toFloat(), (top + dt).toFloat(),
                (right - dr).toFloat(), (bottom - db).toFloat(), fill
            )
        }

        // Corners, drawn unscaled (apart from the density scale in the insets).
        drawPiece(canvas, Rect(0, 0, sl, st), Rect(left, top, left + dl, top + dt))
        drawPiece(canvas, Rect(srcW - sr, 0, srcW, st), Rect(right - dr, top, right, top + dt))
        drawPiece(canvas, Rect(0, srcH - sb, sl, srcH), Rect(left, bottom - db, left + dl, bottom))
        drawPiece(canvas, Rect(srcW - sr, srcH - sb, srcW, srcH), Rect(right - dr, bottom - db, right, bottom))

        // Edges, along the length between the corners.
        drawEdge(canvas, Rect(sl, 0, srcW - sr, st), Rect(left + dl, top, right - dr, top + dt), horizontal = true)
        drawEdge(canvas, Rect(sl, srcH - sb, srcW - sr, srcH), Rect(left + dl, bottom - db, right - dr, bottom), horizontal = true)
        drawEdge(canvas, Rect(0, st, sl, srcH - sb), Rect(left, top + dt, left + dl, bottom - db), horizontal = false)
        drawEdge(canvas, Rect(srcW - sr, st, srcW, srcH - sb), Rect(right - dr, top + dt, right, bottom - db), horizontal = false)
    }

    private fun drawPiece(canvas: Canvas, src: Rect, dst: Rect) {
        if (src.width() <= 0 || src.height() <= 0 || dst.width() <= 0 || dst.height() <= 0) return
        canvas.drawBitmap(bitmap, src, dst, paint)
    }

    /**
     * One edge. Stretched, it is a single draw scaled to the length. Tiled, the
     * picture's own edge segment is repeated at its natural (density-scaled) length
     * and the last tile is cut short, so the pattern keeps its size whatever the
     * window's size is.
     */
    private fun drawEdge(canvas: Canvas, src: Rect, dst: Rect, horizontal: Boolean) {
        if (src.width() <= 0 || src.height() <= 0 || dst.width() <= 0 || dst.height() <= 0) return
        if (!tileEdges) {
            canvas.drawBitmap(bitmap, src, dst, paint)
            return
        }
        val tileLength = ((if (horizontal) src.width() else src.height()) * scale).toInt().coerceAtLeast(1)
        val total = if (horizontal) dst.width() else dst.height()
        var offset = 0
        while (offset < total) {
            val step = minOf(tileLength, total - offset)
            val part = Rect(src)
            val target = Rect(dst)
            if (horizontal) {
                // The last, cut-short tile shows only the matching first part of the segment.
                part.right = src.left + ((step / scale).toInt()).coerceIn(1, src.width())
                target.left = dst.left + offset
                target.right = target.left + step
            } else {
                part.bottom = src.top + ((step / scale).toInt()).coerceIn(1, src.height())
                target.top = dst.top + offset
                target.bottom = target.top + step
            }
            canvas.drawBitmap(bitmap, part, target, paint)
            offset += step
        }
    }

    override fun setAlpha(alpha: Int) {
        paint.alpha = alpha
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        paint.colorFilter = colorFilter
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
