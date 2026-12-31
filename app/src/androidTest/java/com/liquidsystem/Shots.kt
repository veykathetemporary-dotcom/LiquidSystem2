package com.liquidsystem

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File

/** Saves pictures where the build script can collect them. */
object Shots {
    /** Opens the app without waiting for it to go still, which its moving glass never does. */
    fun openApp(): Activity {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val monitor = instrumentation.addMonitor(MainActivity::class.java.name, null, false)
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        val activity = checkNotNull(monitor.waitForActivityWithTimeout(30_000)) { "the app did not open" }
        instrumentation.removeMonitor(monitor)
        Thread.sleep(2000)
        return activity
    }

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
