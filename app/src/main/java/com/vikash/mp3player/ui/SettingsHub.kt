package com.vikash.mp3player.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Equalizer
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R

/** The Settings home page lists these groups; each opens its own page with the cards for that group. */
enum class SettingsGroup(
    val id: String,
    @StringRes val title: Int,
    @StringRes val desc: Int,
    @StringRes val keywords: Int,
    val icon: ImageVector,
) {
    Look("look", R.string.sg_look, R.string.sg_look_desc, R.string.sg_look_kw, Icons.Outlined.Palette),
    Sound("sound", R.string.sg_sound, R.string.sg_sound_desc, R.string.sg_sound_kw, Icons.Outlined.Equalizer),
    Playback("playback", R.string.sg_playback, R.string.sg_playback_desc, R.string.sg_playback_kw, Icons.Outlined.PlayCircleOutline),
    Library("library", R.string.sg_library, R.string.sg_library_desc, R.string.sg_library_kw, Icons.Outlined.LibraryMusic),
    Car("car", R.string.sg_car, R.string.sg_car_desc, R.string.sg_car_kw, Icons.Outlined.DirectionsCar),
    Backup("backup", R.string.sg_backup, R.string.sg_backup_desc, R.string.sg_backup_kw, Icons.Outlined.CloudUpload),
    More("more", R.string.sg_more, R.string.sg_more_desc, R.string.sg_more_kw, Icons.Outlined.Apps),
    Help("help", R.string.sg_help, R.string.sg_help_desc, R.string.sg_help_kw, Icons.AutoMirrored.Outlined.HelpOutline);

    companion object {
        fun from(id: String?): SettingsGroup? = entries.firstOrNull { it.id == id }
    }
}

@Composable
fun SettingsTitle(query: String, onQuery: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.settings_title_big), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.SemiBold)
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(cs.surface)
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(20.dp))
            Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                if (query.isEmpty()) Text(stringResource(R.string.settings_search_hint), color = cs.onSurfaceVariant, fontSize = 15.sp)
                BasicTextField(
                    value = query, onValueChange = onQuery, singleLine = true,
                    textStyle = TextStyle(color = cs.onSurface, fontSize = 15.sp),
                    cursorBrush = SolidColor(cs.primary), modifier = Modifier.fillMaxWidth(),
                )
            }
            if (query.isNotEmpty()) Icon(
                Icons.Outlined.Close, stringResource(R.string.settings_search_clear), tint = cs.onSurfaceVariant,
                modifier = Modifier.size(20.dp).clip(CircleShape).clickable { onQuery("") },
            )
        }
    }
}

@Composable
fun SettingsQuickTiles(onSleep: () -> Unit, onSound: () -> Unit, onCar: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        QuickTile(Icons.Outlined.Bedtime, stringResource(R.string.settings_sleep_timer), Modifier.weight(1f), onSleep)
        QuickTile(Icons.Outlined.Tune, stringResource(R.string.settings_equalizer), Modifier.weight(1f), onSound)
        QuickTile(Icons.Outlined.DirectionsCar, stringResource(R.string.sg_quick_car), Modifier.weight(1f), onCar)
    }
}

@Composable
private fun QuickTile(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(cs.surface)
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, null, tint = cs.primary, modifier = Modifier.size(22.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** One card holding a row per group: tinted icon, title, one-line summary, chevron. */
@Composable
fun SettingsGroupList(groups: List<SettingsGroup>, onOpen: (SettingsGroup) -> Unit) {
    val cs = MaterialTheme.colorScheme
    if (groups.isEmpty()) {
        Text(stringResource(R.string.settings_search_none), color = cs.onSurfaceVariant, modifier = Modifier.padding(8.dp))
        return
    }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface)
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp)),
    ) {
        groups.forEachIndexed { i, g ->
            Row(
                Modifier.fillMaxWidth().clickable { onOpen(g) }.padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(cs.primary.copy(alpha = 0.12f)),
                    contentAlignment = Alignment.Center,
                ) { Icon(g.icon, null, tint = cs.primary, modifier = Modifier.size(21.dp)) }
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text(stringResource(g.title), fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(stringResource(g.desc), fontSize = 12.sp, color = cs.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = cs.onSurfaceVariant)
            }
            if (i < groups.lastIndex) Box(Modifier.fillMaxWidth().padding(start = 64.dp).height(1.dp).background(cs.outlineVariant))
        }
    }
}

@Composable
fun SettingsGroupBar(group: SettingsGroup, onBack: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.AutoMirrored.Outlined.ArrowBack, stringResource(R.string.common_back),
            modifier = Modifier.clip(CircleShape).clickable(onClick = onBack).padding(6.dp),
        )
        Text(stringResource(group.title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 8.dp))
    }
}

/** Our own game, promoted from the music player. Opens its Play page (or our Play developer page). */
object DoNotDiePromo {
    /** Set to the game's package name once known; until then the card opens a Play search for it. */
    const val PACKAGE = "com.ampli.oopsnaut"
    private const val PREFS = "ampli_promo"
    private const val KEY_HIDDEN_AT = "dnd_home_hidden_at"
    private const val WEEK_MS = 7L * 24 * 60 * 60 * 1000

    fun open(context: Context) {
        val urls = if (PACKAGE.isNotEmpty()) listOf(
            "market://details?id=$PACKAGE&referrer=$CROSS_PROMO_REFERRER",
            "https://play.google.com/store/apps/details?id=$PACKAGE&referrer=$CROSS_PROMO_REFERRER",
        ) else listOf(
            "market://search?q=Do%20Not%20Die%20Ampli%20Studio&c=apps",
            "https://play.google.com/store/search?q=Do%20Not%20Die%20Ampli%20Studio&c=apps",
        )
        for (u in urls) {
            try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); return } catch (_: ActivityNotFoundException) { }
        }
    }

    /** The small Home card shows at most once a week: hiding it keeps it away for 7 days. */
    fun showOnHome(context: Context): Boolean {
        val at = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_HIDDEN_AT, 0L)
        return System.currentTimeMillis() - at > WEEK_MS
    }

    fun hideOnHome(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_HIDDEN_AT, System.currentTimeMillis()).apply()
    }
}

private val GameInk = Color(0xFF0E0C14)

/** Big promo card for Settings > More from Ampli. Always dark, so the game has its own mood. */
@Composable
fun DoNotDieCard() {
    val context = LocalContext.current
    val accent = MaterialTheme.colorScheme.primary
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(GameInk).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(stringResource(R.string.dnd_kicker), color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(accent), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.FavoriteBorder, null, tint = GameInk, modifier = Modifier.size(30.dp))
            }
            Column(Modifier.padding(start = 14.dp)) {
                Text(stringResource(R.string.dnd_name), color = Color(0xFFF3F0FA), fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.dnd_line), color = Color(0xFFB9B3CC), fontSize = 13.sp, lineHeight = 18.sp)
            }
        }
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(accent)
                .clickable { DoNotDiePromo.open(context) }.padding(vertical = 12.dp),
            contentAlignment = Alignment.Center,
        ) { Text(stringResource(R.string.dnd_cta), color = MaterialTheme.colorScheme.onPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
    }
}

/** Slim Home card ("Break time? Try Do Not Die"), at most once a week; X hides it for 7 days. */
@Composable
fun DoNotDieHomeCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(DoNotDiePromo.showOnHome(context)) }
    if (!visible) return
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(cs.surface)
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(16.dp))
            .clickable { DoNotDiePromo.open(context) }.padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(GameInk), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.FavoriteBorder, null, tint = cs.primary, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(stringResource(R.string.dnd_home_title), fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Text(stringResource(R.string.dnd_home_line), fontSize = 12.sp, color = cs.onSurfaceVariant)
        }
        Icon(
            Icons.Outlined.Close, stringResource(R.string.dnd_hide), tint = cs.onSurfaceVariant,
            modifier = Modifier.size(28.dp).clip(CircleShape).clickable { DoNotDiePromo.hideOnHome(context); visible = false }.padding(4.dp),
        )
    }
}
