package com.example.ui.intro

import androidx.compose.runtime.State
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.Icons
import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.L
import com.example.util.LowRam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pehli baar app khulne par intro. Home se "Tour" dabakar dobara bhi dikh sakta hai. */
object Intro {
    private fun prefs(c: Context) = c.getSharedPreferences("intro", Context.MODE_PRIVATE)
    var replay by mutableStateOf(false)
    fun seen(c: Context) = prefs(c).getBoolean("seen_v1", false)
    fun markSeen(c: Context) = prefs(c).edit().putBoolean("seen_v1", true).apply()
}

@Composable
fun IntroGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var first by remember { mutableStateOf(!Intro.seen(context)) }
    if (first || Intro.replay) {
        IntroScreen {
            Intro.markSeen(context)
            first = false
            Intro.replay = false
        }
    } else {
        content()
    }
}

private class Feature(
    val icon: ImageVector,
    val title: String,
    val text: String,
    val points: List<String>,
    val a: Color,
    val b: Color
)

private fun features() = listOf(
    Feature(Icons.Rounded.Movie, "Reel Studio", L("Edit reels right inside the app.", "App ke andar hi reel edit karo."),
        listOf(L("Green screen and layers", "Green screen aur layers"), L("Cuts, effects, colour and motion", "Cut, effects, colour aur motion"), L("Upload continues in the background", "Upload background me chalta hai")), Color(0xFF7C3AED), Color(0xFFEC4899)),
    Feature(Icons.Rounded.SportsEsports, "Arcade", L("Play games and climb the monthly leaderboard.", "Game khelo aur monthly leaderboard me upar aao."),
        listOf("Flappy, Snake, Fighter Jet", L("Monthly leaderboard", "Har mahine leaderboard"), L("Rewards for the top player", "Top player ko reward")), Color(0xFF0EA5E9), Color(0xFF22C55E)),
    Feature(Icons.Rounded.Storefront, L("Coins and Store", "Coins aur Store"), L("Earn coins and make your profile yours.", "Coins kamao aur profile apni banao."),
        listOf(L("Daily tasks", "Roz ke tasks"), L("Banners, themes and wallpapers", "Banner, theme aur wallpaper"), L("Send gifts to friends", "Dosto ko gift bhejo")), Color(0xFFF59E0B), Color(0xFFEF4444)),
    Feature(Icons.Rounded.AutoAwesome, "Dreams", L("Share a goal and let people cheer you on.", "Apna sapna share karo, log cheer karenge."),
        listOf(L("Post your progress", "Progress daalte raho"), L("Get support and comments", "Support aur comments pao")), Color(0xFF6366F1), Color(0xFF06B6D4)),
    Feature(Icons.Rounded.Forum, L("Chat, Calls and Live", "Chat, Call aur Live"), L("Stay close to your people.", "Apno se jude raho."),
        listOf(L("Audio and video calls", "Audio aur video call"), L("Disappearing messages", "Gayab hone wale message"), L("Go live, post stories and polls", "Live aao, story aur poll lagao")), Color(0xFFE11D48), Color(0xFF8B5CF6)),
    Feature(Icons.Rounded.Shield, L("Your space, your rules", "Aapki jagah, aapke niyam"), L("You decide who sees you.", "Kaun dekhe, ye aap tay karo."),
        listOf(L("Private account", "Private account"), L("App lock", "App lock"), L("Block and report", "Block aur report")), Color(0xFF0F766E), Color(0xFF3B82F6))
)

@Composable
fun IntroScreen(onDone: () -> Unit) {
    val list = remember { features() }
    var splash by rememberSaveable { mutableStateOf(true) }
    val pager = rememberPagerState { list.size }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val low = remember { LowRam.isLow(context) }
    // Low-RAM phones get a still background, so nothing redraws every frame
    var drift: State<Float> = remember { mutableStateOf(0.3f) }
    var pulse: State<Float> = remember { mutableStateOf(1f) }
    if (!low) {
        val motion = rememberInfiniteTransition(label = "intro")
        drift = motion.animateFloat(0f, 1f, infiniteRepeatable(tween(9000, easing = LinearEasing)), label = "drift")
        pulse = motion.animateFloat(0.94f, 1.06f, infiniteRepeatable(tween(1100, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "pulse")
    }
    val page = list[pager.currentPage]
    BackHandler { onDone() }

    Box(Modifier.fillMaxSize().background(Color(0xFF07071A))) {
        // Udte hue roshni ke gole
        Canvas(Modifier.fillMaxSize()) {
            for (i in 0 until if (low) 8 else 22) {
                val x = ((i * 0.381f) % 1f) * size.width
                val y = (1f - ((i * 0.137f + drift.value * (1 + i % 3)) % 1f)) * size.height
                drawCircle(if (i % 2 == 0) page.a else page.b, radius = (3 + i % 5) * density, center = Offset(x, y), alpha = 0.45f)
            }
            drawCircle(Brush.radialGradient(listOf(page.a.copy(alpha = 0.55f), Color.Transparent), Offset(0f, 0f), size.width), size.width, Offset(0f, 0f))
            val corner = Offset(size.width, size.height)
            drawCircle(Brush.radialGradient(listOf(page.b.copy(alpha = 0.45f), Color.Transparent), corner, size.width), size.width, corner)
        }

        if (splash) {
            Splash { splash = false }
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Filtrom", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDone) { Text("Skip", color = Color.White.copy(alpha = 0.8f)) }
                }
                HorizontalPager(pager, Modifier.weight(1f)) { i ->
                    val f = list[i]
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp).graphicsLayer {
                            val off = ((pager.currentPage - i) + pager.currentPageOffsetFraction).coerceIn(-1f, 1f)
                            val away = kotlin.math.abs(off)
                            alpha = 1f - away * 0.7f
                            scaleX = 1f - away * 0.2f
                            scaleY = 1f - away * 0.2f
                            rotationY = off * 35f
                        },
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Spacer(Modifier.height(16.dp))
                        Box(
                            Modifier.size(170.dp)
                                .graphicsLayer { scaleX = pulse.value; scaleY = pulse.value }
                                .background(Brush.linearGradient(listOf(f.a, f.b)), CircleShape)
                                .border(6.dp, Color.White.copy(alpha = 0.18f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(f.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(84.dp)) }
                        Spacer(Modifier.height(28.dp))
                        Text(f.title, color = Color.White, fontSize = 30.sp, lineHeight = 36.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(8.dp))
                        Text(f.text, color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp, textAlign = TextAlign.Center)
                        Spacer(Modifier.height(20.dp))
                        f.points.forEach { p ->
                            Text(
                                p, color = Color.White, fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)
                                    .background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(16.dp))
                                    .padding(horizontal = 16.dp, vertical = 12.dp)
                            )
                        }
                    }
                }
                Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(list.size) { i ->
                        Box(Modifier.height(8.dp).width(if (i == pager.currentPage) 26.dp else 8.dp)
                            .background(Color.White.copy(alpha = if (i == pager.currentPage) 1f else 0.35f), CircleShape))
                    }
                }
                val last = pager.currentPage == list.lastIndex
                Button(
                    onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF12102E)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(56.dp)
                ) {
                    Text(if (last) L("Get started", "Shuru karo") else L("Next", "Aage"), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun Splash(onEnd: () -> Unit) {
    val scale = remember { Animatable(0f) }
    val turn = remember { Animatable(-220f) }
    val text = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessLow)) }
        turn.animateTo(0f, tween(900, easing = FastOutSlowInEasing))
        text.animateTo(1f, tween(600))
        delay(900)
        onEnd()
    }
    Column(Modifier.fillMaxSize(), Arrangement.Center, Alignment.CenterHorizontally) {
        Box(
            Modifier.size(140.dp)
                .graphicsLayer { scaleX = scale.value; scaleY = scale.value; rotationZ = turn.value }
                .background(Brush.linearGradient(listOf(Color(0xFF7C3AED), Color(0xFFEC4899), Color(0xFFF59E0B))), RoundedCornerShape(40.dp)),
            contentAlignment = Alignment.Center
        ) { Text("F", color = Color.White, fontSize = 84.sp, fontWeight = FontWeight.Black) }
        Spacer(Modifier.height(24.dp))
        Column(
            Modifier.graphicsLayer { alpha = text.value; translationY = (1f - text.value) * 60f },
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("FILTROM", color = Color.White, fontSize = 38.sp, letterSpacing = 8.sp, fontWeight = FontWeight.Black)
            Text("Create · Play · Share", color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
        }
    }
}
