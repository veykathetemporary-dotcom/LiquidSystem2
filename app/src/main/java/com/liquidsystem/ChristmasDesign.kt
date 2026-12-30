package com.liquidsystem

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

@Composable
internal fun ChristmasBackdrop(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xFF071020), Color(0xFF10213B), Color(0xFF142B46), Color(0xFF081321))))

        val moon = Offset(w * .79f, h * .19f)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFB8D9FF).copy(.24f), Color(0xFF7FADEB).copy(.08f), Color.Transparent), center = moon, radius = w * .25f), w * .25f, moon)
        drawCircle(Brush.radialGradient(listOf(Color(0xFFE7F2FF), Color(0xFFB8D6F6).copy(.78f), Color(0xFF9ABDE5).copy(.08f), Color.Transparent), center = moon, radius = w * .075f), w * .075f, moon)

        val mountains = Path().apply {
            moveTo(0f, h * .59f)
            lineTo(w * .16f, h * .40f)
            lineTo(w * .28f, h * .50f)
            lineTo(w * .47f, h * .33f)
            lineTo(w * .62f, h * .49f)
            lineTo(w * .79f, h * .36f)
            lineTo(w, h * .53f)
            lineTo(w, h * .82f)
            lineTo(0f, h * .82f)
            close()
        }
        drawPath(mountains, Color(0xFF1A334F))
        val ridge = Path().apply {
            moveTo(0f, h * .59f)
            lineTo(w * .16f, h * .40f)
            lineTo(w * .28f, h * .50f)
            lineTo(w * .47f, h * .33f)
            lineTo(w * .62f, h * .49f)
            lineTo(w * .79f, h * .36f)
            lineTo(w, h * .53f)
        }
        drawPath(ridge, Color(0xFFBBD0E7).copy(.32f), style = Stroke(width = 1.2.dp.toPx()))

        fun pine(cx: Float, base: Float, height: Float, tint: Color) {
            for (i in 0..4) {
                val level = .23f + i * .17f
                val half = height * (.15f + i * .027f)
                val y = base - height * level
                val bough = Path().apply {
                    moveTo(cx, y - height * .13f)
                    cubicTo(cx - half * .28f, y - height * .07f, cx - half * .70f, y, cx - half, y + height * .07f)
                    cubicTo(cx - half * .60f, y + height * .06f, cx - half * .22f, y + height * .13f, cx, y + height * .15f)
                    cubicTo(cx + half * .22f, y + height * .13f, cx + half * .60f, y + height * .06f, cx + half, y + height * .07f)
                    cubicTo(cx + half * .70f, y, cx + half * .28f, y - height * .07f, cx, y - height * .13f)
                    close()
                }
                drawPath(bough, tint)
                val snow = Path().apply {
                    moveTo(cx, y - height * .13f)
                    cubicTo(cx - half * .28f, y - height * .07f, cx - half * .62f, y + height * .005f, cx - half * .78f, y + height * .045f)
                    cubicTo(cx - half * .40f, y + height * .035f, cx - half * .17f, y + height * .085f, cx, y + height * .10f)
                    cubicTo(cx + half * .17f, y + height * .085f, cx + half * .40f, y + height * .035f, cx + half * .78f, y + height * .045f)
                }
                drawPath(snow, Color(0xFFE4EFFB).copy(.70f), style = Stroke(width = 1.1.dp.toPx()))
            }
        }
        pine(w * .08f, h * .79f, h * .34f, Color(0xFF0A1B2B))
        pine(w * .94f, h * .79f, h * .43f, Color(0xFF0A1B2B))
        pine(w * .20f, h * .76f, h * .23f, Color(0xFF10283A))
        pine(w * .83f, h * .76f, h * .25f, Color(0xFF10283A))

        val cabinX = w * .37f
        val cabinY = h * .68f
        val cabinW = w * .36f
        val cabinH = h * .16f
        drawRect(Color(0xFF18283A), Offset(cabinX, cabinY), Size(cabinW, cabinH))
        val roof = Path().apply {
            moveTo(cabinX - w * .035f, cabinY + h * .012f)
            lineTo(cabinX + cabinW * .49f, cabinY - h * .075f)
            lineTo(cabinX + cabinW + w * .035f, cabinY + h * .012f)
            close()
        }
        drawPath(roof, Color(0xFF263B53))
        val roofSnow = Path().apply {
            moveTo(cabinX - w * .035f, cabinY + h * .012f)
            cubicTo(cabinX + cabinW * .12f, cabinY - h * .025f, cabinX + cabinW * .32f, cabinY - h * .062f, cabinX + cabinW * .49f, cabinY - h * .075f)
            cubicTo(cabinX + cabinW * .68f, cabinY - h * .062f, cabinX + cabinW * .88f, cabinY - h * .025f, cabinX + cabinW + w * .035f, cabinY + h * .012f)
        }
        drawPath(roofSnow, Color(0xFFE7F1FC), style = Stroke(width = 4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
        drawCircle(Brush.radialGradient(listOf(Color(0xFFFFD58B).copy(.62f), Color(0xFFFFB85D).copy(.10f), Color.Transparent), center = Offset(cabinX + cabinW * .50f, cabinY + cabinH * .45f), radius = w * .13f), w * .13f, Offset(cabinX + cabinW * .50f, cabinY + cabinH * .45f))
        val win = w * .045f
        listOf(.22f, .68f).forEach { x ->
            drawRect(Color(0xFFFFC875), Offset(cabinX + cabinW * x, cabinY + cabinH * .30f), Size(win, win * 1.25f))
            drawRect(Color(0xFF8A5A36), Offset(cabinX + cabinW * x + win * .45f, cabinY + cabinH * .30f), Size(1.dp.toPx(), win * 1.25f))
        }

        drawRect(Brush.verticalGradient(listOf(Color(0xFF9FB8D2).copy(.04f), Color(0xFF6F91B3).copy(.16f), Color(0xFF071321))), Offset(0f, h * .84f), Size(w, h * .16f))
        val snowbank = Path().apply {
            moveTo(0f, h * .88f)
            cubicTo(w * .16f, h * .82f, w * .27f, h * .90f, w * .43f, h * .87f)
            cubicTo(w * .62f, h * .83f, w * .82f, h * .90f, w, h * .85f)
            lineTo(w, h)
            lineTo(0f, h)
            close()
        }
        drawPath(snowbank, Brush.verticalGradient(listOf(Color(0xFFDCE9F7), Color(0xFF7895B3), Color(0xFF182D45)), startY = h * .84f, endY = h))
        drawLine(Color(0xFFECF5FF).copy(.32f), Offset(0f, h * .89f), Offset(w, h * .87f), 1.dp.toPx())
    }
}

@Composable
internal fun ChristmasSnowCaps(anchors: List<CardSnowAnchor>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val height = 30.dp.toPx()
        val overlap = 6.dp.toPx()
        val lip = 9.dp.toPx()
        var previousCardBottom = Float.NEGATIVE_INFINITY

        anchors.sortedBy { it.bounds.top }.forEach { anchor ->
            val bounds = anchor.bounds
            val radius = anchor.cornerRadius.coerceAtMost(minOf(bounds.width, bounds.height) / 2f)
            val left = bounds.left + radius * .62f
            val right = bounds.right - radius * .62f
            if (right <= left) return@forEach
            val width = right - left
            val top = bounds.top
            val safeTop = maxOf(top - height - 2.dp.toPx(), previousCardBottom)
            previousCardBottom = bounds.bottom

            fun bank(offset: Float): Path = Path().apply {
                moveTo(left, top + overlap + offset)
                cubicTo(left + width * .06f, top + overlap - height * .08f + offset, left + width * .10f, top - height * .60f + offset, left + width * .23f, top - height * .69f + offset)
                cubicTo(left + width * .31f, top - height * .77f + offset, left + width * .35f, top - height * 1.04f + offset, left + width * .48f, top - height * .91f + offset)
                cubicTo(left + width * .58f, top - height * .82f + offset, left + width * .61f, top - height * .56f + offset, left + width * .72f, top - height * .62f + offset)
                cubicTo(left + width * .84f, top - height * .70f + offset, left + width * .88f, top - height * .25f + offset, right, top + overlap + offset)
                cubicTo(right - width * .08f, top + overlap + lip + offset, right - width * .19f, top + overlap + lip * .48f + offset, right - width * .30f, top + overlap + lip * .72f + offset)
                cubicTo(left + width * .58f, top + overlap + lip + offset, left + width * .43f, top + overlap + lip * .46f + offset, left + width * .32f, top + overlap + lip * .78f + offset)
                cubicTo(left + width * .18f, top + overlap + lip + offset, left + width * .08f, top + overlap + lip * .35f + offset, left, top + overlap + offset)
                close()
            }

            // Clip each bank to the free space above its own card, so a lower cap cannot pass through a card above it.
            clipRect(left = 0f, top = safeTop, right = size.width, bottom = top + overlap + lip + 2.dp.toPx()) {
                drawPath(bank(2.2.dp.toPx()), Color(0xFF7898BC).copy(alpha = .30f))
                drawPath(bank(0f), Brush.verticalGradient(listOf(Color.White, Color(0xFFF5F9FF), Color(0xFFDDE9F7)), startY = top - height, endY = top + overlap + lip))
                val contact = Path().apply {
                    moveTo(left + width * .08f, top + overlap + 1.dp.toPx())
                    cubicTo(left + width * .27f, top + overlap + 5.dp.toPx(), left + width * .48f, top + overlap + 3.dp.toPx(), left + width * .67f, top + overlap + 5.dp.toPx())
                    cubicTo(left + width * .82f, top + overlap + 5.dp.toPx(), right - width * .05f, top + overlap + 2.dp.toPx(), right, top + overlap)
                }
                drawPath(contact, Color(0xFFB7CBE1).copy(alpha = .36f), style = Stroke(width = 1.2.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round))
            }
        }
    }
}
