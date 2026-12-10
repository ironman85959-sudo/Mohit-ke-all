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
            type = ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            if (video) type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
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

        fun start(ctx: Context, title: String, video: Boolean, screen: Boolean = false) {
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
