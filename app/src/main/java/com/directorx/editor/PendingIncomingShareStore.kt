package com.directorx.editor

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.AtomicFile
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException

/**
 * Durable, bounded handoff for an incoming share while its Activity/UI import
 * is pending. The record intentionally stores only the supported URI-based
 * Intent fields; arbitrary extras are never persisted or rehydrated.
 *
 * The caller keeps the record until the project/document import is committed
 * or explicitly dismissed. A repeated Activity launch can therefore resume the
 * same idempotency key instead of creating a second project.
 */
internal class PendingIncomingShareStore(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, FILE_NAME))
    private val contentResolver = context.contentResolver

    data class Record(
        val shareId: String,
        val intent: Intent,
    )

    @Synchronized
    fun save(intent: Intent, shareId: String) {
        require(shareId.isNotBlank() && shareId.length <= MAX_SHARE_ID_CHARS)
        val action = intent.action
        require(action in SUPPORTED_ACTIONS) { "Unsupported incoming share action" }

        val uris = collectUris(intent)
        require(uris.isNotEmpty() && uris.size <= MAX_URI_COUNT) {
            "Incoming share must contain between 1 and $MAX_URI_COUNT URIs"
        }
        val json = JSONObject().apply {
            put("schemaVersion", SCHEMA_VERSION)
            put("shareId", shareId)
            put("action", action)
            put("mimeType", intent.type ?: JSONObject.NULL)
            put("data", intent.data?.toString() ?: JSONObject.NULL)
            put("flags", intent.flags and PERSISTED_GRANT_FLAGS)
            put("uris", JSONArray().apply { uris.forEach { put(it.toString()) } })
            put("savedAt", System.currentTimeMillis())
        }
        val bytes = json.toString().toByteArray(Charsets.UTF_8)
        require(bytes.size <= MAX_RECORD_BYTES) { "Incoming share record exceeds size limit" }

        var stream: java.io.FileOutputStream? = null
        try {
            stream = file.startWrite()
            stream.write(bytes)
            stream.fd.sync()
            file.finishWrite(stream)
        } catch (error: Exception) {
            stream?.let(file::failWrite)
            throw IOException("Could not persist incoming share handoff", error)
        }
    }

    @Synchronized
    fun load(): Record? {
        if (!file.baseFile.exists()) return null
        return try {
            val bytes = file.openRead().use { input ->
                val output = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    total += count
                    if (total > MAX_RECORD_BYTES) throw IOException("Incoming share record is oversized")
                    output.write(buffer, 0, count)
                }
                output.toByteArray()
            }
            val json = JSONObject(bytes.toString(Charsets.UTF_8))
            require(json.optInt("schemaVersion") == SCHEMA_VERSION)
            val shareId = json.getString("shareId").takeIf {
                it.isNotBlank() && it.length <= MAX_SHARE_ID_CHARS
            } ?: throw IOException("Incoming share id is invalid")
            val action = json.getString("action")
            require(action in SUPPORTED_ACTIONS)
            val urisJson = json.getJSONArray("uris")
            require(urisJson.length() in 1..MAX_URI_COUNT)
            val uris = (0 until urisJson.length()).map { index ->
                Uri.parse(urisJson.getString(index)).also { uri ->
                    require(uri.scheme == "content" || uri.scheme == "file")
                }
            }
            val mimeType = json.optString("mimeType").takeIf { it.isNotBlank() && it != "null" }
            val data = json.optString("data").takeIf { it.isNotBlank() && it != "null" }?.let(Uri::parse)
            val flags = json.optInt("flags") and PERSISTED_GRANT_FLAGS
            val restored = Intent(action).apply {
                if (mimeType != null) type = mimeType
                if (data != null) setDataAndType(data, mimeType)
                addFlags(flags)
                when (action) {
                    Intent.ACTION_SEND -> putExtra(Intent.EXTRA_STREAM, uris.first())
                    Intent.ACTION_SEND_MULTIPLE -> putParcelableArrayListExtra(
                        Intent.EXTRA_STREAM,
                        ArrayList(uris),
                    )
                }
                val first = ClipData.newUri(contentResolver, "Director X incoming share", uris.first())
                uris.drop(1).forEach { first.addItem(ClipData.Item(it)) }
                clipData = first
            }
            Record(shareId = shareId, intent = restored)
        } catch (error: Exception) {
            AppLog.w("PendingIncomingShareStore", "Discarding invalid persisted share handoff", error)
            delete()
            null
        }
    }

    @Synchronized
    fun delete() {
        file.delete()
    }

    private fun collectUris(intent: Intent): List<Uri> {
        val result = linkedSetOf<Uri>()
        intent.data?.let(result::add)
        when (val stream = intent.getParcelableExtra<android.os.Parcelable>(Intent.EXTRA_STREAM)) {
            is Uri -> result += stream
            is ArrayList<*> -> stream.filterIsInstance<Uri>().forEach(result::add)
        }
        intent.clipData?.let { clip ->
            for (index in 0 until clip.itemCount) {
                clip.getItemAt(index).uri?.let(result::add)
            }
        }
        return result.filter { it.scheme == "content" || it.scheme == "file" }
    }

    companion object {
        private const val FILE_NAME = "pending-incoming-share.json"
        private const val SCHEMA_VERSION = 1
        private const val MAX_RECORD_BYTES = 64 * 1024
        private const val MAX_URI_COUNT = 64
        private const val MAX_SHARE_ID_CHARS = 128
        private const val PERSISTED_GRANT_FLAGS =
            Intent.FLAG_GRANT_READ_URI_PERMISSION or
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION
        private val SUPPORTED_ACTIONS = setOf(
            Intent.ACTION_VIEW,
            Intent.ACTION_SEND,
            Intent.ACTION_SEND_MULTIPLE,
        )
    }
}
