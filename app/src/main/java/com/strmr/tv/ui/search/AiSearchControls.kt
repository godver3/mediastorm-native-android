package com.strmr.tv.ui.search

import com.strmr.tv.app.tr
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import com.strmr.tv.home.HomeCard
import com.strmr.tv.search.AiSearchState
import com.strmr.tv.ui.Accent
import com.strmr.tv.ui.AppIcons
import com.strmr.tv.ui.PageMargin
import com.strmr.tv.ui.PosterGrid
import com.strmr.tv.ui.fullWidth

/**
 * A pill beside the search field (AI toggle, AI Search button) in the card focus language:
 * 1.06 lift and a 1 dp white hairline; accent-tinted while [selected].
 */
@Composable
fun SearchPillButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.06f else 1f, label = "pillScale")
    val shape = RoundedCornerShape(50)
    Row(
        modifier
            .height(SearchFieldHeight)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .onFocusChanged { focused = it.isFocused }
            .background(
                when {
                    selected -> Accent.copy(alpha = if (focused) 0.32f else 0.2f)
                    else -> Color.White.copy(alpha = if (focused) 0.16f else 0.08f)
                },
                shape,
            )
            .border(1.dp, Color.White.copy(alpha = if (focused) 0.9f else 0f), shape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Accent else Color.White, modifier = Modifier.size(20.dp))
        Text(label, fontSize = 16.sp, color = Color.White)
    }
}

/** The AI toggle: "AI" with sparkles, accent-filled while on. */
@Composable
fun AiToggleButton(on: Boolean, onClick: () -> Unit) =
    SearchPillButton("AI", AppIcons.Sparkles, onClick, selected = on)

/** The AI mode's grid: the picks for the submitted prompt, or its loading, error or empty state. */
@Composable
fun AiResultsGrid(ai: AiSearchState, modifier: Modifier = Modifier) {
    val cards = ai.results.map { HomeCard.from(it) }
    PosterGrid(
        cards,
        modifier = modifier,
        columns = GridCells.Fixed(6),
        contentPadding = PaddingValues(start = PageMargin, end = PageMargin, top = 20.dp, bottom = 32.dp),
        header = {
            val prompt = ai.prompt
            if (prompt != null && cards.isNotEmpty()) {
                fullWidth("ai-prompt") { Text(tr("AI picks for “%s”", prompt), fontSize = 20.sp) }
            }
            val error = ai.error
            if (error != null && !ai.loading) {
                fullWidth("ai-error") {
                    Row(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(error, color = Color.White.copy(alpha = 0.7f))
                        OutlinedButton(onClick = ai::retry) { Text(tr("Retry")) }
                    }
                }
            }
        },
        footer = {
            when {
                ai.loading -> fullWidth("ai-loading") {
                    Column(Modifier.fillMaxWidth().padding(top = 60.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        CircularProgressIndicator(Modifier.size(28.dp), color = Color.White, strokeWidth = 2.dp)
                        Text(tr("Asking AI…"), color = Color.White.copy(alpha = 0.7f))
                    }
                }
                cards.isEmpty() && ai.error == null -> fullWidth("ai-empty") {
                    Box(Modifier.fillMaxWidth().padding(top = 60.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(if (ai.prompt == null) AppIcons.Sparkles else Icons.Default.Search, contentDescription = null, tint = Color.White.copy(alpha = 0.3f), modifier = Modifier.size(36.dp))
                            Text(
                                if (ai.prompt == null) tr("Describe a mood, theme or era, then press Ask AI") else tr("No AI picks for that. Try describing it differently."),
                                color = Color.White.copy(alpha = 0.6f),
                            )
                        }
                    }
                }
            }
        },
    )
}
