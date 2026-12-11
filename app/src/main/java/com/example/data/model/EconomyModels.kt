package com.example.data.model

/** Coin store item: banner (image) ya theme (gradient). Firestore: store/{id} */
data class StoreItem(
    val id: String = "",
    val type: String = "banner",        // "banner" | "theme"
    val name: String = "",
    val price: Long = 0L,
    val imageUrl: String = "",          // banner
    val c1: String = "#1B2340",         // theme gradient start
    val c2: String = "#3B4CCA",         // theme gradient end
    val accent: String = "#FFD740",
    val premium: Boolean = false,       // true = coins se nahi, sirf Premium / admin gift
    val active: Boolean = true
)

/** wallets/{uid} */
data class Wallet(val coins: Long = 0L, val owned: List<String> = emptyList())

/** profileStyle/{uid} (sabko dikhta hai) */
data class ProfileStyle(
    val bannerId: String = "",
    val themeId: String = "",
    val badges: List<String> = emptyList(),
    val premium: Boolean = false
)

/** scores/{yyyy-MM}_{game}_{uid} */
data class ScoreRow(val uid: String, val name: String, val game: String, val score: Long, val gameName: String = "")

/** coupons/{CODE} */
data class CouponItem(
    val code: String,
    val coins: Long,
    val maxUses: Long,
    val used: Long,
    val active: Boolean,
    val expiresAt: Long
)

/** Coin kamane ka task (reward 60 se zyada nahi). */
data class TaskDef(
    val id: String,
    val title: String,
    val desc: String,
    val reward: Long,
    val daily: Boolean,
    val target: Int = 1
)

/** taskProgress/{uid} - daily fields roz reset hoti hain. */
data class TaskProgress(
    val reels: Long = 0L,
    val game: Boolean = false,
    val posted: Boolean = false,
    val follows: Long = 0L
)

/** redeemOffers/{id}: "coins dekar Rs ka redeem code" (admin set karta hai) */
data class RedeemOffer(
    val id: String,
    val rupees: Long,
    val coins: Long,
    val label: String,
    val expiresAt: Long,
    val active: Boolean
)

/** redeemRequests/{id} */
data class RedeemRequest(
    val id: String,
    val uid: String,
    val name: String,
    val offerId: String,
    val rupees: Long,
    val coins: Long,
    val status: String,   // pending | sent | rejected
    val code: String,
    val createdAt: Long
)

/** promoPlans/{id}: reel promote karne ke packages (admin custom amount) */
data class PromoPlan(
    val id: String,
    val name: String,
    val coins: Long,
    val days: Long,
    val expiresAt: Long,
    val active: Boolean
)

/** promotions/{id} */
data class Promotion(
    val id: String,
    val reelId: String,
    val uid: String,
    val planName: String,
    val coins: Long,
    val endsAt: Long,
    val active: Boolean
)
