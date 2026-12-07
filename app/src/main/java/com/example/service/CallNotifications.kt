package com.example.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity

object CallIntents {
    const val ACTION_ACCEPT = "com.example.CALL_ACCEPT"
    const val ACTION_DECLINE = "com.example.CALL_DECLINE"
    const val ACTION_END = "com.example.CALL_END"
    const val EXTRA_CALL_ID = "call_id"
}

object CallNotifications {
    const val CH_INCOMING = "calls_incoming_v1"
    const val CH_ONGOING = "calls_ongoing_v1"
    const val CH_READY = "calls_ready_v1"
    const val ID_ONGOING = 7001
    const val ID_READY = 7002

    fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val aa = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()
        nm.createNotificationChannel(
            NotificationChannel(CH_INCOMING, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Ringtone and call popup"
                setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE), aa)
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 600, 400, 600, 1200)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ONGOING, "Ongoing call / live", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_READY, "Ready for calls", NotificationManager.IMPORTANCE_MIN)
        )
    }

    private fun canPost(ctx: Context) =
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun openIntent(ctx: Context, id: String, action: String?, req: Int): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).apply {
            this.action = action
            putExtra(CallIntents.EXTRA_CALL_ID, id)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun showIncoming(ctx: Context, callId: String, title: String, kind: String) {
        if (!canPost(ctx)) return
        ensureChannels(ctx)
        val nid = callId.hashCode()
        val decline = PendingIntent.getBroadcast(
            ctx, nid + 1,
            Intent(ctx, CallActionReceiver::class.java).setAction(CallIntents.ACTION_DECLINE)
                .putExtra(CallIntents.EXTRA_CALL_ID, callId),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val full = openIntent(ctx, callId, null, nid + 2)
        val accept = openIntent(ctx, callId, CallIntents.ACTION_ACCEPT, nid + 3)
        val n = NotificationCompat.Builder(ctx, CH_INCOMING)
            .setSmallIcon(android.R.drawable.sym_call_incoming)
            .setContentTitle(title)
            .setContentText("Incoming ${if (kind == "video") "video" else "audio"} call")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(45_000)
            .setContentIntent(full)
            .setFullScreenIntent(full, true)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Decline", decline)
            .addAction(android.R.drawable.sym_action_call, "Accept", accept)
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        runCatching {
            (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(nid, n)
        }
    }

    fun cancelIncoming(ctx: Context, callId: String) {
        runCatching {
            (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(callId.hashCode())
        }
    }

    fun ongoing(ctx: Context, title: String, text: String): Notification {
        ensureChannels(ctx)
        val end = PendingIntent.getBroadcast(
            ctx, 9, Intent(ctx, CallActionReceiver::class.java).setAction(CallIntents.ACTION_END),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(ctx, CH_ONGOING)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle(title).setContentText(text)
            .setOngoing(true).setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openIntent(ctx, "", null, 8))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End", end)
            .build()
    }

    fun ready(ctx: Context): Notification {
        ensureChannels(ctx)
        return NotificationCompat.Builder(ctx, CH_READY)
            .setSmallIcon(android.R.drawable.sym_action_call)
            .setContentTitle("Filtrom is ready for calls")
            .setContentText("Tap to open")
            .setOngoing(true).setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent(ctx, "", null, 7))
            .build()
    }
}
