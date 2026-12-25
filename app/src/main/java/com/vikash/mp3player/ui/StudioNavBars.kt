package com.vikash.mp3player.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Lock
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R
import com.vikash.mp3player.ui.skin.LocalSkin
import com.vikash.mp3player.ui.skin.dropShadow
import com.vikash.mp3player.ui.skin.rememberSkinHaptic

/** Bottom bar styles picked by the owner on 2026-12-19: N4 Audio Center, N5 Soft Tiles, N9 Player Dock. */

private fun Modifier.tabClick(label: String, on: Boolean, onClick: () -> Unit): Modifier = this
    .semantics { contentDescription = label; this.selected = on }
    .clickable(MutableInteractionSource(), indication = null, role = Role.Tab, onClick = onClick)

/** One tab: icon over a small label, accent when open. */
@Composable
private fun LabelledTab(tab: NavTab, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val c = MaterialTheme.colorScheme
    val tint by animateColorAsState(if (on) c.primary else c.onSurfaceVariant, label = "tabTint")
    val haptic = rememberSkinHaptic()
    Column(
        modifier.tabClick(tab.label, on) { haptic(); onClick() },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(if (on) tab.selectedIcon else tab.icon, null, tint = tint, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(3.dp))
        Text(
            tab.label, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
            color = if (on) c.onSurface else c.onSurfaceVariant,
        )
    }
}

/**
 * N4 Audio Center: a flat bar with rounded top corners. The middle tab (Audio) is a big round
 * accent key that rises out of the bar, since listening is the heart of the app.
 */
@Composable
fun CenterNavBar(tabs: List<NavTab>, selected: Int, onSelect: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val s = LocalSkin.current
    val mid = tabs.size / 2
    val shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    val haptic = rememberSkinHaptic()
    Box(
        Modifier.fillMaxWidth().padding(top = 26.dp)
            // A dark shadow on every look: onSurface is white on dark looks and made a white halo.
            .dropShadow(shape, androidx.compose.ui.graphics.Color.Black.copy(alpha = if (s.dark) 0.45f else 0.06f), offsetY = (-2).dp, blur = 14.dp)
            .background(c.surfaceContainer, shape)
            .navigationBarsPadding(),
    ) {
        Row(Modifier.fillMaxWidth().height(62.dp).padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { i, tab ->
                val on = i == selected
                if (i == mid) {
                    val grow by animateFloatAsState(if (on) 1f else 0.92f, label = "centerKey")
                    Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
                        Box(
                            Modifier.offset(y = (-24).dp).size(62.dp).scale(grow)
                                .dropShadow(CircleShape, c.primary.copy(alpha = 0.35f), offsetY = 6.dp, blur = 14.dp)
                                .background(c.background, CircleShape)
                                .padding(5.dp)
                                .background(c.primary, CircleShape)
                                .tabClick(tab.label, on) { haptic(); onSelect(i) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (on) tab.selectedIcon else tab.icon, null, tint = c.onPrimary, modifier = Modifier.size(26.dp))
                        }
                        Text(
                            tab.label, fontSize = 11.sp, maxLines = 1,
                            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (on) c.onSurface else c.onSurfaceVariant,
                            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp),
                        )
                    }
                } else {
                    LabelledTab(tab, on, Modifier.weight(1f).fillMaxHeight()) { onSelect(i) }
                }
            }
        }
    }
}

/** N5 Soft Tiles: five rounded square keys; the open one is filled with the accent. */
@Composable
fun TilesNavBar(tabs: List<NavTab>, selected: Int, onSelect: (Int) -> Unit) {
    val c = MaterialTheme.colorScheme
    val haptic = rememberSkinHaptic()
    Row(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        tabs.forEachIndexed { i, tab ->
            val on = i == selected
            val bg by animateColorAsState(if (on) c.primary else c.surfaceContainer, label = "tileBg")
            val ink by animateColorAsState(if (on) c.onPrimary else c.onSurfaceVariant, label = "tileInk")
            Box(
                Modifier.size(54.dp)
                    .background(bg, RoundedCornerShape(16.dp))
                    .border(1.dp, if (on) c.primary else c.outline, RoundedCornerShape(16.dp))
                    .tabClick(tab.label, on) { haptic(); onSelect(i) },
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (on) tab.selectedIcon else tab.icon, null, tint = ink, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * N9 Player Dock: the mini player and the tabs share one floating card. With nothing playing
 * it is just the tabs.
 */
@Composable
fun PlayerDock(tabs: List<NavTab>, selected: Int, onSelect: (Int) -> Unit, hasPlayer: Boolean, player: @Composable () -> Unit) {
    val c = MaterialTheme.colorScheme
    val s = LocalSkin.current
    val shape = RoundedCornerShape(24.dp)
    val haptic = rememberSkinHaptic()
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 10.dp)
            .dropShadow(shape, androidx.compose.ui.graphics.Color.Black.copy(alpha = if (s.dark) 0.5f else 0.10f), offsetY = 8.dp, blur = 20.dp)
            .background(c.surfaceContainer, shape)
            .border(1.dp, c.outline, shape),
    ) {
        if (hasPlayer) {
            player()
            HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = c.outline)
        }
        Row(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            tabs.forEachIndexed { i, tab ->
                val on = i == selected
                val tint by animateColorAsState(if (on) c.primary else c.onSurfaceVariant, label = "dockTint")
                Box(
                    Modifier.weight(1f).fillMaxHeight().tabClick(tab.label, on) { haptic(); onSelect(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(if (on) tab.selectedIcon else tab.icon, null, tint = tint, modifier = Modifier.size(23.dp))
                    if (on) Box(
                        Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp).size(width = 14.dp, height = 3.dp)
                            .background(c.primary, RoundedCornerShape(2.dp)),
                    )
                }
            }
        }
    }
}

/** Stories (and online music) opened from Home, with a back row; the bottom bar stays below. */
@Composable
fun StoriesPage(onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back)) }
            Text(stringResource(R.string.nav_stories), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxSize(), content = content)
    }
}

/** Settings card: choose how the bottom bar looks. */
@Composable
fun NavStyleCard(unlocked: Boolean = true, onGetPro: () -> Unit = {}) {
    val prefs = (androidx.compose.ui.platform.LocalContext.current.applicationContext as com.vikash.mp3player.MusicApp).prefs
    val current by prefs.navStyle.collectAsState()
    com.vikash.mp3player.ui.skin.SkinCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(stringResource(R.string.navstyle_title), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.navstyle_desc), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(12.dp))
            com.vikash.mp3player.data.NavStyle.entries.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { style ->
                        val locked = style.pro && !unlocked
                        androidx.compose.material3.FilterChip(
                            selected = style == current && !locked,
                            onClick = { if (locked) onGetPro() else prefs.setNavStyle(style) },
                            label = { Text(stringResource(style.labelRes), Modifier.fillMaxWidth(), textAlign = androidx.compose.ui.text.style.TextAlign.Center) },
                            trailingIcon = if (locked) { { androidx.compose.material3.Icon(androidx.compose.material.icons.Icons.Default.Lock, null, Modifier.size(16.dp)) } } else null,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}
