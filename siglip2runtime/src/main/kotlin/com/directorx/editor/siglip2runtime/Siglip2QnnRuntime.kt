package com.directorx.editor.siglip2runtime

import android.os.Build
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.qnnpluginep.QnnPluginEpLibraryKt
import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer
import java.nio.file.Paths
import java.util.Locale

/** Qualcomm QNN and tokenizer code isolated in a Play on-demand feature. */
object Siglip2QnnRuntime {
    private const val PROVIDER_NAME = "QNNExecutionProvider"

    @JvmStatic
    fun probe(): String {
        if (Build.VERSION.SDK_INT < 31) return "UNSUPPORTED_ANDROID_VERSION"
        if (!isQualcommSoc()) return "UNSUPPORTED_SOC"
        if (Build.SUPPORTED_ABIS.none { it == "arm64-v8a" }) return "UNSUPPORTED_ABI"
        return runCatching {
            val environment = OrtEnvironment.getEnvironment()
            environment.registerExecutionProviderLibrary(
                QnnPluginEpLibraryKt.getEpName(),
                QnnPluginEpLibraryKt.getLibraryPath(),
            )
            if (environment.epDevices.any { it.epName == PROVIDER_NAME }) {
                "QNN_PROVIDER_READY"
            } else {
                "QNN_PROVIDER_UNAVAILABLE"
            }
        }.getOrElse { "QNN_PROVIDER_ERROR:${it.javaClass.simpleName}" }
    }

    /** Uses the pinned local tokenizer only; DJL telemetry/network are disabled. */
    @JvmStatic
    fun encodeText(tokenizerPath: String, text: String): LongArray {
        System.setProperty("ai.djl.offline", "true")
        System.setProperty("OPT_OUT_TRACKING", "true")
        val tokenizer = HuggingFaceTokenizer.builder()
            .optTokenizerPath(Paths.get(tokenizerPath))
            .optAddSpecialTokens(true)
            .optTruncateFirstOnly()
            .optPadToMaxLength()
            .optMaxLength(64)
            .build()
        return try {
            tokenizer.encode(text.lowercase(Locale.ROOT)).ids
        } finally {
            tokenizer.close()
        }
    }

    private fun isQualcommSoc(): Boolean =
        Build.SOC_MANUFACTURER.equals("QTI", true) ||
            Build.SOC_MANUFACTURER.equals("Qualcomm", true)
}
