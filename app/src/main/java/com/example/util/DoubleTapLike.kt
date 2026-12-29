package com.example.util

import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Ek tap = onTap, double tap = like (pehle se like ho to hataya nahi jata). */
@Composable
fun DoubleTapLikeBox(
    liked: Boolean,
    onLike: () -> Unit,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val likedNow by rememberUpdatedState(liked)
    val like by rememberUpdatedState(onLike)
    val tap by rememberUpdatedState(onTap)
    var burst by remember { mutableStateOf(0) }
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(burst) {
        if (burst > 0) {
            show = true
            delay(700)
            show = false
        }
    }
    Box(
        modifier = modifier.pointerInput(Unit) {
            detectTapGestures(
                onTap = { tap() },
                onDoubleTap = {
                    if (!likedNow) like()
                    burst++
                }
            )
        }
    ) {
        content()
        if (show) androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.Favorite, contentDescription = null, tint = androidx.compose.ui.graphics.Color(0xFFFF3B5C), modifier = Modifier.align(Alignment.Center).size(96.dp))
    }
}
