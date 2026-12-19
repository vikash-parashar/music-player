package com.vikash.mp3player.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.BuildConfig
import com.vikash.mp3player.R
import com.vikash.mp3player.play.PlayReview
import com.vikash.mp3player.ui.skin.SkinButton
import com.vikash.mp3player.ui.skin.SkinOutlinedButton
import kotlin.random.Random

/** Shown once per phone after Pro is bought (or restored for the first time on this phone). */
object ProThanksState {
    private const val PREFS = "ampli_pro_thanks"
    private const val KEY_SHOWN = "shown"

    fun shouldShow(context: Context): Boolean =
        !context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_SHOWN, false)

    fun markShown(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_SHOWN, true).apply()
    }
}

private tailrec fun Context.activity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.activity()
    else -> null
}

/** Opens an email to Ampli support with the feedback filled in. */
fun sendAmpliFeedback(context: Context, subject: String, body: String) {
    val to = BuildConfig.SUPPORT_EMAIL.ifBlank { "support@ampliapps.in" }
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).apply {
        putExtra(Intent.EXTRA_EMAIL, arrayOf(to))
        putExtra(Intent.EXTRA_SUBJECT, subject)
        putExtra(Intent.EXTRA_TEXT, body + "\n\n—\nAmpli ${BuildConfig.VERSION_NAME}, Android ${android.os.Build.VERSION.RELEASE}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

fun askPlayRating(context: Context) {
    context.activity()?.let { PlayReview.ask(it) {} }
}

/** "Thank you, you're Pro now": what unlocked, a little confetti, then an optional one-tap feedback. */
@Composable
fun ProThanksScreen(supporter: Boolean, onDone: () -> Unit) {
    var step by remember { mutableIntStateOf(0) }
    val cs = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(cs.background).statusBarsPadding().navigationBarsPadding()) {
        if (step == 0) ThanksPage(supporter, onStart = onDone, onFeedback = { step = 1 })
        else FeedbackPage(onDone = onDone)
    }
}

@Composable
private fun ThanksPage(supporter: Boolean, onStart: () -> Unit, onFeedback: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val pop = remember { Animatable(0.6f) }
    val fall = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        pop.animateTo(1f, tween(520))
    }
    LaunchedEffect(Unit) { fall.animateTo(1f, tween(2600)) }
    val pieces = remember { List(26) { Triple(Random.nextFloat(), Random.nextFloat() * 0.5f, Random.nextFloat()) } }
    val accent = cs.primary
    val ink = cs.onSurface
    Column(
        Modifier.fillMaxSize()
            .drawBehind {
                // Confetti drifting down from the top, in the look's own two colours.
                pieces.forEachIndexed { i, (x, y0, r) ->
                    val y = (y0 + fall.value * 0.35f) * size.height
                    val w = 6.dp.toPx() + r * 4.dp.toPx()
                    drawRect(
                        if (i % 3 == 0) ink.copy(alpha = 0.25f * (1f - fall.value * 0.6f)) else accent.copy(alpha = 0.8f * (1f - fall.value * 0.6f)),
                        topLeft = Offset(x * size.width, y), size = Size(w * 0.6f, w * 1.3f),
                    )
                }
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 22.dp, vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))
        Box(Modifier.size(84.dp).scale(pop.value).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Star, null, tint = cs.onPrimary, modifier = Modifier.size(44.dp))
        }
        Text(
            stringResource(if (supporter) R.string.thanks_kicker_supporter else R.string.thanks_kicker),
            color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.6.sp,
            modifier = Modifier.padding(top = 20.dp),
        )
        Text(
            stringResource(R.string.thanks_title), style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 6.dp),
        )
        Text(
            stringResource(R.string.thanks_body), color = cs.onSurfaceVariant, textAlign = TextAlign.Center,
            fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp),
        )
        Column(
            Modifier.padding(top = 20.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface)
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            listOf(R.string.pro_feature_no_ads, R.string.thanks_perk_sound, R.string.thanks_perk_videos, R.string.thanks_perk_looks).forEach {
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Check, null, tint = accent, modifier = Modifier.size(20.dp))
                    Text(stringResource(it), fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(start = 12.dp))
                }
            }
        }
        Spacer(Modifier.height(28.dp))
        SkinButton(onClick = onStart, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.thanks_start)) }
        Spacer(Modifier.height(10.dp))
        SkinOutlinedButton(onClick = onFeedback, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.thanks_feedback)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FeedbackPage(onDone: () -> Unit) {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val reasons = listOf(
        R.string.fb_reason_sound, R.string.fb_reason_noads, R.string.fb_reason_videos,
        R.string.fb_reason_looks, R.string.fb_reason_widgets, R.string.fb_reason_support,
    )
    var picked by remember { mutableStateOf(setOf<Int>()) }
    var stars by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    val reasonText = reasons.filter { it in picked }.map { stringResource(it) }
    val subject = stringResource(R.string.fb_subject)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp, vertical = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(stringResource(R.string.fb_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(stringResource(R.string.fb_why), fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            reasons.forEach { r ->
                val on = r in picked
                Row(
                    Modifier.clip(RoundedCornerShape(50)).then(
                        if (on) Modifier.background(cs.primary) else Modifier.border(1.5.dp, cs.outlineVariant, RoundedCornerShape(50)),
                    ).clickable { picked = if (on) picked - r else picked + r }.padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (on) Icon(Icons.Outlined.Check, null, tint = cs.onPrimary, modifier = Modifier.size(16.dp).padding(end = 2.dp))
                    Text(stringResource(r), color = if (on) cs.onPrimary else cs.onSurface, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Text(stringResource(R.string.fb_how), fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { n ->
                Icon(
                    Icons.Rounded.Star, stringResource(R.string.fb_star_n, n),
                    tint = if (n <= stars) cs.primary else cs.outlineVariant,
                    modifier = Modifier.size(42.dp).clip(CircleShape).clickable { stars = n }.padding(3.dp),
                )
            }
        }
        Box(
            Modifier.fillMaxWidth().heightIn(min = 96.dp).clip(RoundedCornerShape(14.dp)).background(cs.surface)
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(14.dp)).padding(12.dp),
        ) {
            if (text.isEmpty()) Text(stringResource(R.string.fb_next_hint), color = cs.onSurfaceVariant, fontSize = 14.sp)
            BasicTextField(
                text, { text = it }, textStyle = TextStyle(color = cs.onSurface, fontSize = 14.sp),
                cursorBrush = SolidColor(cs.primary), modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(stringResource(R.string.fb_note), color = cs.onSurfaceVariant, fontSize = 12.sp, lineHeight = 16.sp)
        SkinButton(
            enabled = stars > 0 || text.isNotBlank() || picked.isNotEmpty(),
            onClick = {
                val wantsToTalk = text.isNotBlank() || (stars in 1..3)
                if (wantsToTalk) {
                    val body = buildString {
                        if (stars > 0) append("Rating: $stars/5\n")
                        if (reasonText.isNotEmpty()) append("Got Pro for: ${reasonText.joinToString()}\n")
                        if (text.isNotBlank()) append("\n$text\n")
                    }
                    sendAmpliFeedback(context, subject, body)
                }
                if (stars >= 4) askPlayRating(context)
                onDone()
            },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.fb_send)) }
        Text(
            stringResource(R.string.fb_skip), color = cs.onSurfaceVariant, fontSize = 14.sp,
            modifier = Modifier.align(Alignment.CenterHorizontally).clip(RoundedCornerShape(8.dp)).clickable(onClick = onDone).padding(10.dp),
        )
    }
}

/** Settings card for Pro members: suggest the next feature, or rate on Play. */
@Composable
fun HelpShapeAmpliCard() {
    val context = LocalContext.current
    val cs = MaterialTheme.colorScheme
    val subject = stringResource(R.string.fb_subject_idea)
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(cs.surface)
            .border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.MailOutline, null, tint = cs.primary, modifier = Modifier.size(22.dp))
            Text(stringResource(R.string.shape_title), fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 10.dp))
        }
        Text(stringResource(R.string.shape_body), color = cs.onSurfaceVariant, fontSize = 13.sp, lineHeight = 18.sp)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
            SkinButton(onClick = { sendAmpliFeedback(context, subject, "") }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.shape_suggest), maxLines = 1) }
            SkinOutlinedButton(onClick = { askPlayRating(context) }, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.shape_rate), maxLines = 1) }
        }
    }
}
