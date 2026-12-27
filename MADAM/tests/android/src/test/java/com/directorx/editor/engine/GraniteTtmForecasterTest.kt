package com.directorx.editor.engine

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import java.io.File

@RunWith(RobolectricTestRunner::class)
class GraniteTtmForecasterTest {
    private lateinit var modelDirectory: File
    private lateinit var forecaster: GraniteTtmForecaster

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        modelDirectory = File(context.filesDir, "models/madam/granite")
        modelDirectory.deleteRecursively()
        forecaster = GraniteTtmForecaster(context)
    }

    @After
    fun tearDown() {
        forecaster.close()
        modelDirectory.deleteRecursively()
    }

    @Test
    fun missingModelRemainsUnavailableWithoutBlockingMemoryManagement() = runBlocking {
        assertFalse(forecaster.isInstalled())
        assertNull(forecaster.forecast(JSONArray()))
    }
}
