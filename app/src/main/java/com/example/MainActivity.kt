package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.ui.screens.FiltromRootApp
import com.example.util.AppLinks

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        com.example.util.AppLang.load(this)
        // Ads pehla screen banne ke baad shuru hon, taaki app jaldi khule
        window.decorView.postDelayed({ com.example.ui.components.initAds(applicationContext) }, 2000)
        if (savedInstanceState == null) AppLinks.handle(intent?.data)
        setContent {
            com.example.ui.auth.AgeGate { com.example.ui.auth.BirthdayGate { FiltromRootApp() } }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppLinks.handle(intent.data)
    }
}
