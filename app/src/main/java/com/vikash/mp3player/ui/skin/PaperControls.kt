package com.vikash.mp3player.ui.skin

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/*
 * Now Playing transport as one sheet of paper (owner's ask, 2026-11-02; circle keys in a soft grey ring): shuffle, previous,
 * play/pause, next and repeat are not five separate buttons but bumps pressed up out of a single
 * card, the same colour as the card, lit from the top left. Pressing a key pushes it back into
 * the sheet.
 */

/** The colour of the sheet the current content sits on, so keys inside match it. */
val LocalPaper = compositionLocalOf { Color.Unspecified }
private val ease = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

@Composable
internal fun paperColor(): Color {
    val s = LocalSkin.current
    val surface = MaterialTheme.colorScheme.surface
    return when {
        s.look == TactileLook.Frost || s.look == TactileLook.Bubble -> s.card.compositeOver(MaterialTheme.colorScheme.background)
        s.look != TactileLook.Paper -> s.card
        s.skin == com.vikash.mp3player.data.UiSkin.Paper -> s.card
        s.style == SurfaceStyle.Raised -> s.card
        s.dark -> lerp(surface, Color.White, 0.07f)
        else -> lerp(surface, s.tactile, 0.3f)
    }
}

internal fun paperLight(paper: Color, dark: Boolean) = lerp(paper, Color.White, if (dark) 0.10f else 0.9f)
// Darker than at first (owner, 2026-11-02) so each key stands apart from its neighbours.
internal fun paperShade(paper: Color, dark: Boolean) = lerp(paper, Color.Black, if (dark) 0.65f else 0.3f)

/**
 * Raises a shape out of the paper: light on the top-left rim, shade under the bottom-right. [down]
 * 0..1 pushes it back in (the shading flips inside). Put it before clickable; it draws the face.
 */
@Composable
internal fun Modifier.emboss(shape: Shape, face: Brush, down: Float, glow: Color = Color.Transparent, depth: Dp = 7.dp, green: Float = down): Modifier {
    val s = LocalSkin.current
    val paper = LocalPaper.current.takeOrElse { paperColor() }
    val up = 1f - down
    // A soft grey ring between the key and the card, so the key reads as rising out of it.
    // Ring around the key (owner, 2026-11-02): red while the key is up, green while it is pressed
    // or while a toggle is on. A small contact shadow sits right under the key.
    // No hard outer line (owner): the ring melts into the card like a soft embedded glow.
    // Each look tints the ring its own way: an LED glow at night, a coloured bezel on metal,
    // a frosted halo on glass, soft clay, or a print-like ring on the retro keys.
    val (red, green0) = ringColors(s.look)
    // The accent key (play/pause) wears a ring of its own colour; red/green round an orange or
    // yellow key clashed (owner, 2026-12-24 screenshots).
    val ringFill = if (glow.alpha > 0f) glow.copy(alpha = 0.6f) else lerp(red, green0, green)
    val glowRing = s.look == TactileLook.Led
    val keysEdge = s.look == TactileLook.Keys
    // Press motion per look: jelly squish, bubble squash, arcade drop, sticker slide onto its shadow.
    return this
        .graphicsLayer {
            when (s.look) {
                TactileLook.Jelly -> { scaleX = 1f - 0.08f * down; scaleY = 1f - 0.14f * down }
                TactileLook.Bubble -> { scaleX = 1f + 0.08f * down; scaleY = 1f - 0.12f * down }
                TactileLook.Arcade -> translationY = 6.dp.toPx() * down
                TactileLook.Sticker -> { translationX = 4.dp.toPx() * down; translationY = 4.dp.toPx() * down }
                else -> Unit
            }
        }
        .dropShadow(shape, ringFill.copy(alpha = if (glowRing) 0.85f else ringFill.alpha), blur = if (glowRing) 12.dp else 7.dp, spread = if (glowRing) 4.dp else 6.dp)
        .dropShadow(shape, ringFill, spread = if (glowRing) 3.dp else 5.dp)
        .then(if (s.look == TactileLook.Metal) Modifier.dropShadow(shape, Color(0xFF8A8F98), spread = 1.5.dp) else Modifier)
        .then(if (s.look == TactileLook.Sticker) Modifier.dropShadow(shape, s.edge.copy(alpha = up), 4.dp * up, 4.dp * up).dropShadow(shape, s.edge, spread = 2.5.dp) else Modifier)
        .then(if (s.look == TactileLook.Arcade) Modifier.dropShadow(shape, lerp(if (glow.alpha > 0f) s.tactileAccent else s.tactile, Color.Black, 0.5f), offsetY = 6.dp * up + 1.dp) else Modifier)
        .then(if (keysEdge) Modifier.dropShadow(shape, paperShade(paper, s.dark).copy(alpha = up), offsetY = 4.dp * up) else Modifier)
        .dropShadow(shape, Color.Black.copy(alpha = (if (s.dark) 0.5f else 0.3f) * up), offsetY = 2.dp, blur = 3.dp)
        // Lift shadow sits evenly all round the key (owner, 2026-12-24: the old light-top-left /
        // shade-bottom-right pair looked crooked, "should be soft on every side").
        .dropShadow(shape, paperShade(paper, s.dark).copy(alpha = up), blur = depth * 2, spread = 1.dp)
        .dropShadow(shape, glow.copy(alpha = glow.alpha * up), offsetY = depth - 1.dp, blur = depth * 2.2f)
        .background(face, shape)
        .then(if (s.look == TactileLook.Jelly) Modifier.innerShadow(shape, Color.White.copy(alpha = 0.55f * up), offsetY = 3.dp, blur = 4.dp) else Modifier)
        // Pressed in: an even inner shade on every side, not pushed to one corner.
        .innerShadow(shape, paperShade(paper, s.dark).copy(alpha = 0.9f * down), blur = 8.dp, spread = 1.dp)
}

/** Ring colours per look: red while a key is up, green while pressed or on. */
private fun ringColors(look: TactileLook): Pair<Color, Color> = when (look) {
    TactileLook.Paper -> Color(0xFFF5B1BC) to Color(0xFFA6E3BE)
    TactileLook.Clay -> Color(0xFFFFB0A6) to Color(0xFFB2E8C4)
    TactileLook.Led -> Color(0xFFFF3B5C) to Color(0xFF2EE68A)
    TactileLook.Metal -> Color(0xFFFF6B6B) to Color(0xFF3DDC84)
    TactileLook.Frost -> Color(0xB3FF8FA3) to Color(0xB37BE3AE)
    TactileLook.Keys -> Color(0xFFF49C8C) to Color(0xFF9FD8A8)
    TactileLook.Jelly -> Color(0xFFF5B1BC) to Color(0xFFA6E3BE)
    TactileLook.Sticker -> Color(0xFFFFB4BE) to Color(0xFFA6E3BE)
    TactileLook.Bubble -> Color(0xAAF5B1BC) to Color(0xCCA6E3BE)
    TactileLook.Arcade -> Color(0x99FF3B5C) to Color(0xCC2EE68A)
}

/** Face of a paper-coloured key, or of the purple accent key. */
@Composable
internal fun keyFace(accent: Boolean): Brush {
    val s = LocalSkin.current
    val paper = LocalPaper.current.takeOrElse { paperColor() }
    return if (accent) when (s.look) {
        // Top-to-bottom shade, never a radial spot: a radial fill on a wide pill drew a bright
        // white dot in the middle of every button (owner, 2026-11-27).
        TactileLook.Jelly, TactileLook.Arcade, TactileLook.Bubble ->
            Brush.verticalGradient(listOf(lerp(s.tactileAccent, Color.White, 0.22f), s.tactileAccent, lerp(s.tactileAccent, Color.Black, 0.18f)))
        TactileLook.Sticker -> Brush.linearGradient(listOf(Color(0xFFFDE047), Color(0xFFFDE047)))
        else -> Brush.linearGradient(listOf(lerp(s.tactileAccent, Color.White, 0.22f), lerp(s.tactileAccent, Color.Black, 0.12f)))
    }
    else when (s.look) {
        // Brushed chrome knob.
        TactileLook.Metal -> if (s.dark) Brush.verticalGradient(listOf(Color(0xFF6B6F78), Color(0xFF34373D)))
            else Brush.verticalGradient(listOf(Color(0xFFF4F5F7), Color(0xFFC9CDD3)))
        TactileLook.Frost -> Brush.linearGradient(listOf(Color.White.copy(alpha = if (s.dark) 0.30f else 0.85f), Color.White.copy(alpha = if (s.dark) 0.12f else 0.45f)))
        TactileLook.Led -> Brush.linearGradient(listOf(lerp(paper, Color.White, 0.08f), lerp(paper, Color.Black, 0.25f)))
        // Candy: a light top fading into the key colour (no centre gloss spot).
        TactileLook.Jelly -> Brush.verticalGradient(listOf(lerp(s.tactile, Color.White, 0.45f), s.tactile, lerp(s.tactile, Color.Black, 0.10f)))
        TactileLook.Sticker -> Brush.linearGradient(listOf(s.tactile, s.tactile))
        // Rainbow film on a clear bubble.
        TactileLook.Bubble -> Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.15f), Color(0x55F0ABFC), Color(0x887DD3FC), Color(0x66FDE68A)))
        TactileLook.Arcade -> Brush.verticalGradient(listOf(lerp(s.tactile, Color.White, 0.18f), s.tactile))
        else -> Brush.linearGradient(listOf(lerp(paper, Color.White, if (s.dark) 0.05f else 0.5f), lerp(paper, Color.Black, if (s.dark) 0.08f else 0.04f)))
    }
}

/** The single sheet the keys rise out of. */
@Composable
fun PaperPanel(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val s = LocalSkin.current
    val paper = paperColor()
    val shape = RoundedCornerShape(30.dp)
    CompositionLocalProvider(LocalPaper provides paper) {
        Row(
            modifier
                .fillMaxWidth()
                .then(
                    if (s.flat) Modifier.background(s.card, shape).border(1.dp, s.edge, shape)
                    else Modifier
                        .dropShadow(shape, Color.Black.copy(alpha = if (s.dark) 0.45f else 0.14f), offsetY = 8.dp, blur = 20.dp)
                        .background(paper, shape)
                        .innerShadow(shape, paperLight(paper, s.dark), offsetY = 1.5.dp, blur = 1.dp)
                )
                .padding(horizontal = 10.dp, vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

/**
 * A key moulded out of the paper. [accent] makes it the purple play key; [active] lights the icon
 * and a small dot (shuffle / repeat on).
 */
@Composable
fun PaperKey(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    size: Dp,
    round: Boolean = true,
    accent: Boolean = false,
    active: Boolean = false,
    role: Role = Role.Button,
) {
    val s = LocalSkin.current
    val haptic = rememberSkinHaptic()
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val pairHaptics = SkinPressHaptics(pressed)
    val down by animateFloatAsState(if (pressed) 1f else 0f, tween(260, easing = ease), label = "paperKey")
    val on by animateFloatAsState(if (active) 1f else 0f, tween(260, easing = ease), label = "paperKeyOn")
    val shape: Shape = if (round) CircleShape else RoundedCornerShape(size / 3.2f)
    val ink = when {
        accent -> s.onTactileAccent
        active -> MaterialTheme.colorScheme.primary
        else -> s.tactileInk
    }
    Box(
        Modifier
            .size(size)
            .then(
                if (s.flat) Modifier.scale(1f - 0.05f * down).background(
                    if (accent) s.tactileAccent else Color.Transparent,
                    if (round && s.corner < 12.dp) RoundedCornerShape(8.dp) else if (round) RoundedCornerShape(size * 0.32f) else shape,
                )
                else Modifier.emboss(shape, keyFace(accent), down, glow = if (accent) s.tactileAccent.copy(alpha = 0.35f) else Color.Transparent, green = maxOf(down, on))
            )
            .clickable(source, indication = null, role = role) { if (!pairHaptics) haptic(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription, Modifier.size(size * if (accent) 0.42f else 0.4f).scale(1f - 0.06f * down), tint = ink)
        if (active && !accent) Box(
            Modifier.align(Alignment.BottomCenter).offset(y = (-5).dp).size(4.dp)
                .background(MaterialTheme.colorScheme.primary, CircleShape),
        )
    }
}
