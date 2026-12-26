package com.example.data.repository

import com.example.data.model.CouponItem
import com.example.data.model.PromoPlan
import com.example.data.model.Promotion
import com.example.data.model.RedeemOffer
import com.example.data.model.RedeemRequest
import com.example.data.model.TaskDef
import com.example.data.model.TaskProgress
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

        val TASKS = listOf(
            TaskDef("verify", "Verify your email", "Email verify karo", 5, false),
            TaskDef("video", "Watch a video ad", "Poora video dekho aur coins pao", 10, true),
            TaskDef("checkin", "Daily check-in", "Roz ek baar claim karo", 10, true),
            TaskDef("reels5", "Watch 5 reels", "Aaj 5 reels dekho", 20, true, 5),
            TaskDef("game", "Play an arcade game", "Aaj koi bhi ek game khelo", 30, true),
            TaskDef("follow3", "Follow 3 people", "3 logon ko follow karo", 40, false, 3),
            TaskDef("profile", "Complete your profile", "Photo aur bio dono lagao", 50, false),
            TaskDef("postreel", "Post a reel", "Aaj ek reel post karo", 60, true)
        )

        /** UTC date "2026-12-10" (rules bhi UTC me check karte hain) */
        fun today(): String {
            val f = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            f.timeZone = TimeZone.getTimeZone("UTC")
            return f.format(Calendar.getInstance(TimeZone.getTimeZone("UTC")).time)
        }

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
                        d.getString("game") ?: "", d.getLong("score") ?: 0L,
                        d.getString("gameName") ?: ""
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
            // Banner sirf diamonds se milta hai
            if (s.getString("type") == "theme") return@Function "Themes coins se nahi milti."
            if ((s.getString("type") ?: "banner") == "banner" && !itemId.startsWith("pack_coin_")) {
                val dRef = db.collection("dwallets").document(uid)
                val have = tx.get(dRef).getLong("diamonds") ?: 0L
                if (have < price) return@Function "${price - have} diamonds aur chahiye."
                tx.update(dRef, mapOf("diamonds" to have - price, "lastBanner" to itemId))
                tx.update(wRef, mapOf("owned" to (owned + itemId), "updatedAt" to FieldValue.serverTimestamp()))
                return@Function null
            }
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
    suspend fun submitScore(uid: String, name: String, game: String, gameName: String, score: Long) {
        if (score <= 0L || game.isBlank() || game.length > 40) return
        val m = month()
        val ref = db.collection("scores").document("${m}_${game}_$uid")
        db.runTransaction(Transaction.Function<Any?> { tx ->
            val s = tx.get(ref)
            val old = s.getLong("score") ?: 0L
            if (s.exists() && old >= score) return@Function null
            tx.set(
                ref,
                mapOf(
                    "month" to m, "game" to game, "gameName" to gameName.take(24), "uid" to uid, "name" to name.take(30),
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

    /** delta negative = diamonds kaatna. Balance 0 se neeche nahi jata. Naya balance toast me dikhta hai. */
    suspend fun adminEditDiamonds(uid: String, delta: Long): String = try {
        val now = db.runTransaction(Transaction.Function<Long> { tx ->
            val ref = db.collection("dwallets").document(uid)
            val v = maxOf(0L, (tx.get(ref).getLong("diamonds") ?: 0L) + delta)
            tx.set(ref, mapOf("diamonds" to v), SetOptions.merge())
            v
        }).await()
        "Ho gaya. Naya balance: $now diamonds"
    } catch (e: Exception) {
        e.message ?: "Failed."
    }

    suspend fun adminSetItemPrice(id: String, price: Long): String? = try {
        db.collection("store").document(id).update("price", price).await()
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

    // =====================================================================
    //  TASKS (coin kamao)
    // =====================================================================
    fun observeProgress(uid: String): Flow<TaskProgress> =
        db.collection("taskProgress").document(uid).snapshots()
            .map { d ->
                val same = d.getString("day") == today()
                TaskProgress(
                    reels = if (same) (d.getLong("reels") ?: 0L) else 0L,
                    game = if (same) (d.getBoolean("game") ?: false) else false,
                    posted = if (same) (d.getBoolean("posted") ?: false) else false,
                    follows = d.getLong("follows") ?: 0L
                )
            }
            .catch { emit(TaskProgress()) }

    /** Ab tak ke claim ids ("uid_task_period"). */
    fun observeClaims(uid: String): Flow<Set<String>> =
        db.collection("claims").whereEqualTo("uid", uid).snapshots()
            .map { sn -> sn.documents.map { it.id }.toSet() }
            .catch { emit(emptySet()) }

    /** key: reels | game | posted | follows. Fail ho to chup-chap ignore. */
    suspend fun bumpTask(uid: String, key: String) {
        runCatching {
            val ref = db.collection("taskProgress").document(uid)
            db.runTransaction(Transaction.Function<Any?> { tx ->
                val s = tx.get(ref)
                val t = today()
                val same = s.getString("day") == t
                val reels = if (same) (s.getLong("reels") ?: 0L) else 0L
                val game = if (same) (s.getBoolean("game") ?: false) else false
                val posted = if (same) (s.getBoolean("posted") ?: false) else false
                val follows = s.getLong("follows") ?: 0L
                val m = hashMapOf<String, Any>(
                    "day" to t, "reels" to reels, "game" to game, "posted" to posted,
                    "follows" to follows, "updatedAt" to FieldValue.serverTimestamp()
                )
                when (key) {
                    "reels" -> m["reels"] = minOf(reels + 1, 50L)
                    "game" -> m["game"] = true
                    "posted" -> m["posted"] = true
                    "follows" -> m["follows"] = minOf(follows + 1, 1000L)
                }
                tx.set(ref, m)
                null
            }).await()
        }
    }

    /** Reward claim. Eligibility UI check karti hai; double-claim rules + claim doc rokte hain. */
    suspend fun claimTask(uid: String, t: TaskDef): String? = try {
        ensureWallet(uid)
        val period = if (t.daily) today() else "once"
        val cid = uid + "_" + t.id + "_" + period
        val err = db.runTransaction(Transaction.Function<String?> { tx ->
            val cRef = db.collection("claims").document(cid)
            val wRef = db.collection("wallets").document(uid)
            val c = tx.get(cRef)
            val w = tx.get(wRef)
            if (c.exists()) return@Function "Ye reward pehle hi le chuke ho."
            tx.set(
                cRef,
                mapOf("uid" to uid, "task" to t.id, "period" to period, "reward" to t.reward, "at" to FieldValue.serverTimestamp())
            )
            tx.update(
                wRef,
                mapOf(
                    "coins" to (w.getLong("coins") ?: 0L) + t.reward,
                    "lastClaim" to cid,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            null
        }).await()
        err
    } catch (e: Exception) {
        e.message ?: "Claim nahi ho paya."
    }

    // =====================================================================
    //  REDEEM (coins -> Rs redeem code)
    // =====================================================================
    fun observeOffers(): Flow<List<RedeemOffer>> =
        db.collection("redeemOffers").snapshots()
            .map { sn ->
                sn.documents.map { d ->
                    RedeemOffer(
                        d.id, d.getLong("rupees") ?: 0L, d.getLong("coins") ?: 0L, d.getString("label") ?: "",
                        d.getLong("expiresAt") ?: 0L, d.getBoolean("active") ?: true
                    )
                }.sortedBy { it.rupees }
            }
            .catch { emit(emptyList()) }

    private fun reqOf(d: DocumentSnapshot) = RedeemRequest(
        d.id, d.getString("uid") ?: "", d.getString("name") ?: "", d.getString("offerId") ?: "",
        d.getLong("rupees") ?: 0L, d.getLong("coins") ?: 0L, d.getString("status") ?: "pending",
        d.getString("code") ?: "", d.getTimestamp("createdAt")?.toDate()?.time ?: 0L
    )

    fun observeMyRequests(uid: String): Flow<List<RedeemRequest>> =
        db.collection("redeemRequests").whereEqualTo("uid", uid).snapshots()
            .map { sn -> sn.documents.map { reqOf(it) }.sortedByDescending { it.createdAt } }
            .catch { emit(emptyList()) }

    /** Admin: saari requests (naye pehle). */
    fun observeAllRequests(): Flow<List<RedeemRequest>> =
        db.collection("redeemRequests").snapshots()
            .map { sn -> sn.documents.map { reqOf(it) }.sortedByDescending { it.createdAt }.take(100) }
            .catch { emit(emptyList()) }

    suspend fun requestRedeem(uid: String, name: String, offerId: String): String? = try {
        ensureWallet(uid)
        val rRef = db.collection("redeemRequests").document()
        val err = db.runTransaction(Transaction.Function<String?> { tx ->
            val o = tx.get(db.collection("redeemOffers").document(offerId))
            val wRef = db.collection("wallets").document(uid)
            val w = tx.get(wRef)
            if (!o.exists() || o.getBoolean("active") != true) return@Function "Ye offer abhi available nahi hai."
            val exp = o.getLong("expiresAt") ?: 0L
            if (exp != 0L && exp < System.currentTimeMillis()) return@Function "Ye offer khatam ho gaya."
            val cost = o.getLong("coins") ?: 0L
            val have = w.getLong("coins") ?: 0L
            if (have < cost) return@Function "Aur ${cost - have} coins chahiye."
            tx.set(
                rRef,
                mapOf(
                    "uid" to uid, "name" to name.take(30), "offerId" to offerId,
                    "rupees" to (o.getLong("rupees") ?: 0L), "coins" to cost,
                    "status" to "pending", "code" to "", "createdAt" to FieldValue.serverTimestamp()
                )
            )
            tx.update(
                wRef,
                mapOf("coins" to have - cost, "lastRedeem" to rRef.id, "updatedAt" to FieldValue.serverTimestamp())
            )
            null
        }).await()
        err
    } catch (e: Exception) {
        e.message ?: "Redeem nahi ho paya."
    }

    suspend fun adminSaveOffer(rupees: Long, coins: Long, label: String, validDays: Int): String? {
        if (rupees <= 0L || coins <= 0L) return "Rupees aur coins daalo."
        return try {
            val exp = if (validDays > 0) System.currentTimeMillis() + validDays * 86_400_000L else 0L
            db.collection("redeemOffers").document().set(
                hashMapOf<String, Any>(
                    "rupees" to rupees, "coins" to coins, "label" to label.trim().take(40),
                    "expiresAt" to exp, "active" to true, "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            null
        } catch (e: Exception) {
            e.message ?: "Failed."
        }
    }

    /** 1400 coins = Rs10; har multiply par 100/200.. coins ka discount. */
    suspend fun adminSeedOffers(): String? {
        val tiers = listOf(10L to 1400L, 20L to 2700L, 30L to 4000L, 40L to 5300L, 50L to 6600L)
        for ((r, c) in tiers) {
            val e = adminSaveOffer(r, c, "Rs $r redeem code", 0)
            if (e != null) return e
        }
        return null
    }

    suspend fun adminSetOfferActive(id: String, on: Boolean) {
        db.collection("redeemOffers").document(id).update("active", on).await()
    }

    suspend fun adminDeleteOffer(id: String) {
        db.collection("redeemOffers").document(id).delete().await()
    }

    suspend fun adminSendCode(reqId: String, code: String): String? {
        if (code.isBlank()) return "Redeem code paste karo."
        return try {
            db.collection("redeemRequests").document(reqId).update(
                mapOf("status" to "sent", "code" to code.trim().take(200), "sentAt" to FieldValue.serverTimestamp())
            ).await()
            null
        } catch (e: Exception) {
            e.message ?: "Failed."
        }
    }

    /** Reject + coins wapas. */
    suspend fun adminRejectRequest(reqId: String): String? {
        var err: String? = null
        return try {
            db.runTransaction(Transaction.Function<Any?> { tx ->
                val rRef = db.collection("redeemRequests").document(reqId)
                val r = tx.get(rRef)
                if (r.getString("status") != "pending") { err = "Ye request pending nahi hai."; return@Function null }
                val uid = r.getString("uid") ?: ""
                val wRef = db.collection("wallets").document(uid)
                val w = tx.get(wRef)
                tx.update(rRef, mapOf("status" to "rejected"))
                tx.set(
                    wRef,
                    hashMapOf<String, Any>(
                        "coins" to (w.getLong("coins") ?: 0L) + (r.getLong("coins") ?: 0L),
                        "owned" to strList(w.get("owned")),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                )
                null
            }).await()
            err
        } catch (e: Exception) {
            e.message ?: "Failed."
        }
    }

    // =====================================================================
    //  PROMOTE REEL
    // =====================================================================
    fun observePlans(): Flow<List<PromoPlan>> =
        db.collection("promoPlans").snapshots()
            .map { sn ->
                sn.documents.map { d ->
                    PromoPlan(
                        d.id, d.getString("name") ?: "", d.getLong("coins") ?: 0L, d.getLong("days") ?: 1L,
                        d.getLong("expiresAt") ?: 0L, d.getBoolean("active") ?: true
                    )
                }.sortedBy { it.coins }
            }
            .catch { emit(emptyList()) }

    private fun promoOf(d: DocumentSnapshot) = Promotion(
        d.id, d.getString("reelId") ?: "", d.getString("uid") ?: "", d.getString("planName") ?: "",
        d.getLong("coins") ?: 0L, d.getLong("endsAt") ?: 0L, d.getBoolean("active") ?: false
    )

    /** Feed me abhi promote ho rahi reels ke ids. */
    fun observeActivePromoReelIds(): Flow<Set<String>> =
        db.collection("promotions").whereEqualTo("active", true).snapshots()
            .map { sn ->
                val now = System.currentTimeMillis()
                sn.documents.map { promoOf(it) }.filter { it.endsAt > now }.map { it.reelId }.toSet()
            }
            .catch { emit(emptySet()) }

    fun observeAllPromotions(): Flow<List<Promotion>> =
        db.collection("promotions").snapshots()
            .map { sn -> sn.documents.map { promoOf(it) }.sortedByDescending { it.endsAt }.take(60) }
            .catch { emit(emptyList()) }

    suspend fun promoteReel(uid: String, reelId: String, plan: PromoPlan): String? = try {
        ensureWallet(uid)
        val pRef = db.collection("promotions").document()
        val err = db.runTransaction(Transaction.Function<String?> { tx ->
            val pl = tx.get(db.collection("promoPlans").document(plan.id))
            val wRef = db.collection("wallets").document(uid)
            val w = tx.get(wRef)
            if (!pl.exists() || pl.getBoolean("active") != true) return@Function "Ye plan abhi available nahi hai."
            val exp = pl.getLong("expiresAt") ?: 0L
            if (exp != 0L && exp < System.currentTimeMillis()) return@Function "Ye offer khatam ho gaya."
            val cost = pl.getLong("coins") ?: 0L
            val days = pl.getLong("days") ?: 1L
            val have = w.getLong("coins") ?: 0L
            if (have < cost) return@Function "Aur ${cost - have} coins chahiye."
            val now = System.currentTimeMillis()
            tx.set(
                pRef,
                mapOf(
                    "reelId" to reelId, "uid" to uid, "planId" to plan.id, "planName" to (pl.getString("name") ?: ""),
                    "coins" to cost, "startsAt" to now, "endsAt" to now + days * 86_400_000L, "active" to true
                )
            )
            tx.update(
                wRef,
                mapOf("coins" to have - cost, "lastPromo" to pRef.id, "updatedAt" to FieldValue.serverTimestamp())
            )
            null
        }).await()
        err
    } catch (e: Exception) {
        e.message ?: "Promote nahi ho paya."
    }

    suspend fun adminSavePlan(name: String, coins: Long, days: Long, validDays: Int): String? {
        if (name.isBlank() || coins <= 0L || days <= 0L) return "Name, coins aur days daalo."
        return try {
            val exp = if (validDays > 0) System.currentTimeMillis() + validDays * 86_400_000L else 0L
            db.collection("promoPlans").document().set(
                hashMapOf<String, Any>(
                    "name" to name.trim().take(40), "coins" to coins, "days" to days,
                    "expiresAt" to exp, "active" to true, "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()
            null
        } catch (e: Exception) {
            e.message ?: "Failed."
        }
    }

    suspend fun adminSetPlanActive(id: String, on: Boolean) {
        db.collection("promoPlans").document(id).update("active", on).await()
    }

    suspend fun adminDeletePlan(id: String) {
        db.collection("promoPlans").document(id).delete().await()
    }

    suspend fun adminEndPromotion(id: String) {
        db.collection("promotions").document(id).update("active", false).await()
    }
}
