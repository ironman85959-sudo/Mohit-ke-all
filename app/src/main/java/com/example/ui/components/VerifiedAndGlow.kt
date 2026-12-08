package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

/** Filtrom Verified: ghoomta rangeen seal + chamakta glow + safed tick. */
@Composable
fun VerifiedBadge(size: Dp = 18.dp, modifier: Modifier = Modifier) {
    val t = rememberInfiniteTransition(label = "vb")
    val rot by t.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(6000, easing = LinearEasing)), label = "rot"
    )
    val shine by t.animateFloat(
        0.55f, 1f,
        infiniteRepeatable(tween(1200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "shine"
    )
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val c = center
            drawCircle(
                brush = Brush.radialGradient(
                    listOf(Color(0xFF00E5FF).copy(alpha = 0.55f * shine), Color.Transparent),
                    center = c, radius = r
                ),
                radius = r
            )
            val path = Path()
            val n = 12
            for (i in 0 until n * 2) {
                val rad = if (i % 2 == 0) r * 0.92f else r * 0.74f
                val a = Math.toRadians(i * 180.0 / n - 90.0)
                val x = c.x + (rad * cos(a)).toFloat()
                val y = c.y + (rad * sin(a)).toFloat()
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            rotate(rot, pivot = c) {
                drawPath(
                    path,
                    Brush.sweepGradient(
                        listOf(
                            Color(0xFF00E5FF), Color(0xFF7C4DFF), Color(0xFFFF4081),
                            Color(0xFFFFD740), Color(0xFF00E5FF)
                        ),
                        center = c
                    )
                )
            }
        }
        Icon(Icons.Rounded.Check, contentDescription = "Filtrom Verified", tint = Color.White, modifier = Modifier.size(size * 0.6f))
    }
}

/** Glow perk: rangeen ghoomti outline + dhadakta glow (draw phase me, recomposition nahi). */
@Composable
fun rememberGlowModifier(enabled: Boolean, shape: Shape, radius: Dp = 12.dp): Modifier {
    if (!enabled) return Modifier
    val t = rememberInfiniteTransition(label = "glow")
    val hue by t.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(5000, easing = LinearEasing)), label = "hue"
    )
    val pulse by t.animateFloat(
        0.35f, 1f,
        infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse"
    )
    return Modifier.drawBehind {
        val c1 = Color.hsv(hue, 0.8f, 1f)
        val c2 = Color.hsv((hue + 120f) % 360f, 0.8f, 1f)
        val c3 = Color.hsv((hue + 240f) % 360f, 0.8f, 1f)
        val brush = Brush.sweepGradient(listOf(c1, c2, c3, c1), center = Offset(size.width / 2f, size.height / 2f))
        val outline = shape.createOutline(size, layoutDirection, this)
        val rp = radius.toPx()
        for (i in 1..5) {
            drawOutline(outline, brush, alpha = pulse * 0.22f / i, style = Stroke(width = rp * i / 2.5f))
        }
        drawOutline(outline, brush, alpha = 0.95f, style = Stroke(width = 3.dp.toPx()))
    }
}

/** Avatar ke liye: glow + halka dhadakna. */
@Composable
fun rememberAvatarGlow(enabled: Boolean): Modifier {
    if (!enabled) return Modifier
    val t = rememberInfiniteTransition(label = "av")
    val s by t.animateFloat(
        1f, 1.06f,
        infiniteRepeatable(tween(1300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "s"
    )
    return Modifier.scale(s).then(rememberGlowModifier(true, CircleShape, 10.dp))
}

/** Naam: glow wale user ka naam rangeen gradient me badalta rehta hai. */
@Composable
fun GlowName(text: String, glow: Boolean, modifier: Modifier = Modifier) {
    val style = MaterialTheme.typography.titleLarge
    if (!glow) {
        Text(text, style = style, fontWeight = FontWeight.ExtraBold, modifier = modifier)
        return
    }
    val t = rememberInfiniteTransition(label = "nm")
    val hue by t.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "h"
    )
    val brush = Brush.linearGradient(
        listOf(
            Color.hsv(hue, 0.75f, 1f),
            Color.hsv((hue + 120f) % 360f, 0.75f, 1f),
            Color.hsv((hue + 240f) % 360f, 0.75f, 1f)
        )
    )
    Text(text, style = style.copy(brush = brush), fontWeight = FontWeight.ExtraBold, modifier = modifier)
}
