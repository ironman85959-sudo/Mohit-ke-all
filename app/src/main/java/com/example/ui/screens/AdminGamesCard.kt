package com.example.ui.screens

import com.example.util.L
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ArcadeGame
import com.example.data.repository.GamesRepository
import com.example.ui.viewmodel.FiltromViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Admin panel ka "Games" tab: built-in games on/off/naam/order, HTML games add/update/remove. */
@Composable
fun AdminGamesCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    if (!vm.isAdmin()) {
        Text(L("Admins only.", "Sirf admin ke liye."), modifier = modifier)
        return
    }

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { GamesRepository(context.applicationContext) }
    val gamesFlow = remember(repo) { repo.observeGames() }
    val games by gamesFlow.collectAsStateWithLifecycle(GamesRepository.BUILTINS)

    var newName by remember { mutableStateOf("") }
    var newEmoji by remember { mutableStateOf("") }
    var pickedHtml by remember { mutableStateOf<String?>(null) }
    var pickedLabel by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var pickFor by remember { mutableStateOf<ArcadeGame?>(null) }
    var renameTarget by remember { mutableStateOf<ArcadeGame?>(null) }
    var removeTarget by remember { mutableStateOf<ArcadeGame?>(null) }

    fun fail(e: Throwable) {
        val m = e.message.orEmpty()
        vm.emitToast(
            if (m.contains("PERMISSION_DENIED", true)) {
                L("Allow admin write for games and gameFiles in Firestore rules.", "Firestore rules me games aur gameFiles ka admin write allow karo.")
            } else {
                m.ifBlank { L("Something went wrong.", "Kuch galat hua.") }
            }
        )
    }

    fun doAction(okMsg: String, block: suspend () -> Unit) {
        scope.launch {
            working = true
            runCatching { block() }
                .onSuccess { vm.emitToast(okMsg) }
                .onFailure { fail(it) }
            working = false
        }
    }

    suspend fun readFile(uri: Uri): Pair<String, String>? = withContext(Dispatchers.IO) {
        runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return@runCatching null
            if (bytes.size > 2_000_000) return@runCatching "" to "BIG"
            val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "game.html"
            bytes.toString(Charsets.UTF_8) to name
        }.getOrNull()
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = pickFor
        pickFor = null
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val read = readFile(uri)
            if (read == null || read.second == "BIG") {
                vm.emitToast(if (read == null) L("Could not read the file.", "File padh nahi payi.") else L("The file is larger than 900 KB.", "File 900 KB se badi hai."))
                return@launch
            }
            val (html, fname) = read
            val err = repo.checkHtml(html)
            if (err != null) {
                vm.emitToast(err)
                return@launch
            }
            if (target == null) {
                pickedHtml = html
                pickedLabel = "$fname · ${html.toByteArray(Charsets.UTF_8).size / 1024} KB"
            } else {
                doAction(L("${target.name} updated (v${target.version + 1}).", "${target.name} update ho gayi (v${target.version + 1}).")) { repo.updateHtml(target, html) }
            }
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Arcade games", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            L("The code for 4 built-in games is in the app: you can turn them on/off and change name and order. ", "4 built-in games ka code app me hai: on/off, naam aur order badal sakte ho. ") +
                L("Add new games from an HTML file (single file, up to 900 KB, must work offline).", "Naye games HTML file se add karo (ek hi file, 900 KB tak, internet ke bina chalni chahiye)."),
            style = MaterialTheme.typography.bodySmall
        )

        games.forEachIndexed { idx, g ->
            Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(g.name, fontWeight = FontWeight.Bold)
                            Text(
                                (if (g.builtin) "Built-in" else "HTML · v${g.version}") +
                                    (if (g.enabled) " · ON" else " · OFF"),
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                        Switch(
                            checked = g.enabled,
                            enabled = !working,
                            onCheckedChange = { on -> doAction(if (on) "${g.name} on." else "${g.name} off.") { repo.setEnabled(g, on) } }
                        )
                        IconButton(
                            enabled = !working && idx > 0,
                            onClick = {
                                val l = games.toMutableList()
                                val t = l[idx]; l[idx] = l[idx - 1]; l[idx - 1] = t
                                doAction(L("Order changed.", "Order badal gaya.")) { repo.saveOrder(l) }
                            }
                        ) { Icon(Icons.Rounded.KeyboardArrowUp, contentDescription = "Up") }
                        IconButton(
                            enabled = !working && idx < games.lastIndex,
                            onClick = {
                                val l = games.toMutableList()
                                val t = l[idx]; l[idx] = l[idx + 1]; l[idx + 1] = t
                                doAction(L("Order changed.", "Order badal gaya.")) { repo.saveOrder(l) }
                            }
                        ) { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Down") }
                    }
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        TextButton(enabled = !working, onClick = { renameTarget = g }) { Text("Rename") }
                        if (!g.builtin) {
                            TextButton(enabled = !working, onClick = {
                                pickFor = g
                                filePicker.launch(arrayOf("*/*"))
                            }) { Text("Update file") }
                            TextButton(enabled = !working, onClick = { removeTarget = g }) { Text("Remove") }
                        }
                    }
                }
            }
        }

        Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(L("Add a new HTML game", "Naya HTML game add karo"), fontWeight = FontWeight.Bold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = newEmoji, onValueChange = { newEmoji = it.take(4) },
                        label = { Text("Icon") }, singleLine = true, modifier = Modifier.width(84.dp)
                    )
                    OutlinedTextField(
                        value = newName, onValueChange = { newName = it.take(24) },
                        label = { Text(com.example.util.L("Game name", "Game ka naam")) }, singleLine = true, modifier = Modifier.weight(1f)
                    )
                }
                OutlinedButton(
                    enabled = !working,
                    onClick = {
                        pickFor = null
                        filePicker.launch(arrayOf("*/*"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (pickedHtml == null) L("Choose HTML file", "HTML file chuno") else "File: $pickedLabel") }
                Button(
                    enabled = !working && newName.isNotBlank() && pickedHtml != null,
                    onClick = {
                        val html = pickedHtml ?: return@Button
                        val order = (games.maxOfOrNull { it.order } ?: 3) + 1
                        val name = newName
                        doAction(L("$name added.", "$name add ho gaya.")) {
                            repo.addHtmlGame(name, newEmoji, html, order)
                            newName = ""
                            pickedHtml = null
                            pickedLabel = ""
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (working) "Please wait…" else "Add game") }
            }
        }
    }

    renameTarget?.let { g ->
        var n by remember(g.id) { mutableStateOf(g.name) }
        var e by remember(g.id) { mutableStateOf(g.emoji) }
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename ${g.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = e, onValueChange = { e = it.take(4) }, label = { Text("Icon") }, singleLine = true)
                    OutlinedTextField(value = n, onValueChange = { n = it.take(24) }, label = { Text("Naam") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = n.isNotBlank(),
                    onClick = {
                        renameTarget = null
                        doAction(L("Name changed.", "Naam badal gaya.")) { repo.rename(g, n, e) }
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } }
        )
    }

    removeTarget?.let { g ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("Remove ${g.name}?") },
            text = { Text(L("This game will be removed from everyone's app. To bring it back you must upload the HTML file again.", "Ye game sabke app se hat jayegi. Wapas laane ke liye HTML file dobara upload karni padegi.")) },
            confirmButton = {
                TextButton(onClick = {
                    removeTarget = null
                    doAction(L("${g.name} removed.", "${g.name} hata di.")) { repo.remove(g) }
                }) { Text("Remove") }
            },
            dismissButton = { TextButton(onClick = { removeTarget = null }) { Text("Cancel") } }
        )
    }
}
