package com.liquidsystem

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Saves pictures where the build script can collect them. */
object Shots {
    fun save(name: String, bitmap: Bitmap, width: Int = 540) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.filesDir, "shots").apply { mkdirs() }
        val small = Bitmap.createScaledBitmap(bitmap, width, bitmap.height * width / bitmap.width, true)
        File(folder, "$name.png").outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    fun screen(name: String) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()?.let { save(name, it) }
    }
}
