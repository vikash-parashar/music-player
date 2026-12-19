package com.vikash.mp3player.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.MusicApp
import com.vikash.mp3player.R
import com.vikash.mp3player.playback.AmpliSpace
import com.vikash.mp3player.playback.ProSound

private val Champagne = Color(0xFFC9A96E)
private val Cream = Color(0xFFF3EBDD)
private val Dim = Color(0xFFB0AA9F)

/**
 * Pro Studio (owner, 2026-12-19): what a buyer sees after paying. A dark card with a champagne
 * line that thanks them, shows what they have got (hours listened, no monthly fee, no ads) and
 * their Pro tools with what each is set to now, so the money feels well spent.
 */
@Composable
fun ProStudioCard(supporter: Boolean) {
    val app = LocalContext.current.applicationContext as MusicApp
    val stats by app.playStats.data.collectAsState()
    val hours = stats.songs.values.sumOf { it.listenedMs } / 3_600_000L
    val sound by ProSound.state.collectAsState()
    val space by AmpliSpace.state.collectAsState()
    val shape = RoundedCornerShape(22.dp)
    Column(
        Modifier.fillMaxWidth().padding(16.dp).clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF2B2620), Color(0xFF17161A))))
            .border(1.dp, Champagne.copy(alpha = 0.5f), shape)
            .padding(20.dp),
    ) {
        Text(
            stringResource(if (supporter) R.string.studio_badge_supporter else R.string.studio_badge_pro),
            color = Champagne, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.4.sp,
        )
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.studio_thanks), color = Cream, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.studio_thanks_desc), color = Dim, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
            Stat("$hours h", stringResource(R.string.studio_stat_listened))
            Stat(stringResource(R.string.studio_stat_zero_fee), stringResource(R.string.studio_stat_monthly))
            Stat("0", stringResource(R.string.studio_stat_ads))
        }
        Spacer(Modifier.height(18.dp))
        Text(stringResource(R.string.studio_tools), color = Cream, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tool(stringResource(R.string.boost_title), if (sound.boostActive) sound.boostMode.name else stringResource(R.string.studio_off), sound.boostActive, Modifier.weight(1f))
            Tool(stringResource(R.string.space_title), if (space.active) space.mode.name else stringResource(R.string.studio_off), space.active, Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Tool(stringResource(R.string.prosound_title), if (sound.eqEnabled) stringResource(R.string.studio_on) else stringResource(R.string.studio_off), sound.eqEnabled, Modifier.weight(1f))
            Tool(stringResource(R.string.pstyle_tape), stringResource(R.string.studio_chrome), true, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, color = Cream, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Text(label, color = Dim, fontSize = 12.sp)
    }
}

@Composable
private fun Tool(name: String, value: String, on: Boolean, modifier: Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).background(Color(0xFF1F1F23))
            .border(1.dp, Color(0xFF2E2E33), RoundedCornerShape(16.dp)).padding(14.dp),
    ) {
        Row {
            Text(name, color = Cream, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, modifier = Modifier.weight(1f), maxLines = 1)
            Spacer(Modifier.size(6.dp))
            androidx.compose.foundation.layout.Box(
                Modifier.padding(top = 5.dp).size(8.dp).clip(CircleShape).background(if (on) Color(0xFF4ADE80) else Color(0xFF55555C)),
            )
        }
        Text(value, color = Dim, fontSize = 12.sp, maxLines = 1)
    }
}

/**
 * "Why Pro" price card (owner, 2026-12-20): a year of a music subscription next to Ampli Pro's
 * one-time price. Shown with Indian prices only when the Play price is in rupees; elsewhere a
 * plain "pay once" line, so nobody abroad sees the wrong currency.
 */
@Composable
fun WhyProPriceCard(proPrice: String) {
    val inr = proPrice.contains('₹')
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant).padding(16.dp),
    ) {
        Text(stringResource(R.string.whypro_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(10.dp))
        if (inr) {
            PriceRow(stringResource(R.string.whypro_sub_a), "₹1,668", false)
            PriceRow(stringResource(R.string.whypro_sub_b), "₹1,788", false)
        }
        PriceRow(stringResource(R.string.whypro_ampli), stringResource(R.string.whypro_once, proPrice), true)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.whypro_note),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun PriceRow(name: String, price: String, ours: Boolean) {
    Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Text(name, modifier = Modifier.weight(1f), fontWeight = if (ours) FontWeight.Bold else FontWeight.Normal,
            color = if (ours) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
        Text(price, fontWeight = FontWeight.Bold, color = if (ours) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
