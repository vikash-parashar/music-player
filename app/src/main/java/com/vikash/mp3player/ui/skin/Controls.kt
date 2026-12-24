package com.vikash.mp3player.ui.skin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.ui.unit.sp
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay

/*
 * Controls that change with the look. In Classic they are the normal Material ones, so the free
 * app looks exactly as before. In the Pro looks:
 *  - buttons are tactile push keys: a square base with a domed key that sinks in when pressed;
 *  - switches are the 3D pill with a sliding two-dimple knob;
 *  - cards take the look's surface (soft shadow, glass, thick border...).
 * Files import these under the Material names (e.g. `SkinCard as Card`), so every screen follows.
 */

// ---------- cards ----------

@Composable
fun SkinCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val s = LocalSkin.current
    if (s.isClassic) {
        Card(modifier, content = content)
        return
    }
    // One sheet of paper: held down, the whole card is pushed in, with its buttons.
    val pressed = remember { mutableStateOf(false) }
    CompositionLocalProvider(
        LocalContentColor provides MaterialTheme.colorScheme.onSurface,
        LocalCardPressed provides pressed.value,
        LocalPaper provides paperColor(),
    ) {
        Column(modifier.skinPressSurface(s.shape, pressed), content = content)
    }
}

// ---------- push buttons ----------

/**
 * Studio key: a flat face with a thin, even rim of the darker ledge colour on every side. Pressing
 * shrinks it a touch and the rim fades. (Until 2026-12-24 the ledge sat only under the bottom edge;
 * the owner found that heavy, one-sided lip "uneven".)
 */
private fun Modifier.studioKey(face: Color, ledge: Color, radius: androidx.compose.ui.unit.Dp, down: Float): Modifier =
    graphicsLayer { val k = 1f - 0.04f * down; scaleX = k; scaleY = k }
        .drawBehind {
            val up = 1f - down
            val rim = 1.5.dp.toPx()
            if (up > 0.01f) drawRoundRect(
                ledge.copy(alpha = ledge.alpha * up),
                topLeft = Offset(-rim, -rim),
                size = androidx.compose.ui.geometry.Size(size.width + rim * 2, size.height + rim * 2),
                cornerRadius = CornerRadius(radius.toPx() + rim),
            )
            drawRoundRect(face, cornerRadius = CornerRadius(radius.toPx()))
        }

private val pill = RoundedCornerShape(percent = 50)

@Composable
private fun TactileButton(
    onClick: () -> Unit,
    modifier: Modifier,
    enabled: Boolean,
    accent: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    val s = LocalSkin.current
    val haptic = rememberSkinHaptic()
    val source = remember { MutableInteractionSource() }
    val selfPressed by source.collectIsPressedAsState()
    val pairHaptics = SkinPressHaptics(selfPressed)
    // Sinks when pressed itself, and together with the card around it.
    val pressed = selfPressed || LocalCardPressed.current
    val down by animateFloatAsState(if (pressed) 1f else 0f, tween(260, easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)), label = "key")
    // Rises out of the paper like the Now Playing keys; round-ended pill (owner picked circles).
    val shape = if (s.corner < 8.dp) RoundedCornerShape(6.dp) else pill
    // A disabled accent key turns neutral with muted text, instead of a see-through accent with
    // dark text on it that nobody could read (owner, 2026-12-24: "Send" on Report a bug).
    val lit = accent && enabled
    val ink = when {
        lit -> s.onTactileAccent
        enabled -> s.tactileInk
        else -> s.tactileInk.copy(alpha = 0.55f)
    }
    Box(
        modifier
            .defaultMinSize(minHeight = 46.dp)
            .alpha(if (enabled || s.flat) 1f else 0.45f)
            .then(
                if (s.flat) Modifier.studioKey(
                    face = if (lit) s.tactileAccent else s.tactile,
                    ledge = if (lit) lerp(s.tactileAccent, Color.Black, 0.28f) else s.edge,
                    radius = if (s.corner < 12.dp) 6.dp else 14.dp,
                    down = down,
                )
                // Owner, 2026-12-19: no wide colour glow round accent buttons; a thin rose line instead.
                else Modifier.emboss(shape, keyFace(accent), down, glow = Color.Transparent, depth = 5.dp)
                    .then(if (accent) Modifier.border(1.5.dp, s.tactileAccent.copy(alpha = 0.55f), shape) else Modifier)
            )
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) { if (!pairHaptics) haptic(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        CompositionLocalProvider(
            LocalContentColor provides ink,
            LocalTextStyle provides MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
        ) {
            Row(
                Modifier.padding(horizontal = 20.dp, vertical = 12.dp).scale(1f - 0.03f * down),
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }
    }
}

/** Filled button: tactile accent key in the Pro looks. Custom colours (e.g. red Delete) stay Material. */
@Composable
fun SkinButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    colors: ButtonColors? = null,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalSkin.current.isClassic || colors != null) {
        androidx.compose.material3.Button(onClick, modifier, enabled, colors = colors ?: ButtonDefaults.buttonColors(), content = content)
    } else TactileButton(onClick, modifier, enabled, accent = true, content = content)
}

@Composable
fun SkinOutlinedButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalSkin.current.isClassic) OutlinedButton(onClick, modifier, enabled, content = content)
    else TactileButton(onClick, modifier, enabled, accent = false, content = content)
}

@Composable
fun SkinTonalButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable RowScope.() -> Unit,
) {
    if (LocalSkin.current.isClassic) FilledTonalButton(onClick, modifier, enabled, content = content)
    else TactileButton(onClick, modifier, enabled, accent = false, content = content)
}

/** Square push key with a round dome, for the player's transport buttons. */
@Composable
fun TactileIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    size: Dp = 54.dp,
    accent: Boolean = false,
    tint: Color? = null,
    /** 0..1: a soft accent light around the key (Neumorphic play key while music plays). */
    glow: Float = 0f,
) {
    val s = LocalSkin.current
    val haptic = rememberSkinHaptic()
    val source = remember { MutableInteractionSource() }
    val selfPressed by source.collectIsPressedAsState()
    val pairHaptics = SkinPressHaptics(selfPressed)
    val pressed = selfPressed || LocalCardPressed.current
    val down by animateFloatAsState(if (pressed) 1f else 0f, tween(260, easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)), label = "key")
    // A key moulded out of the paper, same as the Now Playing keys.
    val shape = if (s.corner < 8.dp) RoundedCornerShape(6.dp) else CircleShape
    // The glow is the key's own colour: primary could differ (blue accents round a yellow key).
    val accentColor = s.tactileAccent
    Box(
        Modifier
            .size(size)
            .dropShadow(shape, accentColor.copy(alpha = 0.40f * glow * (1f - down)), blur = 18.dp, spread = 2.dp)
            .then(
                // Studio: flat keys. Play is a filled accent square (day) or squircle (night); the
                // others are a quiet tile.
                if (s.flat) Modifier.scale(1f - 0.03f * down).studioKey(
                    face = if (accent) s.tactileAccent else s.tactile,
                    ledge = if (accent) lerp(s.tactileAccent, Color.Black, 0.28f) else s.edge,
                    radius = if (s.corner < 12.dp) 8.dp else size * 0.32f,
                    down = down,
                )
                else Modifier.emboss(shape, keyFace(accent), down, glow = if (accent) s.tactileAccent.copy(alpha = 0.35f) else Color.Transparent)
            )
            .clickable(source, indication = null, role = Role.Button) { if (!pairHaptics) haptic(); onClick() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon, contentDescription,
            Modifier.size(size * if (accent) 0.42f else 0.38f).scale(1f - 0.06f * down),
            tint = tint ?: if (accent) s.onTactileAccent else s.tactileInk,
        )
    }
}

// ---------- 3D switch ----------

private val snap = CubicBezierEasing(1f, 0f, 1f, 1f)

@Composable
fun SkinSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    // Owner, 2026-12-20: one tap ON | OFF pill everywhere (no drag knob).
    // A little room on its left, so a long description beside it never runs into the pill.
    PillSwitch(checked, onCheckedChange, modifier.padding(start = 12.dp), enabled)
}

/** Segmented ON | OFF pill: tap anywhere to flip. Accent ON, grey OFF, both words always visible. */
@Composable
fun PillSwitch(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val haptic = rememberSkinHaptic()
    val cs = MaterialTheme.colorScheme
    val track = cs.onSurface.copy(alpha = 0.07f)
    val onBg by animateColorAsState(if (checked) cs.primary else Color.Transparent, tween(180), label = "on")
    val offBg by animateColorAsState(if (!checked) cs.onSurfaceVariant.copy(alpha = 0.85f) else Color.Transparent, tween(180), label = "off")
    val toggle = if (onCheckedChange != null) Modifier.toggleable(
        value = checked, enabled = enabled, role = Role.Switch,
        interactionSource = remember { MutableInteractionSource() }, indication = null,
    ) { haptic(); onCheckedChange(it) } else Modifier
    Row(
        modifier
            .then(toggle)
            .graphicsLayerAlpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(50))
            .background(track)
            .padding(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillHalf("OFF", offBg, if (!checked) cs.surface else cs.onSurfaceVariant.copy(alpha = 0.6f))
        PillHalf("ON", onBg, if (checked) cs.onPrimary else cs.onSurfaceVariant.copy(alpha = 0.6f))
    }
}

@Composable
private fun PillHalf(text: String, bg: Color, fg: Color) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(bg).padding(horizontal = 10.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = fg, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun Modifier.graphicsLayerAlpha(a: Float): Modifier = this.then(Modifier.alpha(a))

/**
 * The pill switch: a sunk-in track with a lit (accent) half and a grey half, and a two-dimple knob
 * that snaps across and covers one of them. The covered half falls into shadow.
 */
@Composable
fun Switch3D(checked: Boolean, onCheckedChange: ((Boolean) -> Unit)?, modifier: Modifier = Modifier, enabled: Boolean = true) {
    val s = LocalSkin.current
    val haptic = rememberSkinHaptic()
    val w = 60.dp
    val h = 24.dp
    val knobX by animateDpAsState(if (checked) w * 0.40f else w * 0.05f, tween(600, easing = snap), label = "knob")
    val litShade by animateFloatAsState(if (checked) 0f else 1f, tween(600, easing = snap), label = "lit")
    val greyShade by animateFloatAsState(if (checked) 1f else 0f, tween(600, easing = snap), label = "grey")
    // Owner, 2026-11-02: green when on, red when off.
    val lit = Brush.verticalGradient(
        0.10f to Color.hsl(150f, 0.70f, 0.75f),
        0.30f to Color.hsl(148f, 0.70f, 0.52f),
        0.60f to Color.hsl(146f, 0.70f, 0.40f),
        0.75f to Color.hsl(146f, 0.70f, 0.47f),
        1f to Color.hsl(146f, 0.70f, 0.40f),
    )
    val grey = Brush.verticalGradient(
        0f to Color.hsl(352f, 0.85f, 0.85f), 0.6f to Color.hsl(352f, 0.70f, 0.58f),
        0.7f to Color.hsl(352f, 0.70f, 0.63f), 1f to Color.hsl(352f, 0.70f, 0.58f),
    )
    val dark15 = Color.hsl(220f, 0.2f, 0.15f)
    val dark45 = Color.hsl(220f, 0.2f, 0.45f)
    val leftShape = RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50)
    val rightShape = RoundedCornerShape(topEndPercent = 50, bottomEndPercent = 50)
    val toggle = if (onCheckedChange != null) Modifier.toggleable(
        value = checked, enabled = enabled, role = Role.Switch,
        interactionSource = remember { MutableInteractionSource() }, indication = null,
    ) { haptic(); onCheckedChange(it) } else Modifier
    Box(
        modifier
            .size(w, h)
            .alpha(if (enabled) 1f else 0.5f)
            .background(s.tactile, pill)
            .innerShadow(pill, Color.Black.copy(alpha = 0.18f), blur = 5.dp, spread = 1.dp)
            .then(toggle),
    ) {
        Box(
            Modifier.offset(x = w * 0.10f, y = h * 0.20f).size(w * 0.40f, h * 0.60f)
                .background(lit, leftShape)
                .innerShadow(leftShape, dark15.copy(alpha = 0.6f), blur = 2.dp)
                .innerShadow(leftShape, dark15.copy(alpha = litShade), 7.dp, 7.dp, 4.dp)
                .innerShadow(leftShape, dark45.copy(alpha = litShade), 7.dp, 7.dp, 6.dp),
        )
        Box(
            Modifier.offset(x = w * 0.50f, y = h * 0.20f).size(w * 0.40f, h * 0.60f)
                .background(grey, rightShape)
                .innerShadow(rightShape, dark15.copy(alpha = 0.6f), blur = 2.dp)
                .innerShadow(rightShape, dark15.copy(alpha = greyShade), 7.dp, 7.dp, 4.dp)
                .innerShadow(rightShape, dark45.copy(alpha = greyShade), 7.dp, 7.dp, 6.dp),
        )
        val knobShadow = Color.hsl(220f, 0.18f, 0.5f)
        Box(
            Modifier.offset(x = knobX, y = h * 0.10f).size(w * 0.55f, h * 0.80f)
                .dropShadow(pill, knobShadow.copy(alpha = 0.8f), 1.dp, 1.dp, 1.dp)
                .dropShadow(pill, knobShadow.copy(alpha = 0.4f), 3.dp, 6.dp, 4.dp)
                .dropShadow(pill, knobShadow.copy(alpha = 0.5f), 6.dp, 9.dp, 10.dp)
                .background(Brush.linearGradient(0.4f to Color.hsl(220f, 0.2f, 0.95f), 0.7f to Color.hsl(220f, 0.2f, 0.65f)), pill),
        ) {
            val dimple = Modifier.size(w * 0.55f * 0.41f, h * 0.80f * 0.8f)
            Box(
                dimple.offset(x = w * 0.55f * 0.05f, y = h * 0.08f).clip(CircleShape)
                    .background(Brush.linearGradient(0.2f to Color.hsl(220f, 0.2f, 0.85f), 0.8f to Color.hsl(220f, 0.2f, 0.95f)))
                    .innerShadow(CircleShape, Color.hsl(220f, 0.2f, 0.85f), 1.dp, 1.dp, 2.dp),
            )
            Box(
                dimple.offset(x = w * 0.55f * 0.54f, y = h * 0.08f).clip(CircleShape)
                    .background(Brush.linearGradient(0.2f to Color.hsl(220f, 0.2f, 0.75f), 0.8f to Color.hsl(220f, 0.2f, 0.95f)))
                    .innerShadow(CircleShape, Color.hsl(220f, 0.2f, 0.70f), 1.dp, 1.dp, 3.dp),
            )
        }
    }
}

// ---------- + button that stretches into a label ----------

/**
 * Round accent button with a +. Phones have no hover, so the first tap stretches it to show the
 * label and the second tap does the action. It folds back by itself after a few seconds.
 */
@Composable
fun ExpandFab(label: String, icon: ImageVector, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val s = LocalSkin.current
    val haptic = rememberSkinHaptic()
    var open by remember { mutableStateOf(false) }
    LaunchedEffect(open) { if (open) { delay(3500); open = false } }
    val corner by animateDpAsState(if (open) 40.dp else 23.dp, tween(300), label = "corner")
    val shape = RoundedCornerShape(corner)
    Row(
        modifier
            .height(46.dp)
            .defaultMinSize(minWidth = 46.dp)
            .dropShadow(shape, Color.Black.copy(alpha = 0.2f), 2.dp, 2.dp, 10.dp)
            .clip(shape)
            .background(s.tactileAccent)
            .clickable(role = Role.Button) {
                haptic()
                if (open) { open = false; onClick() } else open = true
            }
            .animateContentSize(tween(300))
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, label, Modifier.size(18.dp), tint = s.onTactileAccent)
        AnimatedVisibility(open, enter = fadeIn(tween(300)) + expandHorizontally(tween(300)), exit = fadeOut(tween(200)) + shrinkHorizontally(tween(300))) {
            Row {
                Spacer(Modifier.width(10.dp))
                Text(label, color = s.onTactileAccent, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold))
                Spacer(Modifier.width(4.dp))
            }
        }
    }
}

/** Square-socket play/pause key for the Pro looks (the accent dome glows while playing). */
@Composable
fun TactilePlayButton(isPlaying: Boolean, size: Dp, playIcon: ImageVector, pauseIcon: ImageVector, description: String, onClick: () -> Unit) {
    val s = LocalSkin.current
    // Neumorphic: a rose light breathes around the key while music plays.
    val glow = if (s.style == SurfaceStyle.Raised && isPlaying && !com.vikash.mp3player.ui.LocalLiteMode.current) {
        androidx.compose.animation.core.rememberInfiniteTransition(label = "led").animateFloat(
            0.45f, 1f,
            androidx.compose.animation.core.infiniteRepeatable(tween(1200), androidx.compose.animation.core.RepeatMode.Reverse),
            label = "ledGlow",
        ).value
    } else 0f
    TactileIconButton(if (isPlaying) pauseIcon else playIcon, description, onClick, size = size, accent = true, glow = glow)
}
