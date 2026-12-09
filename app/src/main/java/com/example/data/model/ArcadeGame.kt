package com.example.data.model

/**
 * Arcade ka ek game. builtin = true wale 4 Kotlin games hain (flappy, snake, jet, hamster),
 * baaki HTML games hain jinki file Firestore (gameFiles/{id}) me rehti hai.
 */
data class ArcadeGame(
    val id: String,
    val name: String,
    val emoji: String,
    val version: Int,
    val enabled: Boolean,
    val order: Int,
    val builtin: Boolean
)
