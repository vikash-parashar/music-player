package com.vikash.mp3player.ui.skin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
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
import com.vikash.mp3player.data.UiSkin

private val Gold = Color(0xFFF5C451)
private val Green = Color(0xFF3BE08A)

/**
 * The buy label for the Cataclysm Plan: "Upgrade for ₹300" for someone who bought Pro (they pay
 * the difference), otherwise the full plan price.
 */
@Composable
fun cataclysmBuyLabel(): String {
    val billing = (LocalContext.current.applicationContext as MusicApp).billing
    val ownsPro by billing.adsRemoved.collectAsState()
    val full by billing.cataclysmPrice.collectAsState()
    val upgrade by billing.upgradePrice.collectAsState()
    return if (ownsPro) stringResource(R.string.cataclysm_upgrade_button, upgrade ?: stringResource(R.string.cataclysm_upgrade_price))
    else stringResource(R.string.cataclysm_get_button, full ?: stringResource(R.string.tier_cataclysm_price))
}

/** Gold-to-green buy button used wherever the plan is offered. */
@Composable
fun CataclysmBuyButton(modifier: Modifier = Modifier, onBuy: () -> Unit) {
    Box(
        modifier.height(50.dp).clip(RoundedCornerShape(16.dp))
            .background(Brush.horizontalGradient(listOf(Gold, Green)))
            .clickable(onClick = onBuy),
        contentAlignment = Alignment.Center,
    ) { Text(cataclysmBuyLabel(), color = Color(0xFF0B0A10), fontWeight = FontWeight.Bold) }
}

/**
 * Settings home card for anyone who does not own the Cataclysm Plan yet. Pro owners have no
 * "Get Pro" button, so without this card they had no way to reach the plan.
 */
@Composable
fun CataclysmCard(onBuy: () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF2A200A), Color(0xFF16141C), Color(0xFF0B2A1D))))
            .border(1.dp, Gold.copy(alpha = 0.45f), shape)
            .padding(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.look_new), color = Gold, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            Text(stringResource(R.string.cataclysm_one_time), color = Color(0xFF9A93A6), style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(4.dp))
        Text(stringResource(R.string.tier_cataclysm_name), color = Color(0xFFF1EEE6), fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(stringResource(R.string.tier_cataclysm_desc), color = Color(0xFFC9C3D2), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CataclysmBuyButton(Modifier.weight(1f), onBuy)
            Box(
                Modifier.width(104.dp).height(50.dp).clip(RoundedCornerShape(16.dp))
                    .background(Color.White.copy(alpha = 0.08f))
                    .clickable { SkinTrial.start(UiSkin.Collision) },
                contentAlignment = Alignment.Center,
            ) { Text(stringResource(R.string.skin_try), color = Color(0xFFF1EEE6), fontWeight = FontWeight.Bold) }
        }
    }
}
