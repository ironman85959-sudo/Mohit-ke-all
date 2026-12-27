package com.example.ui.screens

import com.example.util.L
import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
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
import com.example.data.call.IceConfig
import com.example.service.CallPrefs
import kotlinx.coroutines.launch

@Composable
fun CallSettingsCard(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var on by remember { mutableStateOf(CallPrefs.listenerOn(ctx)) }
    var info by remember { mutableStateOf(IceConfig.lastInfo) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    fun open(i: Intent) {
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 1.dp, modifier = modifier) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Calls & Live", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Ring even when app is closed", modifier = Modifier.weight(1f))
                Switch(checked = on, onCheckedChange = { v ->
                    if (v && Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    on = v
                    CallPrefs.setListener(ctx, v)
                })
            }
            Text(
                L("A small silent notification stays on, so calls and notifications arrive even when the app is closed.", "Ek chhoti silent notification rehti hai. Phone deep sleep me ho to Cloud Function wala FCM push bhi lagao (functions/index.js)."),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (Build.VERSION.SDK_INT >= 34) {
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (!nm.canUseFullScreenIntent()) {
                    OutlinedButton(onClick = {
                        open(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${ctx.packageName}")))
                    }, modifier = Modifier.fillMaxWidth()) { Text("Allow full-screen call popup") }
                }
            }
            OutlinedButton(onClick = {
                open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }, modifier = Modifier.fillMaxWidth()) { Text("Battery: don't restrict Filtrom") }
            OutlinedButton(onClick = {
                scope.launch { IceConfig.load(ctx, true); info = IceConfig.lastInfo }
            }, modifier = Modifier.fillMaxWidth()) { Text("Test TURN config") }
            Text("TURN: $info", style = MaterialTheme.typography.bodySmall)
        }
    }
}
