package com.example.data.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.filtromDataStore: DataStore<Preferences> by preferencesDataStore(name = "filtrom_prefs")

data class LocalPrefsState(
    val darkMode: String = "system",
    val dataSaver: Boolean = false,
    val recentSearches: List<String> = emptyList(),
    val hiddenPostIds: Set<String> = emptySet(),
    val flappyBest: Int = 0,
    val snakeBest: Int = 0,
    val jetBest: Int = 0,
    val hamsterCoins: Int = 0,
    val hamsterTapLevel: Int = 1,
    val hamsterAutoLevel: Int = 0
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val DARK_MODE = stringPreferencesKey("dark_mode")
        val DATA_SAVER = booleanPreferencesKey("data_saver")
        val RECENT_SEARCHES = stringPreferencesKey("recent_searches")
        val HIDDEN_POSTS = stringPreferencesKey("hidden_posts")
        val FLAPPY_BEST = intPreferencesKey("flappy_best")
        val SNAKE_BEST = intPreferencesKey("snake_best")
        val JET_BEST = intPreferencesKey("jet_best")
        val HAMSTER_COINS = intPreferencesKey("hamster_coins")
        val HAMSTER_TAP_LVL = intPreferencesKey("hamster_tap_lvl")
        val HAMSTER_AUTO_LVL = intPreferencesKey("hamster_auto_lvl")
    }

    val stateFlow: Flow<LocalPrefsState> = context.filtromDataStore.data.map { prefs ->
        LocalPrefsState(
            darkMode = prefs[Keys.DARK_MODE] ?: "system",
            dataSaver = prefs[Keys.DATA_SAVER] ?: false,
            recentSearches = (prefs[Keys.RECENT_SEARCHES] ?: "")
                .split("|")
                .map { it.trim() }
                .filter { it.isNotEmpty() },
            hiddenPostIds = (prefs[Keys.HIDDEN_POSTS] ?: "")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toSet(),
            flappyBest = prefs[Keys.FLAPPY_BEST] ?: 0,
            snakeBest = prefs[Keys.SNAKE_BEST] ?: 0,
            jetBest = prefs[Keys.JET_BEST] ?: 0,
            hamsterCoins = prefs[Keys.HAMSTER_COINS] ?: 0,
            hamsterTapLevel = prefs[Keys.HAMSTER_TAP_LVL] ?: 1,
            hamsterAutoLevel = prefs[Keys.HAMSTER_AUTO_LVL] ?: 0
        )
    }

    suspend fun setDarkMode(mode: String) {
        context.filtromDataStore.edit { it[Keys.DARK_MODE] = mode }
    }

    suspend fun setDataSaver(enabled: Boolean) {
        context.filtromDataStore.edit { it[Keys.DATA_SAVER] = enabled }
    }

    suspend fun addRecentSearch(query: String) {
        val clean = query.trim().replace("|", "")
        if (clean.isEmpty()) return
        context.filtromDataStore.edit { prefs ->
            val current = (prefs[Keys.RECENT_SEARCHES] ?: "")
                .split("|")
                .map { it.trim() }
                .filter { it.isNotEmpty() && !it.equals(clean, ignoreCase = true) }
            prefs[Keys.RECENT_SEARCHES] = (listOf(clean) + current).take(8).joinToString("|")
        }
    }

    suspend fun clearRecentSearches() {
        context.filtromDataStore.edit { it[Keys.RECENT_SEARCHES] = "" }
    }

    suspend fun hidePost(postId: String) {
        context.filtromDataStore.edit { prefs ->
            val current = (prefs[Keys.HIDDEN_POSTS] ?: "")
                .split(",")
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .toMutableSet()
            current.add(postId)
            prefs[Keys.HIDDEN_POSTS] = current.take(100).joinToString(",")
        }
    }

    suspend fun updateFlappyBest(score: Int) {
        context.filtromDataStore.edit { prefs ->
            val prev = prefs[Keys.FLAPPY_BEST] ?: 0
            if (score > prev) prefs[Keys.FLAPPY_BEST] = score
        }
    }

    suspend fun updateSnakeBest(score: Int) {
        context.filtromDataStore.edit { prefs ->
            val prev = prefs[Keys.SNAKE_BEST] ?: 0
            if (score > prev) prefs[Keys.SNAKE_BEST] = score
        }
    }

    suspend fun updateJetBest(score: Int) {
        context.filtromDataStore.edit { prefs ->
            val prev = prefs[Keys.JET_BEST] ?: 0
            if (score > prev) prefs[Keys.JET_BEST] = score
        }
    }

    suspend fun saveHamsterProgress(coins: Int, tapLevel: Int, autoLevel: Int) {
        context.filtromDataStore.edit { prefs ->
            prefs[Keys.HAMSTER_COINS] = coins
            prefs[Keys.HAMSTER_TAP_LVL] = tapLevel
            prefs[Keys.HAMSTER_AUTO_LVL] = autoLevel
        }
    }
}
