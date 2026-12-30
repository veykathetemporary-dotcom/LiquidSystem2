package com.liquidsystem

import android.os.Bundle
import android.os.Build
import android.graphics.RuntimeShader
import android.graphics.RenderEffect as AndroidRenderEffect
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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
    val hazeState = remember { HazeState() }
    var switchLensCenter by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    var sliderLensCenter by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    var sliderVelocity by remember { mutableFloatStateOf(0f) }
    var sliderWrinkle by remember { mutableFloatStateOf(0f) }
    val snowAnchors = remember { mutableStateListOf<SnowSurface?>(null, null, null) }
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
            Box(Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF07120F), Color(0xFF0A1420), Void, Color(0xFF101126)))).hazeSource(hazeState).graphicsLayer { distortionEffect?.let { renderEffect = it } }) {
                Box(Modifier.align(Alignment.TopEnd).offset(90.dp, (-90).dp).size(270.dp).background(Color(0xFF1E6650).copy(.25f), CircleShape).blur(78.dp))
                Box(Modifier.align(Alignment.CenterStart).offset((-145).dp, 110.dp).size(280.dp).background(LiquidBlue.copy(.18f), CircleShape).blur(86.dp))
                Box(Modifier.align(Alignment.BottomEnd).offset(100.dp, 110.dp).size(250.dp).background(Color(0xFFB88A4A).copy(.10f), CircleShape).blur(82.dp))
            }
            Column(Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(start = 21.dp, end = 21.dp, top = 18.dp, bottom = 30.dp), verticalArrangement = Arrangement.spacedBy(19.dp)) {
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
                GlassCard(hazeState, onBounds = { snowAnchors[0] = it }) {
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
                GlassCard(hazeState, onBounds = { snowAnchors[1] = it }) {
                    DashboardModuleRow("Glass surfaces", "Depth, blur and refraction", "◈", glassEnabled) { glassEnabled = it; masterEnabled = glassEnabled && motionEnabled && winterEnabled }
                    ModuleDivider()
                    DashboardModuleRow("Motion engine", "Natural, responsive movement", "⌁", motionEnabled) { motionEnabled = it; masterEnabled = glassEnabled && motionEnabled && winterEnabled }
                    ModuleDivider()
                    DashboardModuleRow("Winter ambience", "Seasonal light and atmosphere", "✳", winterEnabled) { winterEnabled = it; masterEnabled = glassEnabled && motionEnabled && winterEnabled }
                }
                GlassCard(hazeState, onBounds = { snowAnchors[2] = it }) {
                    Row(verticalAlignment = Alignment.CenterVertically) { Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) { Text("AMBIENT LIGHT", color = MutedText, fontSize = 9.sp, letterSpacing = 1.6.sp); Text("Set the atmosphere", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }; Text("${(intensity * 100).toInt()}%", color = Color(0xFFC9E5D8), fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                    Spacer(Modifier.height(12.dp))
                    GlassSlider(value = intensity, hazeState = hazeState, onLensPosition = { sliderLensCenter = it }, onMotion = { velocity, wrinkle -> sliderVelocity = velocity; sliderWrinkle = wrinkle }, onValueChange = { intensity = it })
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Text("SUBTLE", color = MutedText.copy(.75f), fontSize = 8.sp, letterSpacing = 1.sp); Text("RADIANT", color = MutedText.copy(.75f), fontSize = 8.sp, letterSpacing = 1.sp) }
                }
                Row(Modifier.fillMaxWidth().padding(top = 1.dp), verticalAlignment = Alignment.CenterVertically) { Text("LIQUID SYSTEM", color = MutedText.copy(.72f), fontSize = 9.sp, letterSpacing = 1.5.sp); Spacer(Modifier.weight(1f)); Text("MADE FOR THE MOMENT  ✳", color = Color(0xFF9DB9A9).copy(.75f), fontSize = 8.sp, letterSpacing = .8.sp) }
            }
            ChristmasSnowCaps(snowAnchors.filterNotNull(), Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun DashboardModuleRow(title: String, subtitle: String, symbol: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(Color.White.copy(.055f)).border(1.dp, Color.White.copy(.085f), RoundedCornerShape(13.dp)), contentAlignment = Alignment.Center) { Text(symbol, color = Color(0xFFB9DCCB), fontSize = 19.sp, fontWeight = FontWeight.Medium) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) { Text(title, color = SoftWhite, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, color = MutedText, fontSize = 10.sp) }
        MiniGlassSwitch(checked, onCheckedChange)
    }
}

@Composable
private fun MiniGlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val progress by animateFloatAsState(if (checked) 1f else 0f, animationSpec = spring(dampingRatio = .68f, stiffness = 360f), label = "module toggle")
    val shape = RoundedCornerShape(50)
    Box(Modifier.size(width = 43.dp, height = 25.dp).clip(shape).background(Color.White.copy(.06f)).border(1.dp, Color.White.copy(.13f), shape).clickable { onCheckedChange(!checked) }, contentAlignment = Alignment.CenterStart) {
        Box(Modifier.padding(start = 3.dp).offset(x = 18.dp * progress).size(19.dp).background(Brush.linearGradient(if (checked) listOf(Color(0xFFBFE9D7), Color(0xFF7BBFA7)) else listOf(Color(0xFF8995A6), Color(0xFF657184))), CircleShape).border(1.dp, Color.White.copy(.22f), CircleShape))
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
private data class SnowSurface(val bounds: Rect, val cornerRadius: Float)

@Composable
private fun GlassCard(
    hazeState: HazeState,
    onBounds: (SnowSurface) -> Unit = {},
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(25.dp)
    val cornerRadiusPx = with(LocalDensity.current) { 25.dp.toPx() }
    Column(
        modifier = Modifier.fillMaxWidth()
            .onGloballyPositioned { coordinates ->
                val p = coordinates.positionInRoot()
                onBounds(SnowSurface(Rect(p.x, p.y, p.x + coordinates.size.width, p.y + coordinates.size.height), cornerRadiusPx))
            }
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


@Composable
private fun ChristmasSnowCaps(
    anchors: List<SnowSurface>,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        // Keep the snowbank visibly ABOVE the card boundary; only its thin base overlaps the glass.
        val capHeight = 38.dp.toPx()
        val edgeOverlap = 2.5.dp.toPx()
        val shadowDrop = 1.6.dp.toPx()

        anchors.forEach { anchor ->
            val bounds = anchor.bounds
            val corner = anchor.cornerRadius.coerceAtMost(minOf(bounds.width, bounds.height) / 2f)
            // Stop at the straight section of the rounded card edge, not across its curved corners.
            val left = bounds.left + corner
            val right = bounds.right - corner
            if (right <= left) return@forEach

            val width = right - left
            val top = bounds.top

            fun snowBank(verticalOffset: Float): Path = Path().apply {
                moveTo(left, top + edgeOverlap + verticalOffset)
                cubicTo(
                    left + width * .07f, top + edgeOverlap - capHeight * .05f + verticalOffset,
                    left + width * .09f, top - capHeight * .76f + verticalOffset,
                    left + width * .23f, top - capHeight * .70f + verticalOffset
                )
                cubicTo(
                    left + width * .34f, top - capHeight * .64f + verticalOffset,
                    left + width * .35f, top - capHeight * 1.08f + verticalOffset,
                    left + width * .49f, top - capHeight * .91f + verticalOffset
                )
                cubicTo(
                    left + width * .61f, top - capHeight * .76f + verticalOffset,
                    left + width * .63f, top - capHeight * .54f + verticalOffset,
                    left + width * .75f, top - capHeight * .67f + verticalOffset
                )
                cubicTo(
                    left + width * .87f, top - capHeight * .78f + verticalOffset,
                    left + width * .91f, top - capHeight * .25f + verticalOffset,
                    right, top + edgeOverlap + verticalOffset
                )
                lineTo(right, top + edgeOverlap + 2.dp.toPx() + verticalOffset)
                lineTo(left, top + edgeOverlap + 2.dp.toPx() + verticalOffset)
                close()
            }

            // A separate offset shadow gives the mound a visible contact edge on the glass.
            drawPath(
                path = snowBank(shadowDrop),
                color = Color(0xFF789BC2).copy(alpha = .30f)
            )
            drawPath(
                path = snowBank(0f),
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFFFFFFF),
                        Color(0xFFF4F8FF),
                        Color(0xFFE0ECF9)
                    ),
                    startY = top - capHeight,
                    endY = top + edgeOverlap + 3.dp.toPx()
                )
            )

            // A restrained ridge highlight gives the snow volume without a shiny, plastic look.
            val ridge = Path().apply {
                moveTo(left + width * .09f, top - capHeight * .12f)
                cubicTo(
                    left + width * .20f, top - capHeight * .62f,
                    left + width * .30f, top - capHeight * .46f,
                    left + width * .42f, top - capHeight * .78f
                )
                cubicTo(
                    left + width * .52f, top - capHeight * .76f,
                    left + width * .65f, top - capHeight * .47f,
                    left + width * .75f, top - capHeight * .59f
                )
            }
            drawPath(
                path = ridge,
                color = Color.White.copy(alpha = .48f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.dp.toPx())
            )
        }
    }
}
