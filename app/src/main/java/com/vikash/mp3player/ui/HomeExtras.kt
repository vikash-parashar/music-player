package com.vikash.mp3player.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.MusicNote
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.BuildConfig
import com.vikash.mp3player.R
import com.vikash.mp3player.data.StatsData
import java.util.Calendar

/** "What's new" after an update: shown once per new version, never on a fresh install. */
object WhatsNew {
    private const val PREFS = "ampli_whatsnew"
    private const val KEY_SEEN = "seen_code"

    fun shouldShow(context: Context): Boolean {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val seen = p.getInt(KEY_SEEN, -1)
        if (seen == -1) {
            // First run of this card. A fresh install has nothing "new"; an app updated from an
            // older version (installed before this card existed) should see it once.
            val info = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
            val updated = info != null && info.lastUpdateTime - info.firstInstallTime > 60_000L
            if (!updated) p.edit().putInt(KEY_SEEN, BuildConfig.VERSION_CODE).apply()
            return updated
        }
        return seen < BuildConfig.VERSION_CODE
    }

    fun markSeen(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_SEEN, BuildConfig.VERSION_CODE).apply()
    }
}

@Composable
fun WhatsNewCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var visible by remember { mutableStateOf(WhatsNew.shouldShow(context)) }
    if (!visible) return
    val cs = MaterialTheme.colorScheme
    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface)
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.AutoAwesome, null, tint = cs.primary, modifier = Modifier.size(20.dp))
            Text(stringResource(R.string.whatsnew_title), fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f).padding(start = 10.dp))
            Icon(
                Icons.Outlined.Close, stringResource(R.string.whatsnew_close), tint = cs.onSurfaceVariant,
                modifier = Modifier.size(30.dp).clip(CircleShape).clickable { WhatsNew.markSeen(context); visible = false }.padding(5.dp),
            )
        }
        listOf(R.string.whatsnew_1, R.string.whatsnew_2, R.string.whatsnew_3, R.string.whatsnew_4).forEach {
            Row {
                Box(Modifier.padding(top = 7.dp).size(6.dp).clip(CircleShape).background(cs.primary))
                Text(stringResource(it), fontSize = 13.sp, lineHeight = 18.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(start = 10.dp))
            }
        }
    }
}

/** December (and the first week of January): "Your 2026 in music" on Home, opens Ampli Wrapped. */
@Composable
fun WrappedBanner(stats: StatsData, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val cal = remember { Calendar.getInstance() }
    val month = cal.get(Calendar.MONTH)
    val day = cal.get(Calendar.DAY_OF_MONTH)
    val season = month == Calendar.DECEMBER || (month == Calendar.JANUARY && day <= 7)
    if (!season) return
    val year = if (month == Calendar.JANUARY) cal.get(Calendar.YEAR) - 1 else cal.get(Calendar.YEAR)
    val ms = stats.monthMs.filterKeys { it.startsWith("$year-") }.values.sum()
    val hours = (ms / 3_600_000L).toInt()
    if (hours < 1) return
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
            .background(Brush.linearGradient(listOf(cs.primary, cs.primary.copy(alpha = 0.72f))))
            .clickable(onClick = onOpen).padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.wrapped_kicker, year), color = cs.onPrimary.copy(alpha = 0.85f), fontSize = 11.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
            Text(stringResource(R.string.wrapped_title, year), color = cs.onPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Text(
                androidx.compose.ui.res.pluralStringResource(R.plurals.wrapped_hours, hours, hours),
                color = cs.onPrimary.copy(alpha = 0.9f), fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp),
            )
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, tint = cs.onPrimary, modifier = Modifier.size(28.dp))
    }
}

/** Home card that says in full words what the top-bar "Find song" button does. Hidden after first use or close. */
@Composable
fun FindSongCard(onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("home_cards", Context.MODE_PRIVATE) }
    var visible by remember { mutableStateOf(!prefs.getBoolean("find_song_hidden", false)) }
    if (!visible) return
    fun hide() { prefs.edit().putBoolean("find_song_hidden", true).apply(); visible = false }
    val cs = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.primary)
            .clickable { hide(); onOpen() }.padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(cs.onPrimary.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.MusicNote, null, tint = cs.onPrimary, modifier = Modifier.size(26.dp))
        }
        Column(Modifier.weight(1f).padding(start = 12.dp)) {
            Text(stringResource(R.string.find_song_card_title), color = cs.onPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text(stringResource(R.string.find_song_card_sub), color = cs.onPrimary.copy(alpha = 0.9f), fontSize = 13.sp, lineHeight = 17.sp)
        }
        Icon(
            Icons.Outlined.Close, stringResource(R.string.whatsnew_close), tint = cs.onPrimary,
            modifier = Modifier.size(30.dp).clip(CircleShape).clickable { hide() }.padding(5.dp),
        )
    }
}
