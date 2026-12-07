package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.call.CallManager
import com.google.firebase.auth.FirebaseAuth

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
        CallManager.attach(ctx.applicationContext, uid)
        val id = i.getStringExtra(CallIntents.EXTRA_CALL_ID) ?: ""
        when (i.action) {
            CallIntents.ACTION_DECLINE -> CallManager.decline(id)
            CallIntents.ACTION_END -> CallManager.endFromNotification()
        }
    }
}
