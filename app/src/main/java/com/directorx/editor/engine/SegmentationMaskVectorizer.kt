package com.directorx.editor.engine

import android.graphics.Bitmap
import com.directorx.editor.model.MaskPoint

/**
 * Converts the largest connected component of a binary SAM mask to a bounded
 * normalized polygon that the editor's existing FREEHAND mask model can store.
 */
object SegmentationMaskVectorizer {
    private const val MAX_DIMENSION = 512
    private const val MAX_POLYGON_POINTS = 256

    fun toNormalizedPolygon(mask: Bitmap): List<MaskPoint>? {
        if (mask.isRecycled || mask.width < 2 || mask.height < 2) return null
        val scale = minOf(1f, MAX_DIMENSION.toFloat() / maxOf(mask.width, mask.height))
        val width = (mask.width * scale).toInt().coerceAtLeast(2)
        val height = (mask.height * scale).toInt().coerceAtLeast(2)
        val sample = if (width == mask.width && height == mask.height) {
            mask
        } else {
            Bitmap.createScaledBitmap(mask, width, height, true)
        }
        try {
            val pixels = IntArray(width * height)
            sample.getPixels(pixels, 0, width, 0, 0, width, height)
            val foreground = BooleanArray(pixels.size) { index ->
                ((pixels[index] ushr 16) and 0xff) >= 128
            }
            val visited = BooleanArray(pixels.size)
            val queue = IntArray(pixels.size)
            var largestComponent = IntArray(0)
            val neighboursX = intArrayOf(-1, 0, 1, -1, 1, -1, 0, 1)
            val neighboursY = intArrayOf(-1, -1, -1, 0, 0, 1, 1, 1)

            for (start in foreground.indices) {
                if (!foreground[start] || visited[start]) continue
                var head = 0
                var tail = 0
                queue[tail++] = start
                visited[start] = true
                while (head < tail) {
                    val index = queue[head++]
                    val x = index % width
                    val y = index / width
                    for (n in 0 until 8) {
                        val nx = x + neighboursX[n]
                        val ny = y + neighboursY[n]
                        if (nx !in 0 until width || ny !in 0 until height) continue
                        val next = ny * width + nx
                        if (foreground[next] && !visited[next]) {
                            visited[next] = true
                            queue[tail++] = next
                        }
                    }
                }
                if (tail > largestComponent.size) largestComponent = queue.copyOf(tail)
            }
            if (largestComponent.size < 3) return null

            val component = BooleanArray(pixels.size)
            largestComponent.forEach { component[it] = true }
            val startIndex = largestComponent.minWithOrNull(
                compareBy<Int> { it / width }.thenBy { it % width }
            ) ?: return null
            val startX = startIndex % width
            val startY = startIndex / width
            val directionsX = intArrayOf(0, 1, 1, 1, 0, -1, -1, -1)
            val directionsY = intArrayOf(-1, -1, 0, 1, 1, 1, 0, -1)
            var currentX = startX
            var currentY = startY
            var backtrackX = startX - 1
            var backtrackY = startY
            var firstNextX = Int.MIN_VALUE
            var firstNextY = Int.MIN_VALUE
            val boundary = ArrayList<Pair<Int, Int>>()
            val maxSteps = (largestComponent.size * 8).coerceAtLeast(64)
            var steps = 0

            do {
                boundary += currentX to currentY
                val backDirection = directionsX.indices.firstOrNull {
                    currentX + directionsX[it] == backtrackX &&
                        currentY + directionsY[it] == backtrackY
                } ?: 6
                var foundDirection = -1
                for (offset in 1..8) {
                    val direction = (backDirection + offset) % 8
                    val nx = currentX + directionsX[direction]
                    val ny = currentY + directionsY[direction]
                    if (nx in 0 until width && ny in 0 until height && component[ny * width + nx]) {
                        foundDirection = direction
                        break
                    }
                }
                if (foundDirection < 0) break
                val nextX = currentX + directionsX[foundDirection]
                val nextY = currentY + directionsY[foundDirection]
                val precedingDirection = (foundDirection + 7) % 8
                backtrackX = currentX + directionsX[precedingDirection]
                backtrackY = currentY + directionsY[precedingDirection]
                currentX = nextX
                currentY = nextY
                if (firstNextX == Int.MIN_VALUE) {
                    firstNextX = currentX
                    firstNextY = currentY
                }
                steps++
            } while (!(currentX == startX && currentY == startY &&
                    boundary.size > 1 && firstNextX != Int.MIN_VALUE) && steps < maxSteps)

            if (boundary.size < 3) return null
            val stride = (boundary.size + MAX_POLYGON_POINTS - 1) / MAX_POLYGON_POINTS
            val points = boundary.filterIndexed { index, _ -> index % stride == 0 }
                .map { (x, y) ->
                    MaskPoint(
                        x = (x.toFloat() / (width - 1)).coerceIn(0f, 1f),
                        y = (y.toFloat() / (height - 1)).coerceIn(0f, 1f),
                    )
                }
            return points.takeIf { it.size >= 3 }
        } finally {
            if (sample !== mask) sample.recycle()
        }
    }
}
