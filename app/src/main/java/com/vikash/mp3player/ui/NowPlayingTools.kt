package com.vikash.mp3player.ui

import android.content.Context
import androidx.annotation.StringRes
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R

/**
 * The tools under the Now Playing controls (owner picked layout "A. Tool Dock + More sheet",
 * 2026-12-24): four pinned tools and More in one dock; More opens every tool in a grid, and a long
 * press there pins or unpins a tool.
 */
enum class NpTool(val id: String, val icon: ImageVector, @StringRes val label: Int) {
    LYRICS("lyrics", Icons.Default.Lyrics, R.string.lyrics_title),
    EQ("eq", Icons.Default.Equalizer, R.string.np_eq),
    SPEED("speed", Icons.Default.Speed, R.string.player_speed_pitch),
    SLEEP("sleep", Icons.Default.Bedtime, R.string.np_sleep),
    AB("ab", Icons.Default.Loop, R.string.player_ab_repeat),
    SMART("smart", Icons.Default.AutoAwesome, R.string.smart_shuffle),
    RADIO("radio", Icons.Default.Radio, R.string.song_start_radio),
    BOOKMARK("bookmark", Icons.Default.Bookmark, R.string.bookmarks_title),
    VISUALIZER("visualizer", Icons.Default.GraphicEq, R.string.visualizer_title),
    STATUS("status", Icons.Default.Movie, R.string.status_chip),
    STYLE("style", Icons.Default.Palette, R.string.pstyle_chip),
}

/** Which tools sit in the dock; saved on the phone. */
object NpDock {
    private const val KEY = "np_dock"
    const val SLOTS = 4
    private val DEFAULT = listOf(NpTool.LYRICS, NpTool.EQ, NpTool.SPEED, NpTool.SLEEP)
    private fun prefs(c: Context) = c.getSharedPreferences("ampli_prefs", Context.MODE_PRIVATE)

    fun load(c: Context): List<NpTool> {
        val saved = prefs(c).getString(KEY, null) ?: return DEFAULT
        val tools = saved.split(',').mapNotNull { id -> NpTool.entries.firstOrNull { it.id == id } }.distinct()
        return if (tools.isEmpty()) DEFAULT else tools.take(SLOTS)
    }

    /** Pins [tool] (dropping the oldest pin when the dock is full) or unpins it. */
    fun toggle(c: Context, current: List<NpTool>, tool: NpTool): List<NpTool> {
        val next = if (tool in current) current - tool else (current + tool).takeLast(SLOTS)
        prefs(c).edit().putString(KEY, next.joinToString(",") { it.id }).apply()
        return next
    }
}

/** One tool: an icon in a round well with its name centred under it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ToolButton(
    icon: ImageVector, label: String, active: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null, pinned: Boolean = false, wellSize: Int = 44,
) {
    val accent = MaterialTheme.colorScheme.primary
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(role = Role.Button, onClick = onClick, onLongClick = onLongClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = CircleShape,
                color = if (active) accent.copy(alpha = 0.18f) else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
                modifier = Modifier.size(wellSize.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, null, Modifier.size(22.dp), tint = if (active) accent else MaterialTheme.colorScheme.onSurface)
                }
            }
            if (pinned) {
                Icon(
                    Icons.Default.PushPin, null,
                    Modifier.align(Alignment.TopEnd).size(14.dp), tint = accent,
                )
            }
        }
        Text(
            label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = if (active) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp, start = 2.dp, end = 2.dp),
        )
    }
}

/** The dock: the pinned tools and More, evenly spaced in one rounded bar. */
@Composable
fun ToolDock(
    tools: List<NpTool>,
    isActive: (NpTool) -> Boolean,
    label: @Composable (NpTool) -> String,
    onTool: (NpTool) -> Unit,
    onMore: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    ) {
        Row(Modifier.padding(horizontal = 6.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            tools.forEach { t ->
                ToolButton(t.icon, label(t), isActive(t), { onTool(t) }, Modifier.weight(1f))
            }
            ToolButton(Icons.Default.Apps, stringResource(R.string.np_more), false, onMore, Modifier.weight(1f))
        }
    }
}

/** Every tool in a grid. Tap to use; long-press to pin to or unpin from the dock. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolsSheet(
    pinned: List<NpTool>,
    isActive: (NpTool) -> Boolean,
    label: @Composable (NpTool) -> String,
    onTool: (NpTool) -> Unit,
    onTogglePin: (NpTool) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Text(
                stringResource(R.string.np_tools_title), style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
            )
            Text(
                stringResource(R.string.np_tools_hint), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 14.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(4),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(NpTool.entries) { t ->
                    ToolButton(
                        t.icon, label(t), isActive(t), { onTool(t) },
                        onLongClick = { onTogglePin(t) }, pinned = t in pinned, wellSize = 52,
                    )
                }
            }
        }
    }
}
