package com.liquidsystem

import android.os.Bundle
import android.os.Build
import android.graphics.RuntimeShader
import android.graphics.RenderEffect as AndroidRenderEffect
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.RepeatMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import dev.chrisbanes.haze.hazeSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlin.math.max
import kotlin.math.abs

private val Void = Color(0xFF080A10)
private val DeepGlass = Color(0xFF111827)
private val LiquidBlue = Color(0xFF2369D8)
private val IrisViolet = Color(0xFF8065E8)
private val GlassHighlight = Color(0xFFD8E9FF)
private val MutedText = Color(0xFFA4AEC2)
private val SoftWhite = Color(0xFFF5F8FF)

private const val LIQUID_DISTORTION_SHADER = """
    uniform shader content;
    uniform float2 switchCenter;
    uniform float2 sliderCenter;
    uniform float time;
    uniform float strength;
    uniform float radius;
    uniform float sliderVelocity;
    uniform float wrinkleAmount;

    float2 refractPoint(float2 point, float2 center, float sliderLens) {
        float2 delta = point - center;
        float distanceFromCenter = length(delta);
        if (distanceFromCenter >= radius || distanceFromCenter < 0.001) {
            return point;
        }
        float edge = 1.0 - distanceFromCenter / radius;
        float lens = edge * edge * smoothstep(0.0, 0.18, edge);
        float ripple = sin(distanceFromCenter * 0.055 - time * 2.2) * 0.16;
        float wrinkleWave = sin(distanceFromCenter * 0.72 - time * 5.0 + sliderVelocity * 1.8);
        float wrinkles = wrinkleWave * wrinkleAmount * lens * smoothstep(0.0, 0.24, edge) * sliderLens;
        float directional = sliderVelocity * lens * 2.4 * sliderLens;
        float amount = strength * lens * (1.0 + ripple) + wrinkles;
        float2 normal = delta / distanceFromCenter;
        return point + normal * amount + float2(directional, 0.0);
    }

    half4 main(float2 coord) {
        float2 samplePoint = refractPoint(coord, switchCenter, 0.0);
        samplePoint = refractPoint(samplePoint, sliderCenter, 1.0);
        return content.eval(samplePoint);
    }
"""

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Ask Android for the display's 120 Hz mode when it is available.
        window.attributes = window.attributes.apply {
            preferredRefreshRate = 120f
        }
        setContent { LiquidPlayground() }
    }
}

@Composable
private fun LiquidPlayground() {
    var masterEnabled by remember { mutableStateOf(true) }
    var glassEnabled by remember { mutableStateOf(true) }
    var motionEnabled by remember { mutableStateOf(true) }
    var winterEnabled by remember { mutableStateOf(true) }
    var intensity by remember { mutableFloatStateOf(0.72f) }
    var selectedSystemUiTab by remember { mutableStateOf<String?>(null) }
    val dashboardScrollState = rememberScrollState()
    val systemUiScrollState = rememberScrollState()
    BackHandler(enabled = selectedSystemUiTab != null) {
        selectedSystemUiTab = if (selectedSystemUiTab == "overview") null else "overview"
    }
    val hazeState = remember { HazeState() }
    var switchLensCenter by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    var sliderLensCenter by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    var sliderVelocity by remember { mutableFloatStateOf(0f) }
    var sliderWrinkle by remember { mutableFloatStateOf(0f) }
    val distortionShader = remember { if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LIQUID_DISTORTION_SHADER) else null }
    val distortionEffect = remember(distortionShader) { distortionShader?.let { AndroidRenderEffect.createRuntimeShaderEffect(it, "content").asComposeRenderEffect() } }
    val clock = rememberInfiniteTransition(label = "glass refraction")
    val time by clock.animateFloat(0f, 6.28318f, infiniteRepeatable(tween(4200), repeatMode = RepeatMode.Restart), label = "refractive phase")
    SideEffect {
        distortionShader?.setFloatUniform("switchCenter", switchLensCenter.x, switchLensCenter.y)
        distortionShader?.setFloatUniform("sliderCenter", sliderLensCenter.x, sliderLensCenter.y)
        distortionShader?.setFloatUniform("time", time)
        distortionShader?.setFloatUniform("strength", 17f)
        distortionShader?.setFloatUniform("radius", 104f)
        distortionShader?.setFloatUniform("sliderVelocity", sliderVelocity)
        distortionShader?.setFloatUniform("wrinkleAmount", sliderWrinkle * 4.5f)
    }
    MaterialTheme {
        Box(Modifier.fillMaxSize().background(Void)) {
            ChristmasBackdrop(
                modifier = Modifier.fillMaxSize()
                    .hazeSource(hazeState)
                    .graphicsLayer { distortionEffect?.let { renderEffect = it } }
            )
            AnimatedContent(
                targetState = selectedSystemUiTab,
                transitionSpec = {
                    val goingDeeper = liquidScreenDepth(targetState) > liquidScreenDepth(initialState)
                    if (goingDeeper) {
                        (slideInHorizontally(tween(320)) { it / 5 } +
                            fadeIn(tween(240))) togetherWith
                            (slideOutHorizontally(tween(240)) { -it / 9 } +
                                fadeOut(tween(200)))
                    } else {
                        (slideInHorizontally(tween(300)) { -it / 7 } +
                            fadeIn(tween(230))) togetherWith
                            (slideOutHorizontally(tween(240)) { it / 6 } +
                                fadeOut(tween(190)))
                    }
                },
                label = "Liquid feature navigation"
            ) { destination ->
            if (destination == null) {
            Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(dashboardScrollState).padding(start = 21.dp, end = 21.dp, top = 18.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(19.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(45.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(Color(0xFF234C50), Color(0xFF17243A)))).border(1.dp, Color(0xFFB9E6D8).copy(.22f), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Bolt, null, tint = Color(0xFFD8F6E9), modifier = Modifier.size(23.dp)) }
                    Spacer(Modifier.width(12.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text("LIQUID SYSTEM", color = SoftWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp); Text("WINTER MODULE", color = Color(0xFF9BC9B7), fontSize = 9.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.8.sp) }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.size(40.dp).clip(CircleShape).background(Color.White.copy(.055f)).border(1.dp, Color.White.copy(.11f), CircleShape), contentAlignment = Alignment.Center) { Icon(Icons.Default.Tune, null, tint = MutedText, modifier = Modifier.size(19.dp)) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("A little more", color = MutedText, fontSize = 13.sp, letterSpacing = .4.sp)
                    Text("magic in every", color = SoftWhite, fontSize = 31.sp, lineHeight = 35.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.8).sp)
                    Row(verticalAlignment = Alignment.CenterVertically) { Text("moment.", color = SoftWhite, fontSize = 31.sp, lineHeight = 35.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.8).sp); Spacer(Modifier.width(9.dp)); Text("✳", color = Color(0xFFD6BD88), fontSize = 21.sp) }
                    Text("Your interface, tuned for a quieter kind of winter.", color = MutedText, fontSize = 13.sp, lineHeight = 19.sp)
                }
                GlassCard(hazeState) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) { Box(Modifier.size(6.dp).background(Color(0xFF9AD8B5), CircleShape)); Text("MODULE INTERFACE", color = Color(0xFFB9D8C9), fontSize = 9.sp, letterSpacing = 1.6.sp, fontWeight = FontWeight.SemiBold) }
                            Text("Liquid engine", color = SoftWhite, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
                            Text("Glass, motion and atmosphere.", color = MutedText, fontSize = 12.sp)
                        }
                        GlassSwitch(checked = masterEnabled, hazeState = hazeState, onLensPosition = { switchLensCenter = it }, onCheckedChange = { masterEnabled = it; glassEnabled = it; motionEnabled = it; winterEnabled = it })
                    }
                    Spacer(Modifier.height(17.dp))
                    Box(Modifier.fillMaxWidth().height(128.dp).clip(RoundedCornerShape(19.dp)).background(Brush.linearGradient(listOf(Color(0xFF173A3A).copy(.78f), Color(0xFF18243A).copy(.78f), Color(0xFF25213A).copy(.70f)))).border(1.dp, Color.White.copy(.10f), RoundedCornerShape(19.dp))) {
                        Box(Modifier.align(Alignment.Center).size(105.dp).background(Brush.radialGradient(listOf(Color(0xFFB8E8D6).copy(.30f), Color(0xFF6D9DCB).copy(.17f), Color.Transparent)), CircleShape))
                        Box(Modifier.align(Alignment.Center).size(68.dp).background(Brush.radialGradient(listOf(Color(0xFFE2F8EE).copy(.25f), Color(0xFF7FAED6).copy(.13f), Color(0xFF25334B).copy(.12f))), CircleShape).border(1.dp, Color(0xFFD8F5E9).copy(.27f), CircleShape))
                        Text("✳", modifier = Modifier.align(Alignment.Center), color = Color(0xFFE7F4E9).copy(.88f), fontSize = 26.sp)
                        Text("LIVE VISUAL PREVIEW", modifier = Modifier.align(Alignment.BottomStart).padding(13.dp), color = Color(0xFFB7CDBF), fontSize = 8.sp, letterSpacing = 1.5.sp)
                        Text("01  /  03", modifier = Modifier.align(Alignment.BottomEnd).padding(13.dp), color = MutedText, fontSize = 9.sp, letterSpacing = 1.sp)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text("System integration", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.Medium); Text("Root connection · interface preview", color = MutedText, fontSize = 10.sp) }
                        Box(Modifier.clip(RoundedCornerShape(30.dp)).background(Color(0xFFD6BD88).copy(.12f)).border(1.dp, Color(0xFFD6BD88).copy(.25f), RoundedCornerShape(30.dp)).padding(horizontal = 10.dp, vertical = 6.dp)) { Text("PREVIEW", color = Color(0xFFE5D1A8), fontSize = 8.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) { Text("MODULE CONTROLS", color = SoftWhite, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.7.sp); Spacer(Modifier.weight(1f)); Text("03 COMPONENTS", color = MutedText, fontSize = 9.sp, letterSpacing = 1.sp) }
                GlassCard(hazeState) {
                    DashboardModuleRow(hazeState, "Glass surfaces", "Depth, blur and refraction", "◈", glassEnabled) { glassEnabled = it; masterEnabled = glassEnabled && motionEnabled && winterEnabled }
                    ModuleDivider()
                    DashboardModuleRow(hazeState, "Motion engine", "Natural, responsive movement", "⌁", motionEnabled) { motionEnabled = it; masterEnabled = glassEnabled && motionEnabled && winterEnabled }
                    ModuleDivider()
                    DashboardModuleRow(hazeState, "Winter ambience", "Seasonal light and atmosphere", "✳", winterEnabled) { winterEnabled = it; masterEnabled = glassEnabled && motionEnabled && winterEnabled }
                }
                GlassCard(hazeState) {
                    Row(Modifier.fillMaxWidth().clickable { selectedSystemUiTab = "overview" }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(43.dp).clip(RoundedCornerShape(14.dp)).background(Brush.linearGradient(listOf(Color(0xFF315B82).copy(.45f), Color(0xFF55447F).copy(.35f)))).border(1.dp, Color.White.copy(.13f), RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) { Icon(Icons.Default.Tune, null, tint = Color(0xFFD8E9FF), modifier = Modifier.size(21.dp)) }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("SYSTEM UI", color = SoftWhite, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.7.sp); Text("Shape the way your system moves.", color = MutedText, fontSize = 12.sp) }
                        Text("›", color = SoftWhite, fontSize = 25.sp)
                    }
                }
                GlassCard(hazeState) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("AMBIENT LIGHT", color = MutedText, fontSize = 9.sp, letterSpacing = 1.6.sp); Text("Set the atmosphere", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }; Text("${(intensity * 100).toInt()}%", color = Color(0xFFC9E5D8), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(12.dp))
                    GlassSlider(value = intensity, hazeState = hazeState, onLensPosition = { sliderLensCenter = it }, onMotion = { velocity, wrinkle -> sliderVelocity = velocity; sliderWrinkle = wrinkle }, onValueChange = { intensity = it })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("SUBTLE", color = MutedText.copy(.75f), fontSize = 8.sp, letterSpacing = 1.sp); Text("RADIANT", color = MutedText.copy(.75f), fontSize = 8.sp, letterSpacing = 1.sp) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) { Text("LIQUID SYSTEM", color = MutedText.copy(.72f), fontSize = 9.sp, letterSpacing = 1.5.sp); Spacer(Modifier.weight(1f)); Text("MADE FOR THE MOMENT  ✳", color = Color(0xFF9DB9A9).copy(.75f), fontSize = 8.sp, letterSpacing = .8.sp) }
                }
            } else {
                SystemUiScreen(hazeState, destination!!, { selectedSystemUiTab = null }, { selectedSystemUiTab = it }, { sliderLensCenter = it }, { velocity, wrinkle -> sliderVelocity = velocity; sliderWrinkle = wrinkle }, systemUiScrollState)
            }
            }
        }
    }
}

private fun liquidScreenDepth(screen: String?): Int = when {
    screen == null -> 0
    screen == "overview" -> 1
    else -> 2
}

@Composable
private fun ChristmasBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF050B1B), Color(0xFF10213B), Color(0xFF172A35), Color(0xFF09131F))))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB7D9FF).copy(.34f), Color(0xFF6D9BD0).copy(.10f), Color.Transparent), center = Offset(w * .72f, h * .19f), radius = w * .23f), radius = w * .23f, center = Offset(w * .72f, h * .19f))
        drawCircle(Color(0xFFB9D7F2).copy(.82f), radius = w * .065f, center = Offset(w * .72f, h * .19f))
        val farMountains = androidx.compose.ui.graphics.Path().apply { moveTo(0f, h*.49f); lineTo(w*.19f,h*.34f); lineTo(w*.31f,h*.46f); lineTo(w*.49f,h*.31f); lineTo(w*.67f,h*.47f); lineTo(w*.84f,h*.35f); lineTo(w,h*.48f); lineTo(w,h); lineTo(0f,h); close() }
        drawPath(farMountains, Brush.linearGradient(listOf(Color(0xFF1A3150), Color(0xFF0A1728)), start=Offset(0f,h*.3f), end=Offset(w,h)))
        val snowSlope = androidx.compose.ui.graphics.Path().apply { moveTo(0f,h*.72f); lineTo(w*.22f,h*.62f); lineTo(w*.45f,h*.70f); lineTo(w*.69f,h*.60f); lineTo(w,h*.68f); lineTo(w,h); lineTo(0f,h); close() }
        drawPath(snowSlope, Brush.verticalGradient(listOf(Color(0xFF243B50), Color(0xFF101D2B)), start=Offset(0f,h*.6f), end=Offset(0f,h)))
        // Distant fir forest
        for (i in 0..15) {
            val x = w * (i / 15f)
            val base = h * (.68f + ((i*7)%4)*.018f)
            val ht = h * (.10f + ((i*11)%5)*.018f)
            val p = androidx.compose.ui.graphics.Path().apply { moveTo(x,base-ht); lineTo(x-ht*.34f,base); lineTo(x+ht*.34f,base); close() }
            drawPath(p, Color(0xFF102B2B).copy(.9f))
            drawLine(Color(0xFFB7D5E4).copy(.28f), Offset(x,base-ht), Offset(x-ht*.15f,base-ht*.45f), 1.4f)
        }
        // Warm cabin on the right
        val cabinX=w*.63f; val cabinY=h*.53f; val cabinW=w*.29f; val cabinH=h*.20f
        drawRoundRect(Color(0xFF392A2B), Offset(cabinX,cabinY), androidx.compose.ui.geometry.Size(cabinW,cabinH), androidx.compose.ui.geometry.CornerRadius(8f))
        val roof=androidx.compose.ui.graphics.Path().apply { moveTo(cabinX-w*.035f,cabinY+w*.005f); lineTo(cabinX+cabinW*.48f,cabinY-h*.105f); lineTo(cabinX+cabinW+w*.035f,cabinY+w*.005f); close() }
        drawPath(roof, Color(0xFF18283A))
        drawLine(Color(0xFFE6E8E8).copy(.85f), Offset(cabinX-w*.02f,cabinY), Offset(cabinX+cabinW*.5f,cabinY-h*.10f), w*.012f)
        drawRoundRect(Color(0xFFFFC56F), Offset(cabinX+cabinW*.12f,cabinY+cabinH*.28f), androidx.compose.ui.geometry.Size(cabinW*.20f,cabinH*.32f), androidx.compose.ui.geometry.CornerRadius(5f))
        drawRoundRect(Color(0xFFFFC56F), Offset(cabinX+cabinW*.57f,cabinY+cabinH*.28f), androidx.compose.ui.geometry.Size(cabinW*.20f,cabinH*.32f), androidx.compose.ui.geometry.CornerRadius(5f))
        drawCircle(Color(0xFFFFC56F).copy(.20f), cabinW*.28f, Offset(cabinX+cabinW*.48f,cabinY+cabinH*.45f))
        // Foreground Christmas tree
        val tx=w*.22f; val ty=h*.72f; val treeH=h*.47f
        drawRect(Color(0xFF54382B), Offset(tx-w*.018f,ty-treeH*.13f), androidx.compose.ui.geometry.Size(w*.036f,treeH*.15f))
        for (layer in 0..3) {
            val top=ty-treeH*(.98f-layer*.20f)
            val bottom=ty-treeH*(.56f-layer*.13f)
            val half=w*(.07f+layer*.025f)
            val p=androidx.compose.ui.graphics.Path().apply { moveTo(tx,top); lineTo(tx-half,bottom); lineTo(tx+half,bottom); close() }
            drawPath(p, Brush.verticalGradient(listOf(Color(0xFF2D7652),Color(0xFF0C382C)), start=Offset(tx,top),end=Offset(tx,bottom)))
            drawLine(Color(0xFFE6F4F4).copy(.75f),Offset(tx,top),Offset(tx-half*.62f,bottom-half*.08f),w*.009f)
            drawLine(Color(0xFFE6F4F4).copy(.55f),Offset(tx,top),Offset(tx+half*.62f,bottom-half*.08f),w*.009f)
        }
        val ornaments=listOf(Offset(-.075f,-.55f),Offset(.065f,-.48f),Offset(-.12f,-.34f),Offset(.12f,-.28f),Offset(-.04f,-.18f),Offset(.18f,-.12f),Offset(-.17f,-.08f))
        ornaments.forEachIndexed { i, o -> drawCircle(if(i%2==0) Color(0xFFC94B48) else Color(0xFFE5C47A), w*.012f, Offset(tx+w*o.x,ty+treeH*o.y)) }
        // Snowfall, placed deterministically so the backdrop stays still while UI animates
        for (i in 0..95) {
            val x=w*((i*73%997)/997f)
            val y=h*((i*137%991)/991f)
            val r=if(i%7==0) 2.8f else 1.1f+(i%3)*.45f
            drawCircle(Color.White.copy(if(i%7==0).52f else .24f),r,Offset(x,y))
        }
        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color(0xFF050A12).copy(.32f)),start=Offset(0f,h*.62f),end=Offset(0f,h)))
    }
}

@Composable
private fun SystemUiScreen(hazeState: HazeState, selectedTab: String, onBack: () -> Unit, onSelectTab: (String) -> Unit, onSliderLensPosition: (Offset) -> Unit, onSliderMotion: (Float, Float) -> Unit, scrollState: ScrollState) {
    val tabs = listOf(
        listOf("nowbar", "Now bar", "Live activities and glanceable updates", "◒"),
        listOf("notifications", "Notifications", "Arrival, grouping and dismissal", "▤"),
        listOf("screenshots", "Screenshots", "Capture feedback and save motion", "▧"),
        listOf("recording", "Screen recording", "Recording controls and transitions", "◉")
    )
    var animationStyle by remember(selectedTab) { mutableStateOf("Fluid") }
    var duration by remember(selectedTab) { mutableFloatStateOf(.55f) }
    var intensity by remember(selectedTab) { mutableFloatStateOf(.7f) }
    val current = tabs.firstOrNull { it[0] == selectedTab }
    Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(scrollState).padding(start = 21.dp, end = 21.dp, top = 18.dp, bottom = 34.dp), verticalArrangement = Arrangement.spacedBy(19.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(.055f)).border(1.dp, Color.White.copy(.12f), RoundedCornerShape(14.dp)).clickable { if (selectedTab == "overview") onBack() else onSelectTab("overview") }, contentAlignment = Alignment.Center) { Text("‹", color = SoftWhite, fontSize = 27.sp) }
            Spacer(Modifier.width(13.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) { Text("LIQUID SYSTEM", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.8.sp); Text("SYSTEM UI STUDIO", color = Color(0xFF9BC9B7), fontSize = 9.sp, fontWeight = FontWeight.Medium, letterSpacing = 1.5.sp) }
        }
        if (selectedTab == "overview") {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) { Text("System UI", color = SoftWhite, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.7).sp); Text("Choose an interface element to shape its motion and personality.", color = MutedText, fontSize = 13.sp, lineHeight = 19.sp) }
            GlassCard(hazeState) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("ANIMATION STUDIO", color = Color(0xFFB9D8C9), fontSize = 9.sp, letterSpacing = 1.5.sp); Text("Four parts. One fluid system.", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold); Text("Select a category to open its animation controls.", color = MutedText, fontSize = 11.sp) }
                    Text("✳", color = Color(0xFFD6BD88), fontSize = 27.sp)
                }
            }
            tabs.forEach { item ->
                GlassCard(hazeState) {
                    Row(Modifier.fillMaxWidth().clickable { onSelectTab(item[0]) }, verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Brush.linearGradient(listOf(Color(0xFF315B82).copy(.40f), Color(0xFF8065E8).copy(.19f)))).border(1.dp, Color.White.copy(.12f), RoundedCornerShape(15.dp)), contentAlignment = Alignment.Center) { Text(item[3], color = Color(0xFFD8E9FF), fontSize = 22.sp) }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text(item[1], color = SoftWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text(item[2], color = MutedText, fontSize = 10.sp) }
                        Text("›", color = Color(0xFFB9D8C9), fontSize = 25.sp)
                    }
                }
            }
            Text("ANIMATION CONTROLS · UI PREVIEW", color = MutedText.copy(.7f), fontSize = 8.sp, letterSpacing = 1.3.sp)
        } else if (current != null) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) { Text("CUSTOMIZE", color = Color(0xFF9BC9B7), fontSize = 9.sp, letterSpacing = 1.7.sp, fontWeight = FontWeight.SemiBold); Text(current[1], color = SoftWhite, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-.7).sp); Text(current[2], color = MutedText, fontSize = 13.sp) }
            GlassCard(hazeState) {
                Text("MOTION PREVIEW", color = MutedText, fontSize = 9.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(20.dp)).background(Brush.linearGradient(listOf(Color(0xFF183B48), Color(0xFF1C2942), Color(0xFF302447)))).border(1.dp, Color.White.copy(.12f), RoundedCornerShape(20.dp)), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(122.dp).background(Brush.radialGradient(listOf(Color(0xFF9BCBFF).copy(.23f), Color.Transparent)), CircleShape))
                    Box(Modifier.width(if (selectedTab == "nowbar") 210.dp else 150.dp).height(if (selectedTab == "nowbar") 64.dp else 88.dp).clip(RoundedCornerShape(22.dp)).background(Color.White.copy(.10f)).border(1.dp, Color.White.copy(.24f), RoundedCornerShape(22.dp)), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) { Text(current[1].uppercase(), color = Color(0xFFD8E9FF), fontSize = 8.sp, letterSpacing = 1.3.sp); Text("Liquid motion", color = SoftWhite, fontSize = 14.sp, fontWeight = FontWeight.Medium) }
                    }
                    Text("CONCEPT PREVIEW", Modifier.align(Alignment.BottomStart).padding(12.dp), color = MutedText, fontSize = 8.sp, letterSpacing = 1.2.sp)
                }
            }
            GlassCard(hazeState) {
                Text("ANIMATION STYLE", color = MutedText, fontSize = 9.sp, letterSpacing = 1.5.sp)
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.fillMaxWidth()) {
                    listOf("Fluid", "Spring", "Smooth").forEach { style ->
                        val active = animationStyle == style
                        Box(Modifier.weight(1f).clip(RoundedCornerShape(13.dp)).background(if (active) Color(0xFF4779A8).copy(.30f) else Color.White.copy(.045f)).border(1.dp, if (active) Color(0xFF9BCBFF).copy(.35f) else Color.White.copy(.09f), RoundedCornerShape(13.dp)).clickable { animationStyle = style }.padding(vertical = 12.dp), contentAlignment = Alignment.Center) { Text(style, color = if (active) SoftWhite else MutedText, fontSize = 10.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal) }
                    }
                }
                Spacer(Modifier.height(19.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Duration", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.weight(1f)); Text("${(duration * 1000).toInt()} ms", color = Color(0xFFB9D8C9), fontSize = 11.sp) }
                GlassSlider(value = ((duration - .15f) / .85f).coerceIn(0f, 1f), hazeState = hazeState, onLensPosition = onSliderLensPosition, onMotion = onSliderMotion, onValueChange = { duration = .15f + it * .85f })
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) { Text("Motion intensity", color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.Medium); Spacer(Modifier.weight(1f)); Text("${(intensity * 100).toInt()}%", color = Color(0xFFB9D8C9), fontSize = 11.sp) }
                GlassSlider(value = intensity, hazeState = hazeState, onLensPosition = onSliderLensPosition, onMotion = onSliderMotion, onValueChange = { intensity = it })
            }
            GlassCard(hazeState) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("MORE CONTROL", color = MutedText, fontSize = 9.sp, letterSpacing = 1.5.sp); Text("Fine-tune the feel", color = SoftWhite, fontSize = 15.sp, fontWeight = FontWeight.SemiBold); Text("Additional animation options can live here.", color = MutedText, fontSize = 10.sp) }
                    Text("⌁", color = Color(0xFFB9D8C9), fontSize = 25.sp)
                }
            }
        }
    }
}

@Composable
private fun DashboardModuleRow(hazeState: HazeState, title: String, subtitle: String, symbol: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(.055f)).border(1.dp, Color.White.copy(.085f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { Text(symbol, color = Color(0xFFB9DCCB), fontSize = 19.sp, fontWeight = FontWeight.Medium) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(title, color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, color = MutedText, fontSize = 10.sp) }
        MiniGlassSwitch(checked, hazeState, onCheckedChange)
    }
}

@Composable
private fun MiniGlassSwitch(
    checked: Boolean,
    hazeState: HazeState,
    onCheckedChange: (Boolean) -> Unit
) {
    val progress by animateFloatAsState(
        if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = .62f, stiffness = 340f),
        label = "module glass switch progress"
    )
    val thumbOffset by animateDpAsState(
        if (checked) 19.dp else 3.dp,
        animationSpec = spring(dampingRatio = .62f, stiffness = 340f),
        label = "module glass thumb"
    )
    val lensScale by animateFloatAsState(
        if (checked) 1f else .94f,
        animationSpec = spring(dampingRatio = .48f, stiffness = 420f),
        label = "module glass deformation"
    )
    val lightTransition = rememberInfiniteTransition(label = "module refracted light")
    val lightPosition by lightTransition.animateFloat(
        initialValue = .16f,
        targetValue = .84f,
        animationSpec = infiniteRepeatable(tween(2500), repeatMode = RepeatMode.Reverse),
        label = "module glass light movement"
    )
    val shape = RoundedCornerShape(50)
    val thumbShape = RoundedCornerShape(50)
    val density = LocalDensity.current
    val thumbWidthPx = with(density) { 21.dp.toPx() }
    val thumbHeightPx = with(density) { 19.dp.toPx() }

    Box(
        Modifier.size(width = 43.dp, height = 25.dp)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(backgroundColor = Color.Transparent, tint = null, blurRadius = 22.dp, noiseFactor = 0f)
            )
            .clip(shape)
            .background(
                Brush.horizontalGradient(
                    listOf(
                        Color(0xFF182A3A).copy(.38f + .12f * progress),
                        Color.White.copy(.045f),
                        Color(0xFF426B8E).copy(.14f + .12f * progress)
                    )
                ),
                shape
            )
            .border(1.dp, Color.White.copy(if (checked) .27f else .15f), shape)
            .clickable { onCheckedChange(!checked) }
            .semantics { role = Role.Switch },
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier.padding(start = 3.dp)
                .offset(x = thumbOffset)
                .size(width = 21.dp, height = 19.dp)
                .graphicsLayer {
                    scaleX = lensScale
                    scaleY = 2f - lensScale
                }
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(backgroundColor = Color.Transparent, tint = null, blurRadius = 20.dp, noiseFactor = 0f)
                )
                .shadow(4.dp, thumbShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(.28f),
                            Color(0xFFBBD8FF).copy(.19f),
                            Color(0xFF789ED8).copy(.14f)
                        )
                    ),
                    thumbShape
                )
                .border(1.dp, Color.White.copy(.24f), thumbShape)
        ) {
            Box(
                Modifier.fillMaxSize()
                    .clip(thumbShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF9BCBFF).copy(.28f),
                                Color.Transparent,
                                IrisViolet.copy(.15f)
                            ),
                            center = Offset(thumbWidthPx * lightPosition, thumbHeightPx * (1f - lightPosition) * .55f),
                            radius = thumbWidthPx * .8f
                        )
                    )
            )
        }
    }
}

@Composable
private fun ModuleDivider() { Spacer(Modifier.height(8.dp)); Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(.065f))); Spacer(Modifier.height(8.dp)) }
@Composable
private fun GlassSwitch(
    checked: Boolean,
    hazeState: HazeState,
    onLensPosition: (Offset) -> Unit,
    onCheckedChange: (Boolean) -> Unit
) {
    val progress by animateFloatAsState(
        if (checked) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 300f),
        label = "viscous switch progress"
    )
    val thumbOffset by animateDpAsState(
        if (checked) 11.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 300f),
        label = "viscous switch thumb"
    )
    val lensScale by animateFloatAsState(
        if (checked) 1f else .94f,
        animationSpec = spring(dampingRatio = .48f, stiffness = 420f),
        label = "switch glass deformation"
    )
    val lightTransition = rememberInfiniteTransition(label = "switch refracted light")
    val lightPosition by lightTransition.animateFloat(
        initialValue = .18f,
        targetValue = .82f,
        animationSpec = infiniteRepeatable(tween(2600), repeatMode = RepeatMode.Reverse),
        label = "switch light movement"
    )
    val tint = androidx.compose.ui.graphics.lerp(Color(0xFF202A3A), LiquidBlue, progress)
    val shape = RoundedCornerShape(50)
    val thumbShape = RoundedCornerShape(50)
    val density = LocalDensity.current
    val lensWidthPx = with(density) { 48.dp.toPx() }
    val lensHeightPx = with(density) { 27.dp.toPx() }

    Box(
        modifier = Modifier.size(width = 62.dp, height = 36.dp)
            .onGloballyPositioned { coordinates ->
                val origin = coordinates.positionInRoot()
                onLensPosition(
                    Offset(
                        origin.x + with(density) { (thumbOffset + 24.dp).toPx() },
                        origin.y + coordinates.size.height / 2f
                    )
                )
            }
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(backgroundColor = Color.Transparent, tint = null, blurRadius = 26.dp, noiseFactor = 0f)
            )
            .semantics { role = Role.Switch }
            .clickable { onCheckedChange(!checked) }
            .background(
                Brush.horizontalGradient(
                    listOf(tint.copy(alpha = .34f), Color.White.copy(alpha = .055f), tint.copy(alpha = .20f))
                ),
                shape
            )
            .border(1.dp, Color.White.copy(alpha = if (checked) .34f else .18f), shape)
    ) {
        Box(
            Modifier.align(Alignment.CenterStart)
                .offset(x = thumbOffset)
                .size(width = 48.dp, height = 27.dp)
                .graphicsLayer {
                    scaleX = lensScale
                    scaleY = 2f - lensScale
                }
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = Color.Transparent,
                        tint = null,
                        blurRadius = 24.dp,
                        noiseFactor = 0f
                    )
                )
                .shadow(5.dp, thumbShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(.25f),
                            Color(0xFFBBD8FF).copy(.17f),
                            Color(0xFF789ED8).copy(.13f)
                        )
                    ),
                    thumbShape
                )
                .border(1.dp, Color.White.copy(.20f), thumbShape)
        ) {
            // Animated refracted light moves through the lens instead of sitting as a static overlay.
            Box(
                Modifier.fillMaxSize()
                    .clip(thumbShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF9BCBFF).copy(.27f),
                                Color.Transparent,
                                IrisViolet.copy(.16f)
                            ),
                            center = Offset(lensWidthPx * lightPosition, lensHeightPx * (1f - lightPosition) * .55f),
                            radius = lensWidthPx * .72f
                        )
                    )
            )
        }
    }
}

@Composable
private fun GlassSlider(
    value: Float,
    hazeState: HazeState,
    onLensPosition: (Offset) -> Unit,
    onMotion: (Float, Float) -> Unit,
    onValueChange: (Float) -> Unit
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var squishAmount by remember { mutableFloatStateOf(0f) }
    var lastDragX by remember { mutableFloatStateOf(0f) }
    var lastDragTime by remember { mutableLongStateOf(0L) }
    var dragDirection by remember { mutableFloatStateOf(0f) }
    val animatedValue by animateFloatAsState(
        value,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 420f),
        label = "viscous liquid slider value"
    )
    val deformation by animateFloatAsState(
        squishAmount,
        animationSpec = spring(dampingRatio = 0.38f, stiffness = 420f),
        label = "velocity driven liquid squish"
    )
    val lightTransition = rememberInfiniteTransition(label = "slider refracted light")
    val lightPosition by lightTransition.animateFloat(
        initialValue = .12f,
        targetValue = .88f,
        animationSpec = infiniteRepeatable(tween(2200), repeatMode = RepeatMode.Reverse),
        label = "slider light movement"
    )
    val thumbWidth = 48.dp
    val thumbHeight = 27.dp
    val trackShape = RoundedCornerShape(50)
    val density = LocalDensity.current
    val lensWidthPx = with(density) { thumbWidth.toPx() }
    val lensHeightPx = with(density) { thumbHeight.toPx() }

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().height(56.dp)
            .onGloballyPositioned { coordinates ->
                val origin = coordinates.positionInRoot()
                val halfThumb = with(density) { thumbWidth.toPx() / 2f }
                val travel = (coordinates.size.width - with(density) { thumbWidth.toPx() }).coerceAtLeast(1f)
                onLensPosition(
                    Offset(
                        origin.x + halfThumb + travel * animatedValue.coerceIn(0f, 1f),
                        origin.y + coordinates.size.height / 2f
                    )
                )
            }
            .onSizeChanged { widthPx = max(1, it.width).toFloat() }
            .pointerInput(widthPx) {
                val halfThumbPx = thumbWidth.toPx() / 2f
                val travelPx = (widthPx - thumbWidth.toPx()).coerceAtLeast(1f)
                detectTapGestures { point ->
                    onValueChange(((point.x - halfThumbPx) / travelPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(widthPx) {
                val halfThumbPx = thumbWidth.toPx() / 2f
                val travelPx = (widthPx - thumbWidth.toPx()).coerceAtLeast(1f)
                detectDragGestures(
                    onDragStart = { start ->
                        isDragging = true
                        lastDragX = start.x
                        lastDragTime = android.os.SystemClock.uptimeMillis()
                        squishAmount = 0f
                        dragDirection = 0f
                        onMotion(0f, 0f)
                    },
                    onDragEnd = {
                        isDragging = false
                        squishAmount = 0f
                        onMotion(0f, 0f)
                    },
                    onDragCancel = {
                        isDragging = false
                        squishAmount = 0f
                        onMotion(0f, 0f)
                    }
                ) { change, _ ->
                    change.consume()
                    val now = change.uptimeMillis
                    val elapsed = (now - lastDragTime).coerceAtLeast(1L)
                    val deltaX = change.position.x - lastDragX
                    val signedVelocity = (deltaX / elapsed.toFloat()).coerceIn(-2.2f, 2.2f)
                    val pixelsPerMillisecond = abs(signedVelocity)
                    dragDirection = if (signedVelocity == 0f) dragDirection else kotlin.math.sign(signedVelocity)
                    squishAmount = (pixelsPerMillisecond / 3.8f).coerceIn(0f, 0.65f)
                    onMotion(signedVelocity / 2.2f, squishAmount)
                    lastDragX = change.position.x
                    lastDragTime = now
                    onValueChange(((change.position.x - halfThumbPx) / travelPx).coerceIn(0f, 1f))
                }
            }
    ) {
        val travelWidth = (maxWidth - thumbWidth).coerceAtLeast(0.dp)
        val safeValue = animatedValue.coerceIn(0f, 1f)
        val thumbX = (travelWidth * safeValue).coerceIn(0.dp, travelWidth)
        val fillWidth = (thumbWidth + travelWidth * safeValue).coerceIn(0.dp, maxWidth)

        Box(
            Modifier.align(Alignment.CenterStart)
                .offset(x = 0.dp)
                .width(maxWidth)
                .height(30.dp)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = Color.Transparent,
                        tint = null,
                        blurRadius = 30.dp,
                        noiseFactor = 0f
                    )
                )
                .clip(trackShape)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.White.copy(.17f), Color.White.copy(.065f), Color.Black.copy(.14f))
                    )
                )
                .border(1.dp, Color.White.copy(.22f), trackShape)
        )

        Box(
            Modifier.align(Alignment.CenterStart)
                .offset(x = 0.dp)
                .width(fillWidth)
                .height(30.dp)
                .clip(trackShape)
                .background(
                    Brush.horizontalGradient(
                        listOf(
                            LiquidBlue.copy(.68f),
                            Color(0xFF5799F5).copy(.76f),
                            IrisViolet.copy(.72f)
                        )
                    )
                )
        )

        Box(
            Modifier.align(Alignment.CenterStart)
                .offset(x = thumbX.coerceIn(0.dp, travelWidth))
                .size(width = thumbWidth, height = thumbHeight)
                .graphicsLayer {
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(
                        if (dragDirection >= 0f) 0.18f else 0.82f, 0.5f
                    )
                    scaleX = 1f - deformation * .28f
                    scaleY = 1f + deformation * .34f
                }
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(
                        backgroundColor = Color.Transparent,
                        tint = null,
                        blurRadius = 26.dp,
                        noiseFactor = 0f
                    )
                )
                .shadow(7.dp, trackShape)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.White.copy(.27f),
                            Color(0xFFBBD8FF).copy(.19f),
                            Color(0xFF7FAEFF).copy(.13f)
                        )
                    ),
                    trackShape
                )
                .border(1.dp, Color.White.copy(.20f), trackShape)
        ) {
            // The refraction field itself travels continuously across the glass lens.
            Box(
                Modifier.fillMaxSize()
                    .clip(trackShape)
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                Color(0xFF9BCBFF).copy(.28f),
                                Color.Transparent,
                                IrisViolet.copy(.15f)
                            ),
                            center = Offset(lensWidthPx * lightPosition, lensHeightPx * (1f - lightPosition) * .55f),
                            radius = lensWidthPx * .72f
                        )
                    )
            )
        }
    }
}
@Composable
private fun GlassCard(
    hazeState: HazeState,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(25.dp)
    Column(
        modifier = Modifier.fillMaxWidth()
            .clip(shape)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(backgroundColor = Color.Transparent, tint = null, blurRadius = 28.dp, noiseFactor = 0f)
            )
            .background(Color.White.copy(alpha = .065f), shape)
            .border(
                1.dp,
                Brush.linearGradient(listOf(Color.White.copy(.34f), Color.White.copy(.08f))),
                shape
            )
            .padding(20.dp),
        content = content
    )
}
