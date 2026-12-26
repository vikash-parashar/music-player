package com.vikash.mp3player.ui

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.AppLanguage
import com.vikash.mp3player.R
import com.vikash.mp3player.monetization.ProTrial
import com.vikash.mp3player.ui.theme.Ampli

/**
 * First run, one screen (owner OK'd 2026-12-26; it was four swipe pages before): what Ampli is,
 * that Pro is already free for 14 days, and one button that asks for music access. The language
 * pill opens the same list as Settings, so the whole app switches before the user reads further.
 * The privacy text (Owner hook spec §6) is one tap away under "Privacy".
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WelcomeScreen(onAllow: () -> Unit) {
    val context = LocalContext.current
    var showLanguages by remember { mutableStateOf(false) }
    var showPrivacy by remember { mutableStateOf(false) }
    val trialOn = remember { ProTrial.isActive() }

    val glow = rememberInfiniteTransition(label = "glow")
    val glowScale by glow.animateFloat(
        initialValue = 0.85f, targetValue = 1.15f,
        animationSpec = infiniteRepeatable(tween(3200, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "glowScale",
    )

    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Ampli.Night, Color(0xFF2A0F1C))))
            // Eat touches so nothing behind the overlay reacts.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
    ) {
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .padding(top = 70.dp)
                .size(340.dp)
                .scale(glowScale)
                .background(Brush.radialGradient(listOf(Ampli.Rose.copy(alpha = 0.35f), Color.Transparent)), CircleShape),
        )

        Column(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.End) {
                val current = AppLanguage.current(context)
                val name = AppLanguage.choices.firstOrNull { it.tag == current }?.name
                    ?: stringResource(R.string.settings_language_system)
                OutlinedButton(
                    onClick = { showLanguages = true },
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                    modifier = Modifier.heightIn(min = 44.dp),
                ) {
                    Icon(Icons.Default.Language, null, tint = Color.White, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(name, color = Color.White, fontSize = 15.sp, maxLines = 1)
                    Spacer(Modifier.width(4.dp))
                    Icon(Icons.Default.KeyboardArrowDown, null, tint = Color.White, modifier = Modifier.size(18.dp))
                }
            }

            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Spacer(Modifier.height(12.dp))
                Image(painterResource(R.drawable.ic_logo_mark), contentDescription = null, modifier = Modifier.size(120.dp))
                Spacer(Modifier.height(30.dp))
                Text(
                    stringResource(R.string.welcome_1_title), color = Color.White, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    stringResource(R.string.fo_body), color = Color.White.copy(alpha = 0.78f),
                    textAlign = TextAlign.Center, fontSize = 16.sp, lineHeight = 23.sp,
                )
                if (trialOn) {
                    Spacer(Modifier.height(24.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(18.dp))
                            .background(Ampli.Rose.copy(alpha = 0.16f))
                            .border(1.dp, Ampli.Blush.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.CardGiftcard, null, tint = Ampli.Blush, modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(stringResource(R.string.fo_pro_title), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                            Text(stringResource(R.string.fo_pro_body), color = Color.White.copy(alpha = 0.72f), fontSize = 14.sp)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(R.string.fo_chip_eq, R.string.fo_chip_car, R.string.fo_chip_sleep).forEach {
                        Text(
                            stringResource(it), color = Color.White, fontSize = 14.sp,
                            modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.07f))
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            PressButton(onClick = onAllow, modifier = Modifier.padding(top = 8.dp)) {
                Text(stringResource(R.string.fo_find_music), color = Color.White, fontWeight = FontWeight.SemiBold, fontSize = 17.sp)
            }
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.fo_private), color = Color.White.copy(alpha = 0.62f), fontSize = 13.sp)
                TextButton(onClick = { showPrivacy = true }) {
                    Text(
                        stringResource(R.string.fo_privacy), color = Ampli.Blush, fontSize = 13.sp,
                        textDecoration = TextDecoration.Underline,
                    )
                }
            }
        }
    }

    if (showLanguages) LanguagePickerDialog(onDismiss = { showLanguages = false })
    if (showPrivacy) AlertDialog(
        onDismissRequest = { showPrivacy = false },
        title = { Text(stringResource(R.string.welcome_privacy_title)) },
        text = {
            Column {
                Text(stringResource(R.string.welcome_privacy_body))
                Spacer(Modifier.height(12.dp))
                Text(stringResource(R.string.welcome_privacy_contact), style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = { TextButton(onClick = { showPrivacy = false }) { Text(stringResource(R.string.common_close)) } },
    )
}

@Composable
private fun PressButton(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, spring(dampingRatio = 0.5f), label = "press")
    Box(
        modifier
            .fillMaxWidth()
            .height(56.dp)
            .scale(scale)
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.horizontalGradient(listOf(Ampli.Rose, Ampli.RoseDeep)))
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}
