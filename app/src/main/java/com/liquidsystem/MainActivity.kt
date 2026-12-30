package com.liquidsystem

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import kotlin.math.max

private val Void = Color(0xFF080A10)
private val DeepGlass = Color(0xFF111827)
private val LiquidBlue = Color(0xFF2369D8)
private val IrisViolet = Color(0xFF8065E8)
private val GlassHighlight = Color(0xFFD8E9FF)
private val MutedText = Color(0xFFA4AEC2)
private val SoftWhite = Color(0xFFF5F8FF)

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

    MaterialTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(Void)
        ) {
            // Haze captures this live background layer for the glass surfaces above it.
            Box(
                Modifier.fillMaxSize()
                    .background(Brush.linearGradient(listOf(Void, Color(0xFF10172A), Color(0xFF090B13))))
                    .hazeSource(hazeState)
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
                        Text("DESIGN PLAYGROUND", color = MutedText, fontSize = 10.sp, letterSpacing = 1.6.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Icon(Icons.Default.Tune, null, tint = MutedText)
                }

                Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Text("Make your UI", color = SoftWhite, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                    Text("feel alive.", color = GlassHighlight, fontSize = 32.sp, fontWeight = FontWeight.SemiBold)
                    Text("A first look at the Liquid visual language.", color = MutedText, fontSize = 14.sp)
                }

                GlassCard(hazeState) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Liquid surface", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            Text("Translucent · dimensional · fluid", color = MutedText, fontSize = 12.sp)
                        }
                        GlassSwitch(checked = enabled, hazeState = hazeState, onCheckedChange = { enabled = it })
                    }
                    Spacer(Modifier.height(22.dp))
                    Text("AMBIENT INTENSITY", color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    GlassSlider(value = intensity, hazeState = hazeState, onValueChange = { intensity = it })
                    Text("${(intensity * 100).toInt()}%", color = GlassHighlight, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                GlassCard(hazeState) {
                    Text("COMPONENT STUDY", color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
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
                Text("LIQUID SYSTEM  /  FOUNDATION 01", color = MutedText.copy(alpha = .7f), fontSize = 10.sp, letterSpacing = 1.3.sp)
            }
        }
    }
}

@Composable
private fun GlassSwitch(
    checked: Boolean,
    hazeState: HazeState,
    onCheckedChange: (Boolean) -> Unit
) {
    val progress by animateFloatAsState(if (checked) 1f else 0f, tween(220), label = "switch progress")
    val thumbOffset by animateDpAsState(if (checked) 31.dp else 3.dp, tween(220), label = "switch thumb")
    val tint = androidx.compose.ui.graphics.lerp(Color(0xFF344052), LiquidBlue, progress)
    val shape = RoundedCornerShape(50)

    Box(
        modifier = Modifier.size(width = 62.dp, height = 36.dp)
            .hazeEffect(
                state = hazeState,
                style = HazeStyle(backgroundColor = Color.Transparent, tint = null, blurRadius = 24.dp, noiseFactor = 0f)
            )
            .semantics { role = Role.Switch }
            .clickable { onCheckedChange(!checked) }
            .background(
                Brush.linearGradient(listOf(tint.copy(alpha = .30f), Color.White.copy(alpha = .045f))),
                shape
            )
            .border(1.dp, Color.White.copy(alpha = if (checked) .42f else .22f), shape)
    ) {
        Box(
            Modifier.align(Alignment.CenterStart).offset(x = thumbOffset)
                .size(27.dp).shadow(7.dp, CircleShape)
                .background(
                    Brush.linearGradient(listOf(Color.White.copy(.96f), Color(0xFFB8D7FF).copy(.72f))),
                    CircleShape
                )
                .border(1.dp, Color.White.copy(.9f), CircleShape)
        ) {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 3.dp)
                    .size(width = 12.dp, height = 4.dp)
                    .background(Color.White.copy(.78f), RoundedCornerShape(50))
            )
        }
    }
}
@Composable
private fun GlassSlider(
    value: Float,
    hazeState: HazeState,
    onValueChange: (Float) -> Unit
) {
    var widthPx by remember { mutableFloatStateOf(1f) }
    val animatedValue by animateFloatAsState(value, tween(90), label = "slider value")
    val thumbSize = 25.dp
    val trackShape = RoundedCornerShape(50)

    BoxWithConstraints(
        modifier = Modifier.fillMaxWidth().height(42.dp)
            .onSizeChanged { widthPx = max(1, it.width).toFloat() }
            .pointerInput(widthPx) {
                detectTapGestures { point ->
                    onValueChange((point.x / widthPx).coerceIn(0f, 1f))
                }
            }
            .pointerInput(widthPx) {
                detectDragGestures { change, _ ->
                    change.consume()
                    onValueChange((change.position.x / widthPx).coerceIn(0f, 1f))
                }
            }
    ) {
        val thumbX = (maxWidth - thumbSize) * animatedValue
        val fillWidth = maxWidth * animatedValue

        // Real source-backed backdrop blur, clipped to a continuous capsule.
        Box(
            Modifier.align(Alignment.Center).fillMaxWidth().height(14.dp)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(backgroundColor = Color.Transparent, tint = null, blurRadius = 20.dp, noiseFactor = 0f)
                )
                .background(Color.White.copy(.075f), trackShape)
                .border(1.dp, Color.White.copy(.25f), trackShape)
        )

        Box(
            Modifier.align(Alignment.CenterStart).width(fillWidth).height(10.dp)
                .clip(trackShape)
                .background(Brush.horizontalGradient(listOf(LiquidBlue.copy(.42f), IrisViolet.copy(.38f))))
        )

        Box(
            Modifier.align(Alignment.CenterStart).offset(x = thumbX)
                .size(thumbSize)
                .hazeEffect(
                    state = hazeState,
                    style = HazeStyle(backgroundColor = Color.Transparent, tint = null, blurRadius = 16.dp, noiseFactor = 0f)
                )
                .shadow(7.dp, CircleShape)
                .background(
                    Brush.linearGradient(listOf(Color.White.copy(.90f), Color(0xFF9FC8FF).copy(.62f))),
                    CircleShape
                )
                .border(1.dp, Color.White.copy(.88f), CircleShape)
        ) {
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 4.dp)
                    .size(width = 11.dp, height = 4.dp)
                    .background(Color.White.copy(.9f), RoundedCornerShape(50))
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
