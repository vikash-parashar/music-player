package com.vikash.mp3player.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicOff
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.vikash.mp3player.R
import com.vikash.mp3player.data.StorySeries
import com.vikash.mp3player.ui.theme.Ampli

/** Opens this app's page in Android settings, the only way back once music access was refused for good. */
fun openAppSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + context.packageName))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}

/** True for the first three days after install: Home leads with one big "Shuffle all" button. */
fun isFirstDays(context: Context): Boolean {
    val installed = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }.getOrNull()
        ?: return false
    return System.currentTimeMillis() - installed < 3L * 24 * 60 * 60 * 1000
}

/** Day-one Home card: every song shuffled with one tap. */
@Composable
fun ShuffleAllCard(count: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            .background(Brush.linearGradient(listOf(Ampli.Rose, Color(0xFF9F1239))))
            .clickable(onClick = onClick)
            .padding(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Color.White), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.PlayArrow, null, tint = Ampli.RoseDeep, modifier = Modifier.size(30.dp))
        }
        Spacer(Modifier.width(16.dp))
        Column {
            Text(stringResource(R.string.fo_shuffle_all), color = Color.White, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(pluralStringResource(R.plurals.library_song_count, count, count), color = Color.White.copy(alpha = 0.85f))
        }
    }
}

/**
 * Home when there is nothing local to play: no music access yet, access refused, or a phone with
 * no songs. It used to be one line of text; now it offers what works without songs (Stories,
 * sleep sounds, playlist import) and the way out (Allow / Open settings / how to add songs).
 */
@Composable
fun NoSongsHome(
    hasPermission: Boolean,
    deniedForGood: Boolean,
    stories: List<StorySeries>,
    isPro: Boolean,
    onGetPro: () -> Unit,
    onOpenStories: () -> Unit,
    onRequestPermission: () -> Unit,
    onScanAgain: () -> Unit,
    importStore: com.vikash.mp3player.data.ImportStore?,
    onOpenImport: (com.vikash.mp3player.data.StreamingApp) -> Unit,
) {
    val context = LocalContext.current
    val pad = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp)) {
        if (!hasPermission) item(key = "access") {
            Column(
                pad.fillMaxWidth()
                    .clip(RoundedCornerShape(22.dp))
                    .background(Ampli.Rose.copy(alpha = 0.12f))
                    .border(1.dp, Ampli.Rose.copy(alpha = 0.35f), RoundedCornerShape(22.dp))
                    .padding(18.dp),
            ) {
                Box(Modifier.size(48.dp).clip(CircleShape).background(Ampli.Rose.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
                    Icon(Icons.Default.MusicOff, null, tint = Ampli.Rose)
                }
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.fo_denied_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(if (deniedForGood) R.string.fo_denied_body else R.string.home_need_access),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = { if (deniedForGood) openAppSettings(context) else onRequestPermission() },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                ) { Text(stringResource(if (deniedForGood) R.string.fo_open_settings else R.string.home_allow)) }
                if (deniedForGood) {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.fo_denied_back), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else item(key = "title") {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp)) {
                Text(stringResource(R.string.fo_no_songs_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.fo_no_songs_sub), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        if (stories.isNotEmpty()) item(key = "stories") {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(
                    stringResource(R.string.home_stories_title), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(stories, key = { "story-" + it.id }) { s ->
                        StoryCover(s, Modifier.width(130.dp).height(172.dp), onClick = onOpenStories)
                    }
                }
            }
        }

        item(key = "sleep") { Box(pad) { SleepSoundsCard(unlocked = isPro, onGetPro = onGetPro) } }

        if (hasPermission) item(key = "add") {
            Card(pad.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Text(stringResource(R.string.fo_add_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    listOf(R.string.fo_add_1, R.string.fo_add_2, R.string.fo_add_3).forEachIndexed { i, res ->
                        Row(Modifier.padding(vertical = 4.dp), verticalAlignment = Alignment.Top) {
                            Box(Modifier.size(22.dp).clip(CircleShape).background(Ampli.Rose), contentAlignment = Alignment.Center) {
                                Text("${i + 1}", color = Color.White, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.width(10.dp))
                            Text(stringResource(res), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = onScanAgain, modifier = Modifier.fillMaxWidth().height(48.dp)) {
                        Text(stringResource(R.string.fo_scan_again))
                    }
                }
            }
        }

        if (importStore != null) item(key = "import") { ImportHomeCard(importStore, onOpenImport, pad) }
    }
}
