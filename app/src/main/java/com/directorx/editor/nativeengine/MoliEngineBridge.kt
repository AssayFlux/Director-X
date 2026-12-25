package com.directorx.editor.nativeengine

/**
 * Minimal JNI visibility for the integrated MOLI core.
 *
 * This bridge deliberately reports worker identities as unavailable until
 * concrete Android backends and their acceptance tests are integrated.
 * Feature code must use typed job APIs once those APIs are introduced.
 */
internal object MoliEngineBridge {
    private val loaded: Boolean = runCatching {
        System.loadLibrary("directorx_moli")
        true
    }.getOrDefault(false)

    private external fun nativeEngineInfo(): String
    private external fun nativeWorkerCatalog(): String

    fun isLoaded(): Boolean = loaded

    fun engineInfo(): String? =
        if (loaded) runCatching { nativeEngineInfo() }.getOrNull() else null

    fun workerCatalog(): String? =
        if (loaded) runCatching { nativeWorkerCatalog() }.getOrNull() else null
}
