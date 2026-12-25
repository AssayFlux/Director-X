package com.directorx.editor.nativeengine

import java.io.File
import java.io.RandomAccessFile
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.roundToInt
import java.util.UUID

internal data class Pcm16WavSource(
    val file: File,
    val offsetMs: Long = 0L,
    val gainDb: Double = 0.0,
)

internal data class Pcm16WavMixResult(
    val file: File,
    val sampleRate: Int,
    val channels: Int,
    val frames: Long,
    val peakBeforeNormalization: Double,
    val appliedGainDb: Double,
)

internal object Pcm16WavMixer {
    private const val MAX_TRACKS = 16
    private const val MAX_OUTPUT_BYTES = 128L * 1024L * 1024L
    private const val CHUNK_FRAMES = 4096
    private const val MAX_OFFSET_MS = 3_600_000L
    private const val MAX_NORMALIZATION_GAIN_DB = 12.0

    private data class Header(
        val sampleRate: Int,
        val channels: Int,
        val blockAlign: Int,
        val dataOffset: Long,
        val dataBytes: Long,
    ) {
        val frames: Long get() = dataBytes / blockAlign
    }

    fun mix(
        sources: List<Pcm16WavSource>,
        output: File,
        sampleRate: Int = 48_000,
        channels: Int = 2,
        targetPeakDbfs: Double = -1.0,
        isCancelled: () -> Boolean = { false },
        onProgress: (Float) -> Unit = {},
    ): Pcm16WavMixResult {
        require(sources.size in 1..MAX_TRACKS) { "WAVE mix requires 1..16 audio tracks" }
        require(sampleRate in 8_000..192_000 && channels in 1..8)
        require(targetPeakDbfs.isFinite() && targetPeakDbfs in -12.0..0.0)
        require(!output.exists()) { "WAVE mix output already exists" }
        output.parentFile?.let { require(it.isDirectory || it.mkdirs()) { "WAVE mix output directory is unavailable" } }

        val files = mutableListOf<RandomAccessFile>()
        val staging = File(output.parentFile, ".${output.name}.partial-${UUID.randomUUID()}")
        try {
            val headers = sources.map { source ->
                require(source.file.isFile && source.file.length() in 44L..MAX_OUTPUT_BYTES) {
                    "WAVE mix source is missing or exceeds the 128 MiB per-track limit"
                }
                require(source.offsetMs in 0L..MAX_OFFSET_MS) { "WAVE mix offset must be within 0..1 hour" }
                require(source.gainDb.isFinite() && source.gainDb in -24.0..12.0) {
                    "WAVE track gain must be within -24..12 dB"
                }
                val file = RandomAccessFile(source.file, "r")
                files += file
                parseHeader(file, sampleRate, channels)
            }
            val offsets = sources.map { (it.offsetMs * sampleRate / 1000.0).roundToLong() }
            val totalFrames = headers.indices.maxOf { offsets[it] + headers[it].frames }
            require(totalFrames > 0L) { "WAVE mix contains no audio frames" }
            val blockAlign = channels * 2
            val dataBytes = totalFrames * blockAlign
            require(dataBytes <= MAX_OUTPUT_BYTES - 44L) {
                "WAVE mixed output exceeds the 128 MiB publication limit"
            }
            val gains = sources.map { 10.0.pow(it.gainDb / 20.0) }
            val accum = DoubleArray(CHUNK_FRAMES * channels)
            var peak = 0.0
            var chunkStart = 0L
            while (chunkStart < totalFrames) {
                check(!isCancelled()) { "WAVE mix cancelled during analysis" }
                val frames = min(CHUNK_FRAMES.toLong(), totalFrames - chunkStart).toInt()
                val sampleCount = frames * channels
                java.util.Arrays.fill(accum, 0, sampleCount, 0.0)
                for (track in headers.indices) {
                    val sourceStart = max(0L, chunkStart - offsets[track])
                    val sourceEnd = min(headers[track].frames, chunkStart + frames - offsets[track])
                    if (sourceEnd <= sourceStart) continue
                    val overlapFrames = (sourceEnd - sourceStart).toInt()
                    val outputStartFrame = (offsets[track] + sourceStart - chunkStart).toInt()
                    val raw = readSamples(files[track], headers[track], sourceStart, overlapFrames)
                    val gain = gains[track]
                    for (frame in 0 until overlapFrames) {
                        for (channel in 0 until channels) {
                            val sample = readInt16(raw, (frame * channels + channel) * 2)
                            val targetIndex = (outputStartFrame + frame) * channels + channel
                            accum[targetIndex] += sample * gain
                        }
                    }
                }
                for (i in 0 until sampleCount) peak = max(peak, abs(accum[i]))
                chunkStart += frames
                onProgress((chunkStart.toDouble() / totalFrames * 0.45).toFloat())
            }

            val targetLinear = 32767.0 * 10.0.pow(targetPeakDbfs / 20.0)
            val normalization = if (peak > 0.0) {
                min(targetLinear / peak, 10.0.pow(MAX_NORMALIZATION_GAIN_DB / 20.0))
            } else 1.0
            RandomAccessFile(staging, "rw").use { out ->
                out.setLength(0L)
                out.write(wavHeader(sampleRate, channels, dataBytes.toInt()))
                chunkStart = 0L
                while (chunkStart < totalFrames) {
                    check(!isCancelled()) { "WAVE mix cancelled during rendering" }
                    val frames = min(CHUNK_FRAMES.toLong(), totalFrames - chunkStart).toInt()
                    val sampleCount = frames * channels
                    java.util.Arrays.fill(accum, 0, sampleCount, 0.0)
                    for (track in headers.indices) {
                        val sourceStart = max(0L, chunkStart - offsets[track])
                        val sourceEnd = min(headers[track].frames, chunkStart + frames - offsets[track])
                        if (sourceEnd <= sourceStart) continue
                        val overlapFrames = (sourceEnd - sourceStart).toInt()
                        val outputStartFrame = (offsets[track] + sourceStart - chunkStart).toInt()
                        val raw = readSamples(files[track], headers[track], sourceStart, overlapFrames)
                        val gain = gains[track]
                        for (frame in 0 until overlapFrames) {
                            for (channel in 0 until channels) {
                                val sample = readInt16(raw, (frame * channels + channel) * 2)
                                val targetIndex = (outputStartFrame + frame) * channels + channel
                                accum[targetIndex] += sample * gain
                            }
                        }
                    }
                    val rendered = ByteArray(sampleCount * 2)
                    for (i in 0 until sampleCount) {
                        val value = (accum[i] * normalization).coerceIn(-32768.0, 32767.0).roundToInt()
                        writeInt16(rendered, i * 2, value)
                    }
                    out.write(rendered)
                    chunkStart += frames
                    onProgress((0.45 + chunkStart.toDouble() / totalFrames * 0.5).toFloat())
                }
                out.fd.sync()
            }
            check(!isCancelled()) { "WAVE mix cancelled before publication" }
            check(staging.isFile && staging.length() == dataBytes + 44L && staging.renameTo(output)) {
                "WAVE mixer could not atomically publish its completed output"
            }
            onProgress(1f)
            return Pcm16WavMixResult(
                file = output,
                sampleRate = sampleRate,
                channels = channels,
                frames = totalFrames,
                peakBeforeNormalization = peak / 32768.0,
                appliedGainDb = 20.0 * kotlin.math.log10(normalization),
            )
        } catch (failure: Throwable) {
            staging.delete()
            output.delete()
            throw failure
        } finally {
            files.forEach { runCatching { it.close() } }
        }
    }

    private fun parseHeader(file: RandomAccessFile, sampleRate: Int, channels: Int): Header {
        file.seek(0L)
        require(readFourCc(file) == "RIFF") { "WAVE source is not a RIFF container" }
        val riffSize = readUInt32(file)
        require(readFourCc(file) == "WAVE" && riffSize + 8L == file.length()) {
            "WAVE source has an invalid RIFF size"
        }
        var formatOk = false
        var dataOffset = -1L
        var dataBytes = -1L
        var sourceRate = 0
        var sourceChannels = 0
        var blockAlign = 0
        var cursor = 12L
        var chunks = 0
        while (cursor < file.length()) {
            require(++chunks <= 1024 && file.length() - cursor >= 8L) { "WAVE source has malformed chunks" }
            file.seek(cursor)
            val id = readFourCc(file)
            val size = readUInt32(file)
            val payload = cursor + 8L
            val end = payload + size
            val paddedEnd = end + (size and 1L)
            require(end >= payload && paddedEnd <= file.length()) { "WAVE source has a truncated chunk" }
            when (id) {
                "fmt " -> {
                    require(size >= 16L) { "WAVE source format chunk is incomplete" }
                    val format = readUInt16(file)
                    sourceChannels = readUInt16(file)
                    sourceRate = readUInt32(file).toInt()
                    val byteRate = readUInt32(file)
                    blockAlign = readUInt16(file)
                    val bits = readUInt16(file)
                    formatOk = format == 1 && bits == 16 && sourceChannels == channels &&
                        sourceRate == sampleRate && blockAlign == channels * 2 &&
                        byteRate == sampleRate.toLong() * blockAlign
                }
                "data" -> {
                    require(dataOffset < 0L) { "WAVE source contains duplicate data chunks" }
                    dataOffset = payload
                    dataBytes = size
                }
            }
            cursor = paddedEnd
        }
        require(formatOk && dataOffset >= 0L && dataBytes > 0L && dataBytes % (channels * 2) == 0L) {
            "WAVE source must be PCM16 with matching sample rate and channel count"
        }
        return Header(sourceRate, sourceChannels, blockAlign, dataOffset, dataBytes)
    }

    private fun readSamples(file: RandomAccessFile, header: Header, startFrame: Long, frames: Int): ByteArray {
        val bytes = ByteArray(frames * header.blockAlign)
        file.seek(header.dataOffset + startFrame * header.blockAlign)
        file.readFully(bytes)
        return bytes
    }

    private fun wavHeader(sampleRate: Int, channels: Int, dataBytes: Int): ByteArray {
        val header = ByteArray(44)
        fun putAscii(offset: Int, value: String) {
            value.toByteArray(Charsets.US_ASCII).copyInto(header, offset)
        }
        fun put16(offset: Int, value: Int) {
            header[offset] = value.toByte()
            header[offset + 1] = (value ushr 8).toByte()
        }
        fun put32(offset: Int, value: Int) {
            for (i in 0..3) header[offset + i] = (value ushr (8 * i)).toByte()
        }
        putAscii(0, "RIFF"); put32(4, dataBytes + 36); putAscii(8, "WAVE")
        putAscii(12, "fmt "); put32(16, 16); put16(20, 1)
        put16(22, channels); put32(24, sampleRate)
        put32(28, sampleRate * channels * 2); put16(32, channels * 2)
        put16(34, 16); putAscii(36, "data"); put32(40, dataBytes)
        return header
    }

    private fun readFourCc(file: RandomAccessFile): String {
        val bytes = ByteArray(4)
        file.readFully(bytes)
        return String(bytes, Charsets.US_ASCII)
    }

    private fun readUInt16(file: RandomAccessFile): Int =
        file.readUnsignedByte() or (file.readUnsignedByte() shl 8)

    private fun readUInt32(file: RandomAccessFile): Long {
        val b0 = file.readUnsignedByte().toLong()
        val b1 = file.readUnsignedByte().toLong()
        val b2 = file.readUnsignedByte().toLong()
        val b3 = file.readUnsignedByte().toLong()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    private fun readInt16(bytes: ByteArray, offset: Int): Int {
        val raw = (bytes[offset].toInt() and 0xff) or
            ((bytes[offset + 1].toInt() and 0xff) shl 8)
        return if (raw >= 0x8000) raw - 0x1_0000 else raw
    }

    private fun writeInt16(bytes: ByteArray, offset: Int, value: Int) {
        bytes[offset] = value.toByte()
        bytes[offset + 1] = (value shr 8).toByte()
    }
}
