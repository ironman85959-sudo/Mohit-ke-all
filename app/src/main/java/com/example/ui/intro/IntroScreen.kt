package com.example.ui.intro

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import com.example.ui.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.util.AppLang
import com.example.util.AutoText
import com.example.util.L
import com.example.util.LowRam
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Pehli baar app khulne par intro. Home se "Tour" dabakar dobara bhi dikh sakta hai. */
object Intro {
    private fun prefs(c: Context) = c.getSharedPreferences("intro", Context.MODE_PRIVATE)
    var replay by mutableStateOf(false)
    fun seen(c: Context) = prefs(c).getBoolean("seen_v2", false)
    fun markSeen(c: Context) = prefs(c).edit().putBoolean("seen_v2", true).apply()
}

@Composable
fun IntroGate(content: @Composable () -> Unit) {
    val context = LocalContext.current
    var first by remember { mutableStateOf(!Intro.seen(context)) }
    if (!AppLang.chosen) {
        LanguagePicker()
    } else if (first || Intro.replay) {
        IntroScreen {
            Intro.markSeen(context)
            first = false
            Intro.replay = false
        }
    } else {
        content()
    }
}

/** First screen on a new install: pick the app's language. */
@Composable
private fun LanguagePicker() {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().background(Color(0xFF07071A)).safeDrawingPadding().padding(20.dp)) {
        Icon(Icons.Rounded.Translate, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
        Spacer(Modifier.height(12.dp))
        Text("Choose your language", color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Black)
        Text("भाषा चुनें · Elige tu idioma · اختر لغتك", color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp)
        Spacer(Modifier.height(16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            AppLang.options.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (code, name) ->
                        val on = AppLang.code == code
                        Box(
                            Modifier.weight(1f).height(56.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (on) Color(0xFF7C3AED) else Color.White.copy(alpha = 0.10f))
                                .clickable { AppLang.set(context, code); AppLang.hold() },
                            contentAlignment = Alignment.Center
                        ) { androidx.compose.material3.Text(name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        if (AppLang.code != "en" && AppLang.code != "hing") Text(
            when {
                AutoText.ready -> "✓"
                AutoText.failed -> "Connect to the internet once to download this language."
                else -> "Downloading language…"
            },
            color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, modifier = Modifier.padding(vertical = 8.dp)
        )
        Button(
            onClick = { AppLang.confirm(context) },
            colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF12102E)),
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) { Text(L("Continue", "Aage badho"), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
    }
}

private class Chip(val icon: ImageVector, val label: String)

private class Page(
    val icon: ImageVector,
    val a: Color,
    val b: Color,
    val art: Int?,
    val title: String,
    val text: String,
    val chips: List<Chip>
)

private fun pages() = listOf(
    Page(
        Icons.Rounded.Movie, Color(0xFF7C3AED), Color(0xFFEC4899), null,
        L("Reel Studio", "Reel Studio"),
        L("Shoot, edit and post reels in one place.", "Ek hi jagah reel banao, edit karo, daalo."),
        listOf(
            Chip(Icons.Rounded.ContentCut, L("Cut and layers", "Cut aur layers")),
            Chip(Icons.Rounded.AutoFixHigh, L("Effects and colour", "Effects aur colour")),
            Chip(Icons.Rounded.MusicNote, L("Sound", "Sound")),
            Chip(Icons.Rounded.CloudUpload, L("Background upload", "Background upload"))
        )
    ),
    Page(
        Icons.Rounded.DynamicFeed, Color(0xFF2563EB), Color(0xFF06B6D4), null,
        L("Posts and stories", "Posts aur stories"),
        L("Show your day to friends.", "Apna din dosto ko dikhao."),
        listOf(
            Chip(Icons.Rounded.PhotoLibrary, L("Photo posts", "Photo posts")),
            Chip(Icons.Rounded.Poll, L("Polls", "Polls")),
            Chip(Icons.Rounded.AddCircle, L("24 hour stories", "24 ghante ki story")),
            Chip(Icons.Rounded.Group, L("Close friends", "Close friends"))
        )
    ),
    Page(
        Icons.Rounded.Forum, Color(0xFFE11D48), Color(0xFF8B5CF6), null,
        L("Chat, calls and live", "Chat, call aur live"),
        L("Stay close to your people.", "Apno se jude raho."),
        listOf(
            Chip(Icons.Rounded.Call, L("Audio calls", "Audio call")),
            Chip(Icons.Rounded.Videocam, L("Video calls", "Video call")),
            Chip(Icons.Rounded.Mic, L("Voice messages", "Voice message")),
            Chip(Icons.Rounded.LiveTv, L("Go live", "Live aao"))
        )
    ),
    Page(
        Icons.Rounded.AutoAwesome, Color(0xFF6366F1), Color(0xFF14B8A6), null,
        L("Dreams", "Sapne"),
        L("Share a goal and let people cheer you on.", "Apna sapna share karo, log cheer karenge."),
        listOf(
            Chip(Icons.Rounded.Flag, L("Set a goal", "Goal rakho")),
            Chip(Icons.Rounded.TrendingUp, L("Post progress", "Progress daalo")),
            Chip(Icons.Rounded.Favorite, L("Get support", "Support pao")),
            Chip(Icons.Rounded.LocalFireDepartment, L("Daily streak", "Daily streak"))
        )
    ),
    Page(
        Icons.Rounded.SportsEsports, Color(0xFF0EA5E9), Color(0xFF22C55E), null,
        L("Arcade", "Arcade"),
        L("Play games and climb the monthly leaderboard.", "Game khelo aur monthly leaderboard me upar aao."),
        listOf(
            Chip(Icons.Rounded.Games, L("Offline games", "Offline games")),
            Chip(Icons.Rounded.EmojiEvents, L("Leaderboard", "Leaderboard")),
            Chip(Icons.Rounded.MonetizationOn, L("Win coins", "Coins jeeto")),
            Chip(Icons.Rounded.MilitaryTech, L("Winner badge", "Winner badge"))
        )
    ),
    Page(
        Icons.Rounded.Storefront, Color(0xFFF59E0B), Color(0xFFEF4444), null,
        L("Make it yours", "Apna bana lo"),
        L("Banners, themes and fonts for your profile and app.", "Profile aur app ke liye banner, theme aur font."),
        listOf(
            Chip(Icons.Rounded.Image, L("Art banners", "Art banner")),
            Chip(Icons.Rounded.Palette, L("Themes", "Themes")),
            Chip(Icons.Rounded.TextFields, L("Fonts", "Fonts")),
            Chip(Icons.Rounded.Wallpaper, L("Chat wallpapers", "Chat wallpaper"))
        )
    ),
    Page(
        Icons.Rounded.Redeem, Color(0xFFFF3B5C), Color(0xFF8B5CF6), R.drawable.ic_airdrop,
        L("Airdrops and rewards", "Airdrop aur inaam"),
        L("Special drops can land right in your account.", "Khaas drop seedha aapke account me gir sakta hai."),
        listOf(
            Chip(Icons.Rounded.Redeem, L("Airdrops", "Airdrop")),
            Chip(Icons.Rounded.TaskAlt, L("Daily tasks", "Roz ke tasks")),
            Chip(Icons.Rounded.PersonAdd, L("Invite friends", "Dost bulao")),
            Chip(Icons.Rounded.CardGiftcard, L("Send gifts", "Gift bhejo"))
        )
    ),
    Page(
        Icons.Rounded.Shield, Color(0xFF0F766E), Color(0xFF3B82F6), null,
        L("Your space, your rules", "Aapki jagah, aapke niyam"),
        L("You decide who sees you.", "Kaun dekhe, ye aap tay karo."),
        listOf(
            Chip(Icons.Rounded.Pin, L("App and chat PIN", "App aur chat PIN")),
            Chip(Icons.Rounded.Lock, L("Private account", "Private account")),
            Chip(Icons.Rounded.Block, L("Block and report", "Block aur report")),
            Chip(Icons.Rounded.Translate, L("Your language", "Apni language"))
        )
    )
)

@Composable
fun IntroScreen(onDone: () -> Unit) {
    val list = pages()
    var splash by rememberSaveable { mutableStateOf(true) }
    // one extra page at the end: everything together
    val pager = rememberPagerState { list.size + 1 }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val low = remember { LowRam.isLow(context) }
    val current = pager.currentPage
    val page = list[current.coerceAtMost(list.lastIndex)]
    fun go(i: Int) {
        scope.launch { if (low) pager.scrollToPage(i) else pager.animateScrollToPage(i) }
    }
    BackHandler { if (!splash && current > 0) go(current - 1) else onDone() }

    Box(Modifier.fillMaxSize().background(Color(0xFF07071A))) {
        // Two soft colour glows; drawn once per page, so weak phones stay smooth
        Canvas(Modifier.fillMaxSize()) {
            val top = Offset(0f, 0f)
            drawCircle(Brush.radialGradient(listOf(page.a.copy(alpha = 0.5f), Color.Transparent), top, size.width), size.width, top)
            val end = Offset(size.width, size.height)
            drawCircle(Brush.radialGradient(listOf(page.b.copy(alpha = 0.4f), Color.Transparent), end, size.width), size.width, end)
        }

        if (splash) {
            Splash { splash = false }
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding().padding(bottom = 16.dp)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    repeat(list.size + 1) { i ->
                        Box(Modifier.weight(1f).height(4.dp).background(Color.White.copy(alpha = if (i <= current) 1f else 0.25f), CircleShape))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Filtrom", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDone) { Text(L("Skip", "Skip"), color = Color.White.copy(alpha = 0.8f)) }
                }
                HorizontalPager(pager, Modifier.weight(1f)) { i ->
                    if (i < list.size) FeaturePage(list[i], current == i, low) else AllPage(list) { go(it) }
                }
                val last = current == list.size
                Button(
                    onClick = { if (last) onDone() else go(current + 1) },
                    colors = ButtonDefaults.buttonColors(containerColor = Color.White, contentColor = Color(0xFF12102E)),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).height(56.dp)
                ) {
                    Text(if (last) L("Get started", "Shuru karo") else L("Next", "Aage"), fontSize = 17.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

/** A hero card with the feature's icon, then its four tools as tiles. */
@Composable
private fun FeaturePage(page: Page, active: Boolean, low: Boolean) {
    val enter = remember { Animatable(if (low) 1f else 0f) }
    LaunchedEffect(active) {
        if (!low) {
            if (active) enter.animateTo(1f, tween(550, easing = FastOutSlowInEasing)) else enter.snapTo(0f)
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier.fillMaxWidth().height(190.dp).clip(RoundedCornerShape(32.dp))
                .background(Brush.linearGradient(listOf(page.a, page.b)))
                .border(1.dp, Color.White.copy(alpha = 0.3f), RoundedCornerShape(32.dp)),
            contentAlignment = Alignment.Center
        ) {
            Box(Modifier.align(Alignment.TopEnd).offset(36.dp, (-36).dp).size(130.dp).background(Color.White.copy(alpha = 0.14f), CircleShape))
            Box(Modifier.align(Alignment.BottomStart).offset((-30).dp, 40.dp).size(120.dp).background(Color.Black.copy(alpha = 0.12f), CircleShape))
            Box(
                Modifier.size(120.dp).graphicsLayer { scaleX = 0.6f + 0.4f * enter.value; scaleY = scaleX }
                    .background(Color.White.copy(alpha = if (page.art != null) 0.95f else 0.2f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (page.art != null) Image(painterResource(page.art), contentDescription = null, modifier = Modifier.size(92.dp))
                else Icon(page.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(68.dp))
            }
        }
        Spacer(Modifier.height(20.dp))
        Text(page.title, color = Color.White, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(page.text, color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(18.dp))
        page.chips.chunked(2).forEachIndexed { row, chips ->
            Row(
                Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(bottom = 10.dp)
                    .graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * (60f + row * 50f) },
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                chips.forEach { chip ->
                    Column(
                        Modifier.weight(1f).fillMaxHeight().background(Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp)).padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(Modifier.size(38.dp).background(Brush.linearGradient(listOf(page.a, page.b)), RoundedCornerShape(12.dp)), Alignment.Center) {
                            Icon(chip.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
                        }
                        Text(chip.label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun AllPage(list: List<Page>, open: (Int) -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(L("Everything in one app", "Sab kuch ek app me"), color = Color.White, fontSize = 28.sp, lineHeight = 34.sp, fontWeight = FontWeight.Black, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(L("Tap any tile to see it again.", "Dobara dekhne ke liye tile dabao."), color = Color.White.copy(alpha = 0.75f), fontSize = 14.sp, textAlign = TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        list.indices.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max).padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { i ->
                    val p = list[i]
                    Column(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp))
                            .background(Brush.linearGradient(listOf(p.a, p.b))).clickable { open(i) }.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(p.icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(28.dp))
                        Text(p.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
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
            Text(L("Create. Play. Share.", "Banao. Khelo. Share karo."), color = Color.White.copy(alpha = 0.75f), fontSize = 15.sp)
        }
    }
}
