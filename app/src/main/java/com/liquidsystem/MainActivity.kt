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
    var enabled by remember { mutableStateOf(true) }
    var intensity by remember { mutableFloatStateOf(0.72f) }
    val hazeState = remember { HazeState() }
    var switchLensCenter by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    var sliderLensCenter by remember { mutableStateOf(Offset(-1000f, -1000f)) }
    var sliderVelocity by remember { mutableFloatStateOf(0f) }
    var sliderWrinkle by remember { mutableFloatStateOf(0f) }
    val snowHitboxes = remember { mutableStateListOf<SnowSurface?>(null, null) }
    val distortionShader = remember {
        if (Build.VERSION.SDK_INT >= 33) RuntimeShader(LIQUID_DISTORTION_SHADER) else null
    }
    val distortionEffect = remember(distortionShader) {
        distortionShader?.let {
            AndroidRenderEffect.createRuntimeShaderEffect(it, "content").asComposeRenderEffect()
        }
    }
    val shaderClock = rememberInfiniteTransition(label = "physical glass refraction")
    val distortionTime by shaderClock.animateFloat(
        initialValue = 0f,
        targetValue = 6.28318f,
        animationSpec = infiniteRepeatable(tween(4200), repeatMode = RepeatMode.Restart),
        label = "refractive wave phase"
    )
    val currentDistortionTime = distortionTime
    SideEffect {
        distortionShader?.setFloatUniform("switchCenter", switchLensCenter.x, switchLensCenter.y)
        distortionShader?.setFloatUniform("sliderCenter", sliderLensCenter.x, sliderLensCenter.y)
        distortionShader?.setFloatUniform("time", currentDistortionTime)
        distortionShader?.setFloatUniform("strength", 17f)
        distortionShader?.setFloatUniform("radius", 104f)
        distortionShader?.setFloatUniform("sliderVelocity", sliderVelocity)
        distortionShader?.setFloatUniform("wrinkleAmount", sliderWrinkle * 4.5f)
    }

    MaterialTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(Void)
        ) {
            // Haze captures this live background layer for the glass surfaces above it.
            Box(
                Modifier.fillMaxSize()
                    .background(Brush.linearGradient(listOf(Void, Color(0xFF10172A), Color(0xFF090B13))))
                    .hazeSource(hazeState)
                    .graphicsLayer { distortionEffect?.let { renderEffect = it } }
            ) {
                Box(
                    Modifier.align(Alignment.TopEnd).offset(x = 75.dp, y = (-65).dp)
                        .size(230.dp).background(IrisViolet.copy(alpha = 0.18f), RoundedCornerShape(100))
                        .blur(65.dp)
                )
                Box(
                    Modifier.align(Alignment.CenterStart).offset(x = (-100).dp, y = 30.dp)
                        .size(220.dp).background(LiquidBlue.copy(alpha = 0.18f), RoundedCornerShape(100))
                        .blur(70.dp)
                )
            }

            Column(
                modifier = Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 22.dp, vertical = 30.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.size(44.dp)
                            .border(1.dp, Color.White.copy(.12f), RoundedCornerShape(15.dp))
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Bolt, null, tint = GlassHighlight)
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text("LIQUID SYSTEM", color = SoftWhite, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
                        Text("CHRISTMAS EDITION", color = Color(0xFFB8D9D0), fontSize = 10.sp, letterSpacing = 1.6.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.Tune, null, tint = MutedText)
                }

                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("A little winter magic", color = SoftWhite, fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    Text("feel the snowfall.", color = Color(0xFFDCEEFF), fontSize = 30.sp, fontWeight = FontWeight.SemiBold)
                    Text("Liquid glass, wrapped in a quiet Christmas night.", color = MutedText, fontSize = 14.sp)
                }

                GlassCard(hazeState, onBounds = { snowHitboxes[0] = it }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Liquid surface", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            Text("Translucent · dimensional · fluid", color = MutedText, fontSize = 12.sp)
                        }
                        GlassSwitch(
                            checked = enabled,
                            hazeState = hazeState,
                            onLensPosition = { switchLensCenter = it },
                            onCheckedChange = { enabled = it }
                        )
                    }
                    Spacer(Modifier.height(22.dp))
                    Text("AMBIENT INTENSITY", color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    GlassSlider(
                        value = intensity,
                        hazeState = hazeState,
                        onLensPosition = { sliderLensCenter = it },
                        onMotion = { velocity, wrinkle ->
                            sliderVelocity = velocity
                            sliderWrinkle = wrinkle
                        },
                        onValueChange = { intensity = it }
                    )
                    Text("${(intensity * 100).toInt()}%", color = GlassHighlight, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                GlassCard(hazeState, onBounds = { snowHitboxes[1] = it }) {
                    Text("WINTER COMPONENTS", color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { enabled = !enabled },
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = LiquidBlue),
                            modifier = Modifier.weight(1f)
                        ) { Text("Primary action", color = Color.White) }
                        OutlinedButton(
                            onClick = { intensity = 0.72f },
                            shape = RoundedCornerShape(16.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color.White.copy(.18f)),
                            modifier = Modifier.weight(1f)
                        ) { Text("Reset", color = SoftWhite) }
                    }
                }

                Spacer(Modifier.weight(1f))
                Text("LIQUID SYSTEM  /  WINTER 01", color = MutedText.copy(alpha = .7f), fontSize = 10.sp, letterSpacing = 1.3.sp)
            }
            ChristmasSnowfall(snowHitboxes.filterNotNull(), Modifier.fillMaxSize())
        }
    }
}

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


private data class SnowParticle(
    var x: Float,
    var y: Float,
    var vx: Float,
    var vy: Float,
    val radius: Float,
    val seed: Float,
    var settled: Boolean = false
)

@Composable
private fun ChristmasSnowfall(surfaces: List<SnowSurface>, modifier: Modifier = Modifier) {
    val particles = remember { mutableStateListOf<SnowParticle>() }
    val latestSurfaces by rememberUpdatedState(surfaces)
    var widthPx by remember { mutableFloatStateOf(1f) }
    var heightPx by remember { mutableFloatStateOf(1f) }
    var seedCounter by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableLongStateOf(0L) }

    LaunchedEffect(Unit) {
        var lastFrame = 0L
        var spawnTimer = 0f
        while (true) {
            val now = withFrameNanos { it }
            val dt = if (lastFrame == 0L) .016f else ((now - lastFrame) / 1_000_000_000f).coerceIn(0f, .04f)
            lastFrame = now
            spawnTimer += dt
            if (spawnTimer >= .075f && particles.size < 190) {
                spawnTimer = 0f
                seedCounter++
                val seed = ((seedCounter * 137) % 997) / 997f
                val scale = (widthPx / 420f).coerceIn(.8f, 1.45f)
                val radius = (2.8f + seed * 3.8f) * scale
                // A fresh flake enters from beyond the left edge, carried across by a steady crosswind.
                particles.add(
                    SnowParticle(
                        x = -radius * 2f,
                        y = seed * heightPx,
                        vx = (62f + seed * 62f) * scale,
                        vy = 8f + seed * 20f,
                        radius = radius,
                        seed = seed * 19.7f
                    )
                )
            }

            val scale = (widthPx / 420f).coerceIn(.8f, 1.45f)
            val gravity = 235f * scale
            val iterator = particles.iterator()
            while (iterator.hasNext()) {
                val p = iterator.next()
                if (p.settled) continue

                val previousBottom = p.y + p.radius
                p.vy = (p.vy + gravity * dt).coerceAtMost(330f * scale)
                val windGust = kotlin.math.sin(now / 1_000_000_000f * 1.35f + p.seed) * 19f
                p.x += (p.vx + windGust) * dt
                p.y += p.vy * dt

                // Rounded-rectangle collision: the top edge rises smoothly through each 25dp corner.
                val surface = latestSurfaces.firstOrNull { candidate ->
                    val b = candidate.bounds
                    val r = candidate.cornerRadius.coerceAtMost(minOf(b.width, b.height) / 2f)
                    val x = p.x.coerceIn(b.left + p.radius, b.right - p.radius)
                    if (p.x < b.left + r - p.radius || p.x > b.right - r + p.radius) {
                        val leftCorner = p.x < b.left + r
                        val dx = if (leftCorner) (p.x - (b.left + r)) else (p.x - (b.right - r))
                        val insideCorner = dx * dx <= r * r
                        if (!insideCorner) return@firstOrNull false
                    }
                    val dx = when {
                        p.x < b.left + r -> p.x - (b.left + r)
                        p.x > b.right - r -> p.x - (b.right - r)
                        else -> 0f
                    }
                    val topY = if (dx == 0f) b.top else b.top + r - kotlin.math.sqrt((r * r - dx * dx).coerceAtLeast(0f))
                    val overlapsTop = p.x + p.radius > b.left + r * .05f &&
                        p.x - p.radius < b.right - r * .05f
                    overlapsTop && previousBottom <= topY + p.radius * .35f && p.y + p.radius >= topY
                }

                if (surface != null) {
                    val b = surface.bounds
                    val r = surface.cornerRadius.coerceAtMost(minOf(b.width, b.height) / 2f)
                    val dx = when {
                        p.x < b.left + r -> p.x - (b.left + r)
                        p.x > b.right - r -> p.x - (b.right - r)
                        else -> 0f
                    }
                    val topY = if (dx == 0f) b.top else b.top + r - kotlin.math.sqrt((r * r - dx * dx).coerceAtLeast(0f))
                    p.y = topY - p.radius * .72f
                    p.vy = 0f
                    p.vx = 0f
                    p.settled = true
                } else if (p.y > heightPx + p.radius || p.x > widthPx + p.radius * 2f) {
                    iterator.remove()
                }
            }
            frameTick++
        }
    }

    Canvas(modifier = modifier.onSizeChanged {
        widthPx = it.width.toFloat()
        heightPx = it.height.toFloat()
    }) {
        val tick = frameTick
        particles.forEach { p -> drawOrganicSnow(p.x, p.y, p.radius, p.seed) }
    }
}

private fun DrawScope.drawOrganicSnow(x: Float, y: Float, radius: Float, seed: Float) {
    // Uneven lobes with soft curved joins: deliberately not circular dots or perfect snowflake stars.
    val count = 7
    val points = ArrayList<Offset>(count)
    for (i in 0 until count) {
        val angle = (i.toFloat() / count) * (Math.PI * 2.0).toFloat() + seed
        val variation = .66f +
            .22f * kotlin.math.sin(seed * 1.7f + i * 2.13f) +
            .13f * kotlin.math.cos(seed * .8f + i * 3.7f)
        points.add(
            Offset(
                x + kotlin.math.cos(angle) * radius * variation,
                y + kotlin.math.sin(angle) * radius * variation * .72f
            )
        )
    }

    val path = Path()
    val first = points.first()
    val last = points.last()
    path.moveTo((first.x + last.x) / 2f, (first.y + last.y) / 2f)
    for (i in points.indices) {
        val current = points[i]
        val next = points[(i + 1) % count]
        val midX = (current.x + next.x) / 2f
        val midY = (current.y + next.y) / 2f
        path.quadraticTo(current.x, current.y, midX, midY)
    }
    path.close()

    drawPath(path, Color(0xFFE9F4FF).copy(alpha = .92f))
    drawCircle(
        Color.White.copy(alpha = .24f),
        radius * .22f,
        Offset(x - radius * .24f, y - radius * .22f)
    )
}
