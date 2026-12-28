package com.example.ui.components

import com.example.util.L
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.data.repository.AppUpdater
import com.example.data.repository.UpdateInfo
import kotlinx.coroutines.launch
import java.io.File

/** App khulte hi nayi version dhoondta hai. Mile to dialog: download + install. */
@Composable
fun UpdateGate() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var info by remember { mutableStateOf<UpdateInfo?>(null) }
    var dismissed by remember { mutableStateOf(false) }
    var progress by remember { mutableIntStateOf(-1) }
    var error by remember { mutableStateOf<String?>(null) }
    var ready by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(Unit) {
        val i = AppUpdater.fetch()
        if (i != null && AppUpdater.isNewer(i)) info = i
    }

    val i = info ?: return
    if (dismissed) return
    val downloading = progress >= 0

    AlertDialog(
        onDismissRequest = { if (!i.force && !downloading) dismissed = true },
        title = { Text(L("New update: v${i.versionName}", "Naya update: v${i.versionName}")) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (i.notes.isNotBlank()) Text(i.notes, style = MaterialTheme.typography.bodyMedium)
                if (downloading) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    Text(L("Downloading… $progress%", "Download ho raha hai… $progress%"), style = MaterialTheme.typography.bodySmall)
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                enabled = !downloading,
                onClick = {
                    error = null
                    val f = ready
                    if (f != null) {
                        AppUpdater.install(context, f)
                    } else if (!AppUpdater.isAllowedUrl(i.apkUrl)) {
                        error = L("This update link is not allowed.", "Update link allowed nahi hai.")
                    } else if (!AppUpdater.canInstall(context)) {
                        error = L("Allow 'Install unknown apps' in Settings, then come back and tap Update.", "Settings me 'Install unknown apps' allow karo, phir wapas aake Update dabao.")
                        AppUpdater.openInstallPermissionSettings(context)
                    } else {
                        progress = 0
                        scope.launch {
                            runCatching { AppUpdater.download(context, i) { progress = it } }
                                .onSuccess { file ->
                                    progress = -1
                                    ready = file
                                    AppUpdater.install(context, file)
                                }
                                .onFailure {
                                    progress = -1
                                    error = it.message ?: L("Update failed.", "Update fail hua.")
                                }
                        }
                    }
                }
            ) { Text(if (ready != null) "Install" else "Update") }
        },
        dismissButton = {
            if (!i.force) TextButton(enabled = !downloading, onClick = { dismissed = true }) { Text(L("Later", "Baad me")) }
        }
    )
}
