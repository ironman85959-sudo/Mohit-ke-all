package com.example.util

import android.app.ActivityManager
import android.content.Context

/** 4 GB ya usse kam RAM wale phone: reels me kam player aur chhota buffer. */
object LowRam {
    fun isLow(context: Context): Boolean {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager ?: return false
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        return am.isLowRamDevice || info.totalMem <= 4L * 1024 * 1024 * 1024
    }
}
