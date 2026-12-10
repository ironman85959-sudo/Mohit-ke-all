package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.repository.AppUpdater
import com.example.data.repository.UpdateInfo
import com.example.ui.viewmodel.FiltromViewModel
import kotlinx.coroutines.launch

/** Admin panel ka "Updates" tab: nayi APK ka link aur version likho, sab users ko update dikhega. */
@Composable
fun AdminUpdateCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    if (!vm.isAdmin()) {
        Text("Sirf admin ke liye.", modifier = modifier)
        return
    }
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf(AppUpdater.DEFAULT_APK_URL) }
    var notes by remember { mutableStateOf("") }
    var sha by remember { mutableStateOf("") }
    var force by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        AppUpdater.fetch()?.let {
            code = it.versionCode.toString(); name = it.versionName
            if (it.apkUrl.isNotBlank()) url = it.apkUrl
            notes = it.notes; sha = it.sha256; force = it.force
        }
    }

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("App update", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "Is phone ki app ka versionCode: ${AppUpdater.currentVersionCode()}. " +
                "Jis versionCode ko yahan likhoge wo isse bada ho to sabko update dikhega.",
            style = MaterialTheme.typography.bodySmall
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = code, onValueChange = { code = it.filter(Char::isDigit).take(6) },
                label = { Text("versionCode") }, singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = name, onValueChange = { name = it.take(12) },
                label = { Text("versionName") }, singleLine = true, modifier = Modifier.weight(1f)
            )
        }
        OutlinedTextField(
            value = url, onValueChange = { url = it },
            label = { Text("APK link (GitHub release)") }, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = notes, onValueChange = { notes = it.take(300) },
            label = { Text("Kya naya hai") }, modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = sha, onValueChange = { sha = it.trim().take(64) },
            label = { Text("SHA-256 (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Switch(checked = force, onCheckedChange = { force = it })
            Text("Zabardasti update (Baad me button nahi)")
        }
        Button(
            enabled = !busy && code.isNotBlank() && name.isNotBlank() && AppUpdater.isAllowedUrl(url.trim()),
            onClick = {
                busy = true
                scope.launch {
                    runCatching {
                        AppUpdater.save(UpdateInfo(code.toInt(), name, url, notes, force, sha))
                    }.onSuccess { vm.emitToast("Update publish ho gaya.") }
                        .onFailure { vm.emitToast(it.message ?: "Save nahi hua.") }
                    busy = false
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (busy) "Please wait…" else "Publish update") }
        if (!AppUpdater.isAllowedUrl(url.trim())) {
            Text(
                "Link ${AppUpdater.ALLOWED_PREFIX} se shuru hona chahiye.",
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
