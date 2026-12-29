package com.example.ui.intro

import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.Icon
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.util.L

/** Home ke upar "Create & Play": app ki alag cheezein pehle dikhti hain. */
@Composable
fun HomeHub(onStudio: () -> Unit, onGames: () -> Unit, onDreams: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Create & Play", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Black, modifier = Modifier.weight(1f))
            Text(L("All features", "Saare features"), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable { Intro.replay = true }.padding(6.dp))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HubCard(Icons.Rounded.Movie, "Studio", Color(0xFF7C3AED), Color(0xFFEC4899), Modifier.weight(1f), onStudio)
            HubCard(Icons.Rounded.SportsEsports, "Games", Color(0xFF0EA5E9), Color(0xFF22C55E), Modifier.weight(1f), onGames)
            HubCard(Icons.Rounded.AutoAwesome, "Dreams", Color(0xFFF59E0B), Color(0xFFEF4444), Modifier.weight(1f), onDreams)
        }
    }
}

@Composable
private fun HubCard(icon: ImageVector, label: String, a: Color, b: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.clip(RoundedCornerShape(22.dp)).background(Brush.linearGradient(listOf(a, b)))
            .clickable(onClick = onClick).padding(vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(32.dp))
        Text(label, color = Color.White, fontWeight = FontWeight.Bold)
    }
}
