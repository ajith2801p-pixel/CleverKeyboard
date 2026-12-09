package com.cleverkeyboard.app.ui.design

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Refined press feedback (150ms scale down to 0.985) consistent with linear/Apple interactions.
 */
fun Modifier.ckClickable(
    enabled: Boolean = true,
    haptic: Boolean = false,
    onClick: () -> Unit
): Modifier = composed {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val hapticFeedback = LocalHapticFeedback.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = tween(durationMillis = 150),
        label = "ckPress"
    )
    this
        .scale(scale)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled
        ) {
            if (haptic) {
                try {
                    hapticFeedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                } catch (_: Exception) {}
            }
            onClick()
        }
}

/**
 * Responsive centered page container supporting phone, tablet, and desktop widths
 * using a strict 8pt spacing rhythm.
 */
@Composable
fun CkPageContainer(
    modifier: Modifier = Modifier,
    scrollState: ScrollState = rememberScrollState(),
    maxWidth: Dp = 720.dp,
    horizontalPadding: Dp = CkSpace.md,
    verticalSpacing: Dp = CkSpace.lg,
    content: @Composable ColumnScope.() -> Unit
) {
    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = maxWidth)
                .fillMaxWidth()
                .verticalScroll(scrollState)
                .padding(horizontal = horizontalPadding, vertical = CkSpace.md),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            content()
            Spacer(modifier = Modifier.height(CkSpace.lg))
        }
    }
}

/**
 * Structured grouped section with optional concise heading and subtle hairline surface.
 */
@Composable
fun CkSection(
    title: String? = null,
    caption: String? = null,
    trailingAction: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CkSpace.sm)
    ) {
        if (title != null || trailingAction != null) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = CkSpace.xs),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    if (title != null) {
                        Text(
                            text = title,
                            style = CkType.sectionHeading,
                            color = CkColors.textPrimary
                        )
                    }
                    if (!caption.isNullOrBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = caption,
                            style = CkType.caption,
                            color = CkColors.textSecondary
                        )
                    }
                }
                trailingAction?.invoke()
            }
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CkRadius.lg),
            color = CkColors.surface,
            border = BorderStroke(1.dp, CkColors.borderSubtle)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                content()
            }
        }
    }
}

@Composable
fun CkHairlineDivider(insetStart: Dp = CkSpace.md) {
    HorizontalDivider(
        modifier = Modifier.padding(start = insetStart, end = CkSpace.md),
        thickness = 1.dp,
        color = CkColors.borderSubtle.copy(alpha = 0.55f)
    )
}

/**
 * Restrained navigation row with neutral monochrome/accent icon slot.
 */
@Composable
fun CkNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    badgeTone: CkTone = CkTone.Neutral,
    highlightIcon: Boolean = false,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .ckClickable(onClick = onClick)
            .padding(horizontal = CkSpace.md, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(CkRadius.sm))
                .background(if (highlightIcon) CkColors.accent.copy(alpha = 0.12f) else CkColors.surfaceSubtle)
                .border(
                    1.dp,
                    if (highlightIcon) CkColors.accent.copy(alpha = 0.35f) else CkColors.borderSubtle,
                    RoundedCornerShape(CkRadius.sm)
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (highlightIcon) CkColors.accent else CkColors.textPrimary,
                modifier = Modifier.size(18.dp)
            )
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = CkType.cardHeading,
                color = CkColors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = CkType.caption,
                    color = CkColors.textSecondary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }

        if (!badgeText.isNullOrBlank()) {
            CkStatusBadge(label = badgeText, tone = badgeTone)
        }

        Icon(
            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            contentDescription = null,
            tint = CkColors.textMuted,
            modifier = Modifier.size(18.dp)
        )
    }
}

/**
 * Clean switch row using restrained vector iconography.
 */
@Composable
fun CkToggleRow(
    icon: ImageVector? = null,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .ckClickable { onCheckedChange(!checked) }
            .padding(horizontal = CkSpace.md, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        if (icon != null) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(CkRadius.sm))
                    .background(CkColors.surfaceSubtle)
                    .border(1.dp, CkColors.borderSubtle, RoundedCornerShape(CkRadius.sm)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = if (checked) CkColors.accent else CkColors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = CkType.cardHeading,
                color = CkColors.textPrimary
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = CkType.caption,
                    color = CkColors.textSecondary
                )
            }
        }

        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = CkColors.onAccent,
                checkedTrackColor = CkColors.accent,
                uncheckedThumbColor = CkColors.textMuted,
                uncheckedTrackColor = CkColors.surfaceSubtle,
                uncheckedBorderColor = CkColors.border
            )
        )
    }
}

@Composable
fun CkStatusBadge(
    label: String,
    tone: CkTone = CkTone.Neutral,
    modifier: Modifier = Modifier
) {
    val fg = when (tone) {
        CkTone.Neutral -> CkColors.textSecondary
        CkTone.Accent -> CkColors.accent
        CkTone.Success -> CkColors.success
        CkTone.Warning -> CkColors.warning
        CkTone.Danger -> CkColors.danger
    }
    val bg = when (tone) {
        CkTone.Neutral -> CkColors.surfaceSubtle
        else -> fg.copy(alpha = 0.12f)
    }
    val stroke = when (tone) {
        CkTone.Neutral -> CkColors.borderSubtle
        else -> fg.copy(alpha = 0.35f)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(CkRadius.xs),
        color = bg,
        border = BorderStroke(1.dp, stroke)
    ) {
        Text(
            text = label,
            style = CkType.meta,
            color = fg,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun <T> CkSegmentedControl(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(40.dp)
            .clip(RoundedCornerShape(CkRadius.md))
            .background(CkColors.surfaceSubtle)
            .border(1.dp, CkColors.borderSubtle, RoundedCornerShape(CkRadius.md))
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        for ((key, label) in options) {
            val isSelected = key == selected
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) CkColors.surface else Color.Transparent,
                animationSpec = tween(180),
                label = "segBg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) CkColors.textPrimary else CkColors.textSecondary,
                animationSpec = tween(180),
                label = "segText"
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(9.dp))
                    .background(bgColor)
                    .then(
                        if (isSelected) {
                            Modifier.border(1.dp, CkColors.border, RoundedCornerShape(9.dp))
                        } else {
                            Modifier
                        }
                    )
                    .ckClickable { onSelect(key) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = CkType.caption.copy(
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

enum class CkButtonVariant {
    Primary,
    Secondary,
    Danger
}

@Composable
fun CkButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: CkButtonVariant = CkButtonVariant.Primary,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val container = when (variant) {
        CkButtonVariant.Primary -> CkColors.accent
        CkButtonVariant.Secondary -> CkColors.surfaceSubtle
        CkButtonVariant.Danger -> CkColors.dangerSurface
    }
    val content = when (variant) {
        CkButtonVariant.Primary -> CkColors.onAccent
        CkButtonVariant.Secondary -> CkColors.textPrimary
        CkButtonVariant.Danger -> CkColors.danger
    }
    val border = when (variant) {
        CkButtonVariant.Primary -> null
        CkButtonVariant.Secondary -> BorderStroke(1.dp, CkColors.border)
        CkButtonVariant.Danger -> BorderStroke(1.dp, CkColors.danger.copy(alpha = 0.35f))
    }

    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(42.dp),
        shape = RoundedCornerShape(CkRadius.md),
        colors = ButtonDefaults.buttonColors(
            containerColor = container,
            contentColor = content,
            disabledContainerColor = CkColors.surfaceSubtle,
            disabledContentColor = CkColors.textMuted
        ),
        border = border,
        contentPadding = PaddingValues(horizontal = CkSpace.md, vertical = 0.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(CkSpace.sm))
        }
        Text(
            text = text,
            style = CkType.supporting.copy(fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun CkTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    placeholder: String? = null,
    singleLine: Boolean = true,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth(),
        label = label?.let { { Text(it, style = CkType.caption) } },
        placeholder = placeholder?.let { { Text(it, style = CkType.body, color = CkColors.textMuted) } },
        singleLine = singleLine,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        shape = RoundedCornerShape(CkRadius.md),
        textStyle = CkType.body,
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = CkColors.textPrimary,
            unfocusedTextColor = CkColors.textPrimary,
            focusedBorderColor = CkColors.accent,
            unfocusedBorderColor = CkColors.border,
            focusedLabelColor = CkColors.accent,
            unfocusedLabelColor = CkColors.textSecondary,
            cursorColor = CkColors.accent
        )
    )
}

@Composable
fun CkInlineNotice(
    message: String?,
    tone: CkTone = CkTone.Success,
    modifier: Modifier = Modifier
) {
    AnimatedVisibility(
        visible = !message.isNullOrBlank(),
        enter = fadeIn(tween(180)) + expandVertically(tween(180)),
        exit = fadeOut(tween(160)) + shrinkVertically(tween(160))
    ) {
        val color = when (tone) {
            CkTone.Success -> CkColors.success
            CkTone.Warning -> CkColors.warning
            CkTone.Danger -> CkColors.danger
            CkTone.Accent -> CkColors.accent
            CkTone.Neutral -> CkColors.textSecondary
        }
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = RoundedCornerShape(CkRadius.sm),
            color = color.copy(alpha = 0.10f),
            border = BorderStroke(1.dp, color.copy(alpha = 0.30f))
        ) {
            Text(
                text = message ?: "",
                style = CkType.caption.copy(fontWeight = FontWeight.Medium),
                color = color,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
            )
        }
    }
}

@Composable
fun CkEmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = CkSpace.lg, horizontal = CkSpace.md),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(CkSpace.xs)
    ) {
        Box(
            modifier = Modifier
                .size(40.dp)
                .clip(RoundedCornerShape(CkRadius.md))
                .background(CkColors.surfaceSubtle)
                .border(1.dp, CkColors.borderSubtle, RoundedCornerShape(CkRadius.md)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = CkColors.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.height(CkSpace.xs))
        Text(
            text = title,
            style = CkType.cardHeading,
            color = CkColors.textPrimary
        )
        Text(
            text = description,
            style = CkType.caption,
            color = CkColors.textSecondary
        )
    }
}
