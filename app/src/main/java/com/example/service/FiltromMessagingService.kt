package com.example.service

import com.example.data.call.CallManager
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

/**
 * FCM data message: { type:"call", callId, kind, title }  (Cloud Function bhejta hai, functions/index.js dekho)
 * type:"cancel" -> popup hata do.
 */
class FiltromMessagingService : FirebaseMessagingService() {
    override fun onNewToken(token: String) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        CallManager.saveToken(applicationContext, uid, token)
    }

    override fun onMessageReceived(m: RemoteMessage) {
        val d = m.data
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        when (d["type"]) {
            "call" -> {
                val id = d["callId"] ?: return
                CallNotifications.showIncoming(applicationContext, id, d["title"] ?: "Filtrom", d["kind"] ?: "audio")
                CallManager.attach(applicationContext, uid)
            }
            "notif" -> {
                val to = d["to"]
                if (!to.isNullOrBlank() && to != uid) return
                PushNotifications.show(
                    applicationContext,
                    d["title"] ?: "Filtrom",
                    d["body"] ?: "New activity",
                    (d["ntype"] ?: "n") + "_" + (d["from"] ?: "")
                )
            }
            "cancel" -> CallNotifications.cancelIncoming(applicationContext, d["callId"] ?: return)
        }
    }
}
