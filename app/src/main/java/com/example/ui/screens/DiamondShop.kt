package com.example.ui.screens

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.example.data.model.ProfileStyle
import com.example.data.repository.EconomyRepository
import com.google.firebase.firestore.FirebaseFirestore

/** Filtrom ka apna diamond: teal-violet gem, beech mein chamak. */
@Composable
fun DiamondIcon(size: Dp = 18.dp) {
    Canvas(Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        fun shape(color: Long, vararg p: Pair<Float, Float>) = drawPath(Path().apply {
            moveTo(p[0].first * w, p[0].second * h)
            p.drop(1).forEach { lineTo(it.first * w, it.second * h) }
            close()
        }, Color(color))
        shape(0xFF5B3FD9, .25f to .08f, .75f to .08f, 1f to .38f, .5f to .96f, 0f to .38f)
        shape(0xFF8EF6E4, .25f to .08f, .75f to .08f, .66f to .38f, .34f to .38f)
        shape(0xFF35C9DD, 0f to .38f, .25f to .08f, .34f to .38f)
        shape(0xFF35C9DD, 1f to .38f, .75f to .08f, .66f to .38f)
        shape(0xFF8B6CFF, .34f to .38f, .66f to .38f, .5f to .96f)
        // chaar-kone wali chamak
        shape(0xFFFFFFFF, .5f to .14f, .54f to .22f, .62f to .25f, .54f to .28f, .5f to .36f, .46f to .28f, .38f to .25f, .46f to .22f)
    }
}

internal class AppTheme(val id: String, val name: String, val text: Long, val bg: Long, val font: FontFamily, val price: Long = 0, val premium: Boolean = false, val bg2: Long = bg, val accent: Long = text, val wall: Boolean = false)

private val SERIF = FontFamily.Serif
private val MONO = FontFamily.Monospace
private val HAND = FontFamily.Cursive
private val SANS = FontFamily.SansSerif

// Price badlo to diamonds.rules mein bhi badlo
internal val THEMES by lazy { listOf(
    AppTheme("ocean", "Ocean (free)", 0xFF06446B, 0xFFEAF7FF, SANS),
    AppTheme("paper", "Paper (free)", 0xFF3B2F20, 0xFFFFF8E7, SERIF),
    AppTheme("rose", "Rose", 0xFF8A0F45, 0xFFFFEEF4, SERIF, 20),
    AppTheme("forest", "Forest", 0xFF1E5128, 0xFFEFF8EC, SANS, 20),
    AppTheme("matrix", "Matrix", 0xFF39FF7A, 0xFF050B06, MONO, 30),
    AppTheme("sunset", "Sunset", 0xFFFFB56B, 0xFF2A0F1F, SANS, 30),
    AppTheme("lavender", "Lavender", 0xFF43237A, 0xFFF3EEFF, HAND, 40),
    AppTheme("ice", "Ice", 0xFFBFEFFF, 0xFF07131F, MONO, 40),
    AppTheme("coffee", "Coffee", 0xFFF2D7B6, 0xFF24170F, SERIF, 50),
    AppTheme("candy", "Candy", 0xFFB0007A, 0xFFFFF0FB, HAND, 50),
    AppTheme("gold", "Gold", 0xFFFFD66B, 0xFF120E03, SERIF, premium = true),
    AppTheme("neon", "Neon", 0xFF00F0FF, 0xFF0C0020, MONO, premium = true),
    AppTheme("royal", "Royal", 0xFFE6D4FF, 0xFF1A0736, SERIF, premium = true),
    AppTheme("crimson", "Crimson", 0xFFFFC2C2, 0xFF210404, HAND, premium = true),
    AppTheme("midnight", "Midnight", 0xFFC9D1FF, 0xFF0B0F2E, SANS, 60),
    AppTheme("mango", "Mango", 0xFF7A3E00, 0xFFFFF3D6, SANS, 60),
    AppTheme("mint", "Mint", 0xFF05604A, 0xFFE9FFF6, SANS, 60),
    AppTheme("berry", "Berry", 0xFFFFD1F0, 0xFF2B0A33, SERIF, 70),
    AppTheme("flame", "Flame", 0xFFFFC7A8, 0xFF2A0703, SANS, 70),
    AppTheme("steel", "Steel", 0xFFD5E4EC, 0xFF1B2126, MONO, 70),
    AppTheme("peacock", "Peacock", 0xFF9FF5E3, 0xFF04262A, SERIF, 80),
    AppTheme("blush", "Blush", 0xFF8C1C4A, 0xFFFFF1F3, HAND, 80),
    AppTheme("galaxy", "Galaxy", 0xFFE3D2FF, 0xFF140A2E, SANS, 90),
    AppTheme("sand", "Sand", 0xFF5C4520, 0xFFFBF2DE, SERIF, 90),
    AppTheme("aurora", "Aurora", 0xFFB6FFD9, 0xFF071B22, SANS, 100),
    AppTheme("cherry", "Cherry", 0xFFFFD5DC, 0xFF3A0511, HAND, 100),
    AppTheme("ocean2", "Deep Sea", 0xFFA8E4FF, 0xFF02172B, MONO, 120),
    AppTheme("grape", "Grape", 0xFF4B1D7A, 0xFFF5ECFF, HAND, 120),
    AppTheme("lime", "Lime", 0xFFD9FF6A, 0xFF101A02, MONO, 150),
    AppTheme("cyber", "Cyber", 0xFFFF5CE1, 0xFF08021A, MONO, 180),
    AppTheme("snow", "Snow", 0xFF1F3A5F, 0xFFF4F9FF, SERIF, 200),
    AppTheme("platinum", "Platinum", 0xFFF2F5F7, 0xFF15181B, SERIF, premium = true),
    AppTheme("phoenix", "Phoenix", 0xFFFFB347, 0xFF1C0500, HAND, premium = true),
    AppTheme("emperor", "Emperor", 0xFFFFDF80, 0xFF1A0A24, SERIF, premium = true)
) + EXTRA_THEMES }

internal class Pack(val id: String, val label: String, val rupees: Int, val diamonds: Long)

/** A buyer's very first purchase is 20% off. */
internal fun firstPrice(rupees: Int) = rupees * 8 / 10

internal val PACKS = listOf(
    Pack("d50", "50 Diamonds", 19, 50), Pack("d120", "120 Diamonds", 39, 120),
    Pack("d350", "350 Diamonds", 99, 350), Pack("d700", "700 Diamonds", 179, 700),
    Pack("d1500", "1500 Diamonds", 349, 1500), Pack("d3500", "3500 Diamonds", 749, 3500),
    Pack("d8000", "8000 Diamonds", 1499, 8000), Pack("premium", "Premium", 49, 0),
    Pack("combo", "Starter Combo: Premium + 500 Diamonds", 129, 500),
    Pack("gold", "Gold Supporter badge", 99, 0)
)

internal data class Shop(val diamonds: Long = 0, val owned: List<String> = emptyList(), val themeId: String = "")
internal data class Req(val utr: String, val uid: String, val name: String, val pack: String, val status: String)

internal val db get() = FirebaseFirestore.getInstance()

@Composable
internal fun shopState(uid: String): Shop {
    var s by remember(uid) { mutableStateOf(Shop()) }
    DisposableEffect(uid) {
        val l = db.collection("dwallets").document(uid).addSnapshotListener { d, _ ->
            if (d != null) s = Shop(
                d.getLong("diamonds") ?: 0,
                (d.get("owned") as? List<*>)?.filterIsInstance<String>() ?: emptyList(),
                d.getString("themeId") ?: ""
            )
        }
        onDispose { l.remove() }
    }
    return s
}

@Composable
internal fun premiumState(uid: String): Boolean {
    val eco = remember { EconomyRepository() }
    val style by remember(uid) { eco.observeStyle(uid) }.collectAsState(initial = ProfileStyle())
    return style.premium
}

/** Chuni hui theme poori app ke text color, background aur font par lagata hai. */
@Composable
fun ShopTheme(uid: String, content: @Composable () -> Unit) {
    val shop = shopState(uid)
    val premium = premiumState(uid)
    // Premium hat jaye to premium theme bhi hat jati hai
    val t = THEMES.find { it.id == shop.themeId && (!it.premium || premium) }
    val c = MaterialTheme.colorScheme
    val y = MaterialTheme.typography
    val text = t?.let { Color(it.text) }
    val bg = t?.let { Color(it.bg) }
    val f = AppFontChoice.current(androidx.compose.ui.platform.LocalContext.current) ?: t?.font
    val accent = t?.let { Color(it.accent) }
    val bg2 = t?.let { Color(it.bg2) }
    // Wrapper hamesha same rehta hai, taaki theme badalne par screen reset na ho
    MaterialTheme(
        colorScheme = if (text == null || bg == null) c else c.copy(
            primary = accent!!, onPrimary = bg, background = Color.Transparent, surface = bg.copy(alpha = 0.86f), surfaceVariant = bg2!!,
            secondary = accent, tertiary = accent, secondaryContainer = bg2, onSecondaryContainer = text,
            primaryContainer = bg2, onPrimaryContainer = text, outline = accent,
            surfaceContainer = bg, surfaceContainerLow = bg, surfaceContainerHigh = bg,
            onBackground = text, onSurface = text, onSurfaceVariant = text
        ),
        typography = if (f == null) y else y.copy(
            displaySmall = y.displaySmall.copy(fontFamily = f),
            headlineMedium = y.headlineMedium.copy(fontFamily = f),
            headlineSmall = y.headlineSmall.copy(fontFamily = f),
            titleLarge = y.titleLarge.copy(fontFamily = f),
            titleMedium = y.titleMedium.copy(fontFamily = f),
            titleSmall = y.titleSmall.copy(fontFamily = f),
            bodyLarge = y.bodyLarge.copy(fontFamily = f),
            bodyMedium = y.bodyMedium.copy(fontFamily = f),
            bodySmall = y.bodySmall.copy(fontFamily = f),
            labelLarge = y.labelLarge.copy(fontFamily = f),
            labelMedium = y.labelMedium.copy(fontFamily = f),
            labelSmall = y.labelSmall.copy(fontFamily = f)
        ),
        shapes = MaterialTheme.shapes,
        content = {
            androidx.compose.foundation.layout.Box(
                androidx.compose.ui.Modifier.fillMaxSize().drawBehind {
                    if (t == null) return@drawBehind
                    drawRect(androidx.compose.ui.graphics.Brush.linearGradient(listOf(Color(t.bg), Color(t.bg2))))
                    if (t.wall) {
                        val r = java.util.Random(t.id.hashCode().toLong())
                        repeat(14) {
                            drawCircle(
                                Color(t.accent).copy(alpha = 0.16f),
                                radius = size.width * (0.04f + r.nextFloat() * 0.18f),
                                center = androidx.compose.ui.geometry.Offset(r.nextFloat() * size.width, r.nextFloat() * size.height)
                            )
                        }
                    }
                }
            ) { content() }
        }
    )
}
