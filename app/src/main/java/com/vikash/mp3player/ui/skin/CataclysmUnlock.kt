package com.vikash.mp3player.ui.skin

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R
import kotlin.math.hypot

private val Gold = Color(0xFFF5C451)
private val Green = Color(0xFF3BE08A)
private val Ink = Color(0xFFF1EEE6)
private val Muted = Color(0xFFC9C3D2)

private fun span(p: Float, a: Float, b: Float) = ((p - a) / (b - a)).coerceIn(0f, 1f)
private fun ease(x: Float) = x * x * (3 - 2 * x)

/**
 * Plays once right after the Cataclysm Plan is bought (owner, 2026-12-24: "the user should feel the
 * money was well spent"). About 6 seconds, our own story: the screen dims, gold smoke and green
 * smoke rush in and clash, two ringed Earths fly in and collide, a golden flash, and a shockwave
 * rolls out that reveals the app already wearing the Collision look. Then a card lists what changed.
 * Skip is always on screen. With animations off or Battery Saver on it goes straight to the card.
 */
@Composable
fun CataclysmUnlock(onStart: () -> Unit, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val still = remember(ctx) { motionOff(ctx) }
    val clock = remember { Animatable(if (still) 1f else 0f) }
    val earths = rememberMoodEarths()
    LaunchedEffect(Unit) {
        onStart()
        if (!still) clock.animateTo(1f, tween(6_000, easing = LinearEasing))
    }
    BackHandler(onBack = onDone)
    val p = clock.value
    Box(Modifier.fillMaxSize().pointerInput(Unit) {}) {
        Canvas(Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val centre = Offset(w / 2f, h * 0.45f)
            // The dark curtain: fades in, and the shockwave later opens it from the centre.
            val curtain = 0.88f * ease(span(p, 0f, 0.12f))
            val reveal = ease(span(p, 0.40f, 0.56f))
            val radius = hypot(w, h) * reveal
            if (curtain > 0f && reveal < 1f) {
                drawRect(
                    Brush.radialGradient(
                        0f to Color.Transparent,
                        (radius / hypot(w, h)).coerceIn(0f, 0.999f) to Color.Transparent,
                        ((radius / hypot(w, h)) + 0.001f).coerceAtMost(1f) to Color(0xFF07060B).copy(alpha = curtain),
                        center = centre, radius = hypot(w, h),
                    ),
                )
            }
            // Smoke from both sides, clashing in the middle, gone by the impact.
            val smokeIn = ease(span(p, 0.10f, 0.30f))
            val smokeA = (span(p, 0.10f, 0.18f) * (1f - span(p, 0.40f, 0.50f))).coerceIn(0f, 1f)
            if (smokeA > 0f) {
                val sw = (w * 1.3f).toInt()
                val sh = (h * 0.55f).toInt()
                val top = (centre.y - sh / 2f).toInt()
                val fight = w * 0.05f * kotlin.math.sin(p * 40f)
                drawImage(earths.goldSmoke, dstOffset = IntOffset((-sw + w * 0.85f * smokeIn + fight).toInt(), top), dstSize = IntSize(sw, sh), alpha = smokeA)
                drawImage(earths.greenSmoke, dstOffset = IntOffset((w - w * 0.85f * smokeIn + fight).toInt(), top), dstSize = IntSize(sw, sh), alpha = smokeA)
            }
            // Two ringed Earths fly in and meet at the centre.
            val fly = ease(span(p, 0.22f, 0.40f))
            val earthA = span(p, 0.22f, 0.27f) * (1f - span(p, 0.40f, 0.42f))
            if (earthA > 0f) {
                val diam = w * 0.30f
                val l = Offset(-diam + (centre.x - diam * 0.35f + diam) * fly, centre.y)
                val r = Offset(w + diam - (w + diam - centre.x - diam * 0.35f) * fly, centre.y)
                drawOrbitRing(l, diam, Gold, -14f, front = false, alpha = earthA)
                drawOrbitRing(r, diam, Green, 14f, front = false, alpha = earthA)
                drawEarth(earths.gold, p, 3, l, diam, earthA)
                drawEarth(earths.green, p, 2, r, diam, earthA)
                drawOrbitRing(l, diam, Gold, -14f, front = true, alpha = earthA)
                drawOrbitRing(r, diam, Green, 14f, front = true, alpha = earthA)
            }
            // The golden flash at impact.
            val flash = (1f - kotlin.math.abs(p - 0.41f) / 0.07f).coerceIn(0f, 1f)
            if (flash > 0f) {
                drawRect(Brush.radialGradient(listOf(Color(0xFFFFF6D8).copy(alpha = flash), Gold.copy(alpha = 0.6f * flash), Color.Transparent), centre, w * 0.9f))
            }
            // The shockwave ring, gold outside and green inside.
            if (reveal in 0.001f..0.999f) {
                val a = 1f - reveal * 0.6f
                drawCircle(Gold.copy(alpha = 0.35f * a), radius, centre, style = Stroke(26.dp.toPx()))
                drawCircle(Color(0xFFFFE7A3).copy(alpha = a), radius, centre, style = Stroke(4.dp.toPx()))
                drawCircle(Green.copy(alpha = 0.6f * a), (radius - 10.dp.toPx()).coerceAtLeast(0f), centre, style = Stroke(3.dp.toPx()))
            }
            // A soft shade behind the card.
            val shade = 0.78f * ease(span(p, 0.57f, 0.64f))
            if (shade > 0f) drawRect(Color(0xFF0B0A10).copy(alpha = shade))
        }

        val card = ease(span(p, 0.58f, 0.66f))
        if (card > 0f) {
            Column(
                Modifier.align(Alignment.Center).padding(20.dp).fillMaxWidth()
                    .graphicsLayer { alpha = card; translationY = (1f - card) * 30.dp.toPx() }
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color(0xFF2A200A), Color(0xFF16141C), Color(0xFF0B2A1D))))
                    .padding(22.dp),
            ) {
                Text(
                    stringResource(R.string.cataclysm_unlocked), color = Gold, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(R.string.tier_cataclysm_name), color = Ink, fontSize = 30.sp, fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(R.string.cataclysm_changed), color = Muted, fontSize = 14.sp,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                listOf(
                    Triple(R.string.cataclysm_item_screens, R.string.cataclysm_item_screens_desc, Gold),
                    Triple(R.string.cataclysm_item_story, R.string.cataclysm_item_story_desc, Green),
                    Triple(R.string.cataclysm_item_battery, R.string.cataclysm_item_battery_desc, Gold),
                ).forEachIndexed { i, (title, desc, dot) ->
                    val show = ease(span(p, 0.64f + i * 0.03f, 0.70f + i * 0.03f))
                    Row(Modifier.padding(top = 12.dp).alpha(show), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.padding(top = 6.dp).size(8.dp).clip(CircleShape).background(dot))
                        Column {
                            Text(stringResource(title), color = Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                            Text(stringResource(desc), color = Muted, fontSize = 13.sp)
                        }
                    }
                }
                Spacer(Modifier.height(20.dp))
                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(16.dp))
                        .background(Brush.horizontalGradient(listOf(Gold, Green)))
                        .clickable(onClick = onDone),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.cataclysm_enter), color = Color(0xFF0B0A10), fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
        if (p < 0.58f) {
            TextButton(onClick = onDone, modifier = Modifier.align(Alignment.TopEnd).systemBarsPadding().padding(8.dp)) {
                Text(stringResource(R.string.cataclysm_skip), color = Ink)
            }
        }
    }
}
