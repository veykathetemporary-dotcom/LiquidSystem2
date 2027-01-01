package com.liquidsystem

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.liquidsystem.nowbar.ClassNameScanner
import com.liquidsystem.nowbar.Limits
import com.liquidsystem.nowbar.NowBarConfig
import com.liquidsystem.nowbar.NowBarGeometry
import com.liquidsystem.nowbar.NowBarKeys
import com.liquidsystem.nowbar.NowBarPreviewView
import com.liquidsystem.nowbar.NowBarStore
import dev.chrisbanes.haze.HazeState
import java.io.File
import java.util.zip.ZipFile
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Muted = Color(0xFFA4AEC2)
private val Bright = Color(0xFFF5F8FF)
private val SECTIONS = listOf("System", "Glass", "Motion", "Size", "Position")

/** System UI → Now bar. The preview stays in view while the controls below it scroll. */
@Composable
internal fun NowBarScreen(
    hazeState: HazeState,
    settings: LiquidSettings,
    onBack: () -> Unit,
    onSliderLensPosition: (Offset) -> Unit,
    onSliderMotion: (Float, Float) -> Unit
) {
    val context = LocalContext.current
    val accent = LocalLiquidAccent.current
    val store = remember { NowBarStore(context) }
    var config by remember { mutableStateOf(store.load()) }
    var section by remember { mutableStateOf(SECTIONS.first()) }
    var publishProblem by remember { mutableStateOf(false) }
    val preview = remember { NowBarPreviewView(context) }
    // Keeps only the newest settings while a root command is still running.
    val outbox = remember { Channel<String>(Channel.CONFLATED) }

    LaunchedEffect(Unit) {
        for (encoded in outbox) {
            publishProblem = !withContext(Dispatchers.IO) { RootAccessBridge.publishNowBarConfig(encoded) }
            delay(60)
        }
    }

    fun update(next: NowBarConfig) {
        val clean = next.sanitized()
        if (clean == config) return
        val wasEnabled = config.enabled
        config = clean
        store.save(clean)
        if (clean.enabled || wasEnabled) outbox.trySend(clean.encode())
    }

    CompositionLocalProvider(LocalSettingsHaze provides hazeState) {
        Column(
            Modifier.fillMaxSize().statusBarsPadding().padding(start = 21.dp, end = 21.dp, top = 18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.055f))
                        .border(1.dp, Color.White.copy(.12f), RoundedCornerShape(14.dp)).clickable { onBack() },
                    contentAlignment = Alignment.Center
                ) { Text("‹", color = Bright, fontSize = 27.sp) }
                Spacer(Modifier.width(13.dp))
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("LIQUID SYSTEM", color = Bright, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp)
                    Text("SYSTEM UI  /  NOW BAR", color = Color(0xFF9BC9B7), fontSize = 9.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.5.sp)
                }
            }
            GlassCard(hazeState) {
                Text("LIVE PREVIEW", color = Muted, fontSize = 9.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(10.dp))
                AndroidView(
                    factory = { preview },
                    modifier = Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(20.dp)),
                    update = { it.apply(config) }
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidButton("Droplet", accent, Modifier.weight(1f)) { preview.playDroplet() }
                    LiquidButton("Expand", accent, Modifier.weight(1f)) { preview.toggleExpanded() }
                    LiquidButton("Next song", accent, Modifier.weight(1f)) { preview.nextTrack() }
                }
            }
            SettingChoice("", SECTIONS, section, accent) { section = it }
            key(section) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 36.dp),
                    verticalArrangement = Arrangement.spacedBy(17.dp)
                ) {
                    when (section) {
                        "System" -> SystemSection(hazeState, accent, config, publishProblem, ::update)
                        "Glass" -> MaterialSection(hazeState, accent, config, ::update)
                        "Motion" -> {
                            AnimationStyleCard(
                                hazeState, config.style, { update(config.copy(style = it)) },
                                config.durationMs, { update(config.copy(durationMs = it)) },
                                "Animation intensity", config.animationIntensity,
                                { update(config.copy(animationIntensity = it)) },
                                onSliderLensPosition, onSliderMotion
                            )
                            SettingsGroup(hazeState, "ANIMATIONS") {
                                SettingToggle("Droplet entrance", "A drop falls in and merges.", config.dropletEntrance, accent) { update(config.copy(dropletEntrance = it)) }
                                Spacer(Modifier.height(10.dp))
                                SettingToggle("Track transition", "Glass morphs into logo, then title.", config.trackTransition, accent) { update(config.copy(trackTransition = it)) }
                                Spacer(Modifier.height(10.dp))
                                SettingToggle("Fluid expand & collapse", "Size changes flow like liquid.", config.fluidResize, accent) { update(config.copy(fluidResize = it)) }
                            }
                        }
                        "Size" -> SizeSection(hazeState, accent, config, ::update)
                        else -> PositionSection(hazeState, accent, config, ::update)
                    }
                }
            }
        }
    }
}

@Composable
private fun DpSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    note: String = "",
    onValue: (Float) -> Unit
) {
    SettingSlider(title, "${value.roundToInt()} dp$note", value, range.start, range.endInclusive, accent) {
        onValue(it.roundToInt().toFloat())
    }
}

@Composable
private fun PercentSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValue: (Float) -> Unit
) {
    SettingSlider(title, "${(value * 100).roundToInt()}%", value, range.start, range.endInclusive, accent, onValue)
}

@Composable
private fun Note(text: String) = Text(text, color = Muted, fontSize = 10.sp, lineHeight = 15.sp)

@Composable
private fun MaterialSection(
    hazeState: HazeState,
    accent: Color,
    config: NowBarConfig,
    update: (NowBarConfig) -> Unit
) {
    SettingsGroup(hazeState, "PRESETS") {
        val active = NowBarConfig.PRESETS.firstOrNull { config.withPreset(it) == config } ?: ""
        SettingChoice("Material preset", NowBarConfig.PRESETS, active, accent) { update(config.withPreset(it)) }
    }
    SettingsGroup(hazeState, "LIQUID GLASS") {
        PercentSlider("Refraction intensity", config.refraction, Limits.refraction, accent) { update(config.copy(refraction = it)) }
        DpSlider("Fluid thickness", config.thickness, Limits.thickness, accent) { update(config.copy(thickness = it)) }
        PercentSlider("Surface gloss", config.gloss, Limits.unit, accent) { update(config.copy(gloss = it)) }
        PercentSlider("Liquid movement", config.liquidMovement, Limits.unit, accent) { update(config.copy(liquidMovement = it)) }
        PercentSlider("Droplet intensity", config.dropletIntensity, Limits.droplet, accent) { update(config.copy(dropletIntensity = it)) }
        PercentSlider("Fluid elasticity", config.elasticity, Limits.unit, accent) { update(config.copy(elasticity = it)) }
    }
}

@Composable
private fun SizeSection(
    hazeState: HazeState,
    accent: Color,
    config: NowBarConfig,
    update: (NowBarConfig) -> Unit
) {
    // Touching any size control switches custom size and position on.
    fun size(next: NowBarConfig) = update(next.copy(customGeometry = true))
    fun limited(chosen: Float, used: Float) = if (chosen != used) " · limited to ${used.roundToInt()}" else ""

    GeometrySwitch(hazeState, accent, config, update)
    SettingsGroup(hazeState, "COLLAPSED & EXPANDED SIZE") {
        DpSlider("Collapsed width", config.collapsedWidth, Limits.width, accent, limited(config.collapsedWidth, NowBarGeometry.targetWidth(config, false))) { size(config.copy(collapsedWidth = it)) }
        DpSlider("Collapsed height", config.collapsedHeight, Limits.height, accent, limited(config.collapsedHeight, NowBarGeometry.targetHeight(config, false))) { size(config.copy(collapsedHeight = it)) }
        DpSlider("Expanded width", config.expandedWidth, Limits.width, accent, limited(config.expandedWidth, NowBarGeometry.targetWidth(config, true))) { size(config.copy(expandedWidth = it)) }
        DpSlider("Expanded height", config.expandedHeight, Limits.height, accent, limited(config.expandedHeight, NowBarGeometry.targetHeight(config, true))) { size(config.copy(expandedHeight = it)) }
    }
    SettingsGroup(hazeState, "LIMITS") {
        DpSlider("Minimum width", config.minWidth, Limits.minWidth, accent) { size(config.copy(minWidth = it)) }
        DpSlider("Maximum width", config.maxWidth, Limits.maxWidth, accent) { size(config.copy(maxWidth = it)) }
        DpSlider("Minimum height", config.minHeight, Limits.minHeight, accent) { size(config.copy(minHeight = it)) }
        DpSlider("Maximum height", config.maxHeight, Limits.maxHeight, accent) { size(config.copy(maxHeight = it)) }
        Note("Limits hold during every animation, including stretch and wobble.")
    }
    ResetButton(accent, config, update)
}

@Composable
private fun PositionSection(
    hazeState: HazeState,
    accent: Color,
    config: NowBarConfig,
    update: (NowBarConfig) -> Unit
) {
    fun size(next: NowBarConfig) = update(next.copy(customGeometry = true))

    GeometrySwitch(hazeState, accent, config, update)
    SettingsGroup(hazeState, "POSITION") {
        DpSlider("Horizontal position", config.offsetX, Limits.offsetX, accent) { size(config.copy(offsetX = it)) }
        DpSlider("Vertical position", config.offsetY, Limits.offsetY, accent) { size(config.copy(offsetY = it)) }
        Note("Negative moves left or up. The preview shows movement at a smaller scale.")
    }
    SettingsGroup(hazeState, "SHAPE & SPACING") {
        DpSlider("Corner radius", config.cornerRadius, Limits.corner, accent) { size(config.copy(cornerRadius = it)) }
        DpSlider("Content padding", config.contentPadding, Limits.padding, accent) { size(config.copy(contentPadding = it)) }
        DpSlider("Maximum animation stretch", config.maxStretch, Limits.stretch, accent) { size(config.copy(maxStretch = it)) }
        DpSlider("Expanded spacing", config.expandedSpacing, Limits.spacing, accent) { size(config.copy(expandedSpacing = it)) }
    }
    ResetButton(accent, config, update)
}

@Composable
private fun GeometrySwitch(hazeState: HazeState, accent: Color, config: NowBarConfig, update: (NowBarConfig) -> Unit) {
    SettingsGroup(hazeState, "SIZE & POSITION") {
        SettingToggle("Use my size & position", "Off keeps Samsung's own layout.", config.customGeometry, accent) {
            update(config.copy(customGeometry = it))
        }
    }
}

@Composable
private fun ResetButton(accent: Color, config: NowBarConfig, update: (NowBarConfig) -> Unit) {
    LiquidButton("Reset size & position to default", accent) {
        update(config.withGeometryReset().copy(customGeometry = false))
    }
}

@Composable
private fun SystemSection(
    hazeState: HazeState,
    accent: Color,
    config: NowBarConfig,
    publishProblem: Boolean,
    update: (NowBarConfig) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var root by remember { mutableStateOf(RootVerificationResult(false, "Not checked yet")) }
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var hook by remember { mutableStateOf(readHookState(context)) }
    var scan by remember { mutableStateOf<List<String>?>(null) }
    val latestConfig by rememberUpdatedState(config)

    LaunchedEffect(Unit) {
        while (true) {
            hook = readHookState(context)
            delay(1500)
        }
    }

    fun rootTask(done: String, failed: String, task: () -> Boolean) {
        scope.launch {
            busy = true
            message = if (withContext(Dispatchers.IO) { task() }) done else failed
            busy = false
        }
    }

    SettingsGroup(hazeState, "SYSTEM INTEGRATION") {
        SettingToggle("Replace Samsung's Now Bar", "Needs root and LSPosed.", config.enabled, accent) { wanted ->
            if (!wanted) {
                update(config.copy(enabled = false))
            } else if (!busy) {
                scope.launch {
                    busy = true
                    message = "Checking root access…"
                    root = withContext(Dispatchers.IO) { RootAccessBridge.verifyAccess() }
                    if (root.granted && withContext(Dispatchers.IO) { RootAccessBridge.allowNowBarIntegration() }) {
                        update(latestConfig.copy(enabled = true))
                        message = "Turned on. Restart System UI once if nothing changes."
                    } else {
                        message = "Not turned on: verified root access is required."
                    }
                    busy = false
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingStatus("Root access", root.message, root.granted)
        SettingStatus("System UI hook", hook.summary, hook.active)
        if (publishProblem) SettingStatus("Last change", "Could not be sent to System UI. Check root access.", false)
        if (message.isNotEmpty()) Note(message)
        Spacer(Modifier.height(10.dp))
        LiquidButton("Restart System UI", accent, enabled = !busy) {
            rootTask("System UI is restarting.", "Restart failed: root access is required.") { RootAccessBridge.restartSystemUi() }
        }
        Spacer(Modifier.height(8.dp))
        LiquidButton("Restore Samsung's Now Bar", accent, enabled = !busy) {
            update(config.copy(enabled = false))
            rootTask("Samsung's Now Bar restored.", "Could not reach System UI. Disable the module in LSPosed instead.") {
                RootAccessBridge.restoreSamsungNowBar()
            }
        }
        Spacer(Modifier.height(10.dp))
        Note("In LSPosed, enable Liquid System with System UI and Always On Display in its scope. Emergency off switch, from any root terminal: settings put global ${NowBarKeys.OFF} 1")
    }
    SettingsGroup(hazeState, "COMPATIBILITY") {
        SettingInfo("Device", Build.MANUFACTURER + " " + Build.MODEL)
        SettingInfo("Android", Build.VERSION.RELEASE + " · " + Build.DISPLAY)
        Note("Samsung names its Now Bar parts differently between One UI versions. Scan this phone and copy the report if the glass does not appear.")
        Spacer(Modifier.height(10.dp))
        LiquidButton(if (busy) "Working…" else "Scan this phone's System UI", accent, enabled = !busy) {
            scope.launch {
                busy = true
                scan = withContext(Dispatchers.IO) { scanNowBarClasses(context) }
                busy = false
            }
        }
        scan?.let { names ->
            Spacer(Modifier.height(10.dp))
            SettingStatus("Scan result", if (names.isEmpty()) "No Now Bar classes found" else "${names.size} Now Bar classes found", names.isNotEmpty())
            names.take(12).forEach { Note(it.substringAfterLast('.')) }
        }
        Spacer(Modifier.height(10.dp))
        LiquidButton("Copy report", accent) {
            scope.launch {
                message = "Collecting the report…"
                if (withContext(Dispatchers.IO) { RootAccessBridge.askForLayouts() }) delay(1500)
                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                clipboard.setPrimaryClip(ClipData.newPlainText("Liquid Now Bar report", report(context, readHookState(context), scan)))
                message = "Report copied."
            }
        }
    }
}

private data class HookState(val active: Boolean, val summary: String, val raw: String, val seen: String)

private fun readHookState(context: Context): HookState {
    val resolver = context.contentResolver
    val raw = runCatching { Settings.Global.getString(resolver, NowBarKeys.STATUS) }.getOrNull().orEmpty()
    val seen = runCatching { Settings.Global.getString(resolver, NowBarKeys.SEEN) }.getOrNull().orEmpty()
    val parts = raw.split('|', limit = 3)
    val time = parts.getOrNull(0)?.toLongOrNull()
    val bootTime = System.currentTimeMillis() - SystemClock.elapsedRealtime()
    if (parts.size < 3 || time == null || time < bootTime) {
        return HookState(false, "Not loaded since the phone started", raw, seen)
    }
    val detail = parts[2]
    return when (parts[1]) {
        "active" -> HookState(true, "Active · $detail", raw, seen)
        "loaded" -> HookState(true, "Loaded · $detail", raw, seen)
        "off" -> HookState(false, "Off · $detail", raw, seen)
        else -> HookState(false, "Problem · $detail", raw, seen)
    }
}

/** Looks through the installed System UI (and Samsung's AOD app) for Now Bar class names. */
private fun scanNowBarClasses(context: Context): List<String> {
    val found = sortedSetOf<String>()
    for (packageName in listOf(NowBarKeys.SYSTEM_UI, "com.samsung.android.app.aodservice")) {
        val info = runCatching { context.packageManager.getApplicationInfo(packageName, 0) }.getOrNull() ?: continue
        val apks = listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty()
        for (apk in apks) {
            runCatching {
                ZipFile(apk).use { zip ->
                    zip.entries().asSequence()
                        .filter { it.name.endsWith(".dex") }
                        .forEach { entry -> zip.getInputStream(entry).use { found += ClassNameScanner.scan(it, "NowBar") } }
                }
            }
        }
        // Preinstalled apps often keep their code next to the APK instead of inside it.
        val oat = File(File(info.sourceDir).parentFile, "oat")
        oat.walkTopDown().filter { it.extension == "vdex" }.forEach { file ->
            runCatching { file.inputStream().use { found += ClassNameScanner.scan(it, "NowBar") } }
        }
    }
    return found.toList()
}

private fun report(context: Context, hook: HookState, scan: List<String>?): String = buildString {
    appendLine("Liquid Now Bar report")
    appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}")
    appendLine("Android: ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
    appendLine("Build: ${Build.DISPLAY}")
    appendLine("App: " + runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull())
    appendLine("Hook: ${hook.raw.ifEmpty { "no status" }}")
    appendLine("Views seen: ${hook.seen.ifEmpty { "none" }}")
    appendLine("Scan: " + when {
        scan == null -> "not run"
        scan.isEmpty() -> "nothing found"
        else -> scan.joinToString()
    })
    fun setting(key: String) =
        runCatching { Settings.Global.getString(context.contentResolver, key) }.getOrNull() ?: "none"
    appendLine("Layout:")
    appendLine(setting(NowBarKeys.LAYOUT))
    appendLine("Always On Display hook: " + setting(NowBarKeys.STATUS + NowBarKeys.AOD_SUFFIX))
    appendLine("Always On Display views seen: " + setting(NowBarKeys.SEEN + NowBarKeys.AOD_SUFFIX))
    appendLine("Always On Display layout:")
    appendLine(setting(NowBarKeys.LAYOUT + NowBarKeys.AOD_SUFFIX))
    appendLine("Status bar:")
    appendLine(setting(NowBarKeys.TOP))
}
