package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.repository.MediaUploadRepository.CldAccount
import com.example.data.repository.MediaUploadRepository.SupaProject
import com.example.ui.viewmodel.FiltromViewModel

/** Sirf admin ko dikhta hai: Supabase projects aur Cloudinary accounts add / switch / remove. */
@Composable
fun AdminStorageCard(vm: FiltromViewModel, modifier: Modifier = Modifier) {
    val cfg by vm.storageConfig.collectAsStateWithLifecycle()

    var sName by remember { mutableStateOf("") }
    var sUrl by remember { mutableStateOf("") }
    var sKey by remember { mutableStateOf("") }
    var sBucket by remember { mutableStateOf("uploads") }
    var cName by remember { mutableStateOf("") }
    var cCloud by remember { mutableStateOf("") }
    var cPreset by remember { mutableStateOf("") }
    var soundsUrl by remember(cfg.soundsUrl) { mutableStateOf(cfg.soundsUrl ?: "") }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Admin: Storage", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Text("Supabase projects (photos)", fontWeight = FontWeight.SemiBold)
            cfg.projects.forEachIndexed { i, p ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(p.name + if (i == cfg.active) "  (active)" else "", fontWeight = FontWeight.Bold)
                        Text(p.url, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    if (i != cfg.active) {
                        TextButton(onClick = { vm.saveSupabaseProjects(cfg.projects, i) }) { Text("Use") }
                    }
                    if (cfg.projects.size > 1) {
                        TextButton(onClick = {
                            val newList = cfg.projects.filterIndexed { idx, _ -> idx != i }
                            val newActive = when {
                                i < cfg.active -> cfg.active - 1
                                i == cfg.active -> 0
                                else -> cfg.active
                            }
                            vm.saveSupabaseProjects(newList, newActive)
                        }) { Text("Remove") }
                    }
                }
            }
            OutlinedTextField(sName, { sName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(sUrl, { sUrl = it }, label = { Text("Project URL (https://xxxx.supabase.co)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(sKey, { sKey = it }, label = { Text("Publishable key") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(sBucket, { sBucket = it }, label = { Text("Bucket") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Button(
                onClick = {
                    if (sUrl.isNotBlank() && sKey.isNotBlank()) {
                        val p = SupaProject(
                            sName.ifBlank { "Project ${cfg.projects.size + 1}" }.trim(),
                            sUrl.trim().trimEnd('/'),
                            sKey.trim(),
                            sBucket.ifBlank { "uploads" }.trim()
                        )
                        vm.saveSupabaseProjects(cfg.projects + p, cfg.active)
                        sName = ""; sUrl = ""; sKey = ""; sBucket = "uploads"
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add Supabase project") }

            HorizontalDivider()

            Text("Cloudinary accounts (reels / audio)", fontWeight = FontWeight.SemiBold)
            cfg.cld.forEachIndexed { i, a ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(a.name + if (i == cfg.cactive) "  (active)" else "", fontWeight = FontWeight.Bold)
                        Text("${a.cloud} / ${a.preset}", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    if (i != cfg.cactive) {
                        TextButton(onClick = { vm.saveCloudinaryAccounts(cfg.cld, i) }) { Text("Use") }
                    }
                    if (cfg.cld.size > 1) {
                        TextButton(onClick = {
                            val newList = cfg.cld.filterIndexed { idx, _ -> idx != i }
                            val newActive = when {
                                i < cfg.cactive -> cfg.cactive - 1
                                i == cfg.cactive -> 0
                                else -> cfg.cactive
                            }
                            vm.saveCloudinaryAccounts(newList, newActive)
                        }) { Text("Remove") }
                    }
                }
            }
            OutlinedTextField(cName, { cName = it }, label = { Text("Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(cCloud, { cCloud = it }, label = { Text("Cloud name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(cPreset, { cPreset = it }, label = { Text("Unsigned upload preset") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedButton(
                onClick = {
                    if (cCloud.isNotBlank() && cPreset.isNotBlank()) {
                        val a = CldAccount(
                            cName.ifBlank { "Account ${cfg.cld.size + 1}" }.trim(),
                            cCloud.trim(),
                            cPreset.trim()
                        )
                        vm.saveCloudinaryAccounts(cfg.cld + a, cfg.cactive)
                        cName = ""; cCloud = ""; cPreset = ""
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Add Cloudinary account") }

            HorizontalDivider()

            Text("Sound library (sounds.json link)", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                soundsUrl, { soundsUrl = it },
                label = { Text("https://.../sounds.json (khali = Supabase bucket)") },
                singleLine = true, modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(onClick = { vm.saveSoundsUrl(soundsUrl) }, modifier = Modifier.fillMaxWidth()) {
                Text("Save sounds link")
            }
        }
    }
}
