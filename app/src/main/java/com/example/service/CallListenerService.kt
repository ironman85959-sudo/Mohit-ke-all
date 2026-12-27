package com.example.service

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.call.CallManager
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.example.data.call.LiveManager
import com.google.firebase.auth.FirebaseAuth

object CallPrefs {
    private fun p(ctx: Context) = ctx.getSharedPreferences("call_prefs", Context.MODE_PRIVATE)
    fun listenerOn(ctx: Context) = p(ctx).getBoolean("listener", true)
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
        listenNotifs(uid)
        return START_STICKY
    }

    private var notifUid: String? = null
    private var notifListener: ListenerRegistration? = null

    /** Server ke bina: like, comment, message wagaira app band hone par bhi notification bar me. */
    private fun listenNotifs(uid: String) {
        if (notifUid == uid) return
        notifListener?.remove()
        notifUid = uid
        val prefs = getSharedPreferences("notif_listener", Context.MODE_PRIVATE)
        var since = prefs.getLong("since_$uid", System.currentTimeMillis())
        prefs.edit().putLong("since_$uid", since).apply()
        notifListener = FirebaseFirestore.getInstance(getString(R.string.firestore_database_id))
            .collection("notifs")
            .whereEqualTo("toUserId", uid)
            .addSnapshotListener { snap, _ ->
                if (snap == null || FirebaseAuth.getInstance().currentUser?.uid != uid) return@addSnapshotListener
                var newest = since
                snap.documentChanges.forEach { change ->
                    if (change.type != DocumentChange.Type.ADDED) return@forEach
                    val d = change.document
                    val at = d.getTimestamp("createdAt")?.toDate()?.time ?: return@forEach
                    if (at <= since || d.getBoolean("seen") == true) return@forEach
                    newest = maxOf(newest, at)
                    val type = d.getString("type").orEmpty()
                    PushNotifications.ensureChannel(this)
                    PushNotifications.show(
                        this,
                        d.getString("fromName") ?: "Filtrom",
                        notifText(type),
                        type + "_" + d.getString("fromUserId").orEmpty()
                    )
                }
                if (newest > since) {
                    since = newest
                    prefs.edit().putLong("since_$uid", newest).apply()
                }
            }
    }

    private fun notifText(type: String) = when (type) {
        "like" -> "liked your post"
        "comment" -> "commented on your post"
        "reel_like" -> "liked your reel"
        "reel_comment" -> "commented on your reel"
        "story_like" -> "liked your story"
        "follow" -> "started following you"
        "req" -> "sent you a follow request"
        "req_acc" -> "accepted your follow request"
        "dm" -> "sent you a message"
        "mention" -> "mentioned you"
        "collab_inv" -> "invited you to collaborate"
        "support" -> "supported your dream"
        else -> "sent you a notification"
    }

    override fun onDestroy() {
        notifListener?.remove()
        notifListener = null
        notifUid = null
        super.onDestroy()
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
