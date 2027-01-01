package com.liquidsystem.xposed

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.ParcelFileDescriptor
import android.view.WindowManager
import androidx.annotation.RequiresApi

/** The lock screen picture the glass bends, plus the screen size it is stretched over. */
internal class Wallpaper(val bitmap: Bitmap?, val screenWidth: Int, val screenHeight: Int, val note: String)

/**
 * Reads the current wallpaper with System UI's own permissions. A live wallpaper has no picture
 * to read, so the glass then stays see-through instead of bending a wrong image.
 */
@RequiresApi(33)
internal fun loadWallpaper(context: Context): Wallpaper {
    val screen = context.getSystemService(WindowManager::class.java).maximumWindowMetrics.bounds
    val manager = WallpaperManager.getInstance(context)
    val note = StringBuilder()
    fun attempt(label: String, read: () -> Bitmap?): Bitmap? = runCatching(read)
        .onFailure { note.append(label).append(':').append(it.javaClass.simpleName).append(' ') }
        .onSuccess { note.append(label).append(if (it == null) ":empty " else ":ok ") }
        .getOrNull()

    val live = runCatching { manager.wallpaperInfo }.getOrNull()
    if (live != null) note.append("live=").append(live.packageName).append(' ')

    var bitmap = attempt("lockFile") { decode(manager.getWallpaperFile(WallpaperManager.FLAG_LOCK)) }
    if (bitmap == null && live == null) {
        bitmap = attempt("systemFile") { decode(manager.getWallpaperFile(WallpaperManager.FLAG_SYSTEM)) }
    }
    if (bitmap == null && Build.VERSION.SDK_INT >= 34) {
        bitmap = attempt("lockImage") { picture(manager.getDrawable(WallpaperManager.FLAG_LOCK)) }
    }
    // For a live wallpaper this would return the factory picture, which is not what is on screen.
    if (bitmap == null && live == null) bitmap = attempt("systemImage") { picture(manager.drawable) }
    return Wallpaper(bitmap, screen.width(), screen.height(), note.toString().trim())
}

private fun decode(file: ParcelFileDescriptor?): Bitmap? = file?.use { descriptor ->
    val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFileDescriptor(descriptor.fileDescriptor, null, size)
    val options = BitmapFactory.Options().apply {
        inSampleSize = 1
        while (size.outWidth / (inSampleSize * 2) >= 540) inSampleSize *= 2
    }
    android.system.Os.lseek(descriptor.fileDescriptor, 0, android.system.OsConstants.SEEK_SET)
    BitmapFactory.decodeFileDescriptor(descriptor.fileDescriptor, null, options)
}

private fun picture(drawable: Drawable?): Bitmap? {
    val source = (drawable as? BitmapDrawable)?.bitmap ?: return null
    if (source.width <= 1080) return source.copy(Bitmap.Config.ARGB_8888, false)
    return Bitmap.createScaledBitmap(source, 720, source.height * 720 / source.width, true)
}

/** Reports a new song from whichever media session is playing. */
internal class TrackWatcher(
    private val context: Context,
    private val handler: Handler,
    private val onNewTrack: (packageName: String, title: String) -> Unit
) {
    private val manager = context.getSystemService(MediaSessionManager::class.java)
    private val watched = HashMap<MediaSession.Token, Pair<MediaController, MediaController.Callback>>()
    private var last: String? = null
    private var running = false
    private val listener = MediaSessionManager.OnActiveSessionsChangedListener { runCatching { follow(it.orEmpty()) } }
    private val evaluate = Runnable { runCatching { check() } }

    fun start() {
        if (running) return
        // System UI holds the permission that lets this list every media session.
        manager.addOnActiveSessionsChangedListener(listener, null as ComponentName?, handler)
        running = true
        follow(manager.getActiveSessions(null))
    }

    fun stop() {
        if (!running) return
        running = false
        manager.removeOnActiveSessionsChangedListener(listener)
        handler.removeCallbacks(evaluate)
        watched.values.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        watched.clear()
        last = null
    }

    private fun follow(controllers: List<MediaController>) {
        val current = controllers.map { it.sessionToken }.toSet()
        watched.keys.filter { it !in current }.forEach { token ->
            watched.remove(token)?.let { (controller, callback) -> controller.unregisterCallback(callback) }
        }
        for (controller in controllers) {
            if (controller.sessionToken in watched) continue
            val callback = object : MediaController.Callback() {
                override fun onMetadataChanged(metadata: MediaMetadata?) = schedule()
                override fun onPlaybackStateChanged(state: PlaybackState?) = schedule()
            }
            controller.registerCallback(callback, handler)
            watched[controller.sessionToken] = controller to callback
        }
        schedule()
    }

    // Players update title, artwork and state one after another; wait for them to settle.
    private fun schedule() {
        handler.removeCallbacks(evaluate)
        handler.postDelayed(evaluate, 200)
    }

    private fun check() {
        val playing = manager.getActiveSessions(null)
            .firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: return
        val metadata = playing.metadata ?: return
        val title = (metadata.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?: metadata.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE))
            ?.takeIf { it.isNotBlank() } ?: return
        val key = "${playing.packageName}|$title"
        if (key == last) return
        val first = last == null
        last = key
        if (!first) onNewTrack(playing.packageName, title)
    }
}
