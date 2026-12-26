package com.example.data.local

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/** Recently watched reels, sirf isi phone me (max 30). */
object WatchHistory {
    data class Item(val id: String, val author: String, val url: String)

    private fun prefs(c: Context) = c.getSharedPreferences("watch_history", Context.MODE_PRIVATE)

    fun list(c: Context): List<Item> {
        val a = JSONArray(prefs(c).getString("items", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Item(o.getString("id"), o.getString("author"), o.getString("url"))
        }
    }

    fun add(c: Context, id: String, author: String, url: String) {
        val all = (listOf(Item(id, author, url)) + list(c).filter { it.id != id }).take(30)
        val a = JSONArray()
        all.forEach { a.put(JSONObject().put("id", it.id).put("author", it.author).put("url", it.url)) }
        prefs(c).edit().putString("items", a.toString()).apply()
    }

    fun clear(c: Context) = prefs(c).edit().clear().apply()
}
