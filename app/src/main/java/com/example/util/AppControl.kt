package com.example.util

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.R
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions

/** Admin ke remote switch (config/control). App ke andar lagte hain, server rules me nahi. */
object AppControl {
    const val PAUSED = "Ye feature abhi admin ne band kiya hai."
    private val switches = listOf(
        "maintenance" to "Maintenance mode (sirf admin andar)",
        "posts" to "Nayi posts band",
        "reels" to "Reel upload band",
        "stories" to "Story band",
        "comments" to "Comments band",
        "live" to "Live band",
        "calls" to "Calls band",
        "chat" to "Chat messages band",
        "ads" to "Ads band",
        "shop" to "Shop band"
    )
    private var on by mutableStateOf(emptySet<String>())
    private var admin = false

    fun isOn(key: String) = key in on

    /** Admin par rok nahi lagti. */
    fun blocked(key: String) = !admin && key in on

    private fun document(context: android.content.Context) =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            .collection("config").document("control")

    @Composable
    fun Gate(isAdmin: Boolean, content: @Composable () -> Unit) {
        admin = isAdmin
        val context = LocalContext.current.applicationContext
        DisposableEffect(Unit) {
            val listener = document(context).addSnapshotListener { doc, _ ->
                if (doc != null) on = switches.map { it.first }.filter { doc.getBoolean(it) == true }.toSet()
            }
            onDispose { listener.remove() }
        }
        if (blocked("maintenance")) {
            Surface(Modifier.fillMaxSize()) {
                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🛠 Filtrom", style = MaterialTheme.typography.headlineMedium)
                    Text("Thodi der me wapas aayenge.", Modifier.padding(16.dp))
                }
            }
        } else content()
    }

    @Composable
    fun AdminSwitches(modifier: Modifier = Modifier) {
        val context = LocalContext.current.applicationContext
        Column(modifier.verticalScroll(rememberScrollState())) {
            switches.forEach { (key, label) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Text(label, Modifier.weight(1f))
                    Switch(checked = isOn(key), onCheckedChange = { value ->
                        document(context).set(mapOf(key to value), SetOptions.merge()).addOnFailureListener {
                            android.widget.Toast.makeText(context, it.message ?: "Fail", android.widget.Toast.LENGTH_LONG).show()
                        }
                    })
                }
            }
        }
    }
}
