package com.strmr.tv.ui.details

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Album
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Tv
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text

internal val ReleaseKind.icon: ImageVector
    get() = when (this) {
        ReleaseKind.THEATRICAL -> Icons.Outlined.Movie
        ReleaseKind.DIGITAL -> Icons.Outlined.Cloud
        ReleaseKind.PHYSICAL -> Icons.Outlined.Album
        ReleaseKind.TV -> Icons.Outlined.Tv
        ReleaseKind.HOME -> Icons.Outlined.Home
    }

/** Theatrical + home release windows under the metadata line (movies only). */
@Composable
internal fun ReleaseDatesRow(entries: List<ReleaseDateEntry>) {
    if (entries.isEmpty()) return
    val color = Color.White.copy(alpha = 0.7f)
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        entries.forEach { e ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.clearAndSetSemantics { contentDescription = "${e.kind.label}, ${e.text}" },
            ) {
                Icon(e.kind.icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                Text(e.text, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = color)
            }
        }
    }
}
