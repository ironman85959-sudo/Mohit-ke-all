package com.example.util

import com.google.firebase.Timestamp
import com.example.BuildConfig
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.runtime.remember
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Button
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.Icons
import android.view.WindowManager
import android.content.ContextWrapper
import android.app.Activity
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

/** Admin's remote controls (config/control). Enforced inside the app, not by server rules. */
object AppControl {
    val PAUSED: String get() = L("The admin has paused this feature.", "Ye feature abhi admin ne band kiya hai.")

    private class Switch_(val key: String, val icon: ImageVector, val english: String, val hinglish: String)

    private val switches = listOf(
        Switch_("maintenance", Icons.Rounded.Build, "Maintenance mode (admin only)", "Maintenance mode (sirf admin andar)"),
        Switch_("readonly", Icons.Rounded.Visibility, "Read-only mode", "Sirf dekhne wala mode"),
        Switch_("posts", Icons.Rounded.PostAdd, "Stop new posts", "Nayi posts band"),
        Switch_("reels", Icons.Rounded.Movie, "Stop reel uploads", "Reel upload band"),
        Switch_("stories", Icons.Rounded.AddCircle, "Stop stories", "Story band"),
        Switch_("comments", Icons.Rounded.Comment, "Stop comments", "Comments band"),
        Switch_("live", Icons.Rounded.LiveTv, "Stop live", "Live band"),
        Switch_("calls", Icons.Rounded.Call, "Stop calls", "Calls band"),
        Switch_("chat", Icons.Rounded.Forum, "Stop chat messages", "Chat messages band"),
        Switch_("ads", Icons.Rounded.Campaign, "Stop ads", "Ads band"),
        Switch_("shop", Icons.Rounded.Storefront, "Close the shop", "Shop band"),
        Switch_("nolinks", Icons.Rounded.LinkOff, "Block links in posts, comments and chat", "Posts, comments, chat me link band"),
        Switch_("newwait", Icons.Rounded.HourglassTop, "New accounts wait 24 hours to post", "Naye account 24 ghante baad post kare"),
        Switch_("hide_reels", Icons.Rounded.VideocamOff, "Hide the Reels tab", "Reels tab chhupao"),
        Switch_("hide_dreams", Icons.Rounded.CloudOff, "Hide the Dreams tab", "Dreams tab chhupao"),
        Switch_("noshots", Icons.Rounded.NoPhotography, "Block screenshots", "Screenshot band"),
        Switch_("noairdrop", Icons.Rounded.Redeem, "Hide airdrops", "Airdrop chhupao"),
        Switch_("games", Icons.Rounded.SportsEsports, "Stop games", "Games band")
    )

    private var on by mutableStateOf(emptySet<String>())
    private var blockedWords by mutableStateOf("")
    private var maxPost by mutableStateOf(0L)
    private var minVersion by mutableStateOf(0L)
    private var maintenanceText by mutableStateOf("")
    private var admin = false

    fun isOn(key: String) = key in on

    /** The admin is never blocked. */
    fun blocked(key: String) = !admin &&
        (key in on || ("readonly" in on && key in setOf("posts", "reels", "stories", "comments", "chat")))

    /** Why this text may not be sent, or null if it is fine. */
    fun textError(text: String, isPost: Boolean = false): String? {
        if (admin) return null
        if ("nolinks" in on && Regex("(https?://|www\\.)", RegexOption.IGNORE_CASE).containsMatchIn(text))
            return L("Links are not allowed right now.", "Abhi link bhejna band hai.")
        val words = blockedWords.split(",").map { it.trim() }.filter { it.isNotEmpty() }
        if (words.any { text.contains(it, ignoreCase = true) })
            return L("This message has a word that is not allowed.", "Is message me ek band shabd hai.")
        if (isPost && maxPost > 0 && text.length > maxPost)
            return L("Posts can be at most $maxPost characters.", "Post $maxPost characters se badi nahi ho sakti.")
        return null
    }

    fun tooNew(createdAt: Timestamp?) = blocked("newwait") && createdAt != null &&
        System.currentTimeMillis() - createdAt.toDate().time < 86_400_000L

    private fun document(context: android.content.Context) =
        FirebaseFirestore.getInstance(context.getString(R.string.firestore_database_id))
            .collection("config").document("control")

    private fun activityOf(context: android.content.Context): Activity? =
        context as? Activity ?: (context as? ContextWrapper)?.baseContext?.let { activityOf(it) }

    @Composable
    fun Gate(isAdmin: Boolean, content: @Composable () -> Unit) {
        admin = isAdmin
        val context = LocalContext.current
        DisposableEffect(Unit) {
            val listener = document(context.applicationContext).addSnapshotListener { doc, _ ->
                if (doc != null) {
                    on = switches.map { it.key }.filter { doc.getBoolean(it) == true }.toSet()
                    blockedWords = doc.getString("blockedWords").orEmpty()
                    maxPost = doc.getLong("maxPost") ?: 0
                    minVersion = doc.getLong("minVersion") ?: 0
                    maintenanceText = doc.getString("maintenanceText").orEmpty()
                }
            }
            onDispose { listener.remove() }
        }
        val secure = blocked("noshots")
        DisposableEffect(secure) {
            val window = activityOf(context)?.window
            if (secure) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            onDispose { if (secure) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
        }
        val outdated = !admin && BuildConfig.VERSION_CODE < minVersion
        if (blocked("maintenance") || outdated) {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Filtrom", style = MaterialTheme.typography.headlineMedium)
                    Text(
                        if (outdated) L("Please update Filtrom to continue.", "Aage badhne ke liye Filtrom update karo.")
                        else maintenanceText.ifBlank { L("We will be back soon.", "Thodi der me wapas aayenge.") },
                        Modifier.padding(16.dp)
                    )
                }
            }
        } else content()
    }

    @Composable
    fun AdminSwitches(modifier: Modifier = Modifier) {
        val context = LocalContext.current.applicationContext
        fun save(data: Map<String, Any>) {
            document(context).set(data, SetOptions.merge()).addOnSuccessListener {
                android.widget.Toast.makeText(context, L("Saved", "Save ho gaya"), android.widget.Toast.LENGTH_SHORT).show()
            }.addOnFailureListener {
                android.widget.Toast.makeText(context, it.message ?: "Failed", android.widget.Toast.LENGTH_LONG).show()
            }
        }
        Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            switches.forEach { s ->
                Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Icon(s.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(10.dp))
                    Text(L(s.english, s.hinglish), Modifier.weight(1f))
                    Switch(checked = isOn(s.key), onCheckedChange = { save(mapOf(s.key to it)) })
                }
            }
            Field(L("Blocked words (comma separated)", "Band shabd (comma se alag)"), blockedWords) { save(mapOf("blockedWords" to it)) }
            Field(L("Longest post, characters (0 = no limit)", "Post ki max lambai (0 = no limit)"), maxPost.toString()) { save(mapOf("maxPost" to (it.toLongOrNull() ?: 0L))) }
            Field(L("Oldest allowed version code (force update)", "Sabse purana allowed version code (force update)"), minVersion.toString()) {
                // never above this phone's own version, so the admin cannot lock everyone out by mistake
                save(mapOf("minVersion" to (it.toLongOrNull() ?: 0L).coerceAtMost(BuildConfig.VERSION_CODE.toLong())))
            }
            Field(L("Maintenance message", "Maintenance message"), maintenanceText) { save(mapOf("maintenanceText" to it)) }
        }
    }

    @Composable
    private fun Field(label: String, current: String, onSave: (String) -> Unit) {
        var text by remember(current) { mutableStateOf(current) }
        OutlinedTextField(text, { text = it.take(500) }, label = { Text(label) }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { onSave(text.trim()) }, enabled = text != current) { Text(L("Save", "Save karo")) }
    }
}
