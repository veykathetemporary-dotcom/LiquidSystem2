package com.liquidsystem

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Divider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private enum class FoundationPage { HOME, FEATURES, SETTINGS }

@Composable
internal fun BasicLiquidDashboard() {
    val context = LocalContext.current
    var page by remember { mutableStateOf(FoundationPage.HOME) }
    var settings by remember { mutableStateOf(loadLiquidSettings(context)) }
    var moduleEnabled by remember {
        mutableStateOf(context.getSharedPreferences("liquid_runtime", 0).getBoolean("module_enabled", true))
    }

    BackHandler(enabled = page != FoundationPage.HOME) { page = FoundationPage.HOME }

    MaterialTheme(colorScheme = darkColorScheme(
        primary = Color(0xFFB7C9E8),
        secondary = Color(0xFF9FB5D5),
        background = Color(0xFF101216),
        surface = Color(0xFF1A1D23)
    )) {
        Column(
            modifier = Modifier.fillMaxSize().background(Color(0xFF101216))
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("LIQUID SYSTEM", fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                    Text("FOUNDATION BUILD", color = Color(0xFF9AA3B2), fontSize = 10.sp, letterSpacing = 1.2.sp)
                }
                Text("v1.0.1", color = Color(0xFF9AA3B2), fontSize = 11.sp)
            }
            Divider(color = Color(0xFF30343C))
            when (page) {
                FoundationPage.HOME -> {
                    Text("Dashboard", fontSize = 29.sp, fontWeight = FontWeight.SemiBold)
                    Text("A simple control centre while the underlying features are developed.", color = Color(0xFFABB2BF), fontSize = 13.sp)
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D23))) {
                        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                    Text("Module preference", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                                    Text("Saved locally on this device", color = Color(0xFF9AA3B2), fontSize = 11.sp)
                                }
                                Switch(checked = moduleEnabled, onCheckedChange = {
                                    moduleEnabled = it
                                    context.getSharedPreferences("liquid_runtime", 0).edit().putBoolean("module_enabled", it).apply()
                                })
                            }
                            Text("This switch stores the app preference. It does not yet enable or disable system hooks.", color = Color(0xFF9AA3B2), fontSize = 11.sp)
                        }
                    }
                    SectionCard(title = "System UI", subtitle = "Now bar, notifications and system surfaces", action = "Open feature overview") {
                        page = FoundationPage.FEATURES
                    }
                    SectionCard(title = "Settings", subtitle = "Display, motion and liquid effect preferences", action = "Open settings") {
                        page = FoundationPage.SETTINGS
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D23))) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text("Development status", fontWeight = FontWeight.Medium)
                            Text("Foundation UI", color = Color(0xFFB7C9E8), fontSize = 12.sp)
                            Text("The interface is intentionally plain. Feature controls will be connected only when their underlying system implementation is ready.", color = Color(0xFF9AA3B2), fontSize = 11.sp)
                        }
                    }
                }
                FoundationPage.FEATURES -> {
                    PageHeading("System UI", "Feature areas and their current implementation status.") { page = FoundationPage.HOME }
                    StatusCard("Now bar", "Not implemented yet")
                    StatusCard("Notifications", "Not implemented yet")
                    StatusCard("Screenshots", "Not implemented yet")
                    StatusCard("Screen recording", "Not implemented yet")
                }
                FoundationPage.SETTINGS -> {
                    PageHeading("Settings", "These preferences are saved on this device.") { page = FoundationPage.HOME }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D23))) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Appearance", fontWeight = FontWeight.SemiBold)
                            ValueSlider("Wallpaper blur", settings.wallpaperBlur, 0f, 20f) { settings = settings.copy(wallpaperBlur = it); saveLiquidSettings(context, settings) }
                            ValueSlider("Background dim", settings.backgroundDim, 0f, .65f) { settings = settings.copy(backgroundDim = it); saveLiquidSettings(context, settings) }
                            ValueSlider("Glass transparency", settings.glassTransparency, .025f, .18f) { settings = settings.copy(glassTransparency = it); saveLiquidSettings(context, settings) }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D23))) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Motion", fontWeight = FontWeight.SemiBold)
                            ValueSlider("Animation speed", settings.animationSpeed, .5f, 1.5f) { settings = settings.copy(animationSpeed = it); saveLiquidSettings(context, settings) }
                            ValueSlider("Motion intensity", settings.motionIntensity, 0f, 1f) { settings = settings.copy(motionIntensity = it); saveLiquidSettings(context, settings) }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Reduce motion", modifier = Modifier.weight(1f))
                                Switch(checked = settings.reduceMotion, onCheckedChange = { settings = settings.copy(reduceMotion = it); saveLiquidSettings(context, settings) })
                            }
                        }
                    }
                    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D23))) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Liquid effects", fontWeight = FontWeight.SemiBold)
                            ValueSlider("Blur", settings.glassBlur, 4f, 42f) { settings = settings.copy(glassBlur = it); saveLiquidSettings(context, settings) }
                            ValueSlider("Refraction", settings.refraction, 0f, 1.8f) { settings = settings.copy(refraction = it); saveLiquidSettings(context, settings) }
                            ValueSlider("Distortion", settings.distortion, 0f, 1.8f) { settings = settings.copy(distortion = it); saveLiquidSettings(context, settings) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, action: String, onClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D23))
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = Color(0xFF9AA3B2), fontSize = 12.sp)
            Text(action, color = Color(0xFFB7C9E8), fontSize = 11.sp)
        }
    }
}

@Composable
private fun StatusCard(title: String, status: String) {
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF1A1D23))) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, fontWeight = FontWeight.Medium)
            Text(status, color = Color(0xFF9AA3B2), fontSize = 12.sp)
        }
    }
}

@Composable
private fun PageHeading(title: String, subtitle: String, onBack: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(onClick = onBack) { Text("Back") }
        Text(title, fontSize = 27.sp, fontWeight = FontWeight.SemiBold)
        Text(subtitle, color = Color(0xFFABB2BF), fontSize = 13.sp)
    }
}

@Composable
private fun ValueSlider(title: String, value: Float, minimum: Float, maximum: Float, onChange: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, modifier = Modifier.weight(1f), fontSize = 13.sp)
            Text(String.format("%.2f", value), color = Color(0xFFB7C9E8), fontSize = 11.sp)
        }
        Slider(value = value.coerceIn(minimum, maximum), onValueChange = onChange, valueRange = minimum..maximum)
    }
}
