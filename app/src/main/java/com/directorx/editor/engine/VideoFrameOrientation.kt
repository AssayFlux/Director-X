package com.directorx.editor.engine

import android.graphics.Bitmap
import android.graphics.Matrix

/**
 * MediaMetadataRetriever can return encoded-orientation frames even when the
 * source container carries a display rotation. Normalize only when the bitmap
 * still matches the encoded metadata dimensions; if the retriever already
 * returned display-oriented dimensions, leave it untouched.
 */
object VideoFrameOrientation {
    fun normalize(
        bitmap: Bitmap,
        rotationDegrees: Int,
        encodedWidth: Int,
        encodedHeight: Int,
    ): Bitmap {
        val rotation = ((rotationDegrees % 360) + 360) % 360
        if (rotation == 0 || bitmap.width != encodedWidth || bitmap.height != encodedHeight) {
            return bitmap
        }
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
