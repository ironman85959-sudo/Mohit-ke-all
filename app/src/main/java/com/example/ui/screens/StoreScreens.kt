package com.example.ui.screens

import androidx.compose.material.icons.filled.WorkspacePremium
import com.example.util.L
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Storefront
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.StoreItem
import com.example.data.model.ProfileStyle
import com.example.data.model.Wallet
import com.example.data.repository.EconomyRepository
import com.example.ui.viewmodel.FiltromViewModel
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.launch

/** Saare payment isi UPI ID par aate hain. */
internal const val UPI_ID = "8595945771.wallet@phonepe"

private val GEM_BRUSH = Brush.linearGradient(listOf(Color(0xFF3A1F9E), Color(0xFF7B55F0), Color(0xFF1FA9C4)))

// =====================================================================================
//  TOP BAR
// =====================================================================================

/** Coins ke bagal: diamond balance. Tap = sirf diamond kharidne wala page. */
@Composable
fun DiamondChip(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    val diamonds = diamondBalance(vm.currentUserId)
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = modifier.clip(RoundedCornerShape(50)).background(Color(0x338B6CFF))
            .clickable { open = true }.padding(horizontal = 8.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        DiamondIcon(18.dp)
        Spacer(Modifier.width(4.dp))
        Text(compactCoins(diamonds), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
    }
    if (open) DiamondBuyDialog(vm) { open = false }
}

@Composable
fun diamondBalance(uid: String): Long = shopState(uid).diamonds

@Composable
fun StoreIconButton(vm: FiltromViewModel) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }, modifier = Modifier.size(40.dp)) {
        Icon(Icons.Rounded.Storefront, contentDescription = "Store")
    }
    if (open) StoreDialog(vm) { open = false }
}

@Composable
fun StoreButton(vm: FiltromViewModel) {
    var open by remember { mutableStateOf(false) }
    Button(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Rounded.Storefront, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        Text("Store")
    }
    if (open) StoreDialog(vm) { open = false }
}

// =====================================================================================
//  PURCHASE REQUESTS
// =====================================================================================

/** admin = sabki pending requests, warna sirf apni. */
@Composable
private fun requests(uid: String, admin: Boolean): List<Req> {
    var list by remember(uid, admin) { mutableStateOf(emptyList<Req>()) }
    DisposableEffect(uid, admin) {
        val col = db.collection("purchases")
        val q = if (admin) col.whereEqualTo("status", "pending") else col.whereEqualTo("uid", uid)
        val l = q.addSnapshotListener { s, _ ->
            if (s != null) list = s.documents.map {
                Req(it.id, it.getString("uid") ?: "", it.getString("name") ?: "", it.getString("pack") ?: "", it.getString("status") ?: "")
            }
        }
        onDispose { l.remove() }
    }
    return list
}

/** Sirf admin UI se call karo. */
@Composable
fun pendingPayments(): Int = requests("", true).size

private fun toast(ctx: Context, m: String) = Toast.makeText(ctx.applicationContext, m, Toast.LENGTH_LONG).show()

// =====================================================================================
//  DIAMOND BUY PAGE
// =====================================================================================

@Composable
private fun FullPage(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text("Close") }
                }
                content()
            }
        }
    }
}

@Composable
fun DiamondBuyDialog(vm: FiltromViewModel, onClose: () -> Unit) {
    val uid = vm.currentUserId
    val mine = requests(uid, false)
    var selected by rememberSaveable { mutableStateOf("") }
    val packs = PACKS.filter { it.diamonds > 0 || it.id == "gold" }

    FullPage(com.example.util.L("Buy diamonds", "Diamonds kharido"), onClose) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GEM_BRUSH).padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    DiamondIcon(44.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(L("Your balance", "Aapka balance"), color = Color.White, style = MaterialTheme.typography.labelMedium)
                        Text("${diamondBalance(uid)}", color = Color.White, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
            items(packs, key = { it.id }) { p ->
                PayBlock(vm, p, selected == p.id) { selected = p.id }
            }
            item { Text(L("Diamonds cannot be converted back to rupees.", "Diamonds rupees mein wapas redeem nahi hote."), style = MaterialTheme.typography.bodySmall) }
            requestHistory(mine)
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.requestHistory(list: List<Req>) {
    if (list.isEmpty()) return
    item { Text("Meri requests", fontWeight = FontWeight.Bold) }
    items(list, key = { "req_" + it.utr }) { r ->
        val (label, color) = when (r.status) {
            "approved" -> "Approved" to Color(0xFF1E9E55)
            "rejected" -> "Rejected" to Color(0xFFD64545)
            else -> "Approval baaki" to Color(0xFFE59A00)
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(PACKS.find { it.id == r.pack }?.label ?: r.pack)
                Text("UTR ${r.utr}", style = MaterialTheme.typography.bodySmall)
            }
            Text(label, color = color, fontWeight = FontWeight.Bold)
        }
    }
}

/** Ek pack ka block: Pay -> UPI app (amount bhara hua) -> UTR -> Get approval. */
@Composable
private fun PayBlock(vm: FiltromViewModel, p: Pack, open: Boolean, onOpen: () -> Unit) {
    val ctx = LocalContext.current
    var utr by rememberSaveable(p.id) { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var showQr by remember { mutableStateOf(false) }
    val first = requests(vm.currentUserId, false).none { it.status == "approved" || it.status == "pending" }
    val price = if (first) firstPrice(p.rupees) else p.rupees
    val link = "upi://pay?pa=${Uri.encode(UPI_ID, "@")}&pn=Filtrom&am=$price&cu=INR"

    fun copy() {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText("UPI ID", UPI_ID))
        toast(ctx, L("UPI ID copied", "UPI ID copy ho gayi"))
    }

    fun pay() {
        onOpen()
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
        val found = ctx.packageManager.queryIntentActivities(intent, 0).isNotEmpty()
        val opened = found && runCatching { ctx.startActivity(Intent.createChooser(intent, L("Choose a UPI app", "UPI app chuno"))) }.isSuccess
        if (!opened) {
            showQr = true
            toast(ctx, L("No UPI app found. Scan the QR or copy the UPI ID to pay.", "UPI app nahi mila. QR scan karo ya UPI ID copy karke pay karo."))
        }
    }

    fun submit() {
        sending = true
        db.collection("purchases").document(utr).set(
            mapOf("uid" to vm.currentUserId, "name" to (vm.currentProfile()?.name ?: ""), "pack" to p.id, "status" to "pending", "at" to FieldValue.serverTimestamp())
        ).addOnSuccessListener { sending = false; utr = ""; toast(ctx, L("Sent for approval. The admin will check it.", "Approval ke liye bhej diya. Admin check karega.")) }
            .addOnFailureListener { sending = false; toast(ctx, L("Not sent: this UTR may have been used already", "Nahi bheji: UTR pehle use hua ho sakta hai")) }
    }

    Surface(
        shape = RoundedCornerShape(20.dp), tonalElevation = 3.dp,
        modifier = Modifier.fillMaxWidth().border(
            if (open) 2.dp else 1.dp, if (open) Color(0xFF8B6CFF) else Color(0x338B6CFF), RoundedCornerShape(20.dp)
        )
    ) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (p.diamonds > 0) DiamondIcon(40.dp) else androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Filled.WorkspacePremium, contentDescription = null, tint = Color(0xFFF59E0B), modifier = Modifier.size(40.dp))
            Text(p.label, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
            Button(onClick = { pay() }, modifier = Modifier.fillMaxWidth()) { Text("Pay ₹$price") }
            if (first) Text(
                L("20% off your first purchase (normal ₹${p.rupees})", "Pehli kharidari par 20% off (normal ₹${p.rupees})"),
                style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = Color(0xFF1E9E55)
            )
            if (!open) {
                TextButton(onClick = onOpen) { Text(L("Paid? Enter the UTR", "Pay kar diya? UTR daalo")) }
            } else {
                Text(L("After paying, enter the 12-digit UTR number from your UPI app here", "Payment ke baad UPI app se 12 digit UTR number yahan daalo"), style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    utr, { v -> utr = v.filter { it.isDigit() }.take(12) },
                    label = { Text("UTR number") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = androidx.compose.ui.text.input.KeyboardType.Number)
                )
                Button(onClick = { submit() }, enabled = utr.length == 12 && !sending, modifier = Modifier.fillMaxWidth()) {
                    Text("Get approval")
                }
                Row {
                    TextButton(onClick = { copy() }) { Text("UPI ID copy") }
                    TextButton(onClick = { showQr = !showQr }) { Text(if (showQr) L("Hide QR", "QR chhupao") else L("Show QR", "QR dikhao")) }
                }
                if (showQr) {
                    UpiQr(link)
                    Text(UPI_ID, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
internal fun UpiQr(link: String) {
    val bmp = remember(link) {
        val m = QRCodeWriter().encode(link, BarcodeFormat.QR_CODE, 480, 480)
        val px = IntArray(480 * 480) { i ->
            if (m.get(i % 480, i / 480)) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        }
        Bitmap.createBitmap(px, 480, 480, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(bmp, contentDescription = "UPI QR", modifier = Modifier.size(200.dp))
}

// =====================================================================================
//  STORE
// =====================================================================================

@Composable
private fun StoreDialog(vm: FiltromViewModel, onClose: () -> Unit) {
    if (com.example.util.AppControl.blocked("shop")) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onClose,
            text = { Text(com.example.util.AppControl.PAUSED) },
            confirmButton = { androidx.compose.material3.TextButton(onClick = onClose) { Text("OK") } }
        )
        return
    }
    val uid = vm.currentUserId
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val eco = remember { EconomyRepository() }
    val wallet by remember { eco.observeWallet(uid) }.collectAsStateWithLifecycle(initialValue = Wallet())
    val style by remember { eco.observeStyle(uid) }.collectAsStateWithLifecycle(initialValue = ProfileStyle())
    val storeItems by remember { eco.observeStore() }.collectAsStateWithLifecycle(initialValue = emptyList())
    val shop = shopState(uid)
    val premium = style.premium
    val mine = requests(uid, false)
    var tab by rememberSaveable { mutableStateOf("Banners") }
    var bannerSection by rememberSaveable { mutableStateOf("Diamonds") }
    var payOpen by rememberSaveable { mutableStateOf(false) }
    var buyDiamonds by remember { mutableStateOf(false) }
    LaunchedEffect(uid) { runCatching { eco.ensureWallet(uid); eco.ensureStyle(uid) } }

    fun use(t: AppTheme?) {
        db.collection("dwallets").document(uid).set(mapOf("themeId" to (t?.id ?: "")), SetOptions.merge())
            .addOnFailureListener { toast(ctx, it.message ?: L("Could not do that", "Nahi ho paya")) }
    }

    fun buy(t: AppTheme) {
        val ref = db.collection("dwallets").document(uid)
        db.runTransaction<String> { tx ->
            val d = tx.get(ref)
            val have = d.getLong("diamonds") ?: 0
            val owned = (d.get("owned") as? List<*>)?.filterIsInstance<String>() ?: emptyList()
            if (t.id in owned) L("You already own this", "Pehle se aapki hai")
            else if (have < t.price) L("You need ${t.price - have} more diamonds", "${t.price - have} diamonds aur chahiye")
            else {
                tx.update(ref, mapOf("diamonds" to have - t.price, "owned" to owned + t.id))
                L("Theme unlocked", "Theme mil gayi")
            }
        }.addOnSuccessListener { toast(ctx, it) }.addOnFailureListener { toast(ctx, it.message ?: "Fail") }
    }

    FullPage("Store", onClose) {
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GEM_BRUSH).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CoinIcon(22.dp)
            Spacer(Modifier.width(6.dp))
            Text("${wallet.coins}", color = Color.White, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.width(18.dp))
            DiamondIcon(22.dp)
            Spacer(Modifier.width(6.dp))
            Text("${shop.diamonds}", color = Color.White, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Button(onClick = { buyDiamonds = true }) { Text("+ Diamonds") }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("Banners", "App themes", "Profile themes", "Premium").forEach { t ->
                FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(t) })
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (tab) {
                "Banners", "Profile themes" -> {
                    val type = if (tab == "Banners") "banner" else "theme"
                    val list = storeItems.filter { it.type == type && it.active && !isRetiredBanner(it, wallet.owned) }
                        .filter { type != "banner" || bannerSectionOf(it) == bannerSection }
                        .sortedBy { it.price }
                    if (type == "banner") item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("Diamonds", "Coins", "Premium").forEach { b ->
                                FilterChip(selected = bannerSection == b, onClick = { bannerSection = b }, label = { Text(b) })
                            }
                        }
                    }
                    if (list.isEmpty()) item { Text(L("No items yet. The admin will add some soon.", "Abhi koi item nahi hai. Admin jaldi add karega.")) }
                    items(list, key = { it.id }) { item ->
                        val equipped = (if (type == "banner") style.bannerId else style.themeId) == item.id
                        ProductCard(
                            item = item, owned = item.id in wallet.owned || (item.premium && premium), equipped = equipped,
                            onBuy = { scope.launch { toast(ctx, eco.buy(uid, item.id) ?: L("Got it! Now apply it.", "Mil gaya! Ab lagao.")) } },
                            onEquip = { on ->
                                scope.launch {
                                    val e = eco.equip(uid, if (type == "banner") "bannerId" else "themeId", if (on) item.id else "")
                                    if (e != null) toast(ctx, e)
                                }
                            }
                        )
                    }
                }

                "App themes" -> {
                    item { OutlinedButton(onClick = { use(null) }, modifier = Modifier.fillMaxWidth()) { Text(L("Apply default theme", "Default theme lagao")) } }
                    items(THEMES, key = { it.id }) { t ->
                        val has = if (t.premium) premium else t.price == 0L || t.id in shop.owned
                        ThemeCard(
                            t = t, has = has, applied = has && shop.themeId == t.id,
                            onClick = { if (has) use(t) else if (t.premium) tab = "Premium" else buy(t) }
                        )
                    }
                }

                else -> {
                    item {
                        Text(
                            if (premium) L("You are Premium.", "Aap Premium ho.") else "Premium: Gold, Neon, Royal aur Crimson themes + premium items.",
                            fontWeight = FontWeight.Bold
                        )
                    }
                    val p = PACKS.first { it.id == "premium" }
                    if (!premium) item { PayBlock(vm, p, payOpen) { payOpen = true } }
                    requestHistory(mine.filter { it.pack == "premium" })
                }
            }
        }
    }
    if (buyDiamonds) DiamondBuyDialog(vm) { buyDiamonds = false }
}

@Composable
private fun ProductCard(item: StoreItem, owned: Boolean, equipped: Boolean, onBuy: () -> Unit, onEquip: (Boolean) -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column {
            if (item.type == "banner") {
                AsyncImage(
                    model = item.imageUrl, contentDescription = item.name, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(130.dp)
                )
            } else {
                Box(Modifier.fillMaxWidth().height(100.dp).background(themeBrush(item)), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(36.dp).clip(CircleShape).background(hexColor(item.accent, Color.White)))
                        Text("Profile preview", color = hexColor(item.accent, Color.White), fontWeight = FontWeight.Bold)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, fontWeight = FontWeight.ExtraBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (owned) Text(L("You own this", "Aapka hai"), style = MaterialTheme.typography.bodySmall)
                        else if (item.premium || item.type == "theme") Text("Premium", style = MaterialTheme.typography.bodySmall)
                        else {
                            if (item.id.startsWith("pack_coin_")) CoinIcon(16.dp) else DiamondIcon(16.dp)
                            Spacer(Modifier.width(4.dp))
                            Text("${item.price}", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                when {
                    equipped -> OutlinedButton(onClick = { onEquip(false) }) { Text(L("Remove", "Hatao")) }
                    owned -> Button(onClick = { onEquip(true) }) { Text(L("Equip", "Lagao")) }
                    !item.premium && item.type != "theme" -> Button(onClick = onBuy) { Text(L("Buy", "Kharido")) }
                }
            }
        }
    }
}

/** Theme ka mini screen preview. */
@Composable
private fun ThemeCard(t: AppTheme, has: Boolean, applied: Boolean, onClick: () -> Unit) {
    val text = Color(t.text)
    Surface(
        shape = RoundedCornerShape(20.dp), color = Color(t.bg),
        modifier = Modifier.fillMaxWidth().border(if (applied) 3.dp else 1.dp, text.copy(alpha = if (applied) 1f else 0.3f), RoundedCornerShape(20.dp))
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(34.dp).clip(CircleShape).background(text))
                Spacer(Modifier.width(10.dp))
                Column {
                    Text(t.name, color = text, fontFamily = t.font, fontWeight = FontWeight.ExtraBold)
                    Text(L("Your app will look like this", "Aapki app aisi dikhegi"), color = text, fontFamily = t.font, style = MaterialTheme.typography.bodySmall)
                }
            }
            Box(Modifier.fillMaxWidth().height(8.dp).clip(CircleShape).background(text.copy(alpha = 0.25f)))
            Box(Modifier.fillMaxWidth(0.6f).height(8.dp).clip(CircleShape).background(text.copy(alpha = 0.25f)))
            Button(
                onClick = onClick, enabled = !applied, modifier = Modifier.align(Alignment.End),
                colors = ButtonDefaults.buttonColors(containerColor = text, contentColor = Color(t.bg))
            ) {
                if (applied) Text(L("Applied", "Lagi hai"), color = text)
                else if (has) Text(com.example.util.L("Apply", "Lagao"))
                else if (t.premium) Text(L("Get Premium", "Premium lo"))
                else {
                    DiamondIcon(16.dp)
                    Spacer(Modifier.width(4.dp))
                    Text("${t.price}")
                }
            }
        }
    }
}

// =====================================================================================
//  ADMIN: Payments
// =====================================================================================

@Composable
fun AdminPaymentsCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    if (!vm.isAdmin()) return
    val ctx = LocalContext.current
    val list = requests("", true)
    var confirm by remember { mutableStateOf<Pair<Req, Boolean>?>(null) }

    fun decide(r: Req, ok: Boolean) {
        val ref = db.collection("purchases").document(r.utr)
        val p = PACKS.find { it.id == r.pack } ?: return toast(ctx, "Anjaan pack: ${r.pack}")
        db.runTransaction<Boolean> { tx ->
            val pending = tx.get(ref).getString("status") == "pending"
            if (pending) {
                tx.update(ref, "status", if (ok) "approved" else "rejected")
                if (ok) {
                    val style = db.collection("profileStyle").document(r.uid)
                    if (p.id == "premium" || p.id == "combo") tx.set(style, mapOf("premium" to true), SetOptions.merge())
                    if (p.id == "gold") tx.set(style, mapOf("badges" to FieldValue.arrayUnion("Gold Supporter")), SetOptions.merge())
                    if (p.diamonds > 0) tx.set(db.collection("dwallets").document(r.uid), mapOf("diamonds" to FieldValue.increment(p.diamonds)), SetOptions.merge())
                }
            }
            pending
        }.addOnSuccessListener { toast(ctx, if (ok) L("Approved", "Approve ho gaya") else L("Rejected", "Reject ho gaya")) }
            .addOnFailureListener { toast(ctx, it.message ?: "Fail") }
    }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item { Text(L("Match both UTR and amount in PhonePe before approving.", "Approve se pehle PhonePe me UTR aur amount dono match karo."), style = MaterialTheme.typography.bodySmall) }
        if (list.isEmpty()) item { Text(L("No payments waiting for approval.", "Koi payment approval baaki nahi.")) }
        items(list, key = { it.utr }) { r ->
            val p = PACKS.find { it.id == r.pack }
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // first purchase: the buyer was shown 20% less
                    val first by produceState<Boolean?>(null, r.uid) {
                        db.collection("purchases").whereEqualTo("uid", r.uid).get()
                            .addOnSuccessListener { s -> value = s.documents.none { it.getString("status") == "approved" } }
                    }
                    val amount = p?.let { if (first == true) firstPrice(it.rupees) else it.rupees }
                    Text("@${r.name} · ${p?.label ?: r.pack} · ₹${amount ?: "?"}" + if (first == true) " (first purchase, 20% off)" else "", fontWeight = FontWeight.Bold)
                    Text("UTR: ${r.utr}")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { confirm = r to true }) { Text("Approve") }
                        OutlinedButton(onClick = { confirm = r to false }) { Text("Reject") }
                    }
                }
            }
        }
    }

    confirm?.let { (r, ok) ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (ok) L("Approve?", "Approve karein?") else L("Reject?", "Reject karein?")) },
            text = { Text("UTR ${r.utr} · @${r.name}") },
            confirmButton = { TextButton(onClick = { confirm = null; decide(r, ok) }) { Text(com.example.util.L("Yes", "Haan")) } },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text(L("No", "Nahi")) } }
        )
    }
}
