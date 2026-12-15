package com.directorx.editor

import android.content.Intent
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith

@RunWith(RobolectricTestRunner::class)
class PendingIncomingShareStoreTest {
    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()

    @Test
    fun multipleShareRestoresUrisFlagsMimeAndStableId() {
        val store = PendingIncomingShareStore(context)
        val uris = arrayListOf(
            Uri.parse("content://provider.example/media/one"),
            Uri.parse("content://provider.example/media/two"),
        )
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "video/mp4"
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            clipData = android.content.ClipData.newUri(context.contentResolver, "share", uris.first()).apply {
                addItem(android.content.ClipData.Item(uris.last()))
            }
        }

        store.save(intent, "stable-share-id")
        // A fresh store instance simulates Activity/process reconstruction.\n        val restored = PendingIncomingShareStore(context).load()

        assertNotNull(restored)
        assertEquals("stable-share-id", restored!!.shareId)
        assertEquals(Intent.ACTION_SEND_MULTIPLE, restored.intent.action)
        assertEquals("video/mp4", restored.intent.type)
        assertEquals(
            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION,
            restored.intent.flags and (
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            ),
        )
        val streams = restored.intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)
        assertEquals(uris, streams)
        assertEquals(2, restored.intent.clipData?.itemCount)
        store.delete()
        assertNull(store.load())
    }

    @Test
    fun unsupportedIntentAndEmptyShareAreRejected() {
        val store = PendingIncomingShareStore(context)
        try {
            store.save(Intent(Intent.ACTION_MAIN), "invalid")
            throw AssertionError("unsupported action must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected fail-closed validation.
        }
        try {
            store.save(Intent(Intent.ACTION_SEND).setType("video/mp4"), "empty")
            throw AssertionError("empty share must be rejected")
        } catch (_: IllegalArgumentException) {
            // Expected fail-closed validation.
        }
        assertNull(store.load())
    }
}
