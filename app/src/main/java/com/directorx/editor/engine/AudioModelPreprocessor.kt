package com.directorx.editor.engine

import kotlin.math.ceil
import kotlin.math.floor
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.min

/** Shared bounded PCM conversion for on-device audio models. */
internal object AudioModelPreprocessor {
    suspend fun toMono16k(samples: ShortArray, sourceRate: Int, channels: Int): FloatArray {
        require(sourceRate in 8_000..192_000) { "Unsupported source sample rate" }
        require(channels in 1..8 && samples.size % channels == 0) { "Invalid interleaved PCM layout" }
        val inputFrames = samples.size / channels
        if (inputFrames == 0) return FloatArray(0)
        val outputFrames = ceil(inputFrames.toDouble() * 16_000.0 / sourceRate).toInt()
        require(outputFrames in 1..(16_000 * 60 * 5)) { "Audio model input exceeds five minutes" }
        val output = FloatArray(outputFrames)
        val ratio = sourceRate.toDouble() / 16_000.0
        for (index in output.indices) {
            if (index % 16_384 == 0) currentCoroutineContext().ensureActive()
            val sourcePosition = index * ratio
            val left = floor(sourcePosition).toInt().coerceIn(0, inputFrames - 1)
            val right = min(left + 1, inputFrames - 1)
            val fraction = (sourcePosition - left).toFloat()
            var leftMono = 0f
            var rightMono = 0f
            for (channel in 0 until channels) {
                leftMono += samples[left * channels + channel] / 32768f
                rightMono += samples[right * channels + channel] / 32768f
            }
            leftMono /= channels
            rightMono /= channels
            output[index] = (leftMono + (rightMono - leftMono) * fraction).coerceIn(-1f, 1f)
        }
        return output
    }
}
