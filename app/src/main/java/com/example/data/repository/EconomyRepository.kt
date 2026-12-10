package com.example.data.repository

import com.example.data.model.CouponItem
import com.example.data.model.ProfileStyle
import com.example.data.model.ScoreRow
import com.example.data.model.StoreItem
import com.example.data.model.Wallet
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone

/**
 * Coins / store / coupons / monthly leaderboard.
 * Collections: store, wallets, profileStyle, coupons, couponRedeems, scores, rewards
 * Security Firestore rules me hai (firestore-economy-rules.txt) - client pe bharosa nahi kiya.
 */
class EconomyRepository(private val db: FirebaseFirestore = FirebaseFirestore.getInstance()) {

    companion object {
        const val MONTHLY_REWARD = 5000L
        val GAMES = listOf("flappy" to "Flappy", "snake" to "Snake", "jet" to "Fighter Jet")

        /** UTC month key, jaise "2026-12". offset=-1 => pichla mahina. Rules bhi UTC me check karte hain. */
        fun month(offset: Int = 0): String {
            val c = Calendar.getInstance(TimeZone.getTimeZone("UTC"))
            c.add(Calendar.MONTH, offset)
            val f = SimpleDateFormat("yyyy-MM", Locale.US)
            f.timeZone = TimeZone.getTimeZone("UTC")
            return f.format(c.time)
        }
    }

    // ---------------- parsing ----------------
    private fun strList(v: Any?): List<String> = (v as? List<*>)?.map { it.toString() } ?: emptyList()

    private fun item(d: DocumentSnapshot) = StoreItem(
        id = d.id,
        type = d.getString("type") ?: "banner",
        name = d.getString("name") ?: "",
        price = d.getLong("price") ?: 0L,
        imageUrl = d.getString("imageUrl") ?: "",
        c1 = d.getString("c1") ?: "#1B2340",
        c2 = d.getString("c2") ?: "#3B4CCA",
        accent = d.getString("accent") ?: "#FFD740",
        premium = d.getBoolean("premium") ?: false,
        active = d.getBoolean("active") ?: true
    )

    // ---------------- observe ----------------
    fun observeStore(): Flow<List<StoreItem>> =
        db.collection("store").snapshots()
            .map { sn -> sn.documents.map { item(it) }.sortedWith(compareBy({ it.type }, { it.price }, { it.name.lowercase() })) }
            .catch { emit(emptyList()) }

    fun observeWallet(uid: String): Flow<Wallet> =
        db.collection("wallets").document(uid).snapshots()
            .map { d -> Wallet(d.getLong("coins") ?: 0L, strList(d.get("owned"))) }
            .catch { emit(Wallet()) }

    fun observeStyle(uid: String): Flow<ProfileStyle> =
        db.collection("profileStyle").document(uid).snapshots()
            .map { d ->
                ProfileStyle(
                    d.getString("bannerId") ?: "", d.getString("themeId") ?: "",
                    strList(d.get("badges")), d.getBoolean("premium") ?: false
                )
            }
            .catch { emit(ProfileStyle()) }

    fun observeLeaderboard(monthKey: String): Flow<List<ScoreRow>> =
        db.collection("scores").whereEqualTo("month", monthKey).limit(1000).snapshots()
            .map { sn ->
                sn.documents.map { d ->
                    ScoreRow(
                        d.getString("uid") ?: "", d.getString("name") ?: "user",
                        d.getString("game") ?: "", d.getLong("score") ?: 0L
                    )
                }
            }
            .catch { emit(emptyList()) }

    fun observeCoupons(): Flow<List<CouponItem>> =
        db.collection("coupons").snapshots()
            .map { sn ->
                sn.documents.map { d ->
                    CouponItem(
                        d.id, d.getLong("coins") ?: 0L, d.getLong("maxUses") ?: 0L, d.getLong("used") ?: 0L,
                        d.getBoolean("active") ?: true, d.getLong("expiresAt") ?: 0L
                    )
                }.sortedBy { it.code }
            }
            .catch { emit(emptyList()) }

    // ---------------- first-time docs ----------------
    suspend fun ensureWallet(uid: String) {
        val ref = db.collection("wallets").document(uid)
        if (!ref.get().await().exists()) {
            ref.set(mapOf("coins" to 0L, "owned" to emptyList<String>(), "updatedAt" to FieldValue.serverTimestamp())).await()
        }
    }

    suspend fun ensureStyle(uid: String) {
        val ref = db.collection("profileStyle").document(uid)
        if (!ref.get().await().exists()) {
            ref.set(
                mapOf("bannerId" to "", "themeId" to "", "badges" to emptyList<String>(), "premium" to false)
            ).await()
        }
    }

    // ---------------- user actions ----------------
    /** null = ho gaya, warna error text. */
    suspend fun buy(uid: String, itemId: String): String? = try {
        val err = db.runTransaction(Transaction.Function<String?> { tx ->
            val wRef = db.collection("wallets").document(uid)
            val w = tx.get(wRef)
            val s = tx.get(db.collection("store").document(itemId))
            if (!s.exists() || s.getBoolean("active") == false) return@Function "This item is not available."
            if (s.getBoolean("premium") == true) return@Function "This is a Premium item (admin gifts it)."
            val price = s.getLong("price") ?: 0L
            val coins = w.getLong("coins") ?: 0L
            val owned = strList(w.get("owned"))
            if (itemId in owned) return@Function "You already own this."
            if (coins < price) return@Function "Not enough coins."
            tx.update(
                wRef,
                mapOf("coins" to coins - price, "owned" to (owned + itemId), "updatedAt" to FieldValue.serverTimestamp())
            )
            null
        }).await()
        err
    } catch (e: Exception) {
        e.message ?: "Purchase failed."
    }

    /** field: "bannerId" ya "themeId"; id="" = hata do */
    suspend fun equip(uid: String, field: String, id: String): String? = try {
        ensureStyle(uid)
        db.collection("profileStyle").document(uid).update(field, id).await()
        null
    } catch (e: Exception) {
        e.message ?: "Could not equip."
    }

    /** Returns Pair(error, coinsGot) */
    suspend fun redeemCoupon(uid: String, raw: String): Pair<String?, Long> {
        val code = raw.trim().uppercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(24)
        if (code.isEmpty()) return "Enter a coupon code." to 0L
        var got = 0L
        return try {
            ensureWallet(uid)
            val err = db.runTransaction(Transaction.Function<String?> { tx ->
                val cRef = db.collection("coupons").document(code)
                val rRef = db.collection("couponRedeems").document(code + "_" + uid)
                val wRef = db.collection("wallets").document(uid)
                val c = tx.get(cRef)
                val r = tx.get(rRef)
                val w = tx.get(wRef)
                if (!c.exists() || c.getBoolean("active") != true) return@Function "Invalid or expired code."
                val exp = c.getLong("expiresAt") ?: 0L
                if (exp != 0L && exp < System.currentTimeMillis()) return@Function "This code has expired."
                val used = c.getLong("used") ?: 0L
                val max = c.getLong("maxUses") ?: 0L
                if (used >= max) return@Function "This code is fully used."
                if (r.exists()) return@Function "You already used this code."
                val coins = c.getLong("coins") ?: 0L
                tx.set(rRef, mapOf("uid" to uid, "code" to code, "at" to FieldValue.serverTimestamp()))
                tx.update(cRef, "used", used + 1)
                tx.update(
                    wRef,
                    mapOf(
                        "coins" to (w.getLong("coins") ?: 0L) + coins,
                        "lastCoupon" to code,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                got = coins
                null
            }).await()
            err to (if (err == null) got else 0L)
        } catch (e: Exception) {
            (e.message ?: "Could not redeem.") to 0L
        }
    }

    /** Best score ko hi save karta hai (mahine ke hisaab se). */
    suspend fun submitScore(uid: String, name: String, game: String, score: Long) {
        if (score <= 0L || game !in GAMES.map { it.first }) return
        val m = month()
        val ref = db.collection("scores").document("${m}_${game}_$uid")
        db.runTransaction(Transaction.Function<Any?> { tx ->
            val s = tx.get(ref)
            val old = s.getLong("score") ?: 0L
            if (s.exists() && old >= score) return@Function null
            tx.set(
                ref,
                mapOf(
                    "month" to m, "game" to game, "uid" to uid, "name" to name.take(30),
                    "score" to score, "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            null
        }).await()
    }

    // ---------------- admin ----------------
    suspend fun adminEditWallet(uid: String, coinsDelta: Long = 0L, addItem: String? = null): String? = try {
        db.runTransaction(Transaction.Function<Any?> { tx ->
            val ref = db.collection("wallets").document(uid)
            val s = tx.get(ref)
            val coins = (s.getLong("coins") ?: 0L) + coinsDelta
            val owned = strList(s.get("owned")).toMutableList()
            if (addItem != null && addItem !in owned) owned.add(addItem)
            tx.set(
                ref,
                hashMapOf<String, Any>(
                    "coins" to maxOf(0L, coins), "owned" to owned, "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
            null
        }).await()
        null
    } catch (e: Exception) {
        e.message ?: "Failed."
    }

    suspend fun adminEditStyle(uid: String, premium: Boolean? = null, badge: String? = null): String? = try {
        db.runTransaction(Transaction.Function<Any?> { tx ->
            val ref = db.collection("profileStyle").document(uid)
            val s = tx.get(ref)
            val badges = strList(s.get("badges")).toMutableList()
            if (badge != null && badge !in badges) badges.add(badge)
            tx.set(
                ref,
                hashMapOf<String, Any>(
                    "bannerId" to (s.getString("bannerId") ?: ""),
                    "themeId" to (s.getString("themeId") ?: ""),
                    "badges" to badges,
                    "premium" to (premium ?: (s.getBoolean("premium") ?: false))
                )
            )
            null
        }).await()
        null
    } catch (e: Exception) {
        e.message ?: "Failed."
    }

    suspend fun adminSaveItem(i: StoreItem): String? = try {
        val ref = if (i.id.isBlank()) db.collection("store").document() else db.collection("store").document(i.id)
        ref.set(
            hashMapOf<String, Any>(
                "type" to i.type, "name" to i.name.trim().take(30), "price" to i.price,
                "imageUrl" to i.imageUrl, "c1" to i.c1, "c2" to i.c2, "accent" to i.accent,
                "premium" to i.premium, "active" to i.active, "createdAt" to FieldValue.serverTimestamp()
            )
        ).await()
        null
    } catch (e: Exception) {
        e.message ?: "Failed."
    }

    suspend fun adminSetItemActive(id: String, on: Boolean) {
        db.collection("store").document(id).update("active", on).await()
    }

    suspend fun adminDeleteItem(id: String) {
        db.collection("store").document(id).delete().await()
    }

    suspend fun adminSaveCoupon(codeRaw: String, coins: Long, maxUses: Long, validDays: Int): String? {
        val code = codeRaw.trim().uppercase().filter { it.isLetterOrDigit() || it == '_' || it == '-' }.take(24)
        if (code.length < 3) return "Code kam se kam 3 characters ka rakho."
        if (coins <= 0L || maxUses <= 0L) return "Coins aur max uses 1 se zyada hone chahiye."
        return try {
            val exp = if (validDays > 0) System.currentTimeMillis() + validDays * 86_400_000L else 0L
            db.collection("coupons").document(code).set(
                hashMapOf<String, Any>(
                    "coins" to coins, "maxUses" to maxUses, "used" to 0L, "active" to true,
                    "expiresAt" to exp, "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            null
        } catch (e: Exception) {
            e.message ?: "Failed."
        }
    }

    suspend fun adminSetCouponActive(code: String, on: Boolean) {
        db.collection("coupons").document(code).update("active", on).await()
    }

    suspend fun adminDeleteCoupon(code: String) {
        db.collection("coupons").document(code).delete().await()
    }

    /** Mahine ke top player ko 5000 coins + special badge. Ek month+game ek hi baar. */
    suspend fun adminAwardMonthly(monthKey: String, game: String, gameLabel: String, winner: ScoreRow): String? {
        var err: String? = null
        return try {
            db.runTransaction(Transaction.Function<Any?> { tx ->
                val rRef = db.collection("rewards").document("${monthKey}_$game")
                val wRef = db.collection("wallets").document(winner.uid)
                val sRef = db.collection("profileStyle").document(winner.uid)
                val rs = tx.get(rRef)
                val ws = tx.get(wRef)
                val ss = tx.get(sRef)
                if (rs.exists()) { err = "Is mahine ka reward pehle hi de diya gaya hai."; return@Function null }
                tx.set(
                    rRef,
                    hashMapOf<String, Any>(
                        "uid" to winner.uid, "name" to winner.name, "game" to game, "month" to monthKey,
                        "score" to winner.score, "coins" to MONTHLY_REWARD, "at" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    wRef,
                    hashMapOf<String, Any>(
                        "coins" to (ws.getLong("coins") ?: 0L) + MONTHLY_REWARD,
                        "owned" to strList(ws.get("owned")),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                val badges = strList(ss.get("badges")).toMutableList()
                badges.add("🏆 Top $gameLabel · $monthKey")
                tx.set(
                    sRef,
                    hashMapOf<String, Any>(
                        "bannerId" to (ss.getString("bannerId") ?: ""),
                        "themeId" to (ss.getString("themeId") ?: ""),
                        "badges" to badges,
                        "premium" to (ss.getBoolean("premium") ?: false)
                    )
                )
                null
            }).await()
            err
        } catch (e: Exception) {
            e.message ?: "Failed."
        }
    }
}
