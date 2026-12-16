package com.directorx.editor.ui.editor

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.StringRes
import com.directorx.editor.R
import com.directorx.editor.engine.ExportFailureCause
import com.directorx.editor.engine.exportMimeTypeFor
import com.directorx.editor.engine.exportUsesAudioCollection
import com.directorx.editor.engine.exportUsesImageCollection
import kotlinx.coroutines.delay
import java.io.File

/**
 * Publishes an export through the matching MediaStore collection. Kept as a
 * small internal boundary so the device contract can query the exact row that
 * Gallery / Photos will see after the pending transaction is committed.
 */
internal suspend fun saveExportedFileToMediaStore(context: Context, file: File): String {
    check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        "MediaStore pending exports require Android 10 or newer"
    }
    val usesImageCollection = exportUsesImageCollection(file.name)
    val usesAudioCollection = exportUsesAudioCollection(file.name)
    val relativeDirectory = when {
        usesImageCollection -> Environment.DIRECTORY_PICTURES
        usesAudioCollection -> Environment.DIRECTORY_MUSIC
        else -> Environment.DIRECTORY_MOVIES
    }
    val mimeType = exportMimeTypeFor(file.name)
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, "$relativeDirectory/Director X")
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }
    val collection = when {
        usesImageCollection -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
        usesAudioCollection -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        else -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }
    val contentUri = resolver.insert(collection, values)
        ?: throw IllegalStateException("Failed to create media destination")

    return try {
        resolver.openOutputStream(contentUri)?.use { out ->
            file.inputStream().use { input -> input.copyTo(out) }
        } ?: throw IllegalStateException("Failed to open media destination")

        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        // If MediaStore reports zero rows updated, the file remains marked pending
        // and stays invisible in Gallery / Photos apps. Treat as a failure rather
        // than silently lying to the user that the save succeeded. Some devices
        // transiently return 0 while an indexer run is in flight; retry a couple
        // of times with short backoff before surfacing the error.
        var updated = 0
        val backoffsMs = longArrayOf(0L, 100L, 400L)
        for (delayMs in backoffsMs) {
            if (delayMs > 0L) {
                delay(delayMs)
            }
            updated = resolver.update(contentUri, values, null, null)
            if (updated >= 1) break
        }
        if (updated < 1) {
            throw IllegalStateException("MediaStore failed to clear IS_PENDING (rows=$updated)")
        }
        "Saved to gallery: ${file.name}"
    } catch (e: Exception) {
        resolver.delete(contentUri, null, null)
        throw e
    }
}

/** The two lines a terminal export failure must produce: the cause, then the fix. */
internal data class ExportFailureCopy(
    @StringRes val messageRes: Int,
    @androidx.annotation.StringRes val remediationRes: Int,
)

/**
 * Every terminal export failure maps to its own pair of strings. Seven distinct
 * failures used to collapse into one "export failed" sentence with no remediation,
 * which left the user with nothing to act on and the triager with nothing to read.
 */
internal fun exportFailureCopyFor(cause: ExportFailureCause?): ExportFailureCopy =
    when (cause) {
        ExportFailureCause.SETUP_FAILED -> ExportFailureCopy(
            R.string.export_failure_setup, R.string.export_failure_setup_fix
        )
        ExportFailureCause.ENCODER_FAILED -> ExportFailureCopy(
            R.string.export_failure_encoder, R.string.export_failure_encoder_fix
        )
        ExportFailureCause.EMPTY_OUTPUT -> ExportFailureCopy(
            R.string.export_failure_empty_output, R.string.export_failure_empty_output_fix
        )
        ExportFailureCause.VERIFICATION_FAILED -> ExportFailureCopy(
            R.string.export_failure_verification, R.string.export_failure_verification_fix
        )
        ExportFailureCause.STALLED -> ExportFailureCopy(
            R.string.export_failure_stalled, R.string.export_failure_stalled_fix
        )
        ExportFailureCause.SERVICE_TIMEOUT -> ExportFailureCopy(
            R.string.export_failure_service_timeout, R.string.export_failure_service_timeout_fix
        )
        ExportFailureCause.STORAGE -> ExportFailureCopy(
            R.string.export_failure_storage, R.string.export_failure_storage_fix
        )
        ExportFailureCause.AUDIO_ENCODE_FAILED -> ExportFailureCopy(
            R.string.export_failure_audio_encode, R.string.export_failure_audio_encode_fix
        )
        ExportFailureCause.MIXED_RENDER_FAILED -> ExportFailureCopy(
            R.string.export_failure_mixed_render, R.string.export_failure_mixed_render_fix
        )
        ExportFailureCause.SUBTITLE_BURN_IN_FAILED -> ExportFailureCopy(
            R.string.export_failure_subtitle_burn, R.string.export_failure_subtitle_burn_fix
        )
        ExportFailureCause.STAGE_REFUSED -> ExportFailureCopy(
            R.string.export_failure_stage_refused, R.string.export_failure_stage_refused_fix
        )
        ExportFailureCause.GPU_EFFECT_DEGRADED -> ExportFailureCopy(
            R.string.export_failure_gpu_degraded, R.string.export_failure_gpu_degraded_fix
        )
        ExportFailureCause.UNKNOWN, null -> ExportFailureCopy(
            R.string.export_video_failed_message, R.string.export_failure_unknown_fix
        )
    }
