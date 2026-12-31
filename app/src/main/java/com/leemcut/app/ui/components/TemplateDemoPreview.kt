package com.leemcut.app.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.leemcut.app.data.TemplateItem
import com.leemcut.app.data.VideoEffectType
import com.leemcut.app.ui.theme.LeemColors
import kotlin.math.PI
import kotlin.math.sin

/**
 * Live looping visual demo preview for each video template.
 * Shows simulated beat-synced clip cuts, filter color grading,
 * zoom/motion ramp, speed curve overlay, and animated progress bar
 * without bloating the APK with heavy MP4 demo files.
 */
@Composable
fun TemplateDemoPreview(
    template: TemplateItem,
    height: Dp = 150.dp,
    modifier: Modifier = Modifier
) {
    val transition = rememberInfiniteTransition(label = "tpl_demo_${template.id}")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "tpl_progress"
    )
    val pulse by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 680, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "tpl_pulse"
    )

    val activeClipIndex = ((progress * template.clipCount).toInt()).coerceIn(0, template.clipCount - 1)
    val baseColor = Color(template.accentColorHex)
    val secondaryColor = when (activeClipIndex % 3) {
        0 -> Color(0xFF0F172A)
        1 -> baseColor.copy(alpha = 0.55f)
        else -> Color(0xFF1E1B4B)
    }
    val beatScale = 1f + (if (template.effect == VideoEffectType.FLASH_WHITE) pulse * 0.08f else sin(progress * 2f * PI.toFloat()) * 0.04f)
    val flashAlpha = if (template.effect == VideoEffectType.FLASH_WHITE && (progress * template.clipCount) % 1f < 0.12f) 0.42f else 0f

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(12.dp))
            .background(Brush.linearGradient(listOf(baseColor, secondaryColor, Color(0xFF09090B))))
    ) {
        // Animated simulated video background + speed curve wave
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    scaleX = beatScale
                    scaleY = beatScale
                }
        ) {
            val w = size.width
            val h = size.height

            // Moving light sweep simulating camera pan
            val sweepX = w * progress
            drawCircle(
                color = Color.White.copy(alpha = 0.18f),
                radius = h * 0.55f,
                center = Offset(sweepX, h * (0.4f + 0.15f * sin(progress * 6.28f)))
            )

            // Secondary ambient glow
            drawCircle(
                color = LeemColors.Mint.copy(alpha = 0.2f),
                radius = h * 0.4f,
                center = Offset(w - sweepX * 0.7f, h * 0.7f)
            )

            // VHS scanlines if VHS glitch template
            if (template.effect == VideoEffectType.VHS_GLITCH) {
                val step = 12f
                var y = (pulse * step)
                while (y < h) {
                    drawLine(
                        color = Color.White.copy(alpha = 0.09f),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.5f
                    )
                    y += step
                }
            }

            // Speed curve visualization at bottom
            val pts = template.speedCurve.points
            if (pts.size >= 2) {
                val path = Path()
                pts.forEachIndexed { idx, value ->
                    val x = w * (idx.toFloat() / (pts.size - 1))
                    val norm = (value / 3.2f).coerceIn(0.05f, 0.95f)
                    val y = h - norm * (h * 0.35f) - 10f
                    if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, color = LeemColors.Mint.copy(alpha = 0.65f), style = Stroke(width = 3f))
            }
        }

        // Flash overlay for beat-sync transitions
        if (flashAlpha > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.White.copy(alpha = flashAlpha))
            )
        }

        // Center animated title preview
        Column(
            modifier = Modifier
                .align(Alignment.Center)
                .graphicsLayer {
                    scaleX = 0.95f + pulse * 0.08f
                    scaleY = 0.95f + pulse * 0.08f
                },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = template.title.uppercase(),
                color = Color.White,
                fontSize = 13.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 1.sp
            )
            Text(
                text = "CLIP ${activeClipIndex + 1}/${template.clipCount} • ${template.filter.label}",
                color = LeemColors.Mint,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Top badges
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.PlayArrow, null, tint = LeemColors.Mint, modifier = Modifier.size(11.dp))
                    Text("DEMO", color = Color.White, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                }
            }
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    "${template.aspectRatio.label} • ${template.durationSec}s",
                    color = Color.White,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // Clip progress bar along the bottom
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .align(Alignment.BottomCenter),
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            repeat(template.clipCount.coerceAtLeast(1)) { idx ->
                val fill = when {
                    idx < activeClipIndex -> 1f
                    idx == activeClipIndex -> ((progress * template.clipCount) - idx).coerceIn(0f, 1f)
                    else -> 0f
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(3.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(Color.White.copy(alpha = 0.3f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(fill)
                            .height(3.dp)
                            .background(LeemColors.Mint)
                    )
                }
            }
        }
    }
}
