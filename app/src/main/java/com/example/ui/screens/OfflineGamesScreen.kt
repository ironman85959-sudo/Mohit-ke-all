package com.example.ui.screens

import com.example.util.L
import androidx.activity.compose.BackHandler
import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.model.ArcadeGame
import com.example.data.repository.GamesRepository
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.ui.theme.FiltromAmber
import com.example.ui.theme.FiltromEmerald
import com.example.ui.theme.FiltromRed
import com.example.ui.viewmodel.FiltromViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.abs
import kotlin.random.Random

@Composable
fun OfflineGamesScreen(
    vm: FiltromViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val localPrefs by vm.localPrefs.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val repo = remember { GamesRepository(context.applicationContext) }
    val gamesFlow = remember(repo) { repo.observeGames() }
    val allGames by gamesFlow.collectAsStateWithLifecycle(GamesRepository.BUILTINS)
    val games = allGames.filter { it.enabled }
    var activeId by remember { mutableStateOf<String?>(null) }
    val active = games.firstOrNull { it.id == activeId } ?: games.firstOrNull()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.testTag("games_back_button")) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Icon(Icons.Rounded.SportsEsports, contentDescription = null, tint = FiltromAmber)
            Spacer(Modifier.width(8.dp))
            Text("Filtrom Offline Arcade", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            games.forEachIndexed { idx, g ->
                FilterChip(
                    selected = active?.id == g.id,
                    onClick = { activeId = g.id },
                    label = { Text(g.name) },
                    modifier = Modifier.testTag("game_tab_$idx")
                )
            }
        }

        when {
            active == null -> Text(L("No games are on right now.", "Abhi koi game on nahi hai."))
            active.id == "flappy" -> FlappyBirdGame(bestScore = localPrefs.flappyBest, onScoreFinal = vm::saveFlappyScore)
            active.id == "snake" -> SnakeGame(bestScore = localPrefs.snakeBest, onScoreFinal = vm::saveSnakeScore)
            active.id == "jet" -> FighterJetGame(bestScore = localPrefs.jetBest, onScoreFinal = vm::saveJetScore)
            active.id == "hamster" -> HamsterTapGame(
                initialCoins = localPrefs.hamsterCoins,
                initialTapLvl = localPrefs.hamsterTapLevel,
                initialAutoLvl = localPrefs.hamsterAutoLevel,
                onSave = vm::saveHamsterProgress
            )
            else -> HtmlGame(repo = repo, game = active, onScore = { n -> vm.submitGameScore(active.id, active.name, n) })
        }
    }
}

/** JS se score: window.FiltromArcade.score(n) */
class ArcadeBridge(private val onScore: (Int) -> Unit) {
    @android.webkit.JavascriptInterface
    fun score(n: Int) { onScore(n) }
}

/** Admin se add hui HTML game: pehli baar download, phir phone me save, offline WebView me chalti hai. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun HtmlGame(repo: GamesRepository, game: ArcadeGame, onScore: (Int) -> Unit) {
    var attempt by remember(game.id) { mutableIntStateOf(0) }
    var html by remember(game.id, game.version, attempt) { mutableStateOf<String?>(null) }
    var error by remember(game.id, game.version, attempt) { mutableStateOf<String?>(null) }

    LaunchedEffect(game.id, game.version, attempt) {
        // Network atak jaye to spinner hamesha na ghoome
        val result = withTimeoutOrNull(20_000L) { repo.loadHtml(game) }
        if (result == null) {
            error = L("Timed out. Check your internet and tap Retry.", "Time out. Internet check karke Retry dabao.")
        } else {
            result
                .onSuccess { html = it }
                .onFailure { error = it.message ?: L("Game did not load.", "Game load nahi hui.") }
        }
    }

    Surface(shape = RoundedCornerShape(22.dp), color = Color.Black, modifier = Modifier.fillMaxSize()) {
        val h = html
        when {
            h != null -> key(game.id, game.version) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            // Size na do to kai games 0 height par khaali/kaali dikhti hain
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
                            )
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.allowFileAccess = false
                            settings.allowContentAccess = false
                            // CDN se script/image lene wali games bhi load ho sakein
                            settings.blockNetworkLoads = false
                            webChromeClient = WebChromeClient()
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.setSupportZoom(false)
                            // HTML game score bhej sake: FiltromArcade.score(123)
                            addJavascriptInterface(ArcadeBridge { n -> onScore(n) }, "FiltromArcade")
                            setBackgroundColor(android.graphics.Color.BLACK)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                            }
                            loadDataWithBaseURL("https://arcade.local/", h, "text/html", "utf-8", null)
                        }
                    },
                    onRelease = { it.destroy() },
                    modifier = Modifier.fillMaxSize()
                )
            }
            error != null -> Column(
                modifier = Modifier.fillMaxSize().padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    L("Game did not download. Open it once with internet on, then it works offline.", "Game download nahi hui. Internet on karke ek baar kholo, uske baad ye offline chalegi."),
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(error.orEmpty(), color = Color.LightGray, fontSize = 12.sp)
                Spacer(Modifier.height(10.dp))
                Button(onClick = { attempt++ }) { Text("Retry") }
            }
            else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
    }
}

private data class FlappyPipe(var x: Float, val gapY: Float, var passed: Boolean = false)

@Composable
private fun FlappyBirdGame(
    bestScore: Int,
    onScoreFinal: (Int) -> Unit
) {
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var birdY by remember { mutableFloatStateOf(0.45f) }
    var birdVel by remember { mutableFloatStateOf(0f) }
    val pipes = remember { mutableStateListOf<FlappyPipe>() }

    fun resetGame() {
        birdY = 0.45f
        birdVel = -0.02f
        pipes.clear()
        pipes.add(FlappyPipe(1.05f, 0.45f))
        score = 0
        gameOver = false
        running = true
    }

    LaunchedEffect(running) {
        while (running) {
            delay(16L)
            birdVel += 0.0014f
            birdY += birdVel

            val nextPipes = pipes.map { it.copy(x = it.x - 0.0085f) }.toMutableList()
            if (nextPipes.isEmpty() || nextPipes.last().x < 0.48f) {
                nextPipes.add(FlappyPipe(1.1f, Random.nextFloat() * 0.45f + 0.27f))
            }
            nextPipes.removeAll { it.x < -0.15f }

            nextPipes.forEach { p ->
                if (!p.passed && p.x < 0.25f) {
                    p.passed = true
                    score++
                }
                if (abs(p.x - 0.25f) < 0.065f) {
                    if (birdY < p.gapY - 0.14f || birdY > p.gapY + 0.14f) {
                        running = false
                        gameOver = true
                        onScoreFinal(score)
                    }
                }
            }
            pipes.clear()
            pipes.addAll(nextPipes)

            if (birdY < 0.02f || birdY > 0.96f) {
                running = false
                gameOver = true
                onScoreFinal(score)
            }
        }
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = Color(0xFF0E1B3A),
        modifier = Modifier.fillMaxSize()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Score: $score", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Best: $bestScore", color = FiltromAmber, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF38BDF8))
                    .pointerInput(Unit) {
                        detectTapGestures {
                            if (!running) resetGame() else birdVel = -0.023f
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    pipes.forEach { p ->
                        val px = p.x * size.width
                        val pw = size.width * 0.11f
                        val gapTop = (p.gapY - 0.14f) * size.height
                        val gapBottom = (p.gapY + 0.14f) * size.height
                        drawRect(FiltromEmerald, Offset(px - pw / 2, 0f), Size(pw, gapTop))
                        drawRect(FiltromEmerald, Offset(px - pw / 2, gapBottom), Size(pw, size.height - gapBottom))
                    }
                    drawCircle(
                        color = FiltromAmber,
                        radius = size.width * 0.045f,
                        center = Offset(size.width * 0.25f, birdY * size.height)
                    )
                }
                if (!running) {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            if (gameOver) "Game Over! Tap to Retry" else "Tap Anywhere to Flap",
                            color = Color.White,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SnakeGame(
    bestScore: Int,
    onScoreFinal: (Int) -> Unit
) {
    val grid = 14
    var snake by remember { mutableStateOf(listOf(7 to 7, 6 to 7, 5 to 7)) }
    var dir by remember { mutableStateOf(1 to 0) }
    var food by remember { mutableStateOf(10 to 7) }
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }

    fun startSnake() {
        snake = listOf(7 to 7, 6 to 7, 5 to 7)
        dir = 1 to 0
        food = Random.nextInt(grid) to Random.nextInt(grid)
        score = 0
        gameOver = false
        running = true
    }

    LaunchedEffect(running) {
        while (running) {
            delay(175L)
            val head = snake.first()
            val next = (head.first + dir.first) to (head.second + dir.second)
            if (next.first !in 0 until grid || next.second !in 0 until grid || next in snake) {
                running = false
                gameOver = true
                onScoreFinal(score)
            } else {
                val ate = next == food
                snake = if (ate) {
                    score += 10
                    food = Random.nextInt(grid) to Random.nextInt(grid)
                    listOf(next) + snake
                } else {
                    listOf(next) + snake.dropLast(1)
                }
            }
        }
    }

    Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF12162A), modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Score: $score", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Best: $bestScore", color = FiltromAmber, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF0A0F1F))
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val cellW = size.width / grid
                    val cellH = size.height / grid
                    drawCircle(
                        color = FiltromRed,
                        radius = minOf(cellW, cellH) * 0.4f,
                        center = Offset((food.first + 0.5f) * cellW, (food.second + 0.5f) * cellH)
                    )
                    snake.forEachIndexed { idx, (x, y) ->
                        drawRect(
                            color = if (idx == 0) FiltromAmber else FiltromEmerald,
                            topLeft = Offset(x * cellW + 2f, y * cellH + 2f),
                            size = Size(cellW - 4f, cellH - 4f)
                        )
                    }
                }
                if (!running) {
                    Button(onClick = ::startSnake, modifier = Modifier.align(Alignment.Center)) {
                        Text(if (gameOver) "Play Again" else "Start Snake")
                    }
                }
            }
            // D-Pad Controls
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                IconButton(onClick = { if (dir.second != 1) dir = 0 to -1 }) {
                    Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up", tint = Color.White)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    IconButton(onClick = { if (dir.first != 1) dir = -1 to 0 }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, contentDescription = "Left", tint = Color.White)
                    }
                    IconButton(onClick = { if (dir.first != -1) dir = 1 to 0 }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = "Right", tint = Color.White)
                    }
                }
                IconButton(onClick = { if (dir.second != -1) dir = 0 to 1 }) {
                    Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down", tint = Color.White)
                }
            }
        }
    }
}

private data class JetBullet(var x: Float, var y: Float)
private data class JetEnemy(var x: Float, var y: Float)

@Composable
private fun FighterJetGame(
    bestScore: Int,
    onScoreFinal: (Int) -> Unit
) {
    var running by remember { mutableStateOf(false) }
    var gameOver by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var playerX by remember { mutableFloatStateOf(0.5f) }
    val bullets = remember { mutableStateListOf<JetBullet>() }
    val enemies = remember { mutableStateListOf<JetEnemy>() }

    fun startJet() {
        playerX = 0.5f
        bullets.clear()
        enemies.clear()
        score = 0
        gameOver = false
        running = true
    }

    LaunchedEffect(running) {
        var tick = 0
        while (running) {
            delay(20L)
            tick++
            if (tick % 12 == 0) bullets.add(JetBullet(playerX, 0.85f))
            if (tick % 28 == 0) enemies.add(JetEnemy(Random.nextFloat() * 0.84f + 0.08f, 0.04f))

            val nextBullets = bullets.map { it.copy(y = it.y - 0.03f) }.filter { it.y > 0f }.toMutableList()
            val nextEnemies = enemies.map { it.copy(y = it.y + 0.011f) }.toMutableList()

            val hitBullets = mutableSetOf<Int>()
            val hitEnemies = mutableSetOf<Int>()
            nextBullets.forEachIndexed { bi, b ->
                nextEnemies.forEachIndexed { ei, e ->
                    if (abs(b.x - e.x) < 0.07f && abs(b.y - e.y) < 0.06f) {
                        hitBullets.add(bi)
                        hitEnemies.add(ei)
                        score += 10
                    }
                }
            }
            bullets.clear()
            bullets.addAll(nextBullets.filterIndexed { i, _ -> i !in hitBullets })

            val remainingEnemies = nextEnemies.filterIndexed { i, _ -> i !in hitEnemies }
            enemies.clear()
            enemies.addAll(remainingEnemies.filter { it.y < 1f })

            if (enemies.any { it.y > 0.84f && abs(it.x - playerX) < 0.09f }) {
                running = false
                gameOver = true
                onScoreFinal(score)
            }
        }
    }

    Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF0A0E24), modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Score: $score", color = Color.White, fontWeight = FontWeight.Bold)
                Text("Best: $bestScore", color = FiltromAmber, fontWeight = FontWeight.Bold)
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color(0xFF070A18))
                    .pointerInput(Unit) {
                        detectDragGestures { change, drag ->
                            change.consume()
                            playerX = (playerX + drag.x / size.width).coerceIn(0.08f, 0.92f)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    bullets.forEach { b ->
                        drawRect(FiltromAmber, Offset(b.x * size.width - 4f, b.y * size.height), Size(8f, 22f))
                    }
                    enemies.forEach { e ->
                        drawCircle(FiltromRed, radius = size.width * 0.048f, center = Offset(e.x * size.width, e.y * size.height))
                    }
                    // Player fighter jet triangle-ish rect
                    val px = playerX * size.width
                    val py = 0.88f * size.height
                    drawCircle(Color(0xFF38BDF8), radius = size.width * 0.055f, center = Offset(px, py))
                }
                if (!running) {
                    Button(onClick = ::startJet, modifier = Modifier.align(Alignment.Center)) {
                        Icon(Icons.Rounded.RocketLaunch, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (gameOver) "Drag to Steer · Retry" else "Launch Fighter Jet")
                    }
                }
            }
        }
    }
}

@Composable
private fun HamsterTapGame(
    initialCoins: Int,
    initialTapLvl: Int,
    initialAutoLvl: Int,
    onSave: (coins: Int, tapLevel: Int, autoLevel: Int) -> Unit
) {
    var coins by remember(initialCoins) { mutableIntStateOf(initialCoins) }
    var tapLvl by remember(initialTapLvl) { mutableIntStateOf(initialTapLvl.coerceAtLeast(1)) }
    var autoLvl by remember(initialAutoLvl) { mutableIntStateOf(initialAutoLvl) }
    var pressed by remember { mutableStateOf(false) }

    LaunchedEffect(autoLvl) {
        if (autoLvl > 0) {
            while (true) {
                delay(1000L)
                coins += autoLvl
                onSave(coins, tapLvl, autoLvl)
            }
        }
    }

    val tapCost = tapLvl * 25
    val autoCost = (autoLvl + 1) * 50

    Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp, modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceEvenly
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("$coins Coins", style = MaterialTheme.typography.displaySmall, color = FiltromAmber, fontWeight = FontWeight.ExtraBold)
                Text("+$tapLvl per tap · +$autoLvl/sec auto", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            Box(
                modifier = Modifier
                    .size(165.dp)
                    .scale(if (pressed) 0.93f else 1f)
                    .clip(CircleShape)
                    .background(FiltromAmber)
                    .clickable {
                        pressed = true
                        coins += tapLvl
                        onSave(coins, tapLvl, autoLvl)
                        pressed = false
                    }
                    .testTag("hamster_tap_coin"),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(Icons.Rounded.Pets, contentDescription = "Tap Hamster", tint = Color(0xFF1B2340), modifier = Modifier.size(64.dp))
                    Text("TAP!", fontWeight = FontWeight.ExtraBold, color = Color(0xFF1B2340), fontSize = 20.sp)
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        if (coins >= tapCost) {
                            coins -= tapCost
                            tapLvl++
                            onSave(coins, tapLvl, autoLvl)
                        }
                    },
                    enabled = coins >= tapCost,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(10.dp)
                ) {
                    Text("Tap +1 ($tapCost)")
                }
                OutlinedButton(
                    onClick = {
                        if (coins >= autoCost) {
                            coins -= autoCost
                            autoLvl++
                            onSave(coins, tapLvl, autoLvl)
                        }
                    },
                    enabled = coins >= autoCost,
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(10.dp)
                ) {
                    Text("Auto +1/s ($autoCost)")
                }
            }
        }
    }
}
