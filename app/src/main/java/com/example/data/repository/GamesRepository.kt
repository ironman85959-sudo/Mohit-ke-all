package com.example.data.repository

import com.example.util.L
import android.content.Context
import com.example.data.model.ArcadeGame
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Arcade admin: games/{id} (naam, emoji, version, enabled, order) + gameFiles/{id} (html, version).
 * 4 built-in Kotlin games ke liye sirf override fields (enabled/name/order) rehte hain.
 * HTML game ek baar download hoke filesDir/arcade me save hoti hai, phir offline chalti hai.
 */
class GamesRepository(
    context: Context,
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    companion object {
        const val MAX_HTML_BYTES = 900_000

        val BUILTINS = listOf(
            ArcadeGame("flappy", "Flappy", "", 1, true, 0, true),
            ArcadeGame("snake", "Snake", "", 1, true, 1, true),
            ArcadeGame("jet", "Fighter Jet", "", 1, true, 2, true),
            ArcadeGame("hamster", "Hamster", "", 1, true, 3, true)
        )
        private val BUILTIN_IDS = BUILTINS.map { it.id }.toSet()
    }

    private val dir = File(context.filesDir, "arcade").apply { mkdirs() }

    fun observeGames(): Flow<List<ArcadeGame>> =
        db.collection("games")
            .snapshots()
            .map { snap -> merge(snap.documents) }
            // Rules/network ki dikkat ho to bhi 4 built-in games chalte rahenge
            .catch { emit(BUILTINS) }

    private fun merge(docs: List<DocumentSnapshot>): List<ArcadeGame> {
        val byId = docs.associateBy { it.id }
        val out = mutableListOf<ArcadeGame>()
        BUILTINS.forEach { b ->
            val d = byId[b.id]
            out += if (d == null) b else b.copy(
                name = d.getString("name")?.takeIf { it.isNotBlank() } ?: b.name,
                emoji = d.getString("emoji")?.takeIf { it.isNotBlank() } ?: b.emoji,
                enabled = d.getBoolean("enabled") ?: true,
                order = (d.getLong("order") ?: b.order.toLong()).toInt()
            )
        }
        docs.filter { it.id !in BUILTIN_IDS }.forEach { d ->
            out += ArcadeGame(
                id = d.id,
                name = d.getString("name")?.takeIf { it.isNotBlank() } ?: "Game",
                emoji = d.getString("emoji")?.takeIf { it.isNotBlank() } ?: "",
                version = (d.getLong("version") ?: 1L).toInt(),
                enabled = d.getBoolean("enabled") ?: true,
                order = (d.getLong("order") ?: 100L).toInt(),
                builtin = false
            )
        }
        return out.sortedWith(compareBy({ it.order }, { it.name.lowercase() }))
    }

    /** null = file theek hai, warna user ko dikhane layak error. */
    fun checkHtml(html: String): String? {
        if (html.isBlank()) return L("The file is empty.", "File khali hai.")
        if (html.toByteArray(Charsets.UTF_8).size > MAX_HTML_BYTES) return L("The file is larger than 900 KB.", "File 900 KB se badi hai.")
        val looksHtml = listOf("<html", "<body", "<canvas", "<script").any { html.contains(it, ignoreCase = true) }
        if (!looksHtml) return L("This does not look like an HTML game file.", "Ye HTML game file nahi lag rahi.")
        return null
    }

    // ---------- admin ----------

    suspend fun setEnabled(g: ArcadeGame, enabled: Boolean) {
        db.collection("games").document(g.id).set(mapOf("enabled" to enabled), SetOptions.merge()).await()
    }

    suspend fun rename(g: ArcadeGame, name: String, emoji: String) {
        db.collection("games").document(g.id)
            .set(mapOf("name" to name.trim().take(24), "emoji" to emoji.trim().take(4)), SetOptions.merge())
            .await()
    }

    /** list ka naya order (index = order). */
    suspend fun saveOrder(list: List<ArcadeGame>) {
        val batch = db.batch()
        list.forEachIndexed { i, g ->
            batch.set(db.collection("games").document(g.id), mapOf("order" to i), SetOptions.merge())
        }
        batch.commit().await()
    }

    suspend fun addHtmlGame(name: String, emoji: String, html: String, order: Int) {
        checkHtml(html)?.let { throw IllegalArgumentException(it) }
        val ref = db.collection("games").document()
        val batch = db.batch()
        batch.set(
            ref,
            mapOf(
                "name" to name.trim().take(24),
                "emoji" to emoji.trim().ifBlank { "" }.take(4),
                "version" to 1,
                "enabled" to true,
                "order" to order,
                "builtin" to false,
                "updatedAt" to FieldValue.serverTimestamp()
            )
        )
        batch.set(db.collection("gameFiles").document(ref.id), mapOf("html" to html, "version" to 1))
        batch.commit().await()
    }

    suspend fun updateHtml(g: ArcadeGame, html: String) {
        checkHtml(html)?.let { throw IllegalArgumentException(it) }
        val v = g.version + 1
        val batch = db.batch()
        batch.set(
            db.collection("games").document(g.id),
            mapOf("version" to v, "updatedAt" to FieldValue.serverTimestamp()),
            SetOptions.merge()
        )
        batch.set(db.collection("gameFiles").document(g.id), mapOf("html" to html, "version" to v))
        batch.commit().await()
    }

    suspend fun remove(g: ArcadeGame) {
        if (g.builtin) return
        val batch = db.batch()
        batch.delete(db.collection("games").document(g.id))
        batch.delete(db.collection("gameFiles").document(g.id))
        batch.commit().await()
    }

    // ---------- player ----------

    private fun cached(id: String): List<File> =
        dir.listFiles { f -> f.name.startsWith("${id}_v") }?.toList().orEmpty()

    /** Pehle phone me saved copy (offline), na mile to ek baar Firestore se download. */
    suspend fun loadHtml(g: ArcadeGame): Result<String> = withContext(Dispatchers.IO) {
        val f = File(dir, "${g.id}_v${g.version}.html")
        if (f.exists() && f.length() > 0) return@withContext Result.success(f.readText())
        try {
            val doc = db.collection("gameFiles").document(g.id).get().await()
            val html = doc.getString("html")
                ?: return@withContext Result.failure(IllegalStateException(L("Game file not found.", "Game file nahi mili.")))
            val v = (doc.getLong("version") ?: g.version.toLong()).toInt()
            cached(g.id).forEach { it.delete() }
            File(dir, "${g.id}_v$v.html").writeText(html)
            Result.success(html)
        } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
               
            // Internet na ho to purani saved version chala do
            val old = cached(g.id).firstOrNull()
            if (old != null) Result.success(old.readText()) else Result.failure(e)
        }
    }
}
