package com.vikash.mp3player.dj

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R

/** Home and Settings > Playback: opens DJ Mode. The DJ screen itself shows the Pro lock. */
@Composable
fun DjModeCard(isPro: Boolean, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .background(Brush.horizontalGradient(listOf(Color(0xFF1C1222), Color(0xFF0F0D12))))
            .clickable { DjActivity.open(context) }
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy((-10).dp)) {
            listOf(Dj.A, Dj.B).forEach { k ->
                Canvas(Modifier.size(38.dp)) {
                    val r = size.minDimension / 2
                    drawCircle(Color(0xFF16121A), r)
                    drawCircle(k, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
                    drawCircle(Color(0xFF2A2430), r * 0.7f, style = Stroke(1.dp.toPx()))
                    drawCircle(k, r * 0.3f)
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.dj_card_title), color = Dj.Ink, fontWeight = FontWeight.Bold, fontSize = 16.sp)
            Text(stringResource(R.string.dj_card_sub), color = Dj.Mut, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (!isPro) Text(
            "PRO", color = Color(0xFF1A140C), fontWeight = FontWeight.ExtraBold, fontSize = 10.sp,
            modifier = Modifier.background(Dj.Gold, RoundedCornerShape(5.dp)).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}
