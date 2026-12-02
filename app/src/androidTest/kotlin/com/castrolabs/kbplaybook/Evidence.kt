package com.castrolabs.kbplaybook

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.services.storage.TestStorage

/** Guarda evidencia de las pruebas; AGP la copia a build/outputs/connected_android_test_additional_output. */
object Evidence {
    private val storage by lazy { TestStorage() }

    fun text(name: String, content: String) {
        android.util.Log.i("KbEvidence", "$name:\n$content")
        storage.openOutputFile(name).use { it.write(content.toByteArray()) }
    }

    fun screenshot(name: String) {
        val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot() ?: return
        storage.openOutputFile("$name.png").use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
