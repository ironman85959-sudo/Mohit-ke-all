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
        com.example.util.CrashCatcher.install(this)
        enableEdgeToEdge()
        // Pichla crash ho to pehle wahi dikhao, baaki app band karne wali cheez se pehle
        val crash = com.example.util.CrashCatcher.last(this)
        if (crash != null) {
            setContent {
                androidx.compose.material3.MaterialTheme {
                    com.example.util.CrashCatcher.Report(crash) {
                        com.example.util.CrashCatcher.clear(this)
                        recreate()
                    }
                }
            }
            return
        }
        com.example.util.AppLang.load(this)
        com.example.util.AppLock.load(this)
        com.example.util.Interests.load(this)
        // Ads pehli screen ke baad shuru hon, taaki app jaldi khule
        window.decorView.postDelayed({ com.example.ui.components.initAds(applicationContext) }, 2000)
        if (savedInstanceState == null) AppLinks.handle(intent?.data)
        setContent {
            com.example.ui.intro.IntroGate {
                com.example.ui.auth.AgeGate {
                    com.example.ui.auth.BirthdayGate {
                        com.example.util.AppLock.Gate { FiltromRootApp() }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        AppLinks.handle(intent.data)
    }
}
