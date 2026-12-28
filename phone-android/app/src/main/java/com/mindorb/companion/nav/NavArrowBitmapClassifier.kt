package com.mindorb.companion.nav

import android.app.Notification
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.Icon
import android.os.Build
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.RemoteViews
import java.util.ArrayDeque
import kotlin.math.abs

data class ArrowClassifyResult(
    val maneuver: String,
    val debugInfo: String
)

object NavArrowBitmapClassifier {

    private const val GRID = 32

    fun classify(context: Context, notification: Notification): ArrowClassifyResult? {
        val bmp = extractArrowBitmap(context, notification) ?: return null
        return runCatching { classifyBitmap(bmp) }.getOrNull()
    }

    private fun extractArrowBitmap(context: Context, notification: Notification): Bitmap? {
        // 1. Standard notification.getLargeIcon() (preferred on modern Google Maps)
        runCatching {
            val icon: Icon? = notification.getLargeIcon()
            val drawable = icon?.loadDrawable(context)
            drawableToBitmap(drawable)?.let { if (it.width >= 16 && it.height >= 16) return it }
        }

        // 2. Legacy EXTRA_LARGE_ICON fallback
        runCatching {
            @Suppress("DEPRECATION")
            val raw = notification.extras?.get(Notification.EXTRA_LARGE_ICON)
            when (raw) {
                is Bitmap -> if (raw.width >= 16 && raw.height >= 16) return raw
                is Icon -> drawableToBitmap(raw.loadDrawable(context))?.let {
                    if (it.width >= 16 && it.height >= 16) return it
                }
            }
        }

        // 3. RemoteViews ImageView fallback
        @Suppress("DEPRECATION")
        val candidates = listOfNotNull(notification.bigContentView, notification.contentView)
        for (rv in candidates) {
            extractFromRemoteViews(context, rv)?.let { return it }
        }
        return null
    }

    private fun extractFromRemoteViews(context: Context, rv: RemoteViews): Bitmap? {
        return runCatching {
            val root = rv.apply(context, null)
            val images = mutableListOf<ImageView>()
            collectImageViews(root, images)

            var bestBmp: Bitmap? = null
            var bestScore = -1
            for (iv in images) {
                val bmp = drawableToBitmap(iv.drawable) ?: continue
                val w = bmp.width
                val h = bmp.height
                if (w < 24 || h < 24 || w > 256 || h > 256) continue
                val ratio = w.toFloat() / h.toFloat()
                if (ratio < 0.7f || ratio > 1.45f) continue
                val score = w * h
                if (score > bestScore) {
                    bestScore = score
                    bestBmp = bmp
                }
            }
            bestBmp
        }.getOrNull()
    }

    private fun collectImageViews(view: View?, out: MutableList<ImageView>) {
        if (view == null || out.size >= 16) return
        if (view is ImageView) {
            out.add(view)
        } else if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                collectImageViews(view.getChildAt(i), out)
            }
        }
    }

    private fun drawableToBitmap(drawable: Drawable?): Bitmap? {
        if (drawable == null) return null
        if (drawable is BitmapDrawable && drawable.bitmap != null && !drawable.bitmap.isRecycled) {
            return drawable.bitmap
        }
        val w = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
        val h = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
        val bmp = Bitmap.createBitmap(w.coerceAtMost(256), h.coerceAtMost(256), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    private fun classifyBitmap(src: Bitmap): ArrowClassifyResult? {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        // Check if image uses alpha transparency for the arrow silhouette
        var transparentCount = 0
        for (p in pixels) {
            if (Color.alpha(p) < 64) transparentCount++
        }
        val useAlpha = transparentCount > (pixels.size * 0.12f)

        // Estimate background luminance from corners for opaque icons
        val cornerIndices = listOf(0, w - 1, (h - 1) * w, h * w - 1)
        val bgLum = cornerIndices.map { luminance(pixels[it]) }.average()

        fun isFg(px: Int): Boolean {
            return if (useAlpha) {
                Color.alpha(px) >= 120
            } else {
                abs(luminance(px) - bgLum) > 55.0
            }
        }

        // Find tight bounding box of foreground pixels
        var minX = w
        var maxX = -1
        var minY = h
        var maxY = -1
        for (y in 0 until h) {
            val rowOff = y * w
            for (x in 0 until w) {
                if (isFg(pixels[rowOff + x])) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }
        if (maxX <= minX || maxY <= minY) return null

        val cropW = (maxX - minX + 1).toFloat()
        val cropH = (maxY - minY + 1).toFloat()

        // Resample tight crop into 32x32 binary mask
        val mask = Array(GRID) { BooleanArray(GRID) }
        var fgTotal = 0
        for (gy in 0 until GRID) {
            val sy = (minY + (gy + 0.5f) / GRID * cropH).toInt().coerceIn(0, h - 1)
            for (gx in 0 until GRID) {
                val sx = (minX + (gx + 0.5f) / GRID * cropW).toInt().coerceIn(0, w - 1)
                if (isFg(pixels[sy * w + sx])) {
                    mask[gy][gx] = true
                    fgTotal++
                }
            }
        }
        if (fgTotal < 18) return null

        // 1. Border flood-fill to detect interior hole (roundabout ring)
        val holeCount = countInteriorHolePixels(mask)

        // 2. Count distinct horizontal foreground runs in lower half (uturn has 2 vertical stems)
        var twoStemRows = 0
        for (y in 18..28) {
            val runs = countHorizontalRuns(mask[y])
            if (runs >= 2) twoStemRows++
        }

        // 3. Centroid and horizontal span metrics
        val topX = centroidX(mask, 0, 12)
        val midX = centroidX(mask, 12, 21)
        val botX = centroidX(mask, 21, 31)
        val dx = topX - botX

        val leftTipY = extremeY(mask, xStart = 0, xEnd = 7)
        val rightTipY = extremeY(mask, xStart = 24, xEnd = 31)
        val topRowWidth = countRowFg(mask, 0, 8)
        val botRowWidth = countRowFg(mask, 24, 31)

        val maneuver = when {
            twoStemRows >= 6 && abs(topX - 15.5f) < 6f -> "uturn"
            holeCount >= 32 && twoStemRows < 6 -> "roundabout"
            dx <= -5.5f -> {
                if (leftTipY in 10..20 && topRowWidth < botRowWidth * 1.4f) "left" else "slight_left"
            }
            dx >= 5.5f -> {
                if (rightTipY in 10..20 && topRowWidth < botRowWidth * 1.4f) "right" else "slight_right"
            }
            leftTipY in 0..22 && botX > 16.5f && midX < 14.5f -> "left"
            rightTipY in 0..22 && botX < 14.5f && midX > 16.5f -> "right"
            else -> "straight"
        }

        val info = String.format(
            java.util.Locale.US,
            "icon=%dx%d dx=%.1f botX=%.1f topX=%.1f hole=%d stems=%d -> %s",
            w, h, dx, botX, topX, holeCount, twoStemRows, maneuver
        )
        return ArrowClassifyResult(maneuver, info)
    }

    private fun countInteriorHolePixels(mask: Array<BooleanArray>): Int {
        val visited = Array(GRID) { BooleanArray(GRID) }
        val q = ArrayDeque<Int>()

        fun pushIfBg(x: Int, y: Int) {
            if (x in 0 until GRID && y in 0 until GRID && !mask[y][x] && !visited[y][x]) {
                visited[y][x] = true
                q.add(y * GRID + x)
            }
        }

        for (i in 0 until GRID) {
            pushIfBg(i, 0)
            pushIfBg(i, GRID - 1)
            pushIfBg(0, i)
            pushIfBg(GRID - 1, i)
        }

        while (q.isNotEmpty()) {
            val code = q.removeFirst()
            val x = code % GRID
            val y = code / GRID
            pushIfBg(x + 1, y)
            pushIfBg(x - 1, y)
            pushIfBg(x, y + 1)
            pushIfBg(x, y - 1)
        }

        var enclosed = 0
        for (y in 4 until GRID - 4) {
            for (x in 4 until GRID - 4) {
                if (!mask[y][x] && !visited[y][x]) enclosed++
            }
        }
        return enclosed
    }

    private fun countHorizontalRuns(row: BooleanArray): Int {
        var runs = 0
        var inRun = false
        for (x in 0 until GRID) {
            if (row[x] && !inRun) {
                runs++
                inRun = true
            } else if (!row[x]) {
                inRun = false
            }
        }
        return runs
    }

    private fun centroidX(mask: Array<BooleanArray>, yStart: Int, yEnd: Int): Float {
        var sum = 0f
        var cnt = 0
        for (y in yStart..yEnd.coerceAtMost(GRID - 1)) {
            for (x in 0 until GRID) {
                if (mask[y][x]) {
                    sum += x
                    cnt++
                }
            }
        }
        return if (cnt > 0) sum / cnt else 15.5f
    }

    private fun extremeY(mask: Array<BooleanArray>, xStart: Int, xEnd: Int): Int {
        var sum = 0
        var cnt = 0
        for (y in 0 until GRID) {
            for (x in xStart..xEnd) {
                if (mask[y][x]) {
                    sum += y
                    cnt++
                }
            }
        }
        return if (cnt > 0) sum / cnt else -1
    }

    private fun countRowFg(mask: Array<BooleanArray>, yStart: Int, yEnd: Int): Int {
        var cnt = 0
        for (y in yStart..yEnd.coerceAtMost(GRID - 1)) {
            for (x in 0 until GRID) {
                if (mask[y][x]) cnt++
            }
        }
        return cnt
    }

    private fun luminance(px: Int): Double {
        return 0.299 * Color.red(px) + 0.587 * Color.green(px) + 0.114 * Color.blue(px)
    }
}
