package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.StoreItem
import com.example.data.model.UiState
import com.example.data.repository.EconomyRepository
import com.example.ui.viewmodel.FiltromViewModel
import com.example.util.L
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import java.security.SecureRandom
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

// Admin access keys. The server rules (rules/access-keys.rules) enforce what a key can do.

private val PERMS = listOf(
    "store" to "Store items",
    "games" to "Games on/off",
    "reports" to "Reports",
    "content" to "Delete posts and reels"
)

private data class AccessKey(
    val code: String,
    val label: String,
    val perms: List<String>,
    val claimedBy: String,
    val active: Boolean
)

private val fs get() = FirebaseFirestore.getInstance()

private fun DocumentSnapshot.toKey() = AccessKey(
    code = id,
    label = getString("label").orEmpty(),
    perms = (get("perms") as? List<*>)?.filterIsInstance<String>().orEmpty(),
    claimedBy = getString("claimedBy").orEmpty(),
    active = getBoolean("active") == true
)

private fun newCode(): String {
    val abc = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    val random = SecureRandom()
    return (1..24).map { abc[random.nextInt(abc.length)] }.joinToString("")
}

private fun errorText(e: Exception?): String =
    if ((e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED)
        L("The server did not allow this. The access-key rules may not be published yet.", "Server ne allow nahi kiya. Access-key rules shayad abhi publish nahi hue.")
    else e?.message ?: L("Could not do that.", "Nahi ho paya.")

/** Admin panel tab: create, view, copy, limit and delete keys. */
@Composable
fun AccessKeysCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    if (!vm.isAdmin()) return
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var keys by remember { mutableStateOf(emptyList<AccessKey>()) }
    var label by remember { mutableStateOf("") }
    var picked by remember { mutableStateOf(setOf("reports")) }
    var shown by remember { mutableStateOf("") }
    var deleting by remember { mutableStateOf<AccessKey?>(null) }
    fun toast(t: String) = Toast.makeText(context, t, Toast.LENGTH_LONG).show()

    DisposableEffect(Unit) {
        val l = fs.collection("adminKeys").addSnapshotListener { s, e ->
            if (s != null) keys = s.documents.map { it.toKey() }
            if (e != null) toast(errorText(e))
        }
        onDispose { l.remove() }
    }

    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(label, { label = it.take(30) }, label = { Text("Key name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                PermChips(picked) { picked = it }
                Button(
                    enabled = label.isNotBlank() && picked.isNotEmpty(),
                    onClick = {
                        val code = newCode()
                        fs.collection("adminKeys").document(code)
                            .set(mapOf("label" to label.trim(), "perms" to picked.toList(), "claimedBy" to "", "active" to true))
                            .addOnFailureListener { toast(errorText(it)) }
                        label = ""
                        shown = code
                    }
                ) { Text("Create key") }
            }
        }
        items(keys, key = { it.code }) { k ->
            val doc = fs.collection("adminKeys").document(k.code)
            Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(k.label, fontWeight = FontWeight.Bold)
                    Text(if (shown == k.code) k.code else "•••• •••• •••• " + k.code.takeLast(4))
                    Text(
                        if (k.claimedBy.isBlank()) "Not used yet" else "Used by " + vm.nameForKey(k.claimedBy),
                        style = MaterialTheme.typography.bodySmall
                    )
                    PermChips(k.perms.toSet()) { doc.update("perms", it.toList()).addOnFailureListener { e -> toast(errorText(e)) } }
                    Row(Modifier.horizontalScroll(rememberScrollState())) {
                        TextButton(onClick = { shown = if (shown == k.code) "" else k.code }) { Text(if (shown == k.code) "Hide" else "Show") }
                        TextButton(onClick = { clipboard.setText(AnnotatedString(k.code)); toast("Copied") }) { Text("Copy") }
                        TextButton(onClick = { doc.update("active", !k.active) }) { Text(if (k.active) "Pause" else "Resume") }
                        if (k.claimedBy.isNotBlank()) TextButton(onClick = { doc.update("claimedBy", "") }) { Text("Free account") }
                        TextButton(onClick = { deleting = k }) { Text("Delete", color = MaterialTheme.colorScheme.error) }
                    }
                }
            }
        }
    }

    deleting?.let { k ->
        ConfirmDelete("Delete key \"${k.label}\"?", { deleting = null }) {
            fs.collection("adminKeys").document(k.code).delete().addOnFailureListener { toast(errorText(it)) }
        }
    }
}

private fun FiltromViewModel.nameForKey(uid: String) =
    (usersState.value as? UiState.Success)?.data?.firstOrNull { it.id == uid }?.name ?: uid.take(8)

@Composable
private fun PermChips(selected: Set<String>, onChange: (Set<String>) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        PERMS.forEach { (id, name) ->
            FilterChip(selected = id in selected, onClick = { onChange(if (id in selected) selected - id else selected + id) }, label = { Text(name) })
        }
    }
}

@Composable
private fun ConfirmDelete(text: String, onClose: () -> Unit, onYes: () -> Unit) {
    androidx.compose.material3.AlertDialog(
        onDismissRequest = onClose,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onYes(); onClose() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onClose) { Text("Cancel") } }
    )
}

/** Settings button for a normal account: enter a key, then use only what it allows. */
@Composable
fun AccessKeyEntry(vm: FiltromViewModel) {
    val uid = vm.currentUserId
    val scope = rememberCoroutineScope()
    var code by remember(uid) { mutableStateOf("") }
    var key by remember(uid) { mutableStateOf<AccessKey?>(null) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }

    DisposableEffect(uid) {
        val l = fs.collection("keyClaims").document(uid).addSnapshotListener { s, _ -> code = s?.getString("code").orEmpty() }
        onDispose { l.remove() }
    }
    DisposableEffect(code) {
        val l = if (code.isBlank()) null else fs.collection("adminKeys").document(code).addSnapshotListener { s, _ ->
            key = s?.takeIf { it.exists() }?.toKey()?.takeIf { it.active && it.claimedBy == uid }
        }
        if (code.isBlank()) key = null
        onDispose { l?.remove() }
    }

    OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
        Text(if (key != null) "Open limited admin panel" else "Admin access key")
    }
    if (!open) return

    val current = key
    if (current == null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { open = false },
            title = { Text("Admin access key") },
            text = {
                Column {
                    OutlinedTextField(input, { input = it.uppercase().filter { c -> c.isLetterOrDigit() }.take(24) }, label = { Text("Key") }, singleLine = true)
                    Text(error, color = MaterialTheme.colorScheme.error)
                }
            },
            confirmButton = {
                TextButton(enabled = input.length == 24, onClick = {
                    scope.launch {
                        error = try {
                            val ref = fs.collection("adminKeys").document(input)
                            val k = ref.get().await().takeIf { it.exists() }?.toKey()
                            when {
                                k == null || !k.active -> L("This key is not valid.", "Ye key valid nahi hai.")
                                k.claimedBy.isNotBlank() && k.claimedBy != uid -> L("This key is used by another account.", "Ye key dusre account par lagi hai.")
                                else -> {
                                    if (k.claimedBy.isBlank()) ref.update("claimedBy", uid).await()
                                    fs.collection("keyClaims").document(uid).set(mapOf("code" to input)).await()
                                    ""
                                }
                            }
                        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
                            errorText(e)
                        }
                    }
                }) { Text("Activate") }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text("Cancel") } }
        )
    } else {
        LimitedPanel(vm, current, onClose = { open = false }) {
            fs.collection("keyClaims").document(uid).delete()
            open = false
        }
    }
}

@Composable
private fun LimitedPanel(vm: FiltromViewModel, key: AccessKey, onClose: () -> Unit, onRemove: () -> Unit) {
    val context = LocalContext.current
    val allowed = PERMS.filter { it.first in key.perms }
    var tab by remember { mutableStateOf("") }
    val current = if (allowed.any { it.first == tab }) tab else allowed.firstOrNull()?.first.orEmpty()
    var ask by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }
    fun failed(e: Exception) = Toast.makeText(context, errorText(e), Toast.LENGTH_LONG).show()

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row {
                    Text("Limited admin", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = onRemove) { Text("Remove key") }
                    TextButton(onClick = onClose) { Text("Close") }
                }
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    allowed.forEach { (id, name) -> FilterChip(selected = current == id, onClick = { tab = id }, label = { Text(name) }) }
                }
                when (current) {
                    "store" -> StoreAccess(::failed)
                    "games" -> GamesAccess(::failed)
                    "reports" -> ReportsAccess(::failed)
                    "content" -> ContentAccess(vm) { title, action -> ask = title to action }
                }
            }
        }
    }
    ask?.let { (title, action) -> ConfirmDelete(title, { ask = null }, action) }
}

@Composable
private fun KeyRow(title: String, action: String, onClick: () -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, modifier = Modifier.weight(1f))
            TextButton(onClick = onClick) { Text(action) }
        }
    }
}

@Composable
private fun StoreAccess(failed: (Exception) -> Unit) {
    val eco = remember { EconomyRepository() }
    val list by remember { eco.observeStore() }.collectAsStateWithLifecycle(initialValue = emptyList<StoreItem>())
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.id }) { item ->
            KeyRow("${item.name} · ${item.price}", if (item.active) "Hide" else "Show") {
                fs.collection("store").document(item.id).update("active", !item.active).addOnFailureListener(failed)
            }
        }
    }
}

@Composable
private fun GamesAccess(failed: (Exception) -> Unit) {
    var games by remember { mutableStateOf(emptyMap<String, Boolean>()) }
    DisposableEffect(Unit) {
        val l = fs.collection("games").addSnapshotListener { s, _ ->
            if (s != null) games = s.documents.associate { it.id to (it.getBoolean("enabled") != false) }
        }
        onDispose { l.remove() }
    }
    val all = (listOf("flappy", "snake", "jet", "hamster") + games.keys).distinct()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(all, key = { it }) { id ->
            val on = games[id] != false
            KeyRow(id, if (on) "Turn off" else "Turn on") {
                fs.collection("games").document(id).set(mapOf("enabled" to !on), SetOptions.merge()).addOnFailureListener(failed)
            }
        }
    }
}

@Composable
private fun ReportsAccess(failed: (Exception) -> Unit) {
    var list by remember { mutableStateOf(emptyList<Pair<String, String>>()) }
    DisposableEffect(Unit) {
        val l = fs.collection("reports").limit(100).addSnapshotListener { s, e ->
            if (s != null) list = s.documents.map { it.id to "${it.getString("kind").orEmpty()}: ${it.getString("reason").orEmpty()} ${it.getString("txt").orEmpty()}" }
            if (e != null) failed(e)
        }
        onDispose { l.remove() }
    }
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.first }) { (id, text) ->
            KeyRow(text, "Dismiss") { fs.collection("reports").document(id).delete().addOnFailureListener(failed) }
        }
    }
}

@Composable
private fun ContentAccess(vm: FiltromViewModel, ask: (String, () -> Unit) -> Unit) {
    val posts by vm.postsState.collectAsStateWithLifecycle()
    val reels by vm.reelsState.collectAsStateWithLifecycle()
    val postList = (posts as? UiState.Success)?.data.orEmpty()
    val reelList = (reels as? UiState.Success)?.data.orEmpty()
    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(postList, key = { "p" + it.id }) { p ->
            KeyRow("Post: " + p.text.take(60), "Delete") { ask("Delete this post?") { vm.deletePost(p.id) } }
        }
        items(reelList, key = { "r" + it.id }) { r ->
            KeyRow("Reel: " + r.caption.take(60), "Delete") { ask("Delete this reel?") { vm.deleteReel(r.id) } }
        }
    }
}
