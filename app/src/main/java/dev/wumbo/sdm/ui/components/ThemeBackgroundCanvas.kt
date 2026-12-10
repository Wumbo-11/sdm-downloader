package dev.wumbo.sdm.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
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
            animation = tween(durationMillis = 10000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bgPhase"
    )
    val drift by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 6500, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "bgDrift"
    )

    val stars = remember {
        val rng = Random(42)
        List(32) {
            StarPoint(
                x = rng.nextFloat(),
                y = rng.nextFloat() * 0.76f,
                r = 1.1f + rng.nextFloat() * 2.0f,
                phase = rng.nextFloat() * 6.28f
            )
        }
    }

    // Zero-allocation per frame using drawWithCache + reused Path instances
    Box(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val p1 = Path()
                val p2 = Path()
                val p3 = Path()

                val bgBrush = when (style) {
                    BackgroundStyle.STARRY_DUNES -> Brush.verticalGradient(
                        listOf(Color(0xFF12101B), Color(0xFF231C30), Color(0xFF3A2838))
                    )
                    BackgroundStyle.OCEAN_WAVES -> Brush.verticalGradient(
                        listOf(Color(0xFF0A141E), Color(0xFF0D2333), Color(0xFF0E384A))
                    )
                    BackgroundStyle.MOON_RAIN -> Brush.verticalGradient(
                        listOf(Color(0xFF0B101C), Color(0xFF121C2E), Color(0xFF16273B))
                    )
                    BackgroundStyle.AURORA -> Brush.verticalGradient(
                        listOf(Color(0xFF071119), Color(0xFF0B1F2A), Color(0xFF12152E))
                    )
                    BackgroundStyle.CYBER_GRID -> Brush.verticalGradient(
                        listOf(Color(0xFF090B16), Color(0xFF13162B), Color(0xFF1B1033))
                    )
                    BackgroundStyle.NONE -> Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
                }

                onDrawBehind {
                    val w = size.width
                    val h = size.height
                    drawRect(brush = bgBrush)

                    when (style) {
                        BackgroundStyle.STARRY_DUNES -> {
                            val mc = Offset(w * 0.80f, h * 0.24f)
                            drawCircle(Color(0xFFE7D3A3).copy(alpha = 0.20f), 32f, mc)
                            drawCircle(Color(0xFFE7D3A3).copy(alpha = 0.85f), 18f, mc)
                            drawCircle(Color(0xFF1A1526), 15f, Offset(mc.x + 6f, mc.y - 4f))

                            for (s in stars) {
                                val a = 0.25f + 0.65f * ((sin(phase + s.phase) + 1f) * 0.5f)
                                drawCircle(Color.White.copy(alpha = a), s.r, Offset(w * s.x, h * s.y))
                            }
                            drawWaveCached(p1, w, h, h * 0.68f, 14f, 1.4f, phase * 0.4f, Color(0xFF42304A).copy(alpha = 0.7f))
                            drawWaveCached(p2, w, h, h * 0.78f, 16f, 1.8f, -phase * 0.5f, Color(0xFF6B4845).copy(alpha = 0.75f))
                            drawWaveCached(p3, w, h, h * 0.88f, 12f, 1.2f, phase * 0.6f, Color(0xFF915C3F).copy(alpha = 0.85f))
                        }

                        BackgroundStyle.OCEAN_WAVES -> {
                            for (i in 0 until 14) {
                                val s = stars[i]
                                val yFrac = (s.y + 1f - drift * (0.4f + (i % 3) * 0.2f)) % 1f
                                drawCircle(Color(0xFF80DEEA).copy(alpha = 0.22f), s.r * 1.3f, Offset(w * s.x, h * yFrac))
                            }
                            drawWaveCached(p1, w, h, h * 0.66f, 13f, 1.7f, phase, Color(0xFF13485C).copy(alpha = 0.65f))
                            drawWaveCached(p2, w, h, h * 0.77f, 15f, 2.1f, phase + 1.5f, Color(0xFF17607A).copy(alpha = 0.72f))
                            drawWaveCached(p3, w, h, h * 0.88f, 11f, 1.4f, phase + 3.0f, Color(0xFF1C7A94).copy(alpha = 0.82f))
                        }

                        BackgroundStyle.MOON_RAIN -> {
                            val mc = Offset(w * 0.82f, h * 0.23f)
                            drawCircle(Color(0xFFD6CEAE).copy(alpha = 0.16f), 34f, mc)
                            drawCircle(Color(0xFFD6CEAE).copy(alpha = 0.88f), 19f, mc)

                            for (s in stars) {
                                val a = 0.2f + 0.55f * ((sin(phase + s.phase) + 1f) * 0.5f)
                                drawCircle(Color.White.copy(alpha = a), s.r * 0.85f, Offset(w * s.x, h * s.y))
                            }
                            for (i in 0 until 18) {
                                val s = stars[i]
                                val x = w * s.x
                                val y = ((s.y + drift * 1.4f) % 1f) * h
                                drawLine(Color(0xFF90CAF9).copy(alpha = 0.24f), Offset(x, y), Offset(x - 4f, y + 15f), 1.5f)
                            }
                            drawWaveCached(p1, w, h, h * 0.76f, 11f, 1.6f, phase * 0.7f, Color(0xFF1B2E45).copy(alpha = 0.85f))
                            drawWaveCached(p2, w, h, h * 0.87f, 9f, 2.0f, -phase * 0.8f, Color(0xFF132236).copy(alpha = 0.92f))
                        }

                        BackgroundStyle.AURORA -> {
                            for (s in stars) {
                                val a = 0.2f + 0.6f * ((sin(phase + s.phase) + 1f) * 0.5f)
                                drawCircle(Color.White.copy(alpha = a), s.r * 0.9f, Offset(w * s.x, h * s.y))
                            }
                            drawWaveCached(p1, w, h, h * 0.35f, 24f, 1.3f, phase, Color(0xFF00E5FF).copy(alpha = 0.14f))
                            drawWaveCached(p2, w, h, h * 0.48f, 22f, 1.7f, phase + 2.1f, Color(0xFF00E676).copy(alpha = 0.12f))
                            drawWaveCached(p3, w, h, h * 0.62f, 18f, 1.5f, -phase, Color(0xFF7C4DFF).copy(alpha = 0.14f))
                        }

                        BackgroundStyle.CYBER_GRID -> {
                            val gridColor = Color(0xFF38BDF8).copy(alpha = 0.14f)
                            val step = 42f
                            var x = 0f
                            while (x < w) {
                                drawLine(gridColor, Offset(x, 0f), Offset(x, h), 1f)
                                x += step
                            }
                            var y = (drift * step) % step
                            while (y < h) {
                                drawLine(gridColor, Offset(0f, y), Offset(w, y), 1f)
                                y += step
                            }
                            for (i in 0 until 12) {
                                val s = stars[i]
                                drawCircle(Color(0xFFA855F7).copy(alpha = 0.35f), s.r * 1.4f, Offset(w * s.x, h * s.y))
                            }
                        }

                        BackgroundStyle.NONE -> Unit
                    }
                }
            }
    )
}

private fun DrawScope.drawWaveCached(
    path: Path,
    w: Float,
    h: Float,
    baseY: Float,
    amp: Float,
    freq: Float,
    phase: Float,
    color: Color
) {
    path.reset()
    path.moveTo(0f, h)
    val steps = 16
    val dx = w / steps
    for (i in 0..steps) {
        val x = i * dx
        val normX = (x / w) * (2f * PI.toFloat()) * freq
        val y = baseY + sin(normX + phase) * amp
        path.lineTo(x, y)
    }
    path.lineTo(w, h)
    path.close()
    drawPath(path = path, color = color)
}
