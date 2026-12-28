package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat

/** Call / live chalte waqt mic + camera background me bhi chalta rahe. */
class CallForegroundService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val title = intent?.getStringExtra("title") ?: "Filtrom"
        val video = intent?.getBooleanExtra("video", false) ?: false
        val screen = intent?.getBooleanExtra("screen", false) ?: false
        val n = CallNotifications.ongoing(this, title, "Call in progress")
        var type = 0
        if (Build.VERSION.SDK_INT >= 29) {
            // Jis permission ke bina Android 14+ crash karta hai, woh type mat maango
            if (granted(this, android.Manifest.permission.RECORD_AUDIO)) type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (video && granted(this, android.Manifest.permission.CAMERA)) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
            if (screen) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        try {
            ServiceCompat.startForeground(this, CallNotifications.ID_ONGOING, n, type)
            active = true
        } catch (_: Exception) {
            stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        active = false
        super.onDestroy()
    }

    companion object {
        /** startForeground ho chuka hai? (screen share se pehle isi ka intezaar karte hain) */
        @Volatile var active = false

        private fun granted(ctx: Context, permission: String) =
            ContextCompat.checkSelfPermission(ctx, permission) == android.content.pm.PackageManager.PERMISSION_GRANTED

        fun start(ctx: Context, title: String, video: Boolean, screen: Boolean = false) {
            // Sirf live dekhne wale ke paas mic permission nahi hoti: service shuru hi mat karo
            if (!screen && !granted(ctx, android.Manifest.permission.RECORD_AUDIO)) return
            runCatching {
                ContextCompat.startForegroundService(
                    ctx,
                    Intent(ctx, CallForegroundService::class.java)
                        .putExtra("title", title).putExtra("video", video).putExtra("screen", screen)
                )
            }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, CallForegroundService::class.java)) }
        }
    }
}
