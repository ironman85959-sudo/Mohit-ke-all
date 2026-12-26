package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.lifecycle.viewModelScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.PromoPlan
import com.example.data.model.Promotion
import com.example.data.model.RedeemOffer
import com.example.data.model.RedeemRequest
import com.example.data.model.TaskDef
import com.example.data.model.TaskProgress
import com.example.data.model.UiState
import com.example.data.model.Wallet
import com.example.data.repository.EconomyRepository
import com.example.ui.viewmodel.FiltromViewModel
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

// =====================================================================================
//  Coin icon + top-bar chip
// =====================================================================================

@Composable
fun CoinIcon(size: Dp = 18.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(size).clip(CircleShape)
            .background(Brush.linearGradient(listOf(Color(0xFFFFE082), Color(0xFFFFB300))))
            .border(1.dp, Color(0xFFE59A00), CircleShape),
        contentAlignment = Alignment.Center
    ) {
        Box(
            Modifier.size(size * 0.66f).border(1.dp, Color(0xFFE59A00), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text("C", color = Color(0xFF9A6200), fontWeight = FontWeight.ExtraBold, fontSize = (size.value * 0.42f).sp)
        }
    }
}

fun compactCoins(n: Long): String = when {
    n >= 1_000_000L -> String.format("%.1fM", n / 1_000_000.0)
    n >= 10_000L -> String.format("%.1fK", n / 1_000.0)
    else -> n.toString()
}

/** Notification bell ke bagal me: coin icon + balance. Tap = Coin Store. */
@Composable
fun CoinChip(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    val eco = remember { EconomyRepository() }
    val wallet by remember { eco.observeWallet(vm.currentUserId) }.collectAsStateWithLifecycle(initialValue = Wallet())
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.clip(RoundedCornerShape(50)).background(Color(0x33FFB300))
            .clickable { open = true }.padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoinIcon(18.dp)
        Spacer(Modifier.width(5.dp))
        Text(compactCoins(wallet.coins), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
    if (open) CoinStoreDialog(vm = vm, eco = eco, onDismiss = { open = false })
}

// =====================================================================================
//  USER: Earn tab (tasks)
// =====================================================================================

@Composable
fun EarnTab(eco: EconomyRepository, vm: FiltromViewModel, uid: String, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val progress by remember { eco.observeProgress(uid) }.collectAsStateWithLifecycle(initialValue = TaskProgress())
    val claims by remember { eco.observeClaims(uid) }.collectAsStateWithLifecycle(initialValue = emptySet<String>())
    val me = vm.currentProfile()
    val verified = FirebaseAuth.getInstance().currentUser?.isEmailVerified == true
    val today = EconomyRepository.today()

    fun done(t: TaskDef): Boolean = when (t.id) {
        "verify" -> verified
        "checkin" -> true
        "reels5" -> progress.reels >= 5
        "game" -> progress.game
        "follow3" -> (me?.following?.size ?: 0) >= 3
        "profile" -> me != null && me.bio.isNotBlank() && !me.photoUrl.isNullOrBlank()
        "postreel" -> progress.posted
        else -> false
    }

    fun have(t: TaskDef): String = when (t.id) {
        "reels5" -> "${minOf(progress.reels, 5L)}/5"
        "follow3" -> "${minOf(me?.following?.size ?: 0, 3)}/3"
        else -> if (done(t)) "Done" else "0/1"
    }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text(
                "Tasks poore karo, coins kamao. Roz ke tasks har din naye ho jate hain. Coins se Shop me cheezein kharido!",
                style = MaterialTheme.typography.bodyMedium
            )
        }
        items(EconomyRepository.TASKS, key = { it.id }) { t ->
            val period = if (t.daily) today else "once"
            val claimed = (uid + "_" + t.id + "_" + period) in claims
            val ok = done(t)
            Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.title, fontWeight = FontWeight.Bold)
                        Text(
                            t.desc + "  ·  " + have(t) + if (t.daily) "  ·  daily" else "  ·  ek baar",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoinIcon(14.dp)
                            Spacer(Modifier.width(4.dp))
                            Text("+${t.reward}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                        }
                    }
                    when {
                        claimed -> OutlinedButton(onClick = {}, enabled = false) { Text("Claimed ✓") }
                        t.id == "video" -> Button(onClick = {
                            val activity = ctx.findActivity() ?: return@Button
                            com.example.ui.components.showRewardedVideo(activity) {
                                vm.viewModelScope.launch {
                                    val e = eco.claimTask(uid, t)
                                    Toast.makeText(activity, e ?: "+${t.reward} coins mil gaye", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }) { Text("Watch") }
                        ok -> Button(onClick = {
                            val appCtx = ctx.applicationContext
                            vm.viewModelScope.launch {
                                val e = eco.claimTask(uid, t)
                                Toast.makeText(appCtx, e ?: "+${t.reward} coins mil gaye 🎉", Toast.LENGTH_SHORT).show()
                            }
                        }) { Text("Claim") }
                        else -> OutlinedButton(onClick = {}, enabled = false) { Text("Pending") }
                    }
                }
            }
        }
    }
}

// =====================================================================================
//  USER: Redeem tab
// =====================================================================================

@Composable
fun RedeemTab(eco: EconomyRepository, vm: FiltromViewModel, uid: String, wallet: Wallet, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val offers by remember { eco.observeOffers() }.collectAsStateWithLifecycle(initialValue = emptyList<RedeemOffer>())
    val reqs by remember { eco.observeMyRequests(uid) }.collectAsStateWithLifecycle(initialValue = emptyList<RedeemRequest>())
    val now = System.currentTimeMillis()
    val live = offers.filter { it.active && (it.expiresAt == 0L || it.expiresAt > now) }
    var confirm by remember { mutableStateOf<RedeemOffer?>(null) }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text("Coins dekar redeem code lo. Request ke baad code 24 ghante me bheja jata hai.") }
        if (live.isEmpty()) item { Text("Abhi koi redeem offer nahi hai.") }
        items(live, key = { it.id }) { o ->
            Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("₹${o.rupees} redeem code", fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                CoinIcon(14.dp)
                                Spacer(Modifier.width(4.dp))
                                Text("${o.coins} coins", style = MaterialTheme.typography.bodyMedium)
                            }
                            if (o.label.isNotBlank()) Text(o.label, style = MaterialTheme.typography.bodySmall)
                            if (o.expiresAt > 0L) {
                                Text(
                                    "⏳ Limited time · " + DateFormat.getDateInstance().format(Date(o.expiresAt)) + " tak",
                                    style = MaterialTheme.typography.labelSmall, color = Color(0xFFE65100)
                                )
                            }
                        }
                        Button(enabled = wallet.coins >= o.coins, onClick = { confirm = o }) { Text("Redeem") }
                    }
                    LinearProgressIndicator(
                        progress = { (wallet.coins.toFloat() / o.coins.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("${minOf(wallet.coins, o.coins)} / ${o.coins}", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        if (reqs.isNotEmpty()) item { Text("Meri requests", fontWeight = FontWeight.Bold) }
        items(reqs, key = { it.id }) { r ->
            Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("₹${r.rupees} code · ${r.coins} coins", fontWeight = FontWeight.Bold)
                    when (r.status) {
                        "sent" -> {
                            Text("✅ Aapka redeem code:", style = MaterialTheme.typography.bodySmall)
                            Text(r.code, fontWeight = FontWeight.ExtraBold, fontSize = 18.sp)
                            OutlinedButton(onClick = {
                                clip.setText(AnnotatedString(r.code))
                                Toast.makeText(ctx, "Code copy ho gaya", Toast.LENGTH_SHORT).show()
                            }) { Text("Copy code") }
                        }
                        "rejected" -> Text("❌ Request reject hui. Coins wapas wallet me aa gaye.")
                        else -> Text("⏳ Please wait: aapka redeem code 24 ghante ke andar bhej diya jayega.")
                    }
                }
            }
        }
    }

    confirm?.let { o ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("₹${o.rupees} code lena hai?") },
            text = { Text("${o.coins} coins kat jayenge. Code 24 ghante me milega.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch {
                        val e = eco.requestRedeem(uid, vm.currentProfile()?.name ?: "user", o.id)
                        Toast.makeText(ctx, e ?: "Request bhej di gayi ✔ 24 ghante me code milega.", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Haan, redeem") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}

// =====================================================================================
//  USER: Promote reel tab
// =====================================================================================

@Composable
fun PromoteTab(eco: EconomyRepository, vm: FiltromViewModel, uid: String, wallet: Wallet, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val plans by remember { eco.observePlans() }.collectAsStateWithLifecycle(initialValue = emptyList<PromoPlan>())
    val promos by remember { eco.observeAllPromotions() }.collectAsStateWithLifecycle(initialValue = emptyList<Promotion>())
    val reelsState by vm.reelsState.collectAsStateWithLifecycle()
    val mine = (reelsState as? UiState.Success)?.data.orEmpty().filter { it.userId == uid }
    val now = System.currentTimeMillis()
    val livePlans = plans.filter { it.active && (it.expiresAt == 0L || it.expiresAt > now) }
    val myActive = promos.filter { it.uid == uid && it.active && it.endsAt > now }
    var reelId by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf<PromoPlan?>(null) }

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Coins dekar apni reel ko feed me upar dikhao (promote).")
        if (mine.isEmpty()) Text("Pehle koi reel post karo.")
        else {
            Text("Reel chuno", fontWeight = FontWeight.Bold)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                mine.forEach { r ->
                    FilterChip(
                        selected = reelId == r.id, onClick = { reelId = r.id },
                        label = { Text(r.caption.ifBlank { "Reel" }.take(18)) }
                    )
                }
            }
        }
        Text("Plan chuno", fontWeight = FontWeight.Bold)
        if (livePlans.isEmpty()) Text("Abhi koi promotion plan nahi hai.")
        livePlans.forEach { p ->
            Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name, fontWeight = FontWeight.Bold)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CoinIcon(14.dp)
                            Spacer(Modifier.width(4.dp))
                            Text("${p.coins} coins · ${p.days} din", style = MaterialTheme.typography.bodySmall)
                        }
                        if (p.expiresAt > 0L) {
                            Text(
                                "⏳ Limited offer · " + DateFormat.getDateInstance().format(Date(p.expiresAt)) + " tak",
                                style = MaterialTheme.typography.labelSmall, color = Color(0xFFE65100)
                            )
                        }
                    }
                    Button(enabled = reelId.isNotBlank() && wallet.coins >= p.coins, onClick = { confirm = p }) { Text("Promote") }
                }
            }
        }
        if (myActive.isNotEmpty()) {
            Text("Meri chalti promotions", fontWeight = FontWeight.Bold)
            myActive.forEach { pr ->
                Text(
                    "• ${pr.planName} — " + DateFormat.getDateTimeInstance().format(Date(pr.endsAt)) + " tak",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }

    confirm?.let { p ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Reel promote karein?") },
            text = { Text("${p.coins} coins me ${p.days} din tak aapki reel feed me upar dikhegi.") },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    scope.launch {
                        val e = eco.promoteReel(uid, reelId, p)
                        Toast.makeText(ctx, e ?: "Promotion shuru ho gayi 🚀", Toast.LENGTH_LONG).show()
                    }
                }) { Text("Haan") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Cancel") } }
        )
    }
}

// =====================================================================================
//  ADMIN: Redeem requests + offers
// =====================================================================================

@Composable
fun AdminRedeemCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    if (!vm.isAdmin()) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val eco = remember { EconomyRepository() }
    val reqs by remember { eco.observeAllRequests() }.collectAsStateWithLifecycle(initialValue = emptyList<RedeemRequest>())
    val offers by remember { eco.observeOffers() }.collectAsStateWithLifecycle(initialValue = emptyList<RedeemOffer>())
    val codes = remember { mutableStateMapOf<String, String>() }
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()

    var oRupees by remember { mutableStateOf("") }
    var oCoins by remember { mutableStateOf("") }
    var oLabel by remember { mutableStateOf("") }
    var oDays by remember { mutableStateOf("0") }

    val pending = reqs.filter { it.status == "pending" }
    val done = reqs.filter { it.status != "pending" }.take(15)

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Section("🎁 Redeem requests (${pending.size} pending)") {
            if (pending.isEmpty()) Text("Koi pending request nahi.")
            pending.forEach { r ->
                Surface(shape = RoundedCornerShape(12.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("₹${r.rupees} · ${r.coins} coins · @${r.name}", fontWeight = FontWeight.Bold)
                        Text(
                            DateFormat.getDateTimeInstance().format(Date(r.createdAt)) + "  ·  uid: " + r.uid.take(8),
                            style = MaterialTheme.typography.bodySmall
                        )
                        OutlinedTextField(
                            value = codes[r.id] ?: "", onValueChange = { codes[r.id] = it },
                            label = { Text("Redeem code yahan paste karo") }, singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                scope.launch {
                                    val e = eco.adminSendCode(r.id, codes[r.id] ?: "")
                                    toast(e ?: "Code user ko bhej diya ✔")
                                    if (e == null) codes.remove(r.id)
                                }
                            }) { Text("Send") }
                            OutlinedButton(onClick = {
                                scope.launch { toast(eco.adminRejectRequest(r.id) ?: "Reject + coins wapas") }
                            }) { Text("Reject & refund") }
                        }
                    }
                }
            }
            if (done.isNotEmpty()) {
                Text("Pichli requests", fontWeight = FontWeight.Bold)
                done.forEach { r ->
                    Text(
                        (if (r.status == "sent") "✅ " else "❌ ") + "₹${r.rupees} · @${r.name}" +
                            if (r.status == "sent") " · ${r.code}" else " · rejected",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }

        Section("💸 Redeem offers (coins → ₹ code)") {
            Text("Custom amount/offer banao. 'Days' bharoge to limited-time offer banega.", style = MaterialTheme.typography.bodySmall)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = oRupees, onValueChange = { oRupees = it.filter { c -> c.isDigit() }.take(6) }, label = { Text("₹") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = oCoins, onValueChange = { oCoins = it.filter { c -> c.isDigit() }.take(9) }, label = { Text("Coins") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = oDays, onValueChange = { oDays = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Days (0=always)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = oLabel, onValueChange = { oLabel = it.take(40) }, label = { Text("Label (jaise Diwali offer)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    scope.launch {
                        val e = eco.adminSaveOffer(oRupees.toLongOrNull() ?: 0L, oCoins.toLongOrNull() ?: 0L, oLabel, oDays.toIntOrNull() ?: 0)
                        toast(e ?: "Offer add ho gaya ✔")
                        if (e == null) { oRupees = ""; oCoins = ""; oLabel = "" }
                    }
                }) { Text("Add offer") }
                OutlinedButton(onClick = {
                    scope.launch { toast(eco.adminSeedOffers() ?: "Default offers add ho gaye") }
                }) { Text("Add default offers") }
            }
            offers.forEach { o ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("₹${o.rupees} = ${o.coins} coins" + if (!o.active) " (OFF)" else "", fontWeight = FontWeight.Bold)
                        Text(
                            (if (o.label.isNotBlank()) o.label + " · " else "") +
                                (if (o.expiresAt > 0L) "till " + DateFormat.getDateInstance().format(Date(o.expiresAt)) else "always"),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = { scope.launch { runCatching { eco.adminSetOfferActive(o.id, !o.active) } } }) { Text(if (o.active) "Off" else "On") }
                    TextButton(onClick = { scope.launch { runCatching { eco.adminDeleteOffer(o.id) } } }) { Text("Delete") }
                }
            }
        }
    }
}

// =====================================================================================
//  ADMIN: Promotion plans
// =====================================================================================

@Composable
fun AdminPromoCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    if (!vm.isAdmin()) return
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val eco = remember { EconomyRepository() }
    val plans by remember { eco.observePlans() }.collectAsStateWithLifecycle(initialValue = emptyList<PromoPlan>())
    val promos by remember { eco.observeAllPromotions() }.collectAsStateWithLifecycle(initialValue = emptyList<Promotion>())
    fun toast(m: String) = Toast.makeText(ctx, m, Toast.LENGTH_SHORT).show()
    var pName by remember { mutableStateOf("") }
    var pCoins by remember { mutableStateOf("") }
    var pDays by remember { mutableStateOf("3") }
    var pValid by remember { mutableStateOf("0") }
    val now = System.currentTimeMillis()

    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Section("🚀 Reel promotion plans") {
            Text("Jaise: 100 coins = 3 din. 'Days valid' bharoge to limited-time offer banega.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = pName, onValueChange = { pName = it.take(40) }, label = { Text("Plan name") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = pCoins, onValueChange = { pCoins = it.filter { c -> c.isDigit() }.take(9) }, label = { Text("Coins") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = pDays, onValueChange = { pDays = it.filter { c -> c.isDigit() }.take(3) }, label = { Text("Promote days") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = pValid, onValueChange = { pValid = it.filter { c -> c.isDigit() }.take(4) }, label = { Text("Offer days (0=always)") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f)
                )
            }
            Button(onClick = {
                scope.launch {
                    val e = eco.adminSavePlan(pName, pCoins.toLongOrNull() ?: 0L, pDays.toLongOrNull() ?: 0L, pValid.toIntOrNull() ?: 0)
                    toast(e ?: "Plan add ho gaya ✔")
                    if (e == null) { pName = ""; pCoins = "" }
                }
            }) { Text("Add plan") }
            plans.forEach { p ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(p.name + if (!p.active) " (OFF)" else "", fontWeight = FontWeight.Bold)
                        Text(
                            "${p.coins} coins · ${p.days} din · " +
                                (if (p.expiresAt > 0L) "till " + DateFormat.getDateInstance().format(Date(p.expiresAt)) else "always"),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = { scope.launch { runCatching { eco.adminSetPlanActive(p.id, !p.active) } } }) { Text(if (p.active) "Off" else "On") }
                    TextButton(onClick = { scope.launch { runCatching { eco.adminDeletePlan(p.id) } } }) { Text("Delete") }
                }
            }
        }
        Section("📣 Active promotions") {
            val live = promos.filter { it.active && it.endsAt > now }
            if (live.isEmpty()) Text("Abhi koi promotion nahi chal rahi.")
            live.forEach { pr ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${pr.planName} · ${pr.coins} coins", fontWeight = FontWeight.Bold)
                        Text(
                            "reel ${pr.reelId.take(6)} · user ${pr.uid.take(6)} · " + DateFormat.getDateTimeInstance().format(Date(pr.endsAt)),
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    TextButton(onClick = { scope.launch { runCatching { eco.adminEndPromotion(pr.id) } } }) { Text("End") }
                }
            }
        }
    }
}

private tailrec fun android.content.Context.findActivity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.findActivity()
    else -> null
}
