package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.DreamItem
import com.example.data.model.FiltromUtils
import com.example.data.model.UiState
import com.example.ui.components.AvatarBadge
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.FiltromNetworkOrDataImage
import com.example.ui.components.LoadingCenter
import com.example.ui.theme.FiltromAmber
import com.example.ui.theme.FiltromEmerald
import com.example.ui.theme.FiltromRed
import com.example.ui.viewmodel.FiltromViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DreamsScreen(
    vm: FiltromViewModel,
    onOpenProfile: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val meState by vm.currentUserState.collectAsStateWithLifecycle()
    val dreamsState by vm.dreamsState.collectAsStateWithLifecycle()
    val prefsState by vm.privatePrefsState.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()

    val me = (meState as? UiState.Success)?.data
    val prefs = (prefsState as? UiState.Success)?.data
    val blocked = prefs?.blocked?.toSet() ?: emptySet()

    var dreamTitle by remember { mutableStateOf("") }
    var dreamNote by remember { mutableStateOf("") }
    var activeTimelineDream by remember { mutableStateOf<DreamItem?>(null) }

    val todayIst = FiltromUtils.currentIstDay()
    val tickedToday = me?.streakDay == todayIst

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Streak Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.Transparent,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.primary,
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.85f)
                                )
                            ),
                            RoundedCornerShape(22.dp)
                        )
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(
                            Icons.Rounded.LocalFireDepartment,
                            contentDescription = "Streak",
                            tint = FiltromAmber,
                            modifier = Modifier.size(38.dp)
                        )
                        Column {
                            Text(
                                "${me?.streak ?: 0}-Day Streak",
                                style = MaterialTheme.typography.titleLarge,
                                color = Color.White,
                                fontWeight = FontWeight.ExtraBold
                            )
                            Text(
                                if (tickedToday) "You checked in today!" else "Check in to keep your streak alive",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.88f)
                            )
                        }
                    }

                    Button(
                        onClick = { vm.tickDreamStreakToday() },
                        enabled = !tickedToday,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = FiltromAmber,
                            contentColor = Color(0xFF1B2340)
                        ),
                        modifier = Modifier.testTag("tick_streak_button")
                    ) {
                        Text(if (tickedToday) "Done ✓" else "Tick Today")
                    }
                }
            }
        }

        // New Dream Composer
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Set a New Dream or Goal", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = dreamTitle,
                        onValueChange = { dreamTitle = it },
                        placeholder = { Text("e.g., Run a half marathon, ship my app…") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("dream_title_input")
                    )
                    OutlinedTextField(
                        value = dreamNote,
                        onValueChange = { dreamNote = it },
                        placeholder = { Text("Why this matters (optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Button(
                        onClick = {
                            vm.createDream(dreamTitle, dreamNote)
                            dreamTitle = ""
                            dreamNote = ""
                        },
                        modifier = Modifier.align(Alignment.End).testTag("add_dream_button")
                    ) {
                        Text("Share Dream")
                    }
                }
            }
        }

        // Dreams Feed
        when (val state = dreamsState) {
            is UiState.Loading -> item { LoadingCenter() }
            is UiState.Error -> item { ErrorStateCard(state.message) }
            is UiState.Success -> {
                val visibleDreams = state.data.filter { it.userId !in blocked }
                if (visibleDreams.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.AutoAwesome,
                            title = stringResource(R.string.empty_dreams_title),
                            subtitle = stringResource(R.string.empty_dreams_subtitle)
                        )
                    }
                } else {
                    items(visibleDreams, key = { it.id }) { dream ->
                        val supported = vm.currentUserId in dream.supports
                        val isMine = dream.userId == vm.currentUserId

                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth().testTag("dream_card_${dream.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.clickable { onOpenProfile(dream.userId) }
                                    ) {
                                        AvatarBadge(dream.authorName, dream.authorColor, dream.authorPhoto, size = 38.dp, userId = dream.userId)
                                        Column {
                                            Text(dream.authorName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(FiltromUtils.formatTimeAgo(dream.createdAt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        if (dream.achieved) {
                                            Surface(
                                                color = FiltromEmerald.copy(alpha = 0.16f),
                                                shape = RoundedCornerShape(10.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = FiltromEmerald, modifier = Modifier.size(16.dp))
                                                    Text("Achieved", color = FiltromEmerald, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                                }
                                            }
                                        }
                                        if (isMine) {
                                            IconButton(onClick = { vm.deleteDream(dream.id) }) {
                                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete dream")
                                            }
                                        }
                                    }
                                }

                                Text(dream.text, style = MaterialTheme.typography.titleMedium)
                                if (!dream.note.isNullOrBlank()) {
                                    Text(dream.note, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(onClick = { vm.toggleDreamSupport(dream) }) {
                                        Icon(
                                            if (supported) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                                            contentDescription = null,
                                            tint = if (supported) FiltromRed else MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Text("Support (${dream.supports.size})")
                                    }
                                    OutlinedButton(onClick = {
                                        vm.watchDreamUpdates(dream.id)
                                        activeTimelineDream = dream
                                    }) {
                                        Icon(Icons.Rounded.Timeline, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Updates (${dream.updatesCount})")
                                    }
                                    if (isMine) {
                                        IconButton(onClick = { vm.toggleDreamAchieved(dream) }) {
                                            Icon(
                                                Icons.Rounded.CheckCircle,
                                                contentDescription = "Mark achieved",
                                                tint = if (dream.achieved) FiltromEmerald else MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    activeTimelineDream?.let { dream ->
        val updates by vm.activeDreamUpdates.collectAsStateWithLifecycle()
        var updateText by remember { mutableStateOf("") }
        var updatePhoto by remember { mutableStateOf<Uri?>(null) }
        val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) updatePhoto = uri
        }

        ModalBottomSheet(onDismissRequest = { activeTimelineDream = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("Progress Timeline: ${dream.text}", style = MaterialTheme.typography.titleMedium)

                if (dream.userId == vm.currentUserId) {
                    OutlinedTextField(
                        value = updateText,
                        onValueChange = { updateText = it },
                        placeholder = { Text("Log your progress step…") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedButton(onClick = {
                            photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        }) {
                            Icon(Icons.Rounded.PhotoLibrary, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text(if (updatePhoto != null) "Photo ready" else "Add Photo")
                        }
                        Button(
                            onClick = {
                                vm.addDreamUpdate(dream, updateText, updatePhoto)
                                updateText = ""
                                updatePhoto = null
                            },
                            enabled = !busy
                        ) { Text("Add Step") }
                    }
                    if (updatePhoto != null) {
                        AsyncImage(
                            model = updatePhoto,
                            contentDescription = "Selected progress photo",
                            modifier = Modifier.height(90.dp).clip(RoundedCornerShape(12.dp))
                        )
                    }
                }

                LazyColumn(modifier = Modifier.height(260.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (updates.isEmpty()) {
                        item {
                            Text(
                                "No progress updates logged yet.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    items(updates, key = { it.id }) { upd ->
                        val cheered = vm.currentUserId in upd.cheers
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(upd.text, style = MaterialTheme.typography.bodyMedium)
                                if (!upd.imageUrl.isNullOrBlank()) {
                                    FiltromNetworkOrDataImage(
                                        model = upd.imageUrl,
                                        contentDescription = "Progress update photo",
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(140.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(FiltromUtils.formatTimeAgo(upd.createdAt), style = MaterialTheme.typography.labelSmall)
                                    TextButton(onClick = { vm.toggleDreamUpdateCheer(dream.id, upd) }) {
                                        Text("${if (cheered) "👏 " else "Cheer "} (${upd.cheers.size})")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
