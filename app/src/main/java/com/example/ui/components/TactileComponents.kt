package com.example.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Computes a warm, realistic darker bevel lip color from any face color.
 */
fun bevelShadowOf(faceColor: Color, factor: Float = 0.32f): Color =
    lerp(faceColor, Color(0xFF1A1008), factor)

/**
 * Tactile 3D push-button with a physical beveled bottom lip, subtle top specular sheen,
 * spring depression animation, and haptic feedback.
 */
@Composable
fun TactileButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    contentColor: Color = MaterialTheme.colorScheme.onPrimary,
    shadowColor: Color = bevelShadowOf(containerColor, 0.38f),
    shape: Shape = RoundedCornerShape(18.dp),
    depth: Dp = 5.dp,
    contentPaddingHorizontal: Dp = 20.dp,
    contentPaddingVertical: Dp = 12.dp,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val effectiveContainer = if (enabled) containerColor else containerColor.copy(alpha = 0.45f)
    val effectiveShadow = if (enabled) shadowColor else shadowColor.copy(alpha = 0.35f)
    val topHighlight = lerp(effectiveContainer, Color.White, if (enabled) 0.16f else 0.04f)

    val faceOffsetY by animateDpAsState(
        targetValue = when {
            !enabled -> depth - 2.dp
            isPressed -> depth - 1.dp
            else -> 0.dp
        },
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessHigh,
        ),
        label = "tactile_button_offset",
    )

    Box(
        modifier = modifier
            .padding(bottom = depth)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        // Raised 3D bottom lip / base
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = depth)
                .clip(shape)
                .background(effectiveShadow)
        )

        // Tactile movable button cap
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .offset(y = faceOffsetY)
                .clip(shape)
                .background(
                    Brush.verticalGradient(
                        0.0f to topHighlight,
                        1.0f to effectiveContainer,
                    )
                )
                .border(
                    BorderStroke(1.dp, Color.White.copy(alpha = if (enabled) 0.28f else 0.08f)),
                    shape = shape,
                )
                .padding(horizontal = contentPaddingHorizontal, vertical = contentPaddingVertical),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                    content = content,
                )
            }
        }
    }
}

/**
 * Tactile 3D raised pill button/chip for moods, forms, and quick actions.
 */
@Composable
fun TactileChip(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selectedColor: Color = MaterialTheme.colorScheme.primaryContainer,
    selectedContentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    unselectedColor: Color = MaterialTheme.colorScheme.surface,
    unselectedContentColor: Color = MaterialTheme.colorScheme.onSurface,
    accentLipColor: Color = MaterialTheme.colorScheme.primary,
    content: @Composable RowScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val shape = RoundedCornerShape(14.dp)
    val depth = 3.dp

    val faceColor by animateColorAsState(
        targetValue = if (selected) selectedColor else unselectedColor,
        label = "chip_face",
    )
    val lipColor by animateColorAsState(
        targetValue = if (selected) bevelShadowOf(accentLipColor, 0.22f)
        else MaterialTheme.colorScheme.outlineVariant,
        label = "chip_lip",
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) accentLipColor.copy(alpha = 0.65f)
        else MaterialTheme.colorScheme.outlineVariant,
        label = "chip_border",
    )
    val offsetY by animateDpAsState(
        targetValue = if (isPressed) 2.5.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "chip_offset",
    )

    Box(
        modifier = modifier
            .padding(bottom = depth)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Tab,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = depth)
                .clip(shape)
                .background(lipColor)
        )
        Row(
            modifier = Modifier
                .heightIn(min = 44.dp)
                .offset(y = offsetY)
                .clip(shape)
                .background(faceColor)
                .border(1.dp, borderColor, shape)
                .padding(horizontal = 14.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            CompositionLocalProvider(
                LocalContentColor provides if (selected) selectedContentColor else unselectedContentColor
            ) {
                content()
            }
        }
    }
}

/**
 * Tactile circular raised icon button preserving a 48.dp minimum touch target.
 */
@Composable
fun TactileIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
    shadowColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current
    val depth = 3.dp

    val offsetY by animateDpAsState(
        targetValue = if (isPressed) 2.5.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "icon_btn_offset",
    )

    Box(
        modifier = modifier
            .size(48.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = false, radius = 24.dp),
                role = Role.Button,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onClick()
                },
            ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(38.dp)
                .offset(y = depth)
                .clip(CircleShape)
                .background(shadowColor)
        )
        Box(
            modifier = Modifier
                .size(38.dp)
                .offset(y = offsetY)
                .clip(CircleShape)
                .background(containerColor)
                .border(1.dp, borderColor, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            CompositionLocalProvider(LocalContentColor provides contentColor) {
                content()
            }
        }
    }
}

/**
 * Softly raised 3D editorial card with subtle bottom edge lip.
 */
@Composable
fun TactileCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    containerColor: Color = MaterialTheme.colorScheme.surface,
    shadowColor: Color = MaterialTheme.colorScheme.outlineVariant,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant,
    depth: Dp = 4.dp,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val haptic = LocalHapticFeedback.current

    val offsetY by animateDpAsState(
        targetValue = if (onClick != null && isPressed) depth - 1.dp else 0.dp,
        animationSpec = spring(stiffness = Spring.StiffnessHigh),
        label = "card_offset",
    )

    Box(
        modifier = modifier
            .padding(bottom = depth)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            onClick()
                        },
                    )
                } else Modifier
            ),
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .offset(y = depth)
                .clip(shape)
                .background(shadowColor.copy(alpha = 0.72f))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .offset(y = offsetY)
                .clip(shape)
                .background(containerColor)
                .border(1.dp, borderColor, shape),
            content = content,
        )
    }
}
