package com.example.ui.screens

import com.example.util.tr
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.FiltromUtils
import com.example.data.model.NotifItem
import com.example.data.model.UiState
import com.example.ui.components.AvatarBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.LoadingCenter
import com.example.ui.viewmodel.FiltromViewModel

@Composable
fun ExploreScreen(
    vm: FiltromViewModel,
    initialQuery: String,
    onOpenProfile: (String) -> Unit,
    onOpenReels: () -> Unit,
    modifier: Modifier = Modifier
) {
    val usersState by vm.usersState.collectAsStateWithLifecycle()
    val postsState by vm.postsState.collectAsStateWithLifecycle()
    val reelsState by vm.reelsState.collectAsStateWithLifecycle()
    val prefsState by vm.privatePrefsState.collectAsStateWithLifecycle()
    val localPrefs by vm.localPrefs.collectAsStateWithLifecycle()

    val users = (usersState as? UiState.Success)?.data ?: emptyList()
    val posts = (postsState as? UiState.Success)?.data ?: emptyList()
    val reels = (reelsState as? UiState.Success)?.data ?: emptyList()
    val blocked = (prefsState as? UiState.Success)?.data?.blocked?.toSet() ?: emptySet()

    var query by remember(initialQuery) { mutableStateOf(initialQuery) }

    LaunchedEffect(initialQuery) {
        if (initialQuery.isNotBlank()) query = initialQuery
    }

    val cleanQuery = query.trim().lowercase()
    val visibleUsers = users.filter {
        it.userId != vm.currentUserId &&
            it.userId !in blocked &&
            (cleanQuery.isEmpty() ||
                it.name.lowercase().contains(cleanQuery) ||
                it.bio.lowercase().contains(cleanQuery))
    }

    val trendingPosts = posts
        .filter { it.userId !in blocked }
        .filter { p ->
            cleanQuery.isEmpty() ||
                p.text.lowercase().contains(cleanQuery) ||
                p.authorName.lowercase().contains(cleanQuery)
        }
        .sortedByDescending { it.likes.size + it.commentsCount * 2 }
        .take(15)

    // Trending hashtags: pichle 7 din ke posts + reels ke captions se
    val trendingTags = remember(posts, reels) {
        val cutoff = System.currentTimeMillis() - 7L * 24 * 3600 * 1000
        val re = Regex("#([\\p{L}\\p{N}_]{2,30})")
        val counts = HashMap<String, Int>()
        fun scan(text: String, at: Long?) {
            if (at != null && at < cutoff) return
            re.findAll(text).forEach { counts.merge("#" + it.groupValues[1].lowercase(), 1, Int::plus) }
        }
        posts.forEach { scan(it.text, it.createdAt?.toDate()?.time) }
        reels.forEach { scan(it.caption, it.createdAt?.toDate()?.time) }
        counts.entries.sortedByDescending { it.value }.take(10).map { it.key to it.value }
    }

    val matchingReels = reels
        .filter { it.userId !in blocked }
        .filter { r ->
            cleanQuery.isEmpty() ||
                r.caption.lowercase().contains(cleanQuery) ||
                r.authorName.lowercase().contains(cleanQuery)
        }
        .sortedByDescending { it.likes.size + it.views.size }
        .take(8)

    // Friend suggestions: jinhe mere doston ne follow kiya hai, ya jo mujhe follow karte hain
    val myFollowing = users.firstOrNull { it.userId == vm.currentUserId }?.following?.toSet() ?: emptySet()
    val myFriends = users.filter { it.userId in myFollowing }
    val suggestions = users
        .filter { it.userId != vm.currentUserId && it.userId !in myFollowing && it.userId !in blocked }
        .filter { it.discoverable && !it.suspended }
        .map { u ->
            val mutual = myFriends.count { u.userId in it.following }
            val followsMe = vm.currentUserId in u.following
            Triple(u, mutual, followsMe)
        }
        .filter { it.second > 0 || it.third }
        .sortedByDescending { it.second * 2 + if (it.third) 1 else 0 }
        .take(10)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        TextButton(onClick = {
                            vm.addRecentSearch(query)
                            query = ""
                        }) { Text("Clear") }
                    }
                },
                placeholder = { Text("Search people, #hashtags, posts, reels…") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth().testTag("explore_search_input")
            )
        }

        if (trendingTags.isNotEmpty()) {
            item {
                Text("Trending hashtags", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(trendingTags) { (tag, n) ->
                        FilterChip(
                            selected = query == tag,
                            onClick = { query = tag },
                            label = { Text("$tag · $n") }
                        )
                    }
                }
            }
        }

        if (localPrefs.recentSearches.isNotEmpty()) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Recent Searches", style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { vm.clearRecentSearches() }) { Text("Clear") }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(localPrefs.recentSearches) { itemText ->
                        FilterChip(
                            selected = query == itemText,
                            onClick = { query = itemText },
                            label = { Text(itemText) }
                        )
                    }
                }
            }
        }

        val today = java.text.SimpleDateFormat("MM-dd", java.util.Locale.US).format(java.util.Date())
        val birthdays = myFriends.filter { it.birthday == today && it.userId !in blocked }
        if (cleanQuery.isEmpty() && birthdays.isNotEmpty()) {
            items(birthdays, key = { "bday_" + it.userId }) { u ->
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth().clickable { onOpenProfile(u.userId) }
                ) {
                    Text("" + u.name + " · " + tr("Birthday today!"), modifier = Modifier.padding(14.dp))
                }
            }
        }

        if (cleanQuery.isEmpty() && suggestions.isNotEmpty()) {
            item {
                Text(tr("People you may know"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(suggestions, key = { it.first.userId }) { (u, mutual, _) ->
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.width(150.dp).clickable { onOpenProfile(u.userId) }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AvatarBadge(u.name, u.color, u.photoUrl, size = 48.dp)
                                Text(u.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    if (mutual > 0) "$mutual " + tr("mutual") else tr("Follows you"),
                                    style = MaterialTheme.typography.labelSmall
                                )
                                OutlinedButton(onClick = { vm.toggleFollow(u) }) {
                                    Text(
                                        tr(if (vm.currentUserId in u.requested) "Requested" else "Follow"),
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Text("People on Filtrom", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        }
        item {
            if (visibleUsers.isEmpty()) {
                Text("No matching users found.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(visibleUsers.take(15), key = { it.userId }) { u ->
                        val following = vm.isFollowingUser(u)
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .width(150.dp)
                                .clickable {
                                    if (query.isNotBlank()) vm.addRecentSearch(query)
                                    onOpenProfile(u.userId)
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AvatarBadge(u.name, u.color, u.photoUrl, size = 48.dp)
                                Text(u.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                OutlinedButton(
                                    onClick = { vm.toggleFollow(u) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                    modifier = Modifier.width(120.dp)
                                ) {
                                    Text(
                                        text = when {
                                            following -> "Following"
                                            vm.currentUserId in u.requested -> "Requested"
                                            else -> "Follow"
                                        },
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (matchingReels.isNotEmpty()) {
            item {
                Text("Trending Reels", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(matchingReels, key = { it.id }) { r ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier
                                .width(180.dp)
                                .clickable(onClick = onOpenReels)
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("@${r.authorName}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text(
                                    r.caption.ifBlank { "Watch reel" },
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text("${r.likes.size} likes · ${r.views.size} views", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }

        item {
            Text(
                if (cleanQuery.startsWith("#")) "Posts tagged $cleanQuery" else "Trending Posts",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
        items(trendingPosts, key = { "exp_${it.id}" }) { p ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenProfile(p.userId) }
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        AvatarBadge(p.authorName, p.authorColor, p.authorPhoto, size = 28.dp, userId = p.userId)
                        Text("@${p.authorName}", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                        Text(FiltromUtils.formatTimeAgo(p.createdAt), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (p.text.isNotBlank()) {
                        Text(p.text, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    Text("${p.likes.size} likes · ${p.commentsCount} comments", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

@Composable
fun NotificationsScreen(
    vm: FiltromViewModel,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val notifsState by vm.notifsState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        vm.markAllNotifsSeen()
    }

    Column(modifier = modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Activity", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            TextButton(onClick = { vm.markAllNotifsSeen() }) {
                Icon(Icons.Rounded.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(4.dp))
                Text("Mark read")
            }
        }

        when (val state = notifsState) {
            is UiState.Loading -> LoadingCenter()
            is UiState.Error -> EmptyStateCard(Icons.Rounded.NotificationsNone, "Activity unavailable", state.message)
            is UiState.Success -> {
                if (state.data.isEmpty()) {
                    Box(modifier = Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Rounded.NotificationsNone,
                            title = "All caught up",
                            subtitle = "Likes, comments, follows, and dream cheers appear here."
                        )
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(state.data, key = { it.id }) { notif ->
                            NotifRowCard(
                                notif = notif,
                                onOpenProfile = { onOpenProfile(notif.fromUserId) },
                                onAccept = { vm.acceptFollowRequest(notif) },
                                onDecline = { vm.declineFollowRequest(notif) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotifRowCard(
    notif: NotifItem,
    onOpenProfile: () -> Unit,
    onAccept: () -> Unit,
    onDecline: () -> Unit
) {
    val label = when (notif.type) {
        "req" -> "requested to follow you"
        "req_acc" -> "accepted your follow request"
        "follow" -> "started following you"
        "like" -> "liked your post"
        "comment" -> "commented on your post"
        "reel_like" -> "liked your reel"
        "reel_comment" -> "commented on your reel"
        "story_like" -> "liked your story"
        "support" -> "supported your dream"
        "dm" -> "sent you a message"
        "collab_inv" -> "invited you to collaborate on a post"
        "mention" -> "mentioned you"
        "mcall" -> "missed your call"
        "glive" -> "is live now"
        "gadd" -> "added you to a group"
        else -> "interacted with you"
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (!notif.seen) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
        else MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenProfile)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AvatarBadge(notif.fromName, notif.fromColor, null, size = 38.dp, userId = notif.fromUserId)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "@${notif.fromName} $label",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = FiltromUtils.formatTimeAgo(notif.createdAt),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            if (notif.type == "req" && notif.status == "pending") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onAccept, modifier = Modifier.weight(1f)) { Text("Accept") }
                    OutlinedButton(onClick = onDecline, modifier = Modifier.weight(1f)) { Text("Decline") }
                }
            }
        }
    }
}
