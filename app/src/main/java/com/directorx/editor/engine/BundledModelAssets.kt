package com.directorx.editor.engine

import android.content.Context
import com.directorx.editor.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.security.MessageDigest

/**
 * Installs the model payloads shipped inside the APK/AAB into app-private
 * storage. This is an extraction step only: each inference engine remains
 * responsible for validating its own model contract before creating a session.
 *
 * The source files are packaged from the repository's Models/ and MAAM/models/
 * directories by app/build.gradle.kts. No network access or user file picker is
 * involved.
 */
object BundledModelAssets {
    data class Result(
        val installed: List<String>,
        val alreadyPresent: List<String>,
        val unavailable: List<String>,
    )

    private data class Payload(
        val assetPath: String,
        val targetPath: String,
        val sha256: String? = null,
    )

    private val payloads = listOf(
        Payload(
            "WhisperTinyEn/WhisperEncoder.onnx",
            "whisper/encoder_model.onnx",
            "8c361b9430a5ef6619ee64b7fe06c725df19f36d508cc8b847064b34a888a3fe",
        ),
        Payload(
            "WhisperTinyEn/WhisperDecoder.onnx",
            "whisper/decoder_model.onnx",
            "14f1d425a4821feeba77cf93eeeaf812ca816f2e3fec382b4f0fa93d29de710e",
        ),
        Payload(
            "WhisperTinyEn/vocab.json",
            "whisper/vocab.json",
            "f6bd25a65e4e63ca31360e9fb11c7e4f9a391a78385d640acd814092dd6eee4f",
        ),
        Payload(
            "SelfieSegmenter/SelfieSegmenter.tflite",
            "mediapipe/selfie_segmenter.tflite",
            "191ac9529ae506ee0beefa6b2c945a172dab9d07d1e802a290a4e4038226658b",
        ),
        Payload(
            "Sam21HieraTiny/Sam2Encoder.onnx",
            "models/sam2/Sam2Encoder.onnx",
            "4fda6e68561e27808cedffa8689749a622bba5f11ba66f4ca4e3a8a9f6360db5",
        ),
        Payload(
            "Sam21HieraTiny/Sam2Decoder.onnx",
            "models/sam2/Sam2Decoder.onnx",
            "0ae944e08e55814c19afa4d143ef07b1a3dbad2decd77c15ec3ab220b9f57247",
        ),
        Payload(
            "Kokoro82M/onnx/model_q8f16.onnx",
            "models/tts/kokoro/model_q8f16.onnx",
            "04c658aec1b6008857c2ad10f8c589d4180d0ec427e7e6118ceb487e215c3cd0",
        ),
        Payload("Kokoro82M/voices/af_alloy.bin", "models/tts/kokoro/voices/af_alloy.bin", "c4a6b876047fd7fb472edf4ebd63cfac7c3b958a7cae7c106e8f038ca6308c45"),
        Payload("Kokoro82M/voices/af_bella.bin", "models/tts/kokoro/voices/af_bella.bin", "f69d836209b78eb8c66e75e3cda491e26ea838a3674257e9d4e5703cbaf55c8b"),
        Payload("Kokoro82M/voices/af_heart.bin", "models/tts/kokoro/voices/af_heart.bin", "d583ccff3cdca2f7fae535cb998ac07e9fcb90f09737b9a41fa2734ec44a8f0b"),
        Payload("Kokoro82M/voices/af_sarah.bin", "models/tts/kokoro/voices/af_sarah.bin", "4409fbc125afabacc615d94db5398d847006a737b0247d6892b7a9a0007a2f0a"),
        Payload("Kokoro82M/voices/am_adam.bin", "models/tts/kokoro/voices/am_adam.bin", "162b035ed91cfc48b6046982184c645f72edcdd1b82843347f605d7bf7b15716"),
        Payload("Kokoro82M/voices/am_michael.bin", "models/tts/kokoro/voices/am_michael.bin", "1d1f21dd8da39c30705cd4c75d039d265e9bc4a2a93ed09bc9e1b1225eb95ba1"),
        Payload(
            "Piper/en_US-lessac-medium/en_US-lessac-medium.onnx",
            "models/tts/piper/en_US-lessac-medium.onnx",
            "5efe09e69902187827af646e1a6e9d269dee769f9877d17b16b1b46eeaaf019f",
        ),
        Payload(
            "Piper/en_US-lessac-medium/en_US-lessac-medium.onnx.json",
            "models/tts/piper/en_US-lessac-medium.onnx.json",
            "efe19c417bed055f2d69908248c6ba650fa135bc868b0e6abb3da181dab690a0",
        ),
        Payload(
            "GraniteTTM/model.onnx",
            "models/maam/granite/model.onnx",
            // GraniteTtmForecaster validates this regenerated digest against the
            // adjacent manifest after extraction.
        ),
        Payload("GraniteTTM/model.onnx.manifest.json", "models/maam/granite/model.onnx.manifest.json"),
    )

    suspend fun install(context: Context): Result = withContext(Dispatchers.IO) {
        val installed = mutableListOf<String>()
        val present = mutableListOf<String>()
        val unavailable = mutableListOf<String>()
        val root = context.applicationContext.filesDir
        // Model payloads are immutable within an installed app version. Avoid
        // hashing hundreds of megabytes on every cold start; engines still run
        // their own integrity checks before inference. A versionCode bump
        // invalidates this marker and causes a verified re-extraction.
        val installMarker = File(root, "bundled-model-assets-v${BuildConfig.VERSION_CODE}")
        if (installMarker.isFile) {
            return@withContext Result(
                installed = emptyList(),
                alreadyPresent = payloads.map { it.targetPath },
                unavailable = emptyList(),
            )
        }

        payloads.forEach { payload ->
            val target = File(root, payload.targetPath)
            try {
                if (target.isFile && target.length() > 0L &&
                    (payload.sha256 == null || sha256(target) == payload.sha256)
                ) {
                    present += payload.targetPath
                    return@forEach
                }
                val parent = target.parentFile
                    ?: throw IllegalStateException("Missing parent for ${payload.targetPath}")
                check(parent.exists() || parent.mkdirs()) { "Cannot create ${parent.absolutePath}" }
                val staged = File(parent, "${target.name}.installing")
                staged.delete()
                context.assets.open(payload.assetPath).use { input ->
                    staged.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                check(staged.isFile && staged.length() > 0L) { "Empty bundled asset: ${payload.assetPath}" }
                payload.sha256?.let { expected ->
                    check(sha256(staged) == expected) { "Bundled asset checksum mismatch: ${payload.assetPath}" }
                }
                if (target.exists()) check(target.delete()) { "Cannot replace ${target.absolutePath}" }
                check(staged.renameTo(target)) { "Cannot publish ${target.absolutePath}" }
                installed += payload.targetPath
            } catch (failure: Exception) {
                File(target.parentFile, "${target.name}.installing").delete()
                unavailable += payload.targetPath
                AppLog.w("BundledModelAssets", "Bundled model asset unavailable: ${payload.assetPath}", failure)
            }
        }
        if (unavailable.isEmpty()) {
            val stagedMarker = File(root, "bundled-model-assets.installing")
            stagedMarker.writeText(BuildConfig.VERSION_CODE.toString(), Charsets.UTF_8)
            if (installMarker.exists()) installMarker.delete()
            check(stagedMarker.renameTo(installMarker)) { "Unable to publish bundled model installation marker" }
        }
        Result(installed, present, unavailable)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
