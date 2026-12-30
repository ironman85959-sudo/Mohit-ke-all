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
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Banner par udti chingariyan; tap karo to us jagah blast. */
@Composable
fun BannerFx() {
    val time by rememberInfiniteTransition(label = "fx").animateFloat(
        0f, 1f, infiniteRepeatable(tween(6000, easing = LinearEasing), RepeatMode.Restart), label = "t"
    )
    var tap by remember { mutableStateOf(Offset.Zero) }
    val burst = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    val colors = remember { listOf(Color(0xFFFFD54F), Color(0xFF40C4FF), Color(0xFFFF4081), Color.White) }

    Canvas(
        Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures { at ->
                tap = at
                scope.launch {
                    burst.snapTo(0f)
                    burst.animateTo(1f, tween(800))
                }
            }
        }
    ) {
        val unit = size.width / 400f
        for (i in 0 until 26) {
            val seed = (i * 0.618f) % 1f
            val y = 1f - ((time * (1 + i % 3) + seed) % 1f)
            val x = (seed + 0.03f * sin((time + seed) * 2 * PI.toFloat())) % 1f
            drawCircle(
                colors[i % colors.size].copy(alpha = 0.25f + 0.6f * y),
                (1.2f + i % 3) * unit,
                Offset(x * size.width, y * size.height)
            )
        }
        val p = burst.value
        if (p < 1f) {
            for (i in 0 until 24) {
                val angle = i * PI.toFloat() / 12f
                val far = p * (50f + (i % 4) * 18f) * unit
                drawCircle(
                    colors[i % colors.size].copy(alpha = 1f - p),
                    (4f - 2.5f * p) * unit,
                    Offset(tap.x + cos(angle) * far, tap.y + sin(angle) * far)
                )
            }
        }
    }
}
