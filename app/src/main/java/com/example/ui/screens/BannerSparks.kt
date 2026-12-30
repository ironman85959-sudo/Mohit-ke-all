package com.example.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin
import kotlinx.coroutines.launch

private val SPARK_COLORS = listOf(Color(0xFFFFE082), Color(0xFF80D8FF), Color(0xFFFF80AB), Color.White)

/** Banner par udti chingariyan; tap karne par us jagah blast. */
@Composable
fun BannerSparks() {
    val time by rememberInfiniteTransition(label = "sparks").animateFloat(
        0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t"
    )
    val burst = remember { Animatable(1f) }
    var at by remember { mutableStateOf(Offset.Zero) }
    val scope = rememberCoroutineScope()
    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures { point ->
                at = point
                scope.launch {
                    burst.snapTo(0f)
                    burst.animateTo(1f, tween(700))
                }
            }
        }
    ) {
        repeat(22) { i ->
            val life = (time * (1 + i % 3) + i * 0.137f) % 1f
            val x = ((i * 0.618f) % 1f) * size.width + sin((life + i) * 6.28f) * 10.dp.toPx()
            drawCircle(
                SPARK_COLORS[i % SPARK_COLORS.size].copy(alpha = sin(life * 3.14f).coerceIn(0f, 1f) * 0.9f),
                radius = (1 + i % 3).dp.toPx(),
                center = Offset(x, size.height * (1f - life))
            )
        }
        val p = burst.value
        if (p < 1f) repeat(28) { i ->
            val angle = i * 6.283f / 28
            val reach = (40 + (i % 4) * 18).dp.toPx() * p
            drawCircle(
                SPARK_COLORS[i % SPARK_COLORS.size].copy(alpha = 1f - p),
                radius = (4.dp.toPx()) * (1f - p * 0.6f),
                center = at + Offset(cos(angle) * reach, sin(angle) * reach)
            )
        }
    }
}
