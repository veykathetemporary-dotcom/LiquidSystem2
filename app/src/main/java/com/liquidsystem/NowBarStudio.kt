package com.liquidsystem

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private fun nowBarPct(v: Float): String = "${(v * 100).toInt()}%"
private fun nowBarDp(v: Float): String = "${v.toInt()} dp"

/**
 * "System UI → Now bar" studio. Reuses the shared glass sliders, choices, toggles and cards.
 * Every change is clamped by [NowBarSettings.normalized] and saved immediately.
 */
@Composable
internal fun NowBarStudio(
    hazeState: HazeState,
    settings: NowBarSettings,
    onChange: (NowBarSettings) -> Unit,
    accent: Color,
) {
    var preset by remember { mutableStateOf("Balanced") }
    val s = settings
    fun update(block: NowBarSettings.() -> NowBarSettings) = onChange(s.block().normalized())

    CompositionLocalProvider(LocalSettingsHaze provides hazeState) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(17.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("NOW BAR STUDIO", color = accent, fontSize = 9.sp, letterSpacing = 1.8.sp, fontWeight = FontWeight.Bold)
                Text("Now bar", color = Color(0xFFF5F8FF), fontSize = 29.sp, fontWeight = FontWeight.SemiBold)
                Text("Liquid glass material, geometry and motion. Changes are saved on this device.", color = Color(0xFFA4AEC2), fontSize = 12.sp)
            }

            GlassCard(hazeState) {
                NowBarPreview(s, accent)
            }

            SettingsGroup(hazeState, "PRESETS") {
                SettingChoice("Preset", NowBarPresetNames, preset, accent) {
                    preset = it
                    onChange(s.applyPreset(it))
                }
                Text("Presets change material and motion. Size and position are kept.", color = Color(0xFFA4AEC2), fontSize = 10.sp, lineHeight = 15.sp)
            }

            SettingsGroup(hazeState, "GLASS MATERIAL") {
                SettingSlider("Refraction intensity", nowBarPct(s.refraction / 1.8f), s.refraction / 1.8f, 0f, 1f, accent) { update { copy(refraction = it * 1.8f) } }
                SettingSlider("Fluid thickness", nowBarPct(s.thickness), s.thickness, 0f, 1f, accent) { update { copy(thickness = it) } }
                SettingSlider("Surface gloss", nowBarPct(s.gloss), s.gloss, 0f, 1f, accent) { update { copy(gloss = it) } }
                SettingSlider("Liquid movement", nowBarPct(s.movement), s.movement, 0f, 1f, accent) { update { copy(movement = it) } }
                SettingSlider("Droplet intensity", nowBarPct(s.dropletIntensity), s.dropletIntensity, 0f, 1f, accent) { update { copy(dropletIntensity = it) } }
                SettingSlider("Fluid elasticity", nowBarPct(s.elasticity), s.elasticity, 0f, 1f, accent) { update { copy(elasticity = it) } }
            }

            SettingsGroup(hazeState, "ANIMATION") {
                SettingSlider("Animation intensity", nowBarPct(s.animationIntensity / 1.5f), s.animationIntensity / 1.5f, 0f, 1f, accent) { update { copy(animationIntensity = it * 1.5f) } }
                SettingSlider("Maximum animation stretch", nowBarDp(s.maxStretch), s.maxStretch, 0f, 48f, accent) { update { copy(maxStretch = it) } }
                SettingToggle("Droplet entrance", "A falling droplet lands on the bar when it appears.", s.dropletEnabled, accent) { update { copy(dropletEnabled = it) } }
                SettingToggle("Liquid track transition", "Glass chunk flies out and merges on track change.", s.trackTransitionEnabled, accent) { update { copy(trackTransitionEnabled = it) } }
                SettingToggle("Expand and collapse morph", "Fluid resize between collapsed and expanded states.", s.expandCollapseEnabled, accent) { update { copy(expandCollapseEnabled = it) } }
            }

            SettingsGroup(hazeState, "SIZE LIMITS") {
                SettingSlider("Minimum width", nowBarDp(s.minWidth), s.minWidth, 120f, 400f, accent) { update { copy(minWidth = it) } }
                SettingSlider("Maximum width", nowBarDp(s.maxWidth), s.maxWidth, 240f, 720f, accent) { update { copy(maxWidth = it) } }
                SettingSlider("Minimum height", nowBarDp(s.minHeight), s.minHeight, 32f, 80f, accent) { update { copy(minHeight = it) } }
                SettingSlider("Maximum height", nowBarDp(s.maxHeight), s.maxHeight, 48f, 160f, accent) { update { copy(maxHeight = it) } }
                Text("Every animation stays inside these limits. Other sizes are clamped to them.", color = Color(0xFFA4AEC2), fontSize = 10.sp, lineHeight = 15.sp)
            }

            SettingsGroup(hazeState, "COLLAPSED STATE") {
                SettingSlider("Collapsed width", nowBarDp(s.collapsedWidth), s.collapsedWidth, s.minWidth, s.maxWidth, accent) { update { copy(collapsedWidth = it) } }
                SettingSlider("Collapsed height", nowBarDp(s.collapsedHeight), s.collapsedHeight, s.minHeight, s.maxHeight, accent) { update { copy(collapsedHeight = it) } }
            }

            SettingsGroup(hazeState, "EXPANDED STATE") {
                SettingSlider("Expanded width", nowBarDp(s.expandedWidth), s.expandedWidth, s.minWidth, s.maxWidth, accent) { update { copy(expandedWidth = it) } }
                SettingSlider("Expanded height", nowBarDp(s.expandedHeight), s.expandedHeight, s.minHeight, s.maxHeight, accent) { update { copy(expandedHeight = it) } }
                SettingSlider("Expanded-state spacing", nowBarDp(s.expandedSpacing), s.expandedSpacing, 0f, 40f, accent) { update { copy(expandedSpacing = it) } }
            }

            SettingsGroup(hazeState, "POSITION & SHAPE") {
                SettingSlider("Horizontal position", nowBarDp(s.offsetX), (s.offsetX + 120f) / 240f, 0f, 1f, accent) { update { copy(offsetX = it * 240f - 120f) } }
                SettingSlider("Vertical position", nowBarDp(s.offsetY), (s.offsetY + 80f) / 160f, 0f, 1f, accent) { update { copy(offsetY = it * 160f - 80f) } }
                SettingSlider("Corner radius", nowBarDp(s.cornerRadius), s.cornerRadius, 0f, 80f, accent) { update { copy(cornerRadius = it) } }
                SettingSlider("Internal content padding", nowBarDp(s.contentPadding), s.contentPadding, 4f, 32f, accent) { update { copy(contentPadding = it) } }
            }

            NowBarActionButton("Reset Now bar to defaults", accent, Modifier.fillMaxWidth()) {
                preset = "Balanced"
                onChange(NowBarSettings())
            }
            Text("Changes apply live to the preview. Injecting this look into Samsung's Now Bar requires the System UI integration, which is not active yet.", color = Color(0xFFA4AEC2), fontSize = 10.sp, lineHeight = 15.sp)
        }
    }
}

@Composable
private fun NowBarActionButton(label: String, accent: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(15.dp))
            .background(Brush.linearGradient(listOf(accent.copy(.25f), Color(0xFF7867D8).copy(.2f))))
            .border(1.dp, Color.White.copy(.16f), RoundedCornerShape(15.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, color = Color(0xFFF5F8FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Material preview of the Now bar. Tap the bar to expand or collapse.
 * Geometry, refraction-like edge light, gloss, droplet entrance and track-change chunk all read
 * from [s]. Every animated size is clamped to [NowBarSettings.minWidth]..[NowBarSettings.maxWidth]
 * and the height limits, so overshoot from springs never leaves the configured bounds.
 */
@Composable
internal fun NowBarPreview(s: NowBarSettings, accent: Color) {
    var expanded by remember { mutableStateOf(false) }
    // fxKind: 1 = droplet entrance, 2 = track change. A new fxSerial cancels any running effect.
    var fxKind by remember { mutableIntStateOf(1) }
    var fxSerial by remember { mutableIntStateOf(1) }

    val intensity = s.animationIntensity.coerceIn(0f, 1.5f)
    val speed = (0.5f + 0.5f * intensity).coerceIn(0.5f, 1.25f)
    val morph: FiniteAnimationSpec<Float> = if (s.expandCollapseEnabled && intensity > 0f) {
        spring<Float>(
            dampingRatio = (0.92f - 0.6f * s.elasticity).coerceIn(0.3f, 0.95f),
            stiffness = (160f + 200f * intensity).coerceIn(60f, 520f)
        )
    } else {
        snap<Float>()
    }
    val animatedWidth by animateFloatAsState(
        targetValue = if (expanded) s.expandedWidth else s.collapsedWidth,
        animationSpec = morph,
        label = "now bar width"
    )
    val animatedHeight by animateFloatAsState(
        targetValue = if (expanded) s.expandedHeight else s.collapsedHeight,
        animationSpec = morph,
        label = "now bar height"
    )
    val width = clampTo(animatedWidth, s.minWidth, s.maxWidth)
    val height = clampTo(animatedHeight, s.minHeight, s.maxHeight)
    val cornerDp = min(s.cornerRadius, height / 2f)
    val shape = RoundedCornerShape(cornerDp.dp)

    val drop = remember { Animatable(1f) }
    val chunk = remember { Animatable(1f) }
    val impact = remember { Animatable(0f) }
    val ripple = remember { Animatable(1f) }

    LaunchedEffect(fxSerial) {
        val settle = spring<Float>(
            dampingRatio = (0.3f + 0.5f * s.elasticity).coerceIn(0.25f, 0.95f),
            stiffness = 380f * speed
        )
        when (fxKind) {
            1 -> if (s.dropletEnabled) {
                drop.snapTo(0f)
                drop.animateTo(1f, tween((620f / speed).toInt(), easing = CubicBezierEasing(.55f, 0f, 1f, .45f)))
                impact.snapTo(1f)
                ripple.snapTo(0f)
                launch { ripple.animateTo(1f, tween((900f / speed).toInt())) }
                impact.animateTo(0f, settle)
            }
            2 -> if (s.trackTransitionEnabled) {
                chunk.snapTo(0f)
                chunk.animateTo(1f, tween((720f / speed).toInt(), easing = CubicBezierEasing(.3f, 0f, .6f, 1f)))
                impact.snapTo(1f)
                ripple.snapTo(0f)
                launch { ripple.animateTo(1f, tween((800f / speed).toInt())) }
                impact.animateTo(0f, settle)
            }
        }
    }

    val sweep = rememberInfiniteTransition(label = "now bar shimmer")
    val phase by sweep.animateFloat(
        initialValue = -0.4f,
        targetValue = 1.4f,
        animationSpec = infiniteRepeatable(
            tween(max(1200, (7000f / (0.3f + s.movement)).toInt())),
            repeatMode = RepeatMode.Restart
        ),
        label = "now bar shimmer phase"
    )

    // Droplet: lands on the top edge, then fades out as it merges.
    val landY = -height / 2f - 2f
    val dropY = (landY - 56f) + 56f * drop.value
    val dropAlpha = if (drop.value < .85f) 1f else ((1f - drop.value) / .15f).coerceIn(0f, 1f)
    val dropSize = 10f + 8f * s.dropletIntensity

    // Track chunk: out along a curved arc and back into the bar.
    val arc = sin(PI.toFloat() * chunk.value).coerceIn(0f, 1f)
    val chunkX = 80f * arc * (0.6f + 0.4f * s.thickness)
    val chunkY = -(24f + 0.8f * s.maxStretch) * arc

    // Impact squash plus arc stretch, both clamped to the configured size limits.
    val squash = impact.value
    val barScaleX = clampTo(1f + arc * s.maxStretch / 120f + squash * .03f, s.minWidth / width, s.maxWidth / width)
    val barScaleY = clampTo(1f - squash * .08f * (.5f + s.thickness), s.minHeight / height, s.maxHeight / height)

    val innerHeight = (height - 2f * s.contentPadding).coerceAtLeast(0f)
    val artSize = (innerHeight).coerceIn(10f, 40f)

    BoxWithConstraints(
        Modifier.fillMaxWidth()
            .height(280.dp)
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF173B43), Color(0xFF263354), Color(0xFF44345A))))
    ) {
        val fit = clampTo(
            (maxWidth.value - 24f) / (width + 2f * abs(s.offsetX) + 2f),
            .3f, 1f
        )
        Box(
            Modifier.align(Alignment.Center)
                .offset(x = s.offsetX.dp, y = s.offsetY.dp)
                .graphicsLayer { scaleX = fit; scaleY = fit }
                .size(width.dp, height.dp)
        ) {
            // Bar body
            Box(
                Modifier.align(Alignment.Center)
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = barScaleX
                        scaleY = barScaleY
                        transformOrigin = TransformOrigin(.5f, .5f)
                    }
                    .clip(shape)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                Color.White.copy(.20f),
                                Color.White.copy(.05f),
                                Color(0xFF0D2A44).copy(.42f)
                            )
                        ),
                        shape
                    )
                    .drawBehind {
                        val rPx = cornerDp.dp.toPx()
                        // Refraction-like edge light, stronger with refraction strength
                        drawRoundRect(
                            brush = Brush.radialGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    accent.copy(alpha = .08f + .18f * (s.refraction / 1.8f))
                                ),
                                center = Offset(size.width / 2f, size.height / 2f),
                                radius = max(size.width, size.height) / 2f
                            ),
                            cornerRadius = CornerRadius(rPx)
                        )
                        // Thick optical edge: stroke width follows fluid thickness
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                listOf(
                                    Color.White.copy(.08f + .45f * s.gloss),
                                    Color.White.copy(.04f),
                                    Color.White.copy(.06f + .30f * s.gloss)
                                )
                            ),
                            cornerRadius = CornerRadius(rPx),
                            style = Stroke(width = (1f + 6f * s.thickness).dp.toPx())
                        )
                        // Top specular reflection
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(.30f * s.gloss), Color.Transparent),
                                startY = 0f,
                                endY = size.height * .5f
                            ),
                            cornerRadius = CornerRadius(rPx)
                        )
                        // Moving highlight sweep
                        val x = size.width * phase
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.Transparent, Color.White.copy(.22f * s.gloss), Color.Transparent),
                                start = Offset(x - size.height, 0f),
                                end = Offset(x + size.height, size.height)
                            )
                        )
                    }
                    .clickable { expanded = !expanded }
                    .padding(s.contentPadding.dp)
            ) {
                Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(artSize.dp)
                            .clip(RoundedCornerShape((artSize * .3f).dp))
                            .background(Brush.linearGradient(listOf(accent.copy(.9f), Color(0xFF8065E8))))
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(if (expanded) s.expandedSpacing.dp else 0.dp)
                    ) {
                        Text("Liquid track", color = Color(0xFFF5F8FF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (innerHeight >= 30f) {
                            Text("Now playing", color = Color(0xFFA4AEC2), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (expanded && innerHeight >= 60f) {
                            Text("Expanded · tap to collapse", color = Color(0xFFA4AEC2), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            // Droplet entrance
            Box(
                Modifier.align(Alignment.Center)
                    .offset(y = dropY.dp)
                    .size(dropSize.dp)
                    .graphicsLayer { alpha = dropAlpha * (0.4f + 0.6f * s.dropletIntensity) }
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(
                            listOf(Color.White.copy(.95f), Color(0xFFBBD8FF).copy(.55f), Color(0xFF3B6FB5).copy(.45f))
                        ),
                        CircleShape
                    )
                    .border(1.dp, Color.White.copy(.5f), CircleShape)
            )

            // Track-change glass chunk
            Box(
                Modifier.align(Alignment.Center)
                    .offset(x = chunkX.dp, y = chunkY.dp)
                    .size(28.dp, 16.dp)
                    .graphicsLayer { alpha = arc * (0.5f + 0.5f * s.thickness) }
                    .clip(RoundedCornerShape(9.dp))
                    .background(Brush.linearGradient(listOf(Color.White.copy(.5f), accent.copy(.35f))), RoundedCornerShape(9.dp))
                    .border(1.dp, Color.White.copy(.4f), RoundedCornerShape(9.dp))
            )
        }
    }

    Spacer(Modifier.height(12.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        NowBarActionButton("Replay droplet", accent, Modifier.weight(1f)) {
            fxKind = 1
            fxSerial++
        }
        NowBarActionButton("Simulate track change", accent, Modifier.weight(1f)) {
            fxKind = 2
            fxSerial++
        }
    }
    Spacer(Modifier.height(10.dp))
    Text(
        "Tap the bar to expand or collapse. The preview runs the same geometry and material values the System UI integration will use. Real media-session detection and app logos are not wired up yet.",
        color = Color(0xFFA4AEC2),
        fontSize = 10.sp,
        lineHeight = 15.sp
    )
}
