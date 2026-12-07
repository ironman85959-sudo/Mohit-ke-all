package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.data.call.CallManager
import com.example.data.call.LiveManager
import com.google.firebase.auth.FirebaseAuth

object CallPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("call_prefs", Context.MODE_PRIVATE)
    fun listenerOn(ctx: Context) = p(ctx).getBoolean("listener", false)
    fun setListener(ctx: Context, on: Boolean) {
        p(ctx).edit().putBoolean("listener", on).apply()
        if (on) CallListenerService.start(ctx) else CallListenerService.stop(ctx)
    }
}

/**
 * Server ke bina incoming call: app band hone par bhi Firestore `calls` sunta rehta hai.
 * (FCM push alag se kaam karta hai, uske liye Cloud Function chahiye.)
 */
class CallListenerService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = CallNotifications.ready(this)
        try {
            if (Build.VERSION.SDK_INT >= 34) {
                ServiceCompat.startForeground(this, CallNotifications.ID_READY, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(CallNotifications.ID_READY, n)
            }
        } catch (_: Exception) {
            stopSelf(); return START_NOT_STICKY
        }
        val uid = FirebaseAuth.getInstance().currentUser?.uid
        if (uid == null) { stopSelf(); return START_NOT_STICKY }
        CallManager.attach(applicationContext, uid)
        LiveManager.attach(applicationContext, uid)
        return START_STICKY
    }

    companion object {
        fun start(ctx: Context) {
            runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, CallListenerService::class.java)) }
        }

        fun stop(ctx: Context) {
            runCatching { ctx.stopService(Intent(ctx, CallListenerService::class.java)) }
        }
    }
}
