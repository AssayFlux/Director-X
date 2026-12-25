package com.directorx.editor.engine

import android.content.Context
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.directorx.editor.engine.AppLog
import com.k2fsa.sherpa.onnx.GenerationConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsKokoroModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsVitsModelConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * Offline-first TTS engine. Bundled Kokoro and Piper ONNX models are preferred;
 * Android system TTS remains a compatibility fallback for unsupported locales
 * or while first-run bundled asset extraction is still completing.
 */
@Singleton
class TtsEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(AudioManager::class.java)
    private val focusChangeListener = AudioManager.OnAudioFocusChangeListener { focusChange ->
        if (focusChange == AudioManager.AUDIOFOCUS_LOSS ||
            focusChange == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
        ) {
            stopPreview()
        }
    }
    private var activePreviewFocusRequest: AudioFocusRequest? = null
    @Volatile private var finishActivePreview: (() -> Unit)? = null
    private var tts: TextToSpeech? = null
    private val sherpaLock = Any()
    @Volatile private var kokoroRuntime: OfflineTts? = null
    @Volatile private var piperRuntime: OfflineTts? = null
    private val sherpaModelRoot = File(context.filesDir, "models/tts")
    @Volatile private var isReady = false
    private val outputDir = File(context.filesDir, TTS_OUTPUT_DIR_NAME).also { it.mkdirs() }
    private val mutex = Mutex()

    // Available voice styles mapped to TTS parameters
    enum class VoiceStyle(val displayName: String, val pitch: Float, val rate: Float) {
        NARRATOR("Narrator", 0.9f, 0.9f),
        CASUAL("Casual", 1.0f, 1.1f),
        ENERGETIC("Energetic", 1.1f, 1.3f),
        DEEP("Deep", 0.7f, 0.85f),
        SOFT("Soft", 1.2f, 0.8f),
        FAST("Fast", 1.0f, 1.5f),
        SLOW("Slow & Clear", 1.0f, 0.7f),
        DRAMATIC("Dramatic", 0.8f, 0.75f)
    }

    fun initialize(onReady: () -> Unit = {}) {
        tts = TextToSpeech(context) { status ->
            isReady = status == TextToSpeech.SUCCESS
            if (isReady) {
                tts?.language = Locale.US
                onReady()
            } else {
                AppLog.e("TtsEngine", "TTS initialization failed with status $status")
            }
        }
    }

    fun isAvailable(): Boolean = isReady || hasBundledOfflineModels()
    fun isOfflineRuntimeAvailable(): Boolean = hasBundledOfflineModels()

    /**
     * Get list of available locales on this device.
     */
    fun getAvailableLocales(): List<Locale> {
        val engine = tts ?: return emptyList()
        return engine.availableLanguages?.toList() ?: emptyList()
    }

    /**
     * Synthesize text to an audio file.
     * @return File path of generated audio, or null on failure.
     */
    suspend fun synthesize(
        text: String,
        style: VoiceStyle = VoiceStyle.NARRATOR,
        locale: Locale = Locale.US,
        onProgress: (Float) -> Unit = {}
    ): File? {
        if (text.isBlank()) return null
        withContext(Dispatchers.Main) { stopPreview() }
        val offlineFile = withContext(Dispatchers.Default) {
            synthesizeWithSherpa(text, style, locale)
        }
        if (offlineFile != null) return offlineFile
        return withContext(Dispatchers.Main) {
        val engine = tts ?: return@withContext null
        if (!isReady) return@withContext null
        if (text.isBlank()) return@withContext null

        stopPreview()
        engine.language = locale
        engine.setPitch(style.pitch)
        engine.setSpeechRate(style.rate)

        cleanupOldFiles()
        val fileId = UUID.randomUUID().toString()
        val outputFile = File(outputDir, "${TTS_FILE_PREFIX}${fileId}.wav")
        val partialFile = File(outputDir, "${TTS_FILE_PREFIX}${fileId}.partial.wav")
        val utteranceId = UUID.randomUUID().toString()

        try {
            mutex.withLock {
                suspendCancellableCoroutine { cont ->
                    fun cleanupGeneratedFiles() {
                        partialFile.delete()
                        outputFile.delete()
                    }

                    fun finish(result: File?) {
                        try { engine.setOnUtteranceProgressListener(null) } catch (_: Exception) {}
                        if (cont.isActive) cont.resume(result)
                    }

                    fun reportProgress(value: Float) {
                        runCatching { onProgress(value) }
                            .onFailure { AppLog.w("TtsEngine", "TTS progress callback failed", it) }
                    }

                    engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        override fun onStart(id: String?) {
                            if (id == utteranceId) reportProgress(0.1f)
                        }

                        override fun onDone(id: String?) {
                            if (id == utteranceId) {
                                val finalizedFile = runCatching {
                                    finalizeSynthesizedTtsFile(partialFile, outputFile)
                                }.onFailure {
                                    AppLog.e("TtsEngine", "TTS output finalization failed for $id", it)
                                    cleanupGeneratedFiles()
                                }.getOrNull()
                                if (finalizedFile != null) {
                                    reportProgress(1f)
                                } else {
                                    AppLog.e("TtsEngine", "TTS finished without a readable audio file for $id")
                                }
                                finish(finalizedFile)
                            }
                        }

                        @Deprecated("Deprecated in API")
                        override fun onError(id: String?) {
                            if (id == utteranceId) {
                                AppLog.e("TtsEngine", "TTS error for utterance $id")
                                cleanupGeneratedFiles()
                                finish(null)
                            }
                        }

                        override fun onError(id: String?, errorCode: Int) {
                            if (id == utteranceId) {
                                AppLog.e("TtsEngine", "TTS error code $errorCode for $id")
                                cleanupGeneratedFiles()
                                finish(null)
                            }
                        }
                    })

                    val result = engine.synthesizeToFile(text, null, partialFile, utteranceId)
                    if (result != TextToSpeech.SUCCESS && cont.isActive) {
                        cleanupGeneratedFiles()
                        finish(null)
                    }

                    cont.invokeOnCancellation {
                        // Clear the progress listener before stop() so a stale
                        // `onDone` / `onError` callback from a cancelled job
                        // can't fire into the next synthesis coroutine's
                        // continuation. Without this, the old listener remains
                        // registered on the shared `engine` (the TextToSpeech
                        // instance is a singleton) and would attempt to resume
                        // a continuation that already threw CancellationException.
                        try { engine.setOnUtteranceProgressListener(null) } catch (_: Exception) {}
                        engine.stop()
                        cleanupGeneratedFiles()
                    }
                }
            }
        } catch (e: CancellationException) {
            partialFile.delete()
            outputFile.delete()
            throw e
        } catch (e: Exception) {
            AppLog.e("TtsEngine", "Synthesis failed", e)
            partialFile.delete()
            outputFile.delete()
            null
        }
        }
    }

    /**
     * Preview the same synthesized WAV that is used for generated voiceover clips.
     */
    suspend fun preview(
        text: String,
        style: VoiceStyle = VoiceStyle.NARRATOR,
        locale: Locale = Locale.US
    ) {
        stopPreview()
        val previewFile = synthesize(text, style, locale) ?: return
        withContext(Dispatchers.Main) {
            if (!requestPreviewAudioFocus()) {
                previewFile.delete()
                return@withContext
            }
            suspendCancellableCoroutine<Unit> { cont ->
                var finished = false
                val player = MediaPlayer()
                fun finish() {
                    if (finished) return
                    finished = true
                    finishActivePreview = null
                    runCatching { player.release() }
                    previewFile.delete()
                    abandonPreviewAudioFocus()
                    if (cont.isActive) cont.resume(Unit)
                }
                finishActivePreview = ::finish
                player.setOnPreparedListener { prepared ->
                    runCatching { prepared.start() }.onFailure { finish() }
                }
                player.setOnCompletionListener { finish() }
                player.setOnErrorListener { _, _, _ -> finish(); true }
                try {
                    player.setDataSource(previewFile.absolutePath)
                    player.prepareAsync()
                } catch (failure: Exception) {
                    AppLog.w("TtsEngine", "Offline TTS preview playback failed", failure)
                    finish()
                }
                cont.invokeOnCancellation { finish() }
            }
        }
    }
    fun stopPreview() {
        val finish = finishActivePreview
        if (finish != null) {
            finish()
        } else {
            try { tts?.stop() } catch (_: Exception) {}
            abandonPreviewAudioFocus()
        }
    }

    fun release() {
        stopPreview()
        tts?.shutdown()
        tts = null
        synchronized(sherpaLock) {
            kokoroRuntime?.free()
            piperRuntime?.free()
            kokoroRuntime = null
            piperRuntime = null
        }
        isReady = false
    }

    private fun hasBundledOfflineModels(): Boolean {
        val kokoro = File(sherpaModelRoot, "kokoro")
        val piper = File(sherpaModelRoot, "piper")
        val lexicon = File(sherpaModelRoot, "lexicon-en-us.txt")
        val kokoroReady = File(kokoro, "model.onnx").length() > 20_000_000L &&
            File(kokoro, "voices.bin").length() > 1_000_000L &&
            File(kokoro, "tokens.txt").length() > 1_000L
        val piperReady = File(piper, "model.onnx").length() > 1_000_000L &&
            File(piper, "tokens.txt").length() > 500L
        return lexicon.length() > 1_000_000L && (kokoroReady || piperReady)
    }


    private fun loadKokoroRuntime(): OfflineTts? = synchronized(sherpaLock) {
        kokoroRuntime?.let { return@synchronized it }
        val directory = File(sherpaModelRoot, "kokoro")
        val model = File(directory, "model.onnx")
        val voices = File(directory, "voices.bin")
        val tokens = File(directory, "tokens.txt")
        val lexicon = File(sherpaModelRoot, "lexicon-en-us.txt")
        if (model.length() <= 20_000_000L || voices.length() <= 1_000_000L || tokens.length() <= 1_000L || lexicon.length() <= 1_000_000L) {
            return@synchronized null
        }
        runCatching {
            OfflineTts(
                config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        kokoro = OfflineTtsKokoroModelConfig(
                            model = model.absolutePath,
                            voices = voices.absolutePath,
                            tokens = tokens.absolutePath,
                            lexicon = lexicon.absolutePath,
                            lang = "en-us",
                        ),
                        numThreads = 2,
                        provider = "cpu",
                    ),
                ),
            ).also { kokoroRuntime = it }
        }.onFailure { AppLog.w("TtsEngine", "Kokoro ONNX runtime initialization failed", it) }.getOrNull()
    }

    private fun loadPiperRuntime(): OfflineTts? = synchronized(sherpaLock) {
        piperRuntime?.let { return@synchronized it }
        val directory = File(sherpaModelRoot, "piper")
        val model = File(directory, "model.onnx")
        val tokens = File(directory, "tokens.txt")
        val lexicon = File(sherpaModelRoot, "lexicon-en-us.txt")
        if (model.length() <= 1_000_000L || tokens.length() <= 500L || lexicon.length() <= 1_000_000L) return@synchronized null
        runCatching {
            OfflineTts(
                config = OfflineTtsConfig(
                    model = OfflineTtsModelConfig(
                        vits = OfflineTtsVitsModelConfig(
                            model = model.absolutePath,
                            tokens = tokens.absolutePath,
                            lexicon = lexicon.absolutePath,
                        ),
                        numThreads = 2,
                        provider = "cpu",
                    ),
                ),
            ).also { piperRuntime = it }
        }.onFailure { AppLog.w("TtsEngine", "Piper ONNX runtime initialization failed", it) }.getOrNull()
    }

    private fun synthesizeWithSherpa(text: String, style: VoiceStyle, locale: Locale): File? {
        if (text.isBlank() || !locale.language.equals("en", ignoreCase = true)) return null
        cleanupOldFiles()
        val id = UUID.randomUUID().toString()
        val outputFile = File(outputDir, "${TTS_FILE_PREFIX}${id}.wav")
        val partialFile = File(outputDir, "${TTS_FILE_PREFIX}${id}.partial.wav")

        fun render(engine: OfflineTts): File? {
            val audio = engine.generateWithConfig(
                text,
                GenerationConfig(sid = 0, speed = style.rate.coerceIn(0.6f, 1.6f)),
            )
            check(audio.samples.isNotEmpty() && audio.sampleRate > 0) { "TTS runtime returned empty audio" }
            writePcm16Wav(partialFile, audio.samples, audio.sampleRate)
            return finalizeSynthesizedTtsFile(partialFile, outputFile)
        }

        // Kokoro is the preferred voice. Load Piper only if Kokoro is unavailable
        // or fails, so lower-memory devices never hold both ONNX sessions at once.
        val kokoro = loadKokoroRuntime()
        if (kokoro != null) {
            val kokoroOutput = try {
                render(kokoro)
            } catch (failure: Exception) {
                AppLog.w("TtsEngine", "Kokoro synthesis failed; falling back to Piper", failure)
                null
            }
            if (kokoroOutput != null) return kokoroOutput
            synchronized(sherpaLock) {
                if (kokoroRuntime === kokoro) {
                    kokoro.free()
                    kokoroRuntime = null
                }
            }
            partialFile.delete()
            outputFile.delete()
        }

        val piper = loadPiperRuntime() ?: return null
        return try {
            render(piper)
        } catch (failure: Exception) {
            AppLog.w("TtsEngine", "Piper synthesis failed", failure)
            partialFile.delete()
            outputFile.delete()
            null
        }
    }

    private fun writePcm16Wav(file: File, samples: FloatArray, sampleRate: Int) {
        require(samples.isNotEmpty() && sampleRate in 8_000..96_000)
        val dataBytes = Math.multiplyExact(samples.size, 2)
        FileOutputStream(file).buffered().use { output ->
            fun ascii(value: String) = output.write(value.toByteArray(Charsets.US_ASCII))
            fun intLe(value: Int) {
                output.write(value and 0xff); output.write((value ushr 8) and 0xff)
                output.write((value ushr 16) and 0xff); output.write((value ushr 24) and 0xff)
            }
            fun shortLe(value: Int) { output.write(value and 0xff); output.write((value ushr 8) and 0xff) }
            ascii("RIFF"); intLe(36 + dataBytes); ascii("WAVE"); ascii("fmt "); intLe(16)
            shortLe(1); shortLe(1); intLe(sampleRate); intLe(sampleRate * 2); shortLe(2); shortLe(16)
            ascii("data"); intLe(dataBytes)
            samples.forEach { sample ->
                val pcm = (sample.takeIf { it.isFinite() } ?: 0f).coerceIn(-1f, 1f)
                shortLe((pcm * if (pcm < 0f) 32768f else 32767f).toInt())
            }
        }
    }
    /**
     * Clean up abandoned partial TTS files. Finished clips are project assets and
     * can be referenced by saved timelines, so age-based deletion is unsafe.
     */
    fun cleanupOldFiles() {
        val cutoff = System.currentTimeMillis() - ABANDONED_PARTIAL_MAX_AGE_MS
        outputDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(TTS_PARTIAL_SUFFIX) && it.lastModified() < cutoff }
            ?.forEach { it.delete() }
    }

    private fun requestPreviewAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = DirectorXAudioFocusPolicy.buildFocusRequest(
                gainType = DirectorXAudioFocusPolicy.TTS_PREVIEW_FOCUS_GAIN,
                attributes = DirectorXAudioFocusPolicy.buildSpeechAttributes(),
                listener = focusChangeListener,
            )
            activePreviewFocusRequest = request
            manager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(
                focusChangeListener,
                AudioManager.STREAM_MUSIC,
                DirectorXAudioFocusPolicy.TTS_PREVIEW_FOCUS_GAIN,
            )
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonPreviewAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            activePreviewFocusRequest?.let { manager.abandonAudioFocusRequest(it) }
            activePreviewFocusRequest = null
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(focusChangeListener)
        }
    }
}

internal const val TTS_OUTPUT_DIR_NAME = "tts_output"
private const val TTS_PREVIEW_UTTERANCE_ID = "preview"
private const val TTS_FILE_PREFIX = "tts_"
private const val TTS_PARTIAL_SUFFIX = ".partial.wav"
private const val ABANDONED_PARTIAL_MAX_AGE_MS = 10 * 60 * 1000L

internal fun finalizeSynthesizedTtsFile(partialFile: File, outputFile: File): File? {
    if (!partialFile.isFile || partialFile.length() <= 0L) {
        partialFile.delete()
        outputFile.delete()
        return null
    }
    moveFileReplacing(partialFile, outputFile)
    return if (outputFile.isFile && outputFile.length() > 0L) {
        outputFile
    } else {
        outputFile.delete()
        null
    }
}
