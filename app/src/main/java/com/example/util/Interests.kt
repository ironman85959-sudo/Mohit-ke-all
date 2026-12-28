package com.example.util

import android.content.Context
import android.content.SharedPreferences

/** Jo dekha / like kiya, usi tarah ka content upar. Data sirf is phone par rehta hai. */
object Interests {
    private var store: SharedPreferences? = null
    private val orders = HashMap<String, List<String>>()

    fun load(context: Context) {
        store = context.applicationContext.getSharedPreferences("interests", Context.MODE_PRIVATE)
    }

    private fun tags(text: String) = Regex("#[\\p{L}\\p{N}_]+").findAll(text.lowercase()).map { it.value }.toList()

    fun learn(author: String, text: String, weight: Int) {
        val s = store ?: return
        val edit = s.edit()
        (tags(text) + "u:$author").distinct().forEach { edit.putInt(it, (s.getInt(it, 0) + weight).coerceAtMost(20)) }
        edit.apply()
    }

    /** Ek baar bana order wahi rehta hai, taaki dekhte waqt list na ulte; nayi cheezein upar aati hain. */
    fun <T> order(key: String, items: List<T>, id: (T) -> String, author: (T) -> String, text: (T) -> String): List<T> {
        val s = store ?: return items
        val byId = items.associateBy(id)
        val old = orders[key].orEmpty().filter { it in byId }
        val known = old.toHashSet()
        val fresh = items.withIndex().filter { id(it.value) !in known }.sortedBy { (index, item) ->
            val score = s.getInt("u:" + author(item), 0) + tags(text(item)).sumOf { s.getInt(it, 0) }
            index - score.coerceAtMost(30)
        }.map { id(it.value) }
        val result = fresh + old
        orders[key] = result
        return result.mapNotNull { byId[it] }
    }
}
