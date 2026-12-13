package com.directorx.editor.engine.firebase

import com.directorx.editor.BuildConfig
import com.google.firebase.FirebaseApp
import com.google.firebase.appcheck.AppCheckProviderFactory
import com.google.firebase.appcheck.FirebaseAppCheck

/**
 * Uses the build-specific App Check provider without packaging the debug
 * provider into production. The provider class is supplied by the matching
 * build-type dependency configuration.
 */
object FirebaseAppCheckInstaller {
    fun install(app: FirebaseApp) {
        val providerClassName = if (BuildConfig.BUILD_TYPE == "release") {
            "com.google.firebase.appcheck.playintegrity.PlayIntegrityAppCheckProviderFactory"
        } else {
            "com.google.firebase.appcheck.debug.DebugAppCheckProviderFactory"
        }
        val factory = Class.forName(providerClassName)
            .getMethod("getInstance")
            .invoke(null) as AppCheckProviderFactory
        FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(factory)
    }
}
