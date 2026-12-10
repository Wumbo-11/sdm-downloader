package dev.wumbo.sdm.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import dev.wumbo.sdm.data.BackgroundStyle
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

private data class StarPoint(val x: Float, val y: Float, val r: Float, val phase: Float)

@Composable
fun ThemeBackgroundCanvas(
    style: BackgroundStyle,
    modifier: Modifier = Modifier
) {
    if (style == BackgroundStyle.NONE) return

    val infinite = rememberInfiniteTransition(label = "bgAnim")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 9000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bgPhase"
    )
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bgDrift"
    )

    val stars = remember {
        val rng = Random(42)
        List(45) {
            StarPoint(
                x = rng.nextFloat(),
                y = rng.nextFloat() * 0.78f,
                r = 1.1f + rng.nextFloat() * 2.1f,
                phase = rng.nextFloat() * 6.28f
            )
        }
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height

        when (style) {
            BackgroundStyle.STARRY_DUNES -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF12101B), Color(0xFF231C30), Color(0xFF3A2838))
                    )
                )
                // Crescent moon
                val moonCenter = Offset(w * 0.80f, h * 0.24f)
                drawCircle(color = Color(0xFFE7D3A3).copy(alpha = 0.20f), radius = 34f, center = moonCenter)
                drawCircle(color = Color(0xFFE7D3A3).copy(alpha = 0.85f), radius = 19f, center = moonCenter)
                drawCircle(color = Color(0xFF1A1526), radius = 16f, center = Offset(moonCenter.x + 7f, moonCenter.y - 4f))

                // Twinkling stars
                for (s in stars) {
                    val a = 0.25f + 0.65f * ((sin(phase + s.phase) + 1f) * 0.5f)
                    drawCircle(color = Color.White.copy(alpha = a), radius = s.r, center = Offset(w * s.x, h * s.y))
                }

                // Layered warm dunes
                drawWaveLayer(w, h, baseY = h * 0.68f, amp = 16f, freq = 1.4f, phase = phase * 0.4f, color = Color(0xFF42304A).copy(alpha = 0.7f))
                drawWaveLayer(w, h, baseY = h * 0.78f, amp = 18f, freq = 1.8f, phase = -phase * 0.5f, color = Color(0xFF6B4845).copy(alpha = 0.75f))
                drawWaveLayer(w, h, baseY = h * 0.88f, amp = 14f, freq = 1.2f, phase = phase * 0.6f, color = Color(0xFF915C3F).copy(alpha = 0.85f))
            }

            BackgroundStyle.OCEAN_WAVES -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF0A141E), Color(0xFF0D2333), Color(0xFF0E384A))
                    )
                )
                // Rising bubbles
                for (i in 0 until 18) {
                    val s = stars[i]
                    val yFrac = (s.y + 1f - drift * (0.4f + (i % 3) * 0.2f)) % 1f
                    drawCircle(
                        color = Color(0xFF80DEEA).copy(alpha = 0.22f),
                        radius = s.r * 1.3f,
                        center = Offset(w * s.x, h * yFrac)
                    )
                }
                drawWaveLayer(w, h, baseY = h * 0.66f, amp = 14f, freq = 1.7f, phase = phase, color = Color(0xFF13485C).copy(alpha = 0.65f))
                drawWaveLayer(w, h, baseY = h * 0.77f, amp = 16f, freq = 2.1f, phase = phase + 1.5f, color = Color(0xFF17607A).copy(alpha = 0.72f))
                drawWaveLayer(w, h, baseY = h * 0.88f, amp = 12f, freq = 1.4f, phase = phase + 3.0f, color = Color(0xFF1C7A94).copy(alpha = 0.82f))
            }

            BackgroundStyle.MOON_RAIN -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF0B101C), Color(0xFF121C2E), Color(0xFF16273B))
                    )
                )
                // Full moon
                val mc = Offset(w * 0.82f, h * 0.23f)
                drawCircle(color = Color(0xFFD6CEAE).copy(alpha = 0.16f), radius = 36f, center = mc)
                drawCircle(color = Color(0xFFD6CEAE).copy(alpha = 0.88f), radius = 20f, center = mc)

                for (s in stars) {
                    val a = 0.2f + 0.55f * ((sin(phase + s.phase) + 1f) * 0.5f)
                    drawCircle(color = Color.White.copy(alpha = a), radius = s.r * 0.85f, center = Offset(w * s.x, h * s.y))
                }

                // Gentle falling rain/light streaks
                for (i in 0 until 24) {
                    val s = stars[i]
                    val x = w * s.x
                    val y = ((s.y + drift * 1.4f) % 1f) * h
                    drawLine(
                        color = Color(0xFF90CAF9).copy(alpha = 0.24f),
                        start = Offset(x, y),
                        end = Offset(x - 4f, y + 16f),
                        strokeWidth = 1.5f
                    )
                }

                drawWaveLayer(w, h, baseY = h * 0.76f, amp = 12f, freq = 1.6f, phase = phase * 0.7f, color = Color(0xFF1B2E45).copy(alpha = 0.85f))
                drawWaveLayer(w, h, baseY = h * 0.87f, amp = 10f, freq = 2.0f, phase = -phase * 0.8f, color = Color(0xFF132236).copy(alpha = 0.92f))
            }

            BackgroundStyle.AURORA -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF071119), Color(0xFF0B1F2A), Color(0xFF12152E))
                    )
                )
                for (s in stars) {
                    val a = 0.2f + 0.6f * ((sin(phase + s.phase) + 1f) * 0.5f)
                    drawCircle(color = Color.White.copy(alpha = a), radius = s.r * 0.9f, center = Offset(w * s.x, h * s.y))
                }
                drawWaveLayer(w, h, baseY = h * 0.35f, amp = 28f, freq = 1.3f, phase = phase, color = Color(0xFF00E5FF).copy(alpha = 0.14f))
                drawWaveLayer(w, h, baseY = h * 0.48f, amp = 24f, freq = 1.7f, phase = phase + 2.1f, color = Color(0xFF00E676).copy(alpha = 0.12f))
                drawWaveLayer(w, h, baseY = h * 0.62f, amp = 20f, freq = 1.5f, phase = -phase, color = Color(0xFF7C4DFF).copy(alpha = 0.14f))
            }

            BackgroundStyle.CYBER_GRID -> {
                drawRect(
                    brush = Brush.verticalGradient(
                        listOf(Color(0xFF090B16), Color(0xFF13162B), Color(0xFF1B1033))
                    )
                )
                val gridColor = Color(0xFF38BDF8).copy(alpha = 0.14f)
                val step = 36f
                var x = 0f
                while (x < w) {
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                    x += step
                }
                var y = (drift * step) % step
                while (y < h) {
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                    y += step
                }
                for (i in 0 until 14) {
                    val s = stars[i]
                    drawCircle(
                        color = Color(0xFFA855F7).copy(alpha = 0.35f),
                        radius = s.r * 1.4f,
                        center = Offset(w * s.x, h * s.y)
                    )
                }
            }

            BackgroundStyle.NONE -> Unit
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawWaveLayer(
    w: Float,
    h: Float,
    baseY: Float,
    amp: Float,
    freq: Float,
    phase: Float,
    color: Color
) {
    val path = Path()
    path.moveTo(0f, h)
    var x = 0f
    val step = (w / 28f).coerceAtLeast(10f)
    while (x <= w + step) {
        val normX = (x / w) * (2f * PI.toFloat()) * freq
        val y = baseY + sin(normX + phase) * amp
        path.lineTo(x, y)
        x += step
    }
    path.lineTo(w, h)
    path.close()
    drawPath(path = path, color = color)
}
