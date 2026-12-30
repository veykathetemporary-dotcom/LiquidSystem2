package com.liquidsystem

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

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

    MaterialTheme {
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.linearGradient(
                    listOf(Void, Color(0xFF10172A), Color(0xFF090B13))
                )
            )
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

            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 22.dp, vertical = 30.dp),
                verticalArrangement = Arrangement.spacedBy(22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(15.dp),
                        color = Color.White.copy(alpha = 0.08f),
                        modifier = Modifier.size(44.dp).border(1.dp, Color.White.copy(.12f), RoundedCornerShape(15.dp))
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

                GlassCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Liquid surface", color = SoftWhite, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(5.dp))
                            Text("Translucent · dimensional · fluid", color = MutedText, fontSize = 12.sp)
                        }
                        Switch(checked = enabled, onCheckedChange = { enabled = it })
                    }
                    Spacer(Modifier.height(22.dp))
                    Text("AMBIENT INTENSITY", color = MutedText, fontSize = 10.sp, letterSpacing = 1.5.sp)
                    Slider(value = intensity, onValueChange = { intensity = it }, colors = SliderDefaults.colors(
                        thumbColor = GlassHighlight,
                        activeTrackColor = LiquidBlue,
                        inactiveTrackColor = Color.White.copy(alpha = .12f)
                    ))
                    Text("${(intensity * 100).toInt()}%", color = GlassHighlight, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }

                GlassCard {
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
private fun GlassCard(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth()
            .background(
                Brush.linearGradient(listOf(Color(0xCC1A263B), Color(0x99101725))),
                RoundedCornerShape(25.dp)
            )
            .border(1.dp, Brush.linearGradient(listOf(Color.White.copy(.22f), Color.White.copy(.04f))), RoundedCornerShape(25.dp))
            .padding(20.dp),
        content = content
    )
}
