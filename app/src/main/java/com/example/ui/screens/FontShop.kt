package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.*
import com.example.ui.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore

/** Price badlo to database rules (fontCoins / prices) me bhi badlo. */
private val COIN_FONTS = mapOf("poppins" to 200L, "comicneue" to 200L, "kalam" to 300L, "courgette" to 300L, "satisfy" to 400L, "shadowsintolight" to 400L)
private val DIAMOND_FONTS = mapOf("amaticsc" to 25L, "lobster" to 30L, "pacifico" to 30L, "righteous" to 40L, "bebasneue" to 40L)
private val PREMIUM_FONTS = listOf("greatvibes", "monoton", "bangers", "permanentmarker")

@Composable
fun FontShop(modifier: Modifier = Modifier) {
    val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
    val context = LocalContext.current.applicationContext
    val db = remember { FirebaseFirestore.getInstance() }
    var coins by remember { mutableStateOf(0L) }
    var diamonds by remember { mutableStateOf(0L) }
    var coinOwned by remember { mutableStateOf(emptyList<String>()) }
    var diamondOwned by remember { mutableStateOf(emptyList<String>()) }
    var premium by remember { mutableStateOf(false) }
    var buy by remember { mutableStateOf<String?>(null) }
    fun list(value: Any?) = (value as? List<*>)?.filterIsInstance<String>().orEmpty()

    DisposableEffect(uid) {
        val a = db.collection("wallets").document(uid).addSnapshotListener { d, _ ->
            coins = d?.getLong("coins") ?: 0; coinOwned = list(d?.get("owned"))
        }
        val b = db.collection("dwallets").document(uid).addSnapshotListener { d, _ ->
            diamonds = d?.getLong("diamonds") ?: 0; diamondOwned = list(d?.get("owned"))
        }
        val c = db.collection("profileStyle").document(uid).addSnapshotListener { d, _ ->
            premium = d?.getBoolean("premium") == true
        }
        onDispose { a.remove(); b.remove(); c.remove() }
    }

    fun purchase(name: String) {
        val id = "font_$name"
        val coinPrice = COIN_FONTS[name]
        val ref = db.collection(if (coinPrice != null) "wallets" else "dwallets").document(uid)
        val money = if (coinPrice != null) "coins" else "diamonds"
        val price = coinPrice ?: DIAMOND_FONTS.getValue(name)
        db.runTransaction { tx ->
            val doc = tx.get(ref)
            val owned = list(doc.get("owned"))
            val balance = doc.getLong(money) ?: 0
            if (id !in owned) {
                check(balance >= price) { com.example.util.L("Not enough balance.", "Balance kam hai.") }
                val data = mutableMapOf<String, Any>(money to balance - price, "owned" to owned + id)
                if (coinPrice != null) data["updatedAt"] = FieldValue.serverTimestamp()
                tx.update(ref, data)
            }
        }.addOnSuccessListener { AppFontChoice.set(context, "f_$name") }
            .addOnFailureListener { Toast.makeText(context, it.message ?: "Fail", Toast.LENGTH_LONG).show() }
    }

    val active = AppFontChoice.id(context)
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("Coins: $coins   Diamonds: $diamonds")
            TextButton(onClick = { AppFontChoice.set(context, "") }) { Text(com.example.util.L("Use default font", "Default font lagao")) }
        }
        val sections = listOf(
            "Simple (coins)" to COIN_FONTS.keys.toList(),
            "Stylish (diamonds)" to DIAMOND_FONTS.keys.toList(),
            "Ultra (premium)" to PREMIUM_FONTS
        )
        sections.forEach { (title, names) ->
            item { Text(title, style = MaterialTheme.typography.titleMedium) }
            items(names.size) { i ->
                val name = names[i]
                val owns = "font_$name" in coinOwned || "font_$name" in diamondOwned || (name in PREMIUM_FONTS && premium)
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("Filtrom 123", fontFamily = appFont("f_$name"), style = MaterialTheme.typography.headlineSmall.copy(fontFamily = appFont("f_$name")))
                            Text(name, style = MaterialTheme.typography.labelSmall)
                        }
                        when {
                            active == "f_$name" -> Text(com.example.util.L("In use", "Laga hai"))
                            owns -> Button(onClick = { AppFontChoice.set(context, "f_$name") }) { Text(com.example.util.L("Apply", "Lagao")) }
                            name in PREMIUM_FONTS -> Text("Premium only")
                            else -> Button(onClick = { buy = name }) {
                                Text(COIN_FONTS[name]?.let { "$it coins" } ?: "${DIAMOND_FONTS[name]} diamonds")
                            }
                        }
                    }
                }
            }
        }
    }
    buy?.let { name ->
        AlertDialog(
            onDismissRequest = { buy = null },
            title = { Text("Font khareedein?") },
            text = { Text(name + " : " + (COIN_FONTS[name]?.let { "$it coins" } ?: "${DIAMOND_FONTS[name]} diamonds")) },
            confirmButton = { TextButton(onClick = { purchase(name); buy = null }) { Text("Khareedo") } },
            dismissButton = { TextButton(onClick = { buy = null }) { Text("Cancel") } }
        )
    }
}
