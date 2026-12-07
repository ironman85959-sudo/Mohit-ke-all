package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Deep links: web jaisa `?user=ID` / `?post=ID`, aur app ka `filtrom://user/ID`, `filtrom://post/ID`.
 * WEB_BASE apni web site ka address rakho (Firebase Hosting project ka default address daala hai).
 */
object AppLinks {
    const val WEB_BASE = "https://filtrom-dd311.web.app"

    fun userLink(uid: String) = "$WEB_BASE/?user=$uid"
    fun postLink(postId: String) = "$WEB_BASE/?post=$postId"

    sealed interface Target {
        data class User(val id: String) : Target
        data class Post(val id: String) : Target
    }

    private val _pending = MutableStateFlow<Target?>(null)
    val pending: StateFlow<Target?> = _pending.asStateFlow()

    fun handle(uri: Uri?) {
        uri ?: return
        val user = uri.getQueryParameter("user")
        val post = uri.getQueryParameter("post")
        val target: Target? = when {
            !user.isNullOrBlank() -> Target.User(user)
            !post.isNullOrBlank() -> Target.Post(post)
            uri.scheme == "filtrom" && uri.host == "user" ->
                uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }?.let { Target.User(it) }
            uri.scheme == "filtrom" && uri.host == "post" ->
                uri.pathSegments.firstOrNull()?.takeIf { it.isNotBlank() }?.let { Target.Post(it) }
            else -> null
        }
        if (target != null) _pending.value = target
    }

    fun shareText(context: Context, text: String, chooserTitle: String = "Share") {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, chooserTitle))
    }

    fun consume() {
        _pending.value = null
    }
}
