package com.example.ui.screens

import androidx.compose.material.icons.rounded.VpnKey
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Paid
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Article
import androidx.compose.material.icons.rounded.Group
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserProfile
import com.example.ui.viewmodel.FiltromViewModel
import com.example.data.model.UiState
import java.text.DateFormat
import java.util.Date

private fun strikeEnd(u: UserProfile): Long =
    if (u.strikeAt == null) 0L else u.strikeAt.toDate().time + 86_400_000L

private fun timedOut(u: UserProfile) = !u.suspended && u.strikes >= 2 && strikeEnd(u) > System.currentTimeMillis()
private fun restricted(u: UserProfile) = u.suspended || timedOut(u)

private data class ContentRow(val kind: String, val id: String, val uid: String, val text: String)

/** Admin panel: Users, Content, Reports, Strikes, Storage (web jaisa). Sirf admin ko dikhta hai. */
@Composable
fun AdminPanelDialog(vm: FiltromViewModel, onDismiss: () -> Unit) {
    val usersState by vm.usersState.collectAsStateWithLifecycle()
    val postsState by vm.postsState.collectAsStateWithLifecycle()
    val reelsState by vm.reelsState.collectAsStateWithLifecycle()
    val reports by vm.adminReports.collectAsStateWithLifecycle()
    val verifyReq by vm.verifyRequests.collectAsStateWithLifecycle()

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val posts = (postsState as? UiState.Success)?.data.orEmpty()
    val reels = (reelsState as? UiState.Success)?.data.orEmpty()
    fun nameOf(uid: String) = users.firstOrNull { it.id == uid }?.name?.takeIf { it.isNotBlank() } ?: uid.take(6)

    var tab by remember { mutableStateOf("Users") }
    var query by remember { mutableStateOf("") }
    var userFilter by remember { mutableStateOf("All") }
    var suspendTarget by remember { mutableStateOf<String?>(null) }
    var reason by remember { mutableStateOf("Violation of community rules") }
    var pendingDelete by remember { mutableStateOf<Pair<String, () -> Unit>?>(null) }

    val payPending = pendingPayments()
    val q = query.trim().lowercase()

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface.copy(alpha = 1f)) {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Admin panel", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    TextButton(onClick = onDismiss) { Text("Close") }
                }
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    listOf("Payments", "Users", "Content", "Reports", "Strikes", "Games", "Economy", "Promo", "Updates", "Storage", "Stats", "Announce", "Control", "Tools", "Keys", "Airdrop").forEach { t ->
                        val label = when {
                            t == "Payments" && payPending > 0 -> "Payments ($payPending)"
                            t == "Reports" && reports.isNotEmpty() -> "Reports (${reports.size})"
                            t == "Users" && verifyReq.isNotEmpty() -> "Users (${verifyReq.size})"
                            else -> t
                        }
                        FilterChip(
                            selected = tab == t, onClick = { tab = t }, label = { Text(label) },
                            shape = RoundedCornerShape(14.dp),
                            leadingIcon = { androidx.compose.material3.Icon(adminIcon(t), contentDescription = null, modifier = Modifier.size(18.dp)) }
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))

                if (tab == "Users" || tab == "Content" || tab == "Strikes") {
                    OutlinedTextField(
                        value = query, onValueChange = { query = it },
                        label = { Text("Search by name") }, singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(6.dp))
                }

                when (tab) {
                    "Keys" -> {
                        AccessKeysCard(vm = vm, modifier = Modifier.weight(1f).fillMaxWidth())
                    }

                    "Payments" -> {
                        AdminPaymentsCard(vm = vm, modifier = Modifier.weight(1f).fillMaxWidth())
                    }

                    "Users" -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("All", "Suspended").forEach { f ->
                                FilterChip(selected = userFilter == f, onClick = { userFilter = f }, label = { Text(f) })
                            }
                        }
                        val list = users
                            .filter { (userFilter == "All" || restricted(it)) && (q.isBlank() || it.name.lowercase().contains(q)) }
                            .sortedBy { it.name.lowercase() }
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(list, key = { it.id }) { u ->
                                AdminRow {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(u.name, fontWeight = FontWeight.Bold)
                                        val status = when {
                                            u.suspended -> "Suspended: ${u.reason}"
                                            timedOut(u) -> "Suspended 24h"
                                            else -> u.bio.take(40)
                                        }
                                        Text(
                                            (if (u.strikes > 0) "${u.strikes} strike(s) · " else "") + status,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            FilterChip(
                                                selected = u.verified,
                                                onClick = { vm.adminSetFlag(u.id, "verified", !u.verified) },
                                                label = { Text(if (u.id in verifyReq) "Verified (requested)" else "Verified") }
                                            )
                                            FilterChip(
                                                selected = u.glow,
                                                onClick = { vm.adminSetFlag(u.id, "glow", !u.glow) },
                                                label = { Text("Glow") }
                                            )
                                            if (u.id in verifyReq) {
                                                TextButton(onClick = { vm.adminRejectVerify(u.id) }) { Text("Reject") }
                                            }
                                        }
                                    }
                                    if (u.id != vm.currentUserId) {
                                        if (restricted(u)) {
                                            Button(onClick = { vm.adminUnsuspend(u.id) }) { Text("Unsuspend") }
                                        } else {
                                            OutlinedButton(onClick = { suspendTarget = u.id }) { Text("Suspend") }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Content" -> {
                        val rows = (
                            posts.map { ContentRow("post", it.id, it.userId, it.text.ifBlank { "(photo post)" }) } +
                                reels.map { ContentRow("reel", it.id, it.userId, it.caption.ifBlank { "(reel)" }) }
                            ).filter { q.isBlank() || nameOf(it.uid).lowercase().contains(q) }
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(rows, key = { it.kind + it.id }) { c ->
                                AdminRow {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${c.kind} · ${nameOf(c.uid)}", fontWeight = FontWeight.Bold)
                                        Text(c.text.take(80), style = MaterialTheme.typography.bodySmall)
                                    }
                                    OutlinedButton(onClick = {
                                        pendingDelete = "Delete this ${c.kind}?" to {
                                            if (c.kind == "post") vm.deletePost(c.id) else vm.deleteReel(c.id)
                                        }
                                    }) { Text("Delete") }
                                }
                            }
                        }
                    }

                    "Reports" -> {
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (reports.isEmpty()) item { Text("No reports.") }
                            items(reports, key = { it.id }) { r ->
                                Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Text(
                                            "${r.kind} · reported by ${nameOf(r.by)}" +
                                                (r.time?.let { " · " + DateFormat.getDateTimeInstance().format(Date(it.toDate().time)) } ?: ""),
                                            style = MaterialTheme.typography.labelMedium
                                        )
                                        Text("Against ${nameOf(r.tuid)} · ${r.reason}", fontWeight = FontWeight.Bold)
                                        if (r.txt.isNotBlank()) Text("\u201C${r.txt}\u201D", style = MaterialTheme.typography.bodySmall)
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            when (r.kind) {
                                                "user" -> OutlinedButton(onClick = { suspendTarget = r.tuid }) { Text("Suspend") }
                                                "post", "reel" -> OutlinedButton(onClick = {
                                                    pendingDelete = "Delete this ${r.kind}?" to {
                                                        if (r.kind == "post") vm.deletePost(r.tid) else vm.deleteReel(r.tid)
                                                        vm.adminDismissReport(r.id)
                                                    }
                                                }) { Text("Delete ${r.kind}") }
                                            }
                                            TextButton(onClick = { vm.adminDismissReport(r.id) }) { Text("Dismiss") }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    "Strikes" -> {
                        val list = users
                            .filter { it.strikes > 0 && (q.isBlank() || it.name.lowercase().contains(q)) }
                            .sortedByDescending { strikeEnd(it) }
                        LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (list.isEmpty()) item { Text("No strikes.") }
                            items(list, key = { it.id }) { u ->
                                AdminRow {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(u.name, fontWeight = FontWeight.Bold)
                                        Text(
                                            "${u.strikes} strike(s) · " + when {
                                                u.suspended -> "permanently suspended"
                                                timedOut(u) -> "suspended until " + DateFormat.getDateTimeInstance().format(Date(strikeEnd(u)))
                                                else -> "active"
                                            },
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                    OutlinedButton(onClick = { vm.adminRemoveStrike(u, false) }) { Text("Remove 1") }
                                    TextButton(onClick = { vm.adminRemoveStrike(u, true) }) { Text("Clear") }
                                }
                            }
                        }
                    }

                    "Games" -> {
                        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            AdminGamesCard(vm = vm, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    "Airdrop" -> AdminAirdrop(users, Modifier.weight(1f).fillMaxWidth())
                    "Tools" -> AdminTools(users, Modifier.weight(1f).fillMaxWidth())

                    "Stats" -> AdminStats(Modifier.weight(1f).fillMaxWidth())

                    "Announce" -> AdminAnnounce(Modifier.weight(1f).fillMaxWidth())

                    "Control" -> com.example.util.AppControl.AdminSwitches(Modifier.weight(1f).fillMaxWidth())

                    "Economy" -> {
                        AdminEconomyCard(vm = vm, modifier = Modifier.weight(1f).fillMaxWidth())
                    }

                    "Promo" -> {
                        AdminPromoCard(vm = vm, modifier = Modifier.weight(1f).fillMaxWidth())
                    }

                    "Updates" -> {
                        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            AdminUpdateCard(vm = vm, modifier = Modifier.fillMaxWidth())
                        }
                    }

                    else -> {
                        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                            AdminStorageCard(vm = vm, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
    }

    suspendTarget?.let { uid ->
        AlertDialog(
            onDismissRequest = { suspendTarget = null },
            title = { Text("Suspend ${nameOf(uid)}") },
            text = {
                OutlinedTextField(
                    value = reason, onValueChange = { reason = it },
                    label = { Text("Reason (shown to the user)") }, modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.adminSuspend(uid, reason); suspendTarget = null }) { Text("Suspend") }
            },
            dismissButton = { TextButton(onClick = { suspendTarget = null }) { Text("Cancel") } }
        )
    }

    pendingDelete?.let { (title, action) ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text(title) },
            text = { Text("This can't be undone.") },
            confirmButton = { TextButton(onClick = { action(); pendingDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun AdminRow(content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(shape = RoundedCornerShape(14.dp), tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            content = content
        )
    }
}

private fun adminIcon(tab: String) = with(androidx.compose.material.icons.Icons.Rounded) {
    when (tab) {
        "Payments" -> Payments
        "Users" -> Group
        "Content" -> Article
        "Reports" -> Flag
        "Strikes" -> Gavel
        "Games" -> SportsEsports
        "Economy" -> Paid
        "Promo" -> Campaign
        "Updates" -> SystemUpdate
        "Storage" -> Storage
        "Stats" -> BarChart
        "Announce" -> Notifications
        "Control" -> Tune
        "Keys" -> VpnKey
        else -> Build
    }
}
