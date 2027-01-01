package com.liquidsystem.xposed

import android.app.WallpaperColors
import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.View
import android.view.ViewGroup
import androidx.annotation.RequiresApi
import com.liquidsystem.nowbar.Mark
import com.liquidsystem.nowbar.Marks
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.NowBarKeys
import com.liquidsystem.nowbar.Track
import java.lang.ref.WeakReference
import java.util.WeakHashMap
import java.util.concurrent.ConcurrentHashMap
import kotlin.concurrent.thread

/**
 * Runs inside System UI. It waits for Samsung's Now Bar views to appear and dresses the cards in
 * liquid glass while the user has that turned on.
 *
 * Safety: nothing is changed unless enabled; three internal errors or a System UI crash loop
 * switch it off; and the [NowBarKeys.OFF] setting turns it off from outside.
 */
@RequiresApi(33)
internal class NowBarController(
    /** Empty in System UI. Other processes report under their own keys so they do not overwrite it. */
    private val suffix: String = "",
    private val log: (priority: Int, message: String, error: Throwable?) -> Unit
) {
    private val main = Handler(Looper.getMainLooper())
    private var context: Context? = null
    private var config = NowBarConfig()
    private var switchedOff = false
    private var errors = 0
    private var pausedForCrashes = false
    private var startChecked = false

    private val classNames = ConcurrentHashMap<Class<*>, String>()
    private val cards = WeakHashMap<ViewGroup, String>()
    private val skins = WeakHashMap<ViewGroup, NowBarSkin>()
    private val listened = WeakHashMap<View, Boolean>()
    private val gradients = WeakHashMap<View, String>()
    private val gradientAlpha = WeakHashMap<View, Float>()
    private val seen = sortedSetOf<String>()
    private val stacks = WeakHashMap<View, Boolean>()
    private var lastError = "none"
    // A report only: a failure here must never count towards switching the glass off.
    private val snapshot = Runnable { runCatching { writeSnapshot() } }

    private var wallpaper: Wallpaper? = null
    private var tracks: TrackWatcher? = null
    private val logos = HashMap<String, Mark>()

    private val active get() = config.enabled && !switchedOff && !pausedForCrashes && errors < 3
    private var statusBar: WeakReference<View>? = null
    private val barNames = HashMap<Int, Boolean>()

    fun onViewAttached(view: View) {
        if (Looper.myLooper() != Looper.getMainLooper()) return
        if (context == null) guard { start(view.context) }
        val name = classNames.getOrPut(view.javaClass) { nowBarName(view.javaClass) }
        if (name.isEmpty()) {
            if (suffix.isEmpty()) guardReport { noteStatusBar(view) }
            return
        }
        guard { onNowBarView(view, name) }
    }

    /** The first class in the view's family whose name mentions NowBar, or "" for none. */
    private fun nowBarName(type: Class<*>): String {
        var current: Class<*>? = type
        while (current != null && !current.name.startsWith("android.")) {
            if (current.name.contains("NowBar")) return current.name.substringAfterLast('.')
            current = current.superclass
        }
        return ""
    }

    /** Remembers the status bar so its layout can be reported. It is never changed. */
    private fun noteStatusBar(view: View) {
        if (view.id == View.NO_ID) return
        val isBar = barNames.getOrPut(view.id) {
            runCatching { view.resources.getResourceEntryName(view.id) }.getOrNull() == "status_bar"
        }
        if (isBar) statusBar = WeakReference(view)
    }

    private fun writeStatusBar() {
        val bar = statusBar?.get()?.takeIf { it.isAttachedToWindow } ?: return
        put(NowBarKeys.TOP + suffix, describeLayout(listOf(bar), 12000, 14))
    }

    /** For reports only: a failure here must never count towards switching the glass off. */
    private fun guardReport(block: () -> Unit) {
        runCatching(block).onFailure { log(Log.WARN, "Could not report", it) }
    }

    private fun start(anyContext: Context) {
        val app = anyContext.applicationContext ?: anyContext
        context = app
        val observer = object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) = guard { reload() }
        }
        val resolver = app.contentResolver
        resolver.registerContentObserver(Settings.Global.getUriFor(NowBarKeys.CONFIG), false, observer)
        resolver.registerContentObserver(Settings.Global.getUriFor(NowBarKeys.OFF), false, observer)
        resolver.registerContentObserver(Settings.Global.getUriFor(NowBarKeys.ASK), false, object : ContentObserver(main) {
            override fun onChange(selfChange: Boolean) = guardReport {
                writeStatusBar()
                writeSnapshot()
            }
        })
        app.registerReceiver(object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = guard {
                skins.values.toList().forEach { it.playEntrance() }
                // Right after a restart the wallpaper may not be readable yet, so try again.
                if (active && wallpaper?.bitmap == null) refreshWallpaper()
                scheduleSnapshot()
            }
        }, IntentFilter(Intent.ACTION_SCREEN_ON).apply { addAction(Intent.ACTION_USER_PRESENT) })
        WallpaperManager.getInstance(app).addOnColorsChangedListener(
            { _: WallpaperColors?, _: Int -> if (active) refreshWallpaper() },
            main
        )
        reload()
    }

    private fun onNowBarView(view: View, name: String) {
        if (seen.add(name)) put(NowBarKeys.SEEN + suffix, seen.joinToString(","))
        if (name.contains("CardStack")) stacks[view] = true
        scheduleSnapshot()
        when {
            name.contains("Gradient") -> gradients[view] = name
            view is ViewGroup && name.contains("Card") && !name.contains("Stack") -> {
                cards[view] = name
                if (listened.put(view, true) == null) {
                    view.addOnAttachStateChangeListener(object : View.OnAttachStateChangeListener {
                        override fun onViewAttachedToWindow(v: View) = Unit
                        override fun onViewDetachedFromWindow(v: View) = guard {
                            skins.remove(view)?.restore()
                            main.post { guard { report() } }
                        }
                    })
                }
                // Change it after the current attach pass, not in the middle of it.
                view.post { guard { dress(view) } }
            }
        }
        report()
    }

    /** Waits until Samsung has finished laying the views out. */
    private fun scheduleSnapshot() {
        main.removeCallbacks(snapshot)
        main.postDelayed(snapshot, 2000)
    }

    private fun writeSnapshot() {
        // The holder of the card stack shows every card, including any with an unexpected name.
        val containers = (stacks.keys.toList().ifEmpty { cards.keys.toList() })
            // A hidden bar would only overwrite the useful picture taken while it was showing.
            .filter { view -> view.isAttachedToWindow && generateSequence(view) { it.parent as? View }.none { it.alpha == 0f } }
            .map { it.parent as? View ?: it }
            .distinct()
        if (containers.isEmpty()) return
        val screen = wallpaper?.let { found ->
            (found.bitmap?.let { "${it.width}x${it.height}" } ?: "none") + " [${found.note}]"
        } ?: "not read yet"
        val header = "wallpaper=$screen errors=$errors last=$lastError\n" +
            skins.values.joinToString("") { it.describe() + "\n" }
        put(NowBarKeys.LAYOUT + suffix, header.take(1500) + describeLayout(containers, 6000))
    }

    private fun dress(card: ViewGroup) {
        if (!active || !card.isAttachedToWindow || skins.containsKey(card)) return
        if (!startChecked && !passesCrashLoopCheck()) return
        val skin = NowBarSkin(card, cards[card] ?: return, config, { wallpaper }, ::suppressGradients, { guard(it) }, { main.post { guard { report() } } })
        skins[card] = skin
        skin.attach()
        report()
    }

    private fun reload() {
        val app = context ?: return
        config = NowBarConfig.decode(Settings.Global.getString(app.contentResolver, NowBarKeys.CONFIG))
        val off = Settings.Global.getString(app.contentResolver, NowBarKeys.OFF)
        switchedOff = !off.isNullOrEmpty() && off != "0"
        if (active) {
            if (wallpaper == null) refreshWallpaper()
            if (tracks == null) {
                // Song changes are an extra: if they cannot be watched, the glass still works.
                val watcher = TrackWatcher(app, main) { packageName, title -> guard { onTrack(packageName, title) } }
                runCatching { watcher.start() }
                    .onSuccess { tracks = watcher }
                    .onFailure { log(Log.WARN, "Cannot watch media sessions", it) }
            }
            cards.keys.toList().forEach { card -> skins[card]?.update(config) ?: dress(card) }
        } else {
            removeAll()
        }
        report()
    }

    private fun removeAll() {
        skins.values.toList().forEach { runCatching { it.restore() } }
        skins.clear()
        gradientAlpha.forEach { (view, alpha) -> view.alpha = alpha }
        gradientAlpha.clear()
        runCatching { tracks?.stop() }
        tracks = null
    }

    /** Samsung's colour wash would sit on top of the glass. */
    private fun suppressGradients() {
        for (view in gradients.keys) {
            if (view.alpha == 0f) continue
            gradientAlpha[view] = view.alpha
            view.alpha = 0f
        }
    }

    private fun refreshWallpaper() {
        val app = context ?: return
        thread(name = "liquid-wallpaper") {
            val loaded = runCatching { loadWallpaper(app) }.getOrNull() ?: return@thread
            main.post {
                wallpaper = loaded
                skins.keys.forEach { it.invalidate() }
            }
        }
    }

    private fun onTrack(packageName: String, title: String) {
        val app = context ?: return
        if (!active || !config.trackTransition || skins.isEmpty()) return
        val logo = logos.getOrPut(packageName) {
            runCatching { Marks.logo(app.packageManager.getApplicationIcon(packageName)) }
                .getOrElse { Marks.title("♪") }
        }
        val track = Track("$packageName|$title", logo, Marks.title(title))
        val media = skins.values.filter { it.name.contains("Media") }
        media.ifEmpty { skins.values.filter { it.hasText(title) } }.forEach { it.showTrack(track) }
    }

    /**
     * Four System UI starts with the glass on within fifteen minutes looks like a crash loop, so
     * the integration turns itself off until the user turns it on again.
     */
    private fun passesCrashLoopCheck(): Boolean {
        startChecked = true
        val app = context ?: return false
        val now = System.currentTimeMillis()
        val recent = Settings.Global.getString(app.contentResolver, NowBarKeys.STARTS + suffix).orEmpty()
            .split(',').mapNotNull { it.toLongOrNull() }.filter { now - it in 0..900_000 } + now
        // A process that cannot count its own starts cannot spot a crash loop, so it is left alone.
        if (!put(NowBarKeys.STARTS + suffix, recent.joinToString(","))) {
            pausedForCrashes = true
            return false
        }
        if (recent.size >= 4) {
            // Only System UI switches everything off. Android may restart other processes for
            // ordinary reasons, so those only stop themselves.
            if (suffix.isEmpty()) {
                switchedOff = true
                put(NowBarKeys.OFF, "crash-loop")
            } else {
                pausedForCrashes = true
            }
            report()
            return false
        }
        // Only ten crash-free minutes clear the count, so a slow loop is caught as well.
        main.postDelayed({ put(NowBarKeys.STARTS + suffix, "") }, 600_000)
        return true
    }

    private fun report() {
        val (state, detail) = when {
            errors >= 3 -> "error" to "Turned itself off after repeated errors"
            switchedOff -> "off" to "Emergency off switch is set"
            pausedForCrashes -> "off" to "Paused here after repeated restarts"
            !config.enabled -> "off" to "Turned off in the app"
            skins.isNotEmpty() -> "active" to skins.values.map { it.name }.distinct().joinToString() +
                if (skins.values.any { it.geometryBlocked }) " (size controls paused: Samsung keeps resizing the card)" else ""
            else -> "loaded" to "No Now Bar card seen yet"
        }
        val line = "$state|$detail"
        if (line == lastReport) return
        lastReport = line
        put(NowBarKeys.STATUS + suffix, "${System.currentTimeMillis()}|$line")
    }

    private var lastReport = ""

    private fun put(key: String, value: String): Boolean {
        val app = context ?: return false
        return runCatching { Settings.Global.putString(app.contentResolver, key, value) }
            .onFailure { log(Log.WARN, "Could not write $key", it) }
            .getOrDefault(false)
    }

    fun guard(block: () -> Unit) {
        try {
            block()
        } catch (error: Throwable) {
            errors++
            lastError = "${error.javaClass.simpleName}: ${error.message?.take(160)} at " +
                error.stackTrace.firstOrNull { it.className.startsWith("com.liquidsystem") }
            log(Log.ERROR, "Now Bar integration error $errors", error)
            if (errors == 3) {
                main.post {
                    runCatching { removeAll() }
                    runCatching { report() }
                }
            }
        }
    }
}
