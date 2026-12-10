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
data class ScoreRow(val uid: String, val name: String, val game: String, val score: Long)

/** coupons/{CODE} */
data class CouponItem(
    val code: String,
    val coins: Long,
    val maxUses: Long,
    val used: Long,
    val active: Boolean,
    val expiresAt: Long
)
