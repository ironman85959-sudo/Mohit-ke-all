package com.example.ui.screens

import com.example.util.L
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.ProfileStyle
import com.example.data.model.ScoreRow
import com.example.data.model.StoreItem
import com.example.data.model.UiState
import com.example.data.model.Wallet
import com.example.data.repository.EconomyRepository
import com.example.data.repository.MediaUploadRepository
import com.example.ui.viewmodel.FiltromViewModel
import kotlinx.coroutines.launch

private const val BANNER_BASE =
    "https://raw.githubusercontent.com/ironman85959-sudo/Mohit-ke-all/main/store-banners/"

private val PACK_SCOPE = kotlinx.coroutines.CoroutineScope(
    kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Main
)

private val STARTER_PACK = listOf(
    StoreItem(id = "pack_banner_d_nebula", type = "banner", name = "Nebula", price = 80, imageUrl = BANNER_BASE + "d_nebula.jpg"),
    StoreItem(id = "pack_banner_d_tide", type = "banner", name = "Tide", price = 80, imageUrl = BANNER_BASE + "d_tide.jpg"),
    StoreItem(id = "pack_banner_d_meadow", type = "banner", name = "Meadow", price = 100, imageUrl = BANNER_BASE + "d_meadow.jpg"),
    StoreItem(id = "pack_banner_d_dune", type = "banner", name = "Dune", price = 100, imageUrl = BANNER_BASE + "d_dune.jpg"),
    StoreItem(id = "pack_banner_d_violet_storm", type = "banner", name = "Violet Storm", price = 120, imageUrl = BANNER_BASE + "d_violet_storm.jpg"),
    StoreItem(id = "pack_banner_d_flamingo", type = "banner", name = "Flamingo", price = 120, imageUrl = BANNER_BASE + "d_flamingo.jpg"),
    StoreItem(id = "pack_banner_d_northern_light", type = "banner", name = "Northern Light", price = 150, imageUrl = BANNER_BASE + "d_northern_light.jpg"),
    StoreItem(id = "pack_banner_d_volcano", type = "banner", name = "Volcano", price = 150, imageUrl = BANNER_BASE + "d_volcano.jpg"),
    StoreItem(id = "pack_banner_d_frost", type = "banner", name = "Frost", price = 180, imageUrl = BANNER_BASE + "d_frost.jpg"),
    StoreItem(id = "pack_banner_d_candy_cloud", type = "banner", name = "Candy Cloud", price = 180, imageUrl = BANNER_BASE + "d_candy_cloud.jpg"),
    StoreItem(id = "pack_banner_d_onyx", type = "banner", name = "Onyx", price = 200, imageUrl = BANNER_BASE + "d_onyx.jpg"),
    StoreItem(id = "pack_banner_d_royal_blue", type = "banner", name = "Royal Blue", price = 200, imageUrl = BANNER_BASE + "d_royal_blue.jpg"),
    StoreItem(id = "pack_banner_d_sunset_peak", type = "banner", name = "Sunset Peak", price = 250, imageUrl = BANNER_BASE + "d_sunset_peak.jpg"),
    StoreItem(id = "pack_banner_d_toxic", type = "banner", name = "Toxic", price = 250, imageUrl = BANNER_BASE + "d_toxic.jpg"),
    StoreItem(id = "pack_banner_d_mystic", type = "banner", name = "Mystic", price = 300, imageUrl = BANNER_BASE + "d_mystic.jpg"),
    StoreItem(id = "pack_banner_d_gold_rush", type = "banner", name = "Gold Rush", price = 300, imageUrl = BANNER_BASE + "d_gold_rush.jpg"),
    StoreItem(id = "pack_banner_d_red_velvet", type = "banner", name = "Red Velvet", price = 350, imageUrl = BANNER_BASE + "d_red_velvet.jpg"),
    StoreItem(id = "pack_banner_d_starlight", type = "banner", name = "Starlight", price = 400, imageUrl = BANNER_BASE + "d_starlight.jpg"),
    StoreItem(id = "pack_banner_d_prism", type = "banner", name = "Prism", price = 450, imageUrl = BANNER_BASE + "d_prism.jpg"),
    StoreItem(id = "pack_banner_d_legend", type = "banner", name = "Legend", price = 500, imageUrl = BANNER_BASE + "d_legend.jpg"),
    StoreItem(id = "pack_fr1", type = "banner", name = "Fest 1", price = 200, imageUrl = BANNER_BASE + "fr1.jpg"),
    StoreItem(id = "pack_fr2", type = "banner", name = "Fest 2", price = 300, imageUrl = BANNER_BASE + "fr2.jpg"),
    StoreItem(id = "pack_fr3", type = "banner", name = "Fest 3", price = 400, imageUrl = BANNER_BASE + "fr3.jpg"),
    StoreItem(id = "pack_fr4", type = "banner", name = "Fest 4", price = 500, imageUrl = BANNER_BASE + "fr4.jpg"),
    StoreItem(id = "pack_fr5", type = "banner", name = "Fest 5", price = 600, imageUrl = BANNER_BASE + "fr5.jpg"),
    StoreItem(id = "pack_fr6", type = "banner", name = "Fest 6", price = 200, imageUrl = BANNER_BASE + "fr6.jpg"),
    StoreItem(id = "pack_fr7", type = "banner", name = "Fest 7", price = 300, imageUrl = BANNER_BASE + "fr7.jpg"),
    StoreItem(id = "pack_fr8", type = "banner", name = "Fest 8", price = 400, imageUrl = BANNER_BASE + "fr8.jpg"),
    StoreItem(id = "pack_fr9", type = "banner", name = "Fest 9", price = 500, imageUrl = BANNER_BASE + "fr9.jpg"),
    StoreItem(id = "pack_fr10", type = "banner", name = "Fest 10", price = 600, imageUrl = BANNER_BASE + "fr10.jpg"),
    StoreItem(id = "pack_fr11", type = "banner", name = "Fest 11", price = 200, imageUrl = BANNER_BASE + "fr11.jpg"),
    StoreItem(id = "pack_fr12", type = "banner", name = "Fest 12", price = 300, imageUrl = BANNER_BASE + "fr12.jpg"),
    StoreItem(id = "pack_fr13", type = "banner", name = "Fest 13", price = 400, imageUrl = BANNER_BASE + "fr13.jpg"),
    StoreItem(id = "pack_fr14", type = "banner", name = "Fest 14", price = 500, imageUrl = BANNER_BASE + "fr14.jpg"),
    StoreItem(id = "pack_fr15", type = "banner", name = "Fest 15", price = 600, imageUrl = BANNER_BASE + "fr15.jpg"),
    StoreItem(id = "pack_fr16", type = "banner", name = "Fest 16", price = 200, imageUrl = BANNER_BASE + "fr16.jpg"),
    StoreItem(id = "pack_fr17", type = "banner", name = "Fest 17", price = 300, imageUrl = BANNER_BASE + "fr17.jpg"),
    StoreItem(id = "pack_fr18", type = "banner", name = "Fest 18", price = 400, imageUrl = BANNER_BASE + "fr18.jpg"),
    StoreItem(id = "pack_fr19", type = "banner", name = "Fest 19", price = 500, imageUrl = BANNER_BASE + "fr19.jpg"),
    StoreItem(id = "pack_fr20", type = "banner", name = "Fest 20", price = 600, imageUrl = BANNER_BASE + "fr20.jpg"),
    StoreItem(id = "pack_fr21", type = "banner", name = "Fest 21", price = 200, imageUrl = BANNER_BASE + "fr21.jpg"),
    StoreItem(id = "pack_fr22", type = "banner", name = "Fest 22", price = 300, imageUrl = BANNER_BASE + "fr22.jpg"),
    StoreItem(id = "pack_fr23", type = "banner", name = "Fest 23", price = 400, imageUrl = BANNER_BASE + "fr23.jpg"),
    StoreItem(id = "pack_fr24", type = "banner", name = "Fest 24", price = 500, imageUrl = BANNER_BASE + "fr24.jpg"),
    StoreItem(id = "pack_fr25", type = "banner", name = "Fest 25", price = 600, imageUrl = BANNER_BASE + "fr25.jpg"),
    StoreItem(id = "pack_fr26", type = "banner", name = "Fest 26", price = 200, imageUrl = BANNER_BASE + "fr26.jpg"),
    StoreItem(id = "pack_fr27", type = "banner", name = "Fest 27", price = 300, imageUrl = BANNER_BASE + "fr27.jpg"),
    StoreItem(id = "pack_fr28", type = "banner", name = "Fest 28", price = 400, imageUrl = BANNER_BASE + "fr28.jpg"),
    StoreItem(id = "pack_fr29", type = "banner", name = "Fest 29", price = 500, imageUrl = BANNER_BASE + "fr29.jpg"),
    StoreItem(id = "pack_fr30", type = "banner", name = "Fest 30", price = 600, imageUrl = BANNER_BASE + "fr30.jpg"),
    StoreItem(id = "pack_fr31", type = "banner", name = "Fest 31", price = 200, imageUrl = BANNER_BASE + "fr31.jpg"),
    StoreItem(id = "pack_fr32", type = "banner", name = "Fest 32", price = 300, imageUrl = BANNER_BASE + "fr32.jpg"),
    StoreItem(id = "pack_fr33", type = "banner", name = "Fest 33", price = 400, imageUrl = BANNER_BASE + "fr33.jpg"),
    StoreItem(id = "pack_fr34", type = "banner", name = "Fest 34", price = 500, imageUrl = BANNER_BASE + "fr34.jpg"),
    StoreItem(id = "pack_fr35", type = "banner", name = "Fest 35", price = 600, imageUrl = BANNER_BASE + "fr35.jpg"),
    StoreItem(id = "pack_fr36", type = "banner", name = "Fest 36", price = 200, imageUrl = BANNER_BASE + "fr36.jpg"),
    StoreItem(id = "pack_fr37", type = "banner", name = "Fest 37", price = 300, imageUrl = BANNER_BASE + "fr37.jpg"),
    StoreItem(id = "pack_fr38", type = "banner", name = "Fest 38", price = 400, imageUrl = BANNER_BASE + "fr38.jpg"),
    StoreItem(id = "pack_fr39", type = "banner", name = "Fest 39", price = 500, imageUrl = BANNER_BASE + "fr39.jpg"),
    StoreItem(id = "pack_fr40", type = "banner", name = "Fest 40", price = 600, imageUrl = BANNER_BASE + "fr40.jpg"),
    StoreItem(id = "pack_theme_midnight", type = "theme", name = "Midnight", price = 100, c1 = "#0F0C29", c2 = "#302B63", accent = "#FFD740", premium = true),
    StoreItem(id = "pack_theme_mango", type = "theme", name = "Mango", price = 100, c1 = "#F7971E", c2 = "#FFD200", accent = "#3A1C00", premium = true),
    StoreItem(id = "pack_theme_mint", type = "theme", name = "Mint", price = 150, c1 = "#11998E", c2 = "#38EF7D", accent = "#FFFFFF", premium = true),
    StoreItem(id = "pack_theme_berry", type = "theme", name = "Berry", price = 150, c1 = "#8E2DE2", c2 = "#4A00E0", accent = "#FFE082", premium = true),
    StoreItem(id = "pack_theme_flame", type = "theme", name = "Flame", price = 200, c1 = "#CB2D3E", c2 = "#EF473A", accent = "#FFF3B0", premium = true),
    StoreItem(id = "pack_theme_steel", type = "theme", name = "Steel", price = 200, c1 = "#232526", c2 = "#414345", accent = "#80D8FF", premium = true),
    StoreItem(id = "pack_theme_peacock", type = "theme", name = "Peacock", price = 250, c1 = "#004D40", c2 = "#1565C0", accent = "#B2FF59", premium = true),
    StoreItem(id = "pack_theme_blush", type = "theme", name = "Blush", price = 250, c1 = "#DD5E89", c2 = "#F7BB97", accent = "#4A0A24", premium = true),
    StoreItem(id = "pack_banner_aurora", type = "banner", name = "Aurora", price = 60, imageUrl = BANNER_BASE + "aurora.jpg"),
    StoreItem(id = "pack_banner_sunrise", type = "banner", name = "Sunrise", price = 60, imageUrl = BANNER_BASE + "sunrise.jpg"),
    StoreItem(id = "pack_banner_galaxy", type = "banner", name = "Galaxy", price = 80, imageUrl = BANNER_BASE + "galaxy.jpg"),
    StoreItem(id = "pack_banner_lagoon", type = "banner", name = "Lagoon", price = 80, imageUrl = BANNER_BASE + "lagoon.jpg"),
    StoreItem(id = "pack_banner_rosegold", type = "banner", name = "Rose Gold", price = 100, imageUrl = BANNER_BASE + "rosegold.jpg"),
    StoreItem(id = "pack_banner_ember", type = "banner", name = "Ember", price = 100, imageUrl = BANNER_BASE + "ember.jpg"),
    StoreItem(id = "pack_coin_ocean", type = "banner", name = "Ocean Waves", price = 500, imageUrl = BANNER_BASE + "ocean.jpg"),
    StoreItem(id = "pack_coin_candy", type = "banner", name = "Candy Pop", price = 500, imageUrl = BANNER_BASE + "candy.jpg"),
    StoreItem(id = "pack_coin_forest", type = "banner", name = "Forest", price = 600, imageUrl = BANNER_BASE + "forest.jpg"),
    StoreItem(id = "pack_coin_sky", type = "banner", name = "Blue Sky", price = 600, imageUrl = BANNER_BASE + "sky.jpg"),
    StoreItem(id = "pack_coin_retro", type = "banner", name = "Retro Rays", price = 700, imageUrl = BANNER_BASE + "retro.jpg"),
    StoreItem(id = "pack_coin_night", type = "banner", name = "Night Sky", price = 700, imageUrl = BANNER_BASE + "night.jpg"),
    StoreItem(id = "pack_coin_lava", type = "banner", name = "Lava", price = 800, imageUrl = BANNER_BASE + "lava.jpg"),
    StoreItem(id = "pack_coin_neoncity", type = "banner", name = "Neon City", price = 800, imageUrl = BANNER_BASE + "neoncity.jpg"),
    StoreItem(id = "pack_coin_sakura", type = "banner", name = "Sakura", price = 900, imageUrl = BANNER_BASE + "sakura.jpg"),
    StoreItem(id = "pack_coin_emerald", type = "banner", name = "Emerald", price = 1000, imageUrl = BANNER_BASE + "emerald.jpg"),
    StoreItem(id = "pack_premium_crown", type = "banner", name = "Royal Crown", premium = true, imageUrl = BANNER_BASE + "crown.jpg"),
    StoreItem(id = "pack_premium_blackgold", type = "banner", name = "Black Gold", premium = true, imageUrl = BANNER_BASE + "blackgold.jpg"),
    StoreItem(id = "pack_premium_diamondsky", type = "banner", name = "Diamond Sky", premium = true, imageUrl = BANNER_BASE + "diamondsky.jpg"),
    StoreItem(id = "pack_premium_phoenix", type = "banner", name = "Phoenix", premium = true, imageUrl = BANNER_BASE + "phoenix.jpg"),
    StoreItem(id = "pack_theme_galaxy", type = "theme", name = "Galaxy", premium = true, c1 = "#0B0B2B", c2 = "#5B2A86", accent = "#FFD740"),
    StoreItem(id = "pack_theme_sapphire", type = "theme", name = "Sapphire", premium = true, c1 = "#0F2027", c2 = "#2C5364", accent = "#FFD740"),
    StoreItem(id = "pack_theme_ruby", type = "theme", name = "Ruby", premium = true, c1 = "#41000F", c2 = "#B0003A", accent = "#FFD740"),
    StoreItem(id = "pack_theme_jade", type = "theme", name = "Jade", premium = true, c1 = "#003D33", c2 = "#00897B", accent = "#FFD740"),
    StoreItem(id = "pack_theme_amethyst", type = "theme", name = "Amethyst", premium = true, c1 = "#2E0854", c2 = "#9D50BB", accent = "#FFD740"),
    StoreItem(id = "pack_theme_obsidian", type = "theme", name = "Obsidian", premium = true, c1 = "#000000", c2 = "#434343", accent = "#FFD740"),
    StoreItem(id = "pack_theme_coral", type = "theme", name = "Coral", premium = true, c1 = "#8E2A1E", c2 = "#FF7E5F", accent = "#FFD740"),
    StoreItem(id = "pack_theme_arctic", type = "theme", name = "Arctic", premium = true, c1 = "#1C3B5A", c2 = "#4CA1AF", accent = "#FFD740"),
    StoreItem(id = "pack_theme_wine", type = "theme", name = "Wine", premium = true, c1 = "#2C001E", c2 = "#772953", accent = "#FFD740"),
    StoreItem(id = "pack_theme_cosmic", type = "theme", name = "Cosmic", premium = true, c1 = "#141E30", c2 = "#6A3093", accent = "#FFD740"),
    StoreItem(id = "pack_theme_bronze", type = "theme", name = "Bronze", premium = true, c1 = "#2B1B0E", c2 = "#8C5A2B", accent = "#FFD740"),
    StoreItem(id = "pack_theme_electric", type = "theme", name = "Electric", premium = true, c1 = "#001A66", c2 = "#0072FF", accent = "#FFD740"),
    StoreItem(id = "pack_coin_glacier", type = "banner", name = "Glacier", price = 600, imageUrl = BANNER_BASE + "glacier.jpg"),
    StoreItem(id = "pack_coin_magma", type = "banner", name = "Magma", price = 650, imageUrl = BANNER_BASE + "magma.jpg"),
    StoreItem(id = "pack_coin_orchid", type = "banner", name = "Orchid", price = 700, imageUrl = BANNER_BASE + "orchid.jpg"),
    StoreItem(id = "pack_coin_jungle", type = "banner", name = "Jungle", price = 750, imageUrl = BANNER_BASE + "jungle.jpg"),
    StoreItem(id = "pack_coin_dusk", type = "banner", name = "Dusk", price = 800, imageUrl = BANNER_BASE + "dusk.jpg"),
    StoreItem(id = "pack_coin_cobalt", type = "banner", name = "Cobalt", price = 850, imageUrl = BANNER_BASE + "cobalt.jpg"),
    StoreItem(id = "pack_coin_honey", type = "banner", name = "Honey", price = 900, imageUrl = BANNER_BASE + "honey.jpg"),
    StoreItem(id = "pack_coin_plum", type = "banner", name = "Plum", price = 950, imageUrl = BANNER_BASE + "plum.jpg"),
    StoreItem(id = "pack_coin_reef", type = "banner", name = "Reef", price = 1000, imageUrl = BANNER_BASE + "reef.jpg"),
    StoreItem(id = "pack_coin_crimson", type = "banner", name = "Crimson", price = 1050, imageUrl = BANNER_BASE + "crimson.jpg"),
    StoreItem(id = "pack_theme_topaz2", type = "theme", name = "Topaz", premium = true, c1 = "#7C2D12", c2 = "#F59E0B", accent = "#FFE082"),
    StoreItem(id = "pack_theme_indigo2", type = "theme", name = "Indigo", premium = true, c1 = "#1E1B4B", c2 = "#4F46E5", accent = "#FFE082"),
    StoreItem(id = "pack_theme_teal2", type = "theme", name = "Teal", premium = true, c1 = "#042F2E", c2 = "#0D9488", accent = "#FFE082"),
    StoreItem(id = "pack_theme_mulberry2", type = "theme", name = "Mulberry", premium = true, c1 = "#4A044E", c2 = "#C026D3", accent = "#FFE082"),
    StoreItem(id = "pack_theme_graphite2", type = "theme", name = "Graphite", premium = true, c1 = "#111827", c2 = "#4B5563", accent = "#FFE082"),
    StoreItem(id = "pack_theme_sunburst2", type = "theme", name = "Sunburst", premium = true, c1 = "#9A3412", c2 = "#FACC15", accent = "#FFE082"),
    StoreItem(id = "pack_theme_navy2", type = "theme", name = "Navy", premium = true, c1 = "#020617", c2 = "#1D4ED8", accent = "#FFE082"),
    StoreItem(id = "pack_theme_moss2", type = "theme", name = "Moss", premium = true, c1 = "#1A2E05", c2 = "#4D7C0F", accent = "#FFE082"),
    StoreItem(id = "pack_theme_flamingo2", type = "theme", name = "Flamingo", premium = true, c1 = "#831843", c2 = "#FB7185", accent = "#FFE082"),
    StoreItem(id = "pack_theme_lagoon2", type = "theme", name = "Lagoon", premium = true, c1 = "#083344", c2 = "#06B6D4", accent = "#FFE082"),
    StoreItem(id = "pack_theme_ember2", type = "theme", name = "Ember", premium = true, c1 = "#450A0A", c2 = "#EA580C", accent = "#FFE082"),
    StoreItem(id = "pack_theme_violet2", type = "theme", name = "Violet", premium = true, c1 = "#2E1065", c2 = "#8B5CF6", accent = "#FFE082")
)

/** "#RRGGBB" -> Color (galat ho to fallback). */
fun hexColor(s: String, fallback: Color): Color =
    runCatching { Color(android.graphics.Color.parseColor(s.trim())) }.getOrDefault(fallback)

fun themeBrush(i: StoreItem): Brush =
    Brush.linearGradient(listOf(hexColor(i.c1, Color(0xFF1B2340)), hexColor(i.c2, Color(0xFF3B4CCA))))

// =====================================================================================
//  USER: Coin Store (Settings se khulta hai)
// =====================================================================================

@Composable
fun CoinStoreButton(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    val eco = remember { EconomyRepository() }
    val wallet by remember { eco.observeWallet(vm.currentUserId) }.collectAsStateWithLifecycle(initialValue = Wallet())
    var open by remember { mutableStateOf(false) }
    Button(onClick = { open = true }, modifier = modifier) {
        CoinIcon(18.dp)
        Spacer(Modifier.width(8.dp))
        Text("Shop  ·  ${wallet.coins} coins")
    }
    if (open) CoinStoreDialog(vm = vm, eco = eco, onDismiss = { open = false })
}

@Composable
fun CoinStoreDialog(vm: FiltromViewModel, eco: EconomyRepository, onDismiss: () -> Unit) {
    if (com.example.util.AppControl.blocked("shop")) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onDismiss,
            text = { Text(com.example.util.AppControl.PAUSED) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = onDismiss) { Text("OK") } }
        )
        return
    }
    val uid = vm.currentUserId
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val wallet by remember { eco.observeWallet(uid) }.collectAsStateWithLifecycle(initialValue = Wallet())
    val style by remember { eco.observeStyle(uid) }.collectAsStateWithLifecycle(initialValue = ProfileStyle())
    val storeItems by remember { eco.observeStore() }.collectAsStateWithLifecycle(initialValue = emptyList())
    LaunchedEffect(uid) { runCatching { eco.ensureWallet(uid); eco.ensureStyle(uid) } }

    var tab by remember { mutableStateOf("Banners") }
    var code by remember { mutableStateOf("") }
    var lbGame by remember { mutableStateOf("flappy") }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize().padding(12.dp)) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Shop", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoinIcon(16.dp)
                            Spacer(Modifier.width(5.dp))
                            Text(
                                "${wallet.coins} coins" + if (style.premium) "  ·  👑 Premium" else "",
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Spacer(Modifier.width(12.dp))
                            DiamondIcon(16.dp)
                            Spacer(Modifier.width(5.dp))
                            Text("${diamondBalance(uid)}", style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Banners", "Themes", "Wallpapers", "Diamonds", "Earn", "Promote", "Coupon", "Leaderboard").forEach { t ->
                        FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t) })
                    }
                }
                Spacer(Modifier.height(8.dp))

                when (tab) {
                    "Earn" -> EarnTab(eco = eco, vm = vm, uid = uid, modifier = Modifier.weight(1f))
                    "Wallpapers" -> com.example.util.ChatWallpaper.Grid(Modifier.weight(1f).fillMaxWidth())
                    "Diamonds" -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(L("Buy diamonds and get app themes here.", "Diamonds kharido aur app themes yahan se lo."))
                        StoreButton(vm)
                    }
                    "Promote" -> PromoteTab(eco = eco, vm = vm, uid = uid, wallet = wallet, modifier = Modifier.weight(1f))
                    "Banners", "Themes" -> {
                        val type = if (tab == "Banners") "banner" else "theme"
                        val list = storeItems.filter { it.type == type && it.active }
                        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (list.isEmpty()) item { Text(L("No items yet. The admin will add some soon.", "Abhi koi item nahi hai. Admin jaldi naye add karega.")) }
                            items(list, key = { it.id }) { it2 ->
                                val equipped = (if (type == "banner") style.bannerId else style.themeId) == it2.id
                                StoreItemCard(
                                    item = it2,
                                    owned = it2.id in wallet.owned,
                                    equipped = equipped,
                                    premiumUser = style.premium,
                                    onBuy = {
                                        scope.launch {
                                            val e = eco.buy(uid, it2.id)
                                            toast(e ?: L("Got it! Now tap Equip.", "Mil gaya! Ab Equip karo."))
                                        }
                                    },
                                    onEquip = { on ->
                                        scope.launch {
                                            val f = if (type == "banner") "bannerId" else "themeId"
                                            val e = eco.equip(uid, f, if (on) it2.id else "")
                                            if (e != null) toast(e)
                                        }
                                    }
                                )
                            }
                        }
                    }

                    "Coupon" -> {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(L("Enter a coupon code to get coins.", "Coupon code daalo aur coins pao."))
                            OutlinedTextField(
                                value = code, onValueChange = { code = it.take(24) },
                                label = { Text("Coupon code") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                            )
                            Button(onClick = {
                                scope.launch {
                                    val (err, got) = eco.redeemCoupon(uid, code)
                                    if (err == null) { toast("+$got coins mil gaye 🎉"); code = "" } else toast(err)
                                }
                            }) { Text("Apply") }
                        }
                    }

                    else -> LeaderboardTab(eco = eco, uid = uid, game = lbGame, onGame = { lbGame = it }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun StoreItemCard(
    item: StoreItem,
    owned: Boolean,
    equipped: Boolean,
    premiumUser: Boolean,
    onBuy: () -> Unit,
    onEquip: (Boolean) -> Unit
) {
    Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (item.type == "banner") {
                AsyncImage(
                    model = item.imageUrl, contentDescription = item.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(86.dp).clip(RoundedCornerShape(12.dp))
                )
            } else {
                Box(
                    Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(12.dp)).background(themeBrush(item)),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Aa  ${item.name}", color = hexColor(item.accent, Color.White), fontWeight = FontWeight.ExtraBold)
                }
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.Bold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val inDiamonds = item.type == "banner" && !item.premium && !item.id.startsWith("pack_coin_")
                        if (inDiamonds) {
                            DiamondIcon(14.dp)
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(
                            when {
                                item.premium || item.type == "theme" -> "👑 Premium"
                                inDiamonds -> "${item.price} diamonds"
                                else -> "${item.price} coins"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }
                val usable = owned || (item.premium && premiumUser)
                when {
                    equipped -> OutlinedButton(onClick = { onEquip(false) }) { Text("Remove") }
                    usable -> Button(onClick = { onEquip(true) }) { Text("Equip") }
                    item.premium || item.type == "theme" -> Text("Premium only", style = MaterialTheme.typography.labelMedium)
                    else -> Button(onClick = onBuy) { Text("Buy") }
                }
            }
        }
    }
}

@Composable
private fun LeaderboardTab(
    eco: EconomyRepository,
    uid: String,
    game: String,
    onGame: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val m = remember { EconomyRepository.month() }
    val rows by remember { eco.observeLeaderboard(m) }.collectAsStateWithLifecycle(initialValue = emptyList<ScoreRow>())
    val gameList = rows.map { it.game to it.gameName.ifBlank { it.game } }.distinct()
    val cur = if (gameList.any { it.first == game }) game else (gameList.firstOrNull()?.first ?: game)
    val top = rows.filter { it.game == cur }.sortedByDescending { it.score }.take(20)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(L("This month's top ($m) · the top player of the month gets ${EconomyRepository.MONTHLY_REWARD} coins + a special badge!", "Is mahine ka top ($m) · mahine ke top player ko ${EconomyRepository.MONTHLY_REWARD} coins + special badge!"))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            gameList.forEach { (id, label) ->
                FilterChip(selected = cur == id, onClick = { onGame(id) }, label = { Text(label) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (top.isEmpty()) item { Text(L("No scores yet. Play in the Arcade and be the first!", "Abhi koi score nahi. Arcade khelo aur pehle bano!")) }
            items(top.size) { i ->
                val r = top[i]
                Surface(shape = RoundedCornerShape(12.dp), tonalElevation = if (r.uid == uid) 4.dp else 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            (when (i) { 0 -> "🥇"; 1 -> "🥈"; 2 -> "🥉"; else -> "${i + 1}." }) + "  " + r.name +
                                if (r.uid == uid) " (You)" else "",
                            fontWeight = if (i < 3) FontWeight.Bold else FontWeight.Normal
                        )
                        Text("${r.score}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

// =====================================================================================
//  ADMIN: Economy tab (Admin panel me)
// =====================================================================================

@Composable
fun AdminEconomyCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    if (!vm.isAdmin()) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val eco = remember { EconomyRepository() }
    val storeItems by remember { eco.observeStore() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val usersState by vm.usersState.collectAsStateWithLifecycle()
    val users = (usersState as? UiState.Success)?.data.orEmpty()
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

    // ---- gift ----
    var q by remember { mutableStateOf("") }
    var target by remember { mutableStateOf<com.example.data.model.UserProfile?>(null) }
    var amount by remember { mutableStateOf("") }
    var gems by remember { mutableStateOf("") }
    var priceTarget by remember { mutableStateOf<StoreItem?>(null) }
    var badge by remember { mutableStateOf("") }
    var giftItemId by remember { mutableStateOf("") }

    // ---- new store item ----
    var newType by remember { mutableStateOf("banner") }
    var newName by remember { mutableStateOf("") }
    var newPrice by remember { mutableStateOf("") }
    var newPremium by remember { mutableStateOf(false) }
    var newC1 by remember { mutableStateOf("#1B2340") }
    var newC2 by remember { mutableStateOf("#3B4CCA") }
    var newAccent by remember { mutableStateOf("#FFD740") }
    var pickedUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { pickedUri = it }

    // ---- coupon ----

    // ---- monthly ----
    var monthOffset by remember { mutableStateOf(0) }
    var lbGame by remember { mutableStateOf("flappy") }
    var confirmAward by remember { mutableStateOf<ScoreRow?>(null) }
    val monthKey = EconomyRepository.month(monthOffset)
    val rows by remember(monthKey) { eco.observeLeaderboard(monthKey) }.collectAsStateWithLifecycle(initialValue = emptyList<ScoreRow>())
    val gameList = rows.map { it.game to it.gameName.ifBlank { it.game } }.distinct()
    val curGame = if (gameList.any { it.first == lbGame }) lbGame else (gameList.firstOrNull()?.first ?: lbGame)
    val top = rows.filter { it.game == curGame }.sortedByDescending { it.score }.take(10)

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {

        // ===== 1. Gift =====
        Section("🎁 Gift (coins / diamonds / item / premium / badge)") {
            OutlinedTextField(
                value = q, onValueChange = { q = it; target = null },
                label = { Text(L("Search by user name", "User ka naam search karo")) }, singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            if (target == null && q.isNotBlank()) {
                users.filter { it.name.lowercase().contains(q.trim().lowercase()) }.take(5).forEach { u ->
                    TextButton(onClick = { target = u; q = u.name }) { Text("@${u.name}") }
                }
            }
            val t = target
            if (t != null) {
                Text("Selected: @${t.name}", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = amount, onValueChange = { amount = it.filter { c -> c.isDigit() || c == '-' }.take(9) },
                    label = { Text("Coins (negative = kaatna)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                Button(onClick = {
                    val n = amount.toLongOrNull()
                    if (n == null || n == 0L) { toast(L("Enter a valid amount.", "Sahi amount daalo.")); return@Button }
                    scope.launch { toast(eco.adminEditWallet(t.id, coinsDelta = n) ?: "Done: ${n} coins → @${t.name}") }
                }) { Text("Gift coins") }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    DiamondIcon(16.dp)
                    Spacer(Modifier.width(5.dp))
                    Text(L("Now: ${diamondBalance(t.id)} diamonds", "Abhi: ${diamondBalance(t.id)} diamonds"))
                }
                OutlinedTextField(
                    value = gems, onValueChange = { gems = it.filter { c -> c.isDigit() }.take(9) },
                    label = { Text("Kitne diamonds") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(L("Give diamonds", "Diamonds do") to 1L, "Diamonds kaato" to -1L).forEach { (label, sign) ->
                        Button(enabled = (gems.toLongOrNull() ?: 0L) > 0L, onClick = {
                            val n = gems.toLongOrNull() ?: return@Button
                            gems = ""
                            scope.launch { toast(eco.adminEditDiamonds(t.id, sign * n)) }
                        }) { Text(label) }
                    }
                }

                Text("Item gift (banner / theme)")
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    storeItems.forEach { it2 ->
                        FilterChip(
                            selected = giftItemId == it2.id, onClick = { giftItemId = it2.id },
                            label = { Text((if (it2.type == "theme") "🎨 " else "🖼 ") + it2.name) }
                        )
                    }
                }
                Button(enabled = giftItemId.isNotBlank(), onClick = {
                    scope.launch { toast(eco.adminEditWallet(t.id, addItem = giftItemId) ?: L("Item gifted.", "Item gift ho gaya.")) }
                }) { Text("Gift selected item") }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { scope.launch { toast(eco.adminEditStyle(t.id, premium = true) ?: "💎 Premium ON") } }) { Text("Premium ON") }
                    OutlinedButton(onClick = { scope.launch { toast(eco.adminEditStyle(t.id, premium = false) ?: "Premium OFF") } }) { Text("Premium OFF") }
                }
                OutlinedTextField(
                    value = badge, onValueChange = { badge = it.take(40) },
                    label = { Text("Special badge text (jaise 🔥 Legend)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Button(enabled = badge.isNotBlank(), onClick = {
                    scope.launch { toast(eco.adminEditStyle(t.id, badge = badge.trim()) ?: L("Badge given.", "Badge de diya.")); badge = "" }
                }) { Text("Give badge") }
            }
        }

        // ===== 2. Store items =====
        Section("🎨 Starter pack: ${STARTER_PACK.count { it.type == "banner" }} banners + ${STARTER_PACK.count { it.type == "theme" }} premium themes") {
            val packScope = PACK_SCOPE // screen hatne par bhi chalta rahe
            val packCtx = LocalContext.current.applicationContext
            Button(onClick = {
                packScope.launch {
                    val repo = EconomyRepository()
                    var error: String? = null
                    for (item in STARTER_PACK) {
                        error = repo.adminSaveItem(item)
                        if (error != null) break
                    }
                    Toast.makeText(packCtx, error ?: L("Starter pack added", "Starter pack add ho gaya"), Toast.LENGTH_LONG).show()
                }
            }) { Text(L("Add starter pack", "Starter pack add karo")) }
        }
        Section(L("🛍 Store: new banner / theme", "🛍 Store: naya banner / theme")) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = newType == "banner", onClick = { newType = "banner" }, label = { Text("Banner") })
                FilterChip(selected = newType == "theme", onClick = { newType = "theme" }, label = { Text("Theme") })
            }
            OutlinedTextField(value = newName, onValueChange = { newName = it.take(30) }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = newPrice, onValueChange = { newPrice = it.filter { c -> c.isDigit() }.take(9) },
                label = { Text(if (newType == "banner") "Price (diamonds)" else "Price (coins)") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth()
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = newPremium, onCheckedChange = { newPremium = it })
                Text(L("👑 Premium only (cannot be bought)", "👑 Premium only (khareed nahi sakte)"))
            }
            if (newType == "banner") {
                OutlinedButton(onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                    Text(if (pickedUri == null) L("Choose banner image", "Banner image chuno") else L("Image selected ✔ (tap again to change)", "Image chuni ✔ (badalne ke liye dobara tap)"))
                }
                pickedUri?.let {
                    AsyncImage(
                        model = it, contentDescription = null, contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(12.dp))
                    )
                }
            } else {
                Text(L("Theme colors (keep them dark, text will be white)", "Theme ke colors (dark rakho, text safed dikhega)"), style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = newC1, onValueChange = { newC1 = it.take(9) }, label = { Text("Start") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = newC2, onValueChange = { newC2 = it.take(9) }, label = { Text("End") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = newAccent, onValueChange = { newAccent = it.take(9) }, label = { Text("Accent") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Box(
                    Modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(12.dp))
                        .background(Brush.linearGradient(listOf(hexColor(newC1, Color.DarkGray), hexColor(newC2, Color.Gray)))),
                    contentAlignment = Alignment.Center
                ) { Text("Preview", color = hexColor(newAccent, Color.White), fontWeight = FontWeight.Bold) }
            }
            Button(enabled = !saving, onClick = {
                val price = newPrice.toLongOrNull() ?: 0L
                if (newName.isBlank()) { toast(L("Enter a name.", "Name daalo.")); return@Button }
                if (!newPremium && price <= 0L) { toast(L("Enter a price (or choose Premium only).", "Price daalo (ya Premium only karo).")); return@Button }
                if (newType == "banner" && pickedUri == null) { toast(L("Choose a banner image.", "Banner image chuno.")); return@Button }
                saving = true
                scope.launch {
                    var url = ""
                    if (newType == "banner") {
                        val r = MediaUploadRepository(ctx).uploadImageUri(pickedUri!!, false)
                        url = r.getOrNull().orEmpty()
                        if (url.isBlank()) { toast("Image upload fail: ${r.exceptionOrNull()?.message ?: ""}"); saving = false; return@launch }
                    }
                    val err = eco.adminSaveItem(
                        StoreItem(
                            type = newType, name = newName, price = price, imageUrl = url,
                            c1 = newC1, c2 = newC2, accent = newAccent, premium = newPremium
                        )
                    )
                    toast(err ?: L("Added to the store ✔", "Store me add ho gaya ✔"))
                    if (err == null) { newName = ""; newPrice = ""; pickedUri = null; newPremium = false }
                    saving = false
                }
            }) { Text(if (saving) "Saving…" else "Add to store") }

            Spacer(Modifier.height(6.dp))
            Text("Store items (${storeItems.size})", fontWeight = FontWeight.Bold)
            storeItems.forEach { it2 ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text((if (it2.type == "theme") "🎨 " else "🖼 ") + it2.name, fontWeight = FontWeight.Bold)
                        Text(
                            if (it2.premium) "Premium" else "${it2.price} " + if (it2.type == "banner") "diamonds" else "coins",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    if (!it2.premium) TextButton(onClick = { priceTarget = it2 }) { Text("Price") }
                    TextButton(onClick = { scope.launch { runCatching { eco.adminSetItemActive(it2.id, !it2.active) } } }) {
                        Text(if (it2.active) "Hide" else "Show")
                    }
                    TextButton(onClick = { scope.launch { runCatching { eco.adminDeleteItem(it2.id) } } }) { Text("Delete") }
                }
            }
        }

        priceTarget?.let { item ->
            var p by remember(item.id) { mutableStateOf(item.price.toString()) }
            AlertDialog(
                onDismissRequest = { priceTarget = null },
                title = { Text(L("New price of ${item.name}", "${item.name} ka naya price")) },
                text = {
                    OutlinedTextField(
                        value = p, onValueChange = { p = it.filter { c -> c.isDigit() }.take(9) },
                        label = { Text(if (item.type == "banner") "Diamonds" else "Coins") }, singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                    )
                },
                confirmButton = {
                    TextButton(enabled = (p.toLongOrNull() ?: 0L) > 0L, onClick = {
                        val n = p.toLongOrNull() ?: return@TextButton
                        priceTarget = null
                        scope.launch { toast(eco.adminSetItemPrice(item.id, n) ?: L("Price changed.", "Price badal gaya.")) }
                    }) { Text("Save") }
                },
                dismissButton = { TextButton(onClick = { priceTarget = null }) { Text("Cancel") } }
            )
        }

        // ===== 4. Monthly leaderboard reward =====
        Section("🏆 Monthly leaderboard reward (${EconomyRepository.MONTHLY_REWARD} coins + badge)") {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = monthOffset == 0, onClick = { monthOffset = 0 }, label = { Text("This month") })
                FilterChip(selected = monthOffset == -1, onClick = { monthOffset = -1 }, label = { Text("Last month") })
            }
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                gameList.forEach { (id, label) ->
                    FilterChip(selected = curGame == id, onClick = { lbGame = id }, label = { Text(label) })
                }
            }
            Text("Month: $monthKey", style = MaterialTheme.typography.bodySmall)
            if (top.isEmpty()) Text(L("No score in this game this month.", "Is mahine is game me koi score nahi."))
            top.forEachIndexed { i, r -> Text("${i + 1}. ${r.name} — ${r.score}") }
            Button(enabled = top.isNotEmpty(), onClick = { confirmAward = top.first() }) { Text("Award #1 player") }
        }
    }

    confirmAward?.let { w ->
        val label = gameList.firstOrNull { it.first == curGame }?.second ?: curGame
        AlertDialog(
            onDismissRequest = { confirmAward = null },
            title = { Text("Award ${w.name}?") },
            text = { Text(L("${w.name} (${w.score}) will get ${EconomyRepository.MONTHLY_REWARD} coins + the \"Top $label · $monthKey\" badge. This happens only once per month and game.", "${w.name} (${w.score}) ko ${EconomyRepository.MONTHLY_REWARD} coins + \"Top $label · $monthKey\" badge milega. Ye ek mahine+game ke liye sirf ek baar hota hai.")) },
            confirmButton = {
                TextButton(onClick = {
                    confirmAward = null
                    scope.launch { toast(eco.adminAwardMonthly(monthKey, curGame, label, w) ?: L("Reward given 🏆", "Reward de diya 🏆")) }
                }) { Text("Award") }
            },
            dismissButton = { TextButton(onClick = { confirmAward = null }) { Text("Cancel") } }
        )
    }
}

@Composable
internal fun Section(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}
