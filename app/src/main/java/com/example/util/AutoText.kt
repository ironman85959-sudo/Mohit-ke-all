package com.example.util

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions
import org.json.JSONArray

/**
 * On-device translation for the app's own English texts (assets/ui_strings.json).
 * Only those texts are translated, never what people write. Most languages ship inside the app
 * (assets/i18n); any other one downloads its file once.
 */
object AutoText {
    private var known = emptySet<String>()
    private var patterns = emptyList<Pair<Regex, String>>()
    private val cache = mutableStateMapOf<String, String>()
    private val pending: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private val misses: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()
    private var translator: Translator? = null
    private var lang = ""
    private var store: android.content.SharedPreferences? = null

    /** true once the language file is on the phone. */
    var ready by mutableStateOf(false)
        private set
    var failed by mutableStateOf(false)
        private set

    private const val SLOT = '\u0001'

    fun init(context: Context) {
        if (known.isNotEmpty()) return
        val all = runCatching {
            val a = JSONArray(context.assets.open("ui_strings.json").bufferedReader().use { it.readText() })
            (0 until a.length()).map { a.getString(it) }
        }.getOrDefault(emptyList())
        known = all.filter { SLOT !in it }.toHashSet()
        patterns = all.filter { SLOT in it }.sortedByDescending { it.length }.map { template ->
            Regex(template.split(SLOT).joinToString("(.*?)") { Regex.escape(it) }, RegexOption.DOT_MATCHES_ALL) to template
        }
    }

    /** Translations shipped inside the APK (assets/i18n). Empty if this language has none. */
    private fun bundled(context: Context, code: String): Map<String, String> = runCatching {
        val o = org.json.JSONObject(context.assets.open("i18n/$code.json").bufferedReader().use { it.readText() })
        buildMap { o.keys().forEach { put(it, o.getString(it)) } }
    }.getOrDefault(emptyMap())

    fun use(context: Context, code: String) {
        init(context)
        translator?.close()
        translator = null
        ready = false
        failed = false
        lang = ""
        cache.clear()
        pending.clear()
        misses.clear()
        if (code == "en" || code == "hing") return
        val inside = bundled(context, code)
        if (inside.isNotEmpty()) {
            lang = code
            cache.putAll(inside)
            ready = true
            return
        }
        val target = TranslateLanguage.fromLanguageTag(code) ?: return
        lang = code
        val saved = context.applicationContext.getSharedPreferences("mt_$code", Context.MODE_PRIVATE)
        store = saved
        saved.all.forEach { (k, v) -> if (v is String) cache[k] = v }
        val t = Translation.getClient(
            TranslatorOptions.Builder().setSourceLanguage(TranslateLanguage.ENGLISH).setTargetLanguage(target).build()
        )
        translator = t
        t.downloadModelIfNeeded()
            .addOnSuccessListener { if (lang == code) ready = true }
            .addOnFailureListener { if (lang == code) failed = true }
    }

    /** Translated text, or null if it is not ours or not ready yet. */
    fun lookup(english: String): String? {
        if (lang.isEmpty() || english in misses) return null
        if (english in known) return one(english)
        for ((regex, template) in patterns) {
            val m = regex.matchEntire(english) ?: continue
            val parts = template.split(SLOT)
            val out = StringBuilder()
            parts.forEachIndexed { i, part ->
                // keep the spaces and symbols around each fixed piece
                val core = part.trim { !it.isLetter() }
                if (core.length < 2) out.append(part)
                else {
                    val start = part.indexOf(core)
                    out.append(part, 0, start).append(one(core) ?: core).append(part.substring(start + core.length))
                }
                if (i < parts.lastIndex) out.append(m.groupValues[i + 1])
            }
            return out.toString()
        }
        if (misses.size < 3000) misses.add(english)
        return null
    }

    private fun one(text: String): String? {
        cache[text]?.let { return it }
        val t = translator ?: return null
        if (!ready || !pending.add(text)) return null
        val code = lang
        t.translate(text).addOnSuccessListener { result ->
            if (lang == code) {
                cache[text] = result
                store?.edit()?.putString(text, result)?.apply()
            }
        }
        return null
    }
}
