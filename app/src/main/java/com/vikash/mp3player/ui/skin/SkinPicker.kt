package com.vikash.mp3player.ui.skin

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.MusicApp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.UiSkin
import com.vikash.mp3player.data.KeyColor
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.vikash.mp3player.ui.isDarkTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Free users can wear a Pro look for [SECONDS] seconds; then it goes back to their free look. */
object SkinTrial {
    const val SECONDS = 30
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null

    private val _active = MutableStateFlow<UiSkin?>(null)
    val active: StateFlow<UiSkin?> = _active.asStateFlow()
    private val _left = MutableStateFlow(0)
    val left: StateFlow<Int> = _left.asStateFlow()
    /** The look whose trial just ran out, so the app can offer Pro once. */
    val ended = MutableStateFlow<UiSkin?>(null)

    fun start(skin: UiSkin) {
        job?.cancel()
        _active.value = skin
        job = scope.launch {
            for (s in SECONDS downTo 1) { _left.value = s; delay(1000) }
            _active.value = null
            ended.value = skin
        }
    }

    fun stop() {
        job?.cancel()
        _active.value = null
    }
}

/** A small live sample of a look: its background with one card on it, drawn in that look. */
@Composable
private fun SkinSwatch(skin: UiSkin, dark: Boolean, selected: Boolean, locked: Boolean, modifier: Modifier, isNew: Boolean = false, onClick: () -> Unit) {
    val spec = skinSpec(skin, dark)
    val shape = RoundedCornerShape(14.dp)
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = modifier.padding(horizontal = 4.dp)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(shape)
                .border(if (selected) 2.5.dp else 1.dp, if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f), shape)
                .clickable(onClick = onClick),
        ) {
            // Classic has no scheme of its own: show it in the brand colours of the list's Day/Night form,
            // not in whatever mode the app is in right now.
            MaterialTheme(colorScheme = skinColorScheme(skin, dark) ?: com.vikash.mp3player.ui.theme.baseColorScheme(dark)) {
                CompositionLocalProvider(LocalSkin provides spec) {
                    Box(Modifier.fillMaxSize().skinBackdrop().padding(10.dp), contentAlignment = Alignment.Center) {
                        Box(
                            Modifier.fillMaxWidth().aspectRatio(1.3f).skinSurface(RoundedCornerShape(minOf(spec.corner, 10.dp))),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Aa", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
            if (locked) Icon(
                Icons.Default.Lock, null,
                Modifier.align(Alignment.TopEnd).padding(4.dp).size(14.dp),
                tint = if (isNew) androidx.compose.ui.graphics.Color(0xFFF5C451) else MaterialTheme.colorScheme.onSurface,
            )
            if (isNew) Text(
                stringResource(R.string.look_new),
                Modifier.align(Alignment.TopStart).padding(4.dp)
                    .background(androidx.compose.ui.graphics.Color(0xFFF5C451), RoundedCornerShape(5.dp))
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                color = androidx.compose.ui.graphics.Color(0xFF0B0A10), fontSize = 8.sp, fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.height(4.dp))
        val label = stringResource(skin.labelRes)
        Text(
            label, style = MaterialTheme.typography.labelSmall, maxLines = 1,
            // Long names ("Vintage Romance") step down a size instead of being cut.
            fontSize = if (label.length > 13) 9.sp else MaterialTheme.typography.labelSmall.fontSize,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The looks, split into Day (light looks) and Night (dark looks). Looks with both forms are in both
 * lists, drawn in that form; night-only looks are only under Night. [onPick] gets the look and
 * whether it was picked from the Night list, so the app's Day/Night mode can follow it.
 */
@Composable
fun SkinGrid(current: UiSkin, unlocked: Boolean, cataclysm: Boolean = true, onPick: (UiSkin, Boolean) -> Unit) {
    val nowDark = isDarkTheme()
    var night by rememberSaveable { mutableStateOf(nowDark) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        // Every look is listed, the Cataclysm ones too, locked until the plan is owned, so people
        // can find them and try them.
        val offered = UiSkin.entries
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            listOf(false, true).forEachIndexed { i, n ->
                SegmentedButton(
                    selected = night == n,
                    onClick = { night = n },
                    shape = SegmentedButtonDefaults.itemShape(i, 2),
                    icon = { Icon(if (n) Icons.Default.DarkMode else Icons.Default.LightMode, null, Modifier.size(18.dp)) },
                ) { Text(stringResource(if (n) R.string.settings_theme_night else R.string.settings_theme_day)) }
            }
        }
        val looks = if (night) offered else offered.filter { it.hasDay }
        looks.chunked(4).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { k ->
                    SkinSwatch(
                        k, dark = night, selected = k == current && night == nowDark,
                        locked = if (k in UiSkin.cataclysmOnly) !cataclysm else !unlocked && !k.free,
                        modifier = Modifier.weight(1f),
                        isNew = k in UiSkin.cataclysmOnly && !cataclysm,
                    ) { onPick(k, night) }
                }
                // Keep the last row's swatches the same size as the others.
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** Settings card: pick the app style (Pro), try one for 30 seconds, turn haptics on or off. */
@Composable
fun SkinPickerCard(unlocked: Boolean, onGetPro: () -> Unit, onBuyCataclysm: () -> Unit = onGetPro) {
    val app = LocalContext.current.applicationContext as MusicApp
    val prefs = app.prefs
    val cataclysm by app.billing.cataclysm.collectAsState()
    val chosen by prefs.uiSkin.collectAsState()
    val haptics by prefs.skinHaptics.collectAsState()
    val trial by SkinTrial.active.collectAsState()
    val left by SkinTrial.left.collectAsState()
    val current = trial ?: when {
        chosen in UiSkin.cataclysmOnly -> if (cataclysm) chosen else UiSkin.Default
        unlocked || chosen.free -> chosen
        else -> UiSkin.Default
    }
    SkinCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.skin_card_title), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (!unlocked) Text("PRO", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
            Text(
                stringResource(R.string.skin_card_desc), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            SkinGrid(current, unlocked, cataclysm) { k, night ->
                when {
                    // A Cataclysm look without the plan: wear it for 30 seconds, buy button below.
                    k in UiSkin.cataclysmOnly && !cataclysm -> SkinTrial.start(k)
                    unlocked || k.free -> { SkinTrial.stop(); prefs.pickLook(k, night) }
                    else -> SkinTrial.start(k)
                }
            }
            if (current != UiSkin.Classic && unlocked) {
                Spacer(Modifier.height(14.dp))
                KeyColorRow(prefs.keyColor.collectAsState().value, prefs::setKeyColor)
            }
            val t = trial
            if (t != null && t in UiSkin.cataclysmOnly && !cataclysm) {
                Spacer(Modifier.height(12.dp))
                Text(
                    stringResource(R.string.skin_trying, stringResource(t.labelRes), left),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.tier_cataclysm_desc), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                CataclysmBuyButton(Modifier.fillMaxWidth(), onBuyCataclysm)
            } else if (t != null) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.skin_trying, stringResource(t.labelRes), left),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    SkinButton(onClick = onGetPro) { Text(stringResource(R.string.pstyle_unlock)) }
                }
            } else if (!unlocked) {
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.skin_try) + " · " + stringResource(R.string.skin_keep_body),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.skin_haptics))
                    Text(
                        stringResource(R.string.skin_haptics_desc), style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                SkinSwitch(checked = haptics, onCheckedChange = prefs::setSkinHaptics)
            }
        }
    }
}

/** Button colour for the Pro looks: the look's own colour or one of eight. */
@Composable
private fun KeyColorRow(chosen: KeyColor, onPick: (KeyColor) -> Unit) {
    Text(stringResource(R.string.key_color_title), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(R.string.key_color_desc), style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(10.dp))
    val themeLabel = stringResource(R.string.key_color_theme)
    val ring = MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        KeyColor.entries.forEach { k ->
            val fill: Brush = if (k == KeyColor.Theme) {
                Brush.sweepGradient(listOf(Color(0xFFE11D48), Color(0xFFEA580C), Color(0xFF0F766E), Color(0xFF2563EB), Color(0xFF6D28D9), Color(0xFFE11D48)))
            } else {
                Brush.linearGradient(listOf(Color(k.light), Color(k.argb)))
            }
            val on = k == chosen
            Box(
                Modifier
                    .size(40.dp)
                    .then(if (on) Modifier.border(2.dp, ring, CircleShape) else Modifier)
                    .padding(if (on) 5.dp else 2.dp)
                    .clip(CircleShape)
                    .background(fill)
                    .semantics { contentDescription = if (k == KeyColor.Theme) themeLabel else k.name; selected = on }
                    .clickable(role = Role.RadioButton) { onPick(k) },
            )
        }
    }
}

/** Shown once when a 30-second trial runs out: keep the look with Pro, or go back to Classic. */
@Composable
fun SkinTrialEndedDialog(onGetPro: () -> Unit, proUnlocked: Boolean = false, onBuyCataclysm: () -> Unit = onGetPro) {
    val ended by SkinTrial.ended.collectAsState()
    val skin = ended ?: return
    val plan = skin in UiSkin.cataclysmOnly
    // Pro owners only hear about a trial that ran out when it was a Cataclysm look.
    if (proUnlocked && !plan) return
    AlertDialog(
        onDismissRequest = { SkinTrial.ended.value = null },
        title = { Text(stringResource(R.string.skin_keep_title, stringResource(skin.labelRes))) },
        text = { Text(stringResource(if (plan) R.string.tier_cataclysm_desc else R.string.skin_keep_body)) },
        confirmButton = {
            if (plan) SkinButton(onClick = { SkinTrial.ended.value = null; onBuyCataclysm() }) { Text(cataclysmBuyLabel()) }
            else SkinButton(onClick = { SkinTrial.ended.value = null; onGetPro() }) { Text(stringResource(R.string.pstyle_unlock)) }
        },
        dismissButton = { TextButton(onClick = { SkinTrial.ended.value = null }) { Text(stringResource(R.string.skin_not_now)) } },
    )
}

/** Right after buying Pro (or starting the Pro trial): pick the app style straight away. */
@Composable
fun SkinWelcomeDialog(onDismiss: () -> Unit) {
    val prefs = (LocalContext.current.applicationContext as MusicApp).prefs
    val chosen by prefs.uiSkin.collectAsState()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.skin_welcome_title)) },
        text = {
            Column {
                Text(stringResource(R.string.skin_welcome_body), style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(14.dp))
                val cataclysm by (LocalContext.current.applicationContext as MusicApp).billing.cataclysm.collectAsState()
                SkinGrid(chosen, unlocked = true, cataclysm = cataclysm) { k, night ->
                    if (k in UiSkin.cataclysmOnly && !cataclysm) SkinTrial.start(k)
                    else { SkinTrial.stop(); prefs.pickLook(k, night) }
                }
            }
        },
        confirmButton = { SkinButton(onClick = onDismiss) { Text(stringResource(R.string.skin_done)) } },
    )
}
