package com.example.ui.screens

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.example.ui.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.R
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await

@Composable
private fun appDb(): FirebaseFirestore {
    val id = LocalContext.current.getString(R.string.firestore_database_id)
    return remember(id) { FirebaseFirestore.getInstance(id) }
}

/** App ki ginti: users, posts, reels... */
@Composable
fun AdminStats(modifier: Modifier = Modifier) {
    val db = appDb()
    var rows by remember { mutableStateOf(listOf<Pair<String, String>>()) }
    LaunchedEffect(Unit) {
        rows = listOf("users", "posts", "reels", "stories", "reports").map { name ->
            val count = runCatching { db.collection(name).count().get(AggregateSource.SERVER).await().count.toString() }
            name to count.getOrDefault("-")
        }
    }
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (rows.isEmpty()) Text("Loading…")
        rows.forEach { (name, count) ->
            Card(Modifier.fillMaxWidth()) {
                Text("$name: $count", Modifier.padding(14.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Sab users ko Home par dikhne wala sandesh. */
@Composable
fun AdminAnnounce(modifier: Modifier = Modifier) {
    val db = appDb()
    val context = LocalContext.current.applicationContext
    var text by remember { mutableStateOf("") }
    fun save(value: String) {
        db.collection("config").document("announcement").set(mapOf("text" to value.trim()))
            .addOnSuccessListener { Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show() }
            .addOnFailureListener { Toast.makeText(context, it.message ?: "Fail", Toast.LENGTH_LONG).show() }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        OutlinedTextField(text, { text = it.take(300) }, label = { Text("Announcement") }, modifier = Modifier.fillMaxWidth())
        Button(onClick = { save(text) }, enabled = text.isNotBlank()) { Text(com.example.util.L("Show to everyone", "Sabko dikhao")) }
        Button(onClick = { text = ""; save("") }) { Text(com.example.util.L("Remove", "Hatao")) }
    }
}

@Composable
fun AnnouncementBanner() {
    val db = appDb()
    var text by remember { mutableStateOf("") }
    DisposableEffect(db) {
        val listener = db.collection("config").document("announcement")
            .addSnapshotListener { doc, _ -> text = doc?.getString("text").orEmpty() }
        onDispose { listener.remove() }
    }
    if (text.isNotBlank()) {
        Card(Modifier.fillMaxWidth()) { Text("$text", Modifier.padding(14.dp)) }
    }
}
