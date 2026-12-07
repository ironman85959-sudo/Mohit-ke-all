package com.example.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.google.firebase.auth.FirebaseAuth

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED && CallPrefs.listenerOn(ctx) &&
            FirebaseAuth.getInstance().currentUser != null
        ) CallListenerService.start(ctx)
    }
}
