package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** Instagram jaisa: double tap par like aur uchhalta hua dil. */
@Composable
fun DoubleTapLike(
    liked: Boolean,
    onLike: () -> Unit,
    modifier: Modifier = Modifier,
    onTap: () -> Unit = {},
    content: @Composable BoxScope.() -> Unit
) {
    var taps by remember { mutableStateOf(0) }
    val isLiked by rememberUpdatedState(liked)
    val like by rememberUpdatedState(onLike)
    val tap by rememberUpdatedState(onTap)
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        alpha.snapTo(1f)
        scale.snapTo(0.2f)
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy, stiffness = Spring.StiffnessMedium))
        delay(250)
        alpha.animateTo(0f, tween(250))
    }
    Box(
        modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = { tap() },
                onDoubleTap = { if (!isLiked) like(); taps++ }
            )
        }
    ) {
        content()
        Icon(
            Icons.Rounded.Favorite,
            contentDescription = null,
            tint = Color(0xFFFF2D55),
            modifier = Modifier.align(Alignment.Center).size(110.dp).graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            }
        )
    }
}
