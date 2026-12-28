package com.example.ui.components

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** uid -> profile photo, taaki comments, notifications, reels har jagah photo dikhe. */
object UserPhotos {
    var map by mutableStateOf<Map<String, String>>(emptyMap())
}
