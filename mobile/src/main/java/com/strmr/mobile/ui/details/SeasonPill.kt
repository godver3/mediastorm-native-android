package com.strmr.mobile.ui.details

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.strmr.tv.api.Season
import com.strmr.tv.app.tr

/** The iPhone page's season button: "Season 1 (8)" as a pill that opens a picker when there are others. */
@Composable
fun SeasonPill(seasons: List<Season>, current: Season, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val many = seasons.size > 1
    Box(Modifier.padding(horizontal = 16.dp)) {
        Surface(
            onClick = { open = true },
            enabled = many,
            shape = CircleShape,
            color = Color.White.copy(alpha = 0.12f),
            contentColor = Color.White,
        ) {
            Row(
                Modifier.padding(start = 16.dp, end = if (many) 10.dp else 16.dp, top = 8.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label(current), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                CountBadge(current.episodes.size)
                if (many) Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            seasons.forEach { season ->
                DropdownMenuItem(
                    text = { Text("${label(season)} (${season.episodes.size})") },
                    leadingIcon = if (season.number == current.number) {
                        { Icon(Icons.Filled.Check, contentDescription = tr("Selected")) }
                    } else null,
                    onClick = { open = false; onSelect(season.number) },
                )
            }
        }
    }
}

@Composable
private fun CountBadge(count: Int) {
    Text(
        "$count",
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = Color.White,
        modifier = Modifier.background(Color.White.copy(alpha = 0.15f), CircleShape).padding(horizontal = 6.dp, vertical = 1.dp),
    )
}

private fun label(season: Season): String = seasonName(season.number)
