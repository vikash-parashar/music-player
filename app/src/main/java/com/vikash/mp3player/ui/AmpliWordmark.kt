package com.vikash.mp3player.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vikash.mp3player.R

private val ArchivoBlack = FontFamily(Font(R.font.archivo_black))

/** The five letter colours of the Pro "Colour Tiles" wordmark: rose, amber, emerald, sky, violet. */
private val TileColors = listOf(
    Color(0xFFE11D48), Color(0xFFF59E0B), Color(0xFF10B981), Color(0xFF0EA5E9), Color(0xFF8B5CF6),
)

/** Rose → violet → cyan → rose, so the repeating shimmer has no seam. */
private val ShimmerColors = listOf(Color(0xFFE11D48), Color(0xFF8B5CF6), Color(0xFF06B6D4), Color(0xFFE11D48))

/**
 * Home header name in capitals. Free users get "Live Shimmer" (colours flowing through the
 * letters); Pro users get "Colour Tiles" (each letter on its own coloured pad). Chosen by the
 * owner on 2026-12-29 (options 20 and 21).
 */
@Composable
fun AmpliWordmark(isPro: Boolean, modifier: Modifier = Modifier) {
    val m = modifier.semantics { contentDescription = "AMPLI" }
    if (isPro) ColourTiles(m) else LiveShimmer(m)
}

@Composable
private fun ColourTiles(modifier: Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
        "AMPLI".forEachIndexed { i, c ->
            Box(
                Modifier.size(width = 23.dp, height = 26.dp)
                    .background(TileColors[i], RoundedCornerShape(6.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    c.toString(),
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    style = TextStyle(fontFamily = ArchivoBlack, fontSize = 15.sp, lineHeight = 15.sp),
                )
            }
        }
    }
}

@Composable
private fun LiveShimmer(modifier: Modifier) {
    val span = with(LocalDensity.current) { 110.dp.toPx() }
    // Lite mode (slow phones) keeps the gradient but stops the frame loop.
    val shift = if (LocalLiteMode.current) 0f else {
        val t = rememberInfiniteTransition(label = "wordmark")
        val v by t.animateFloat(0f, span, infiniteRepeatable(tween(4000, easing = LinearEasing), RepeatMode.Restart), label = "shift")
        v
    }
    val brush = Brush.linearGradient(
        ShimmerColors,
        start = Offset(-shift, 0f),
        end = Offset(span - shift, 0f),
        tileMode = TileMode.Repeated,
    )
    Text(
        "AMPLI",
        modifier = modifier,
        style = TextStyle(fontFamily = ArchivoBlack, fontSize = 26.sp, lineHeight = 28.sp, letterSpacing = 0.5.sp, brush = brush),
    )
}
