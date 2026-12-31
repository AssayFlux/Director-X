package com.directorx.editor.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSizeIn
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.requiredHeightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

@Composable
fun DirectorXScreenBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val colors = LocalDirectorXColors.current
    Box(modifier = modifier.background(colors.background), content = content)
}

@Composable
fun DirectorXHeroCard(
    modifier: Modifier = Modifier,
    shape: Shape? = null,
    accent: Color = Color.Unspecified,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.xl, vertical = Spacing.xl),
    content: @Composable ColumnScope.() -> Unit
) {
    val colors = LocalDirectorXColors.current
    val customization = LocalUiCustomization.current
    val layoutDirection = LocalLayoutDirection.current
    val paddingScale = customization.cardPaddingScalePercent / 100f
    val scaledContentPadding = PaddingValues(
        start = contentPadding.calculateLeftPadding(layoutDirection) * paddingScale,
        top = contentPadding.calculateTopPadding() * paddingScale,
        end = contentPadding.calculateRightPadding(layoutDirection) * paddingScale,
        bottom = contentPadding.calculateBottomPadding() * paddingScale,
    )
    val resolvedAccent = if (accent == Color.Unspecified) colors.accent else accent
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = colors.panel,
        shadowElevation = customizationShadowElevation(),
        shape = shape ?: RoundedCornerShape(LocalUiCustomization.current.cardRadiusDp.dp),
        border = BorderStroke(
            1.dp,
            if (colors.highContrast) colors.cardStrokeStrong else resolvedAccent.copy(alpha = 0.12f)
        )
    ) {
        Column(
            modifier = Modifier.padding(scaledContentPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.md * (customization.spacingScalePercent / 100f)),
            content = content
        )
    }
}

@Composable
fun DirectorXPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.lg, vertical = 16.dp),
    compact: Boolean = false,
) {
    val colors = LocalDirectorXColors.current
    val customization = LocalUiCustomization.current
    val buttonScaleFactor = customization.buttonScalePercent / 100f
    val layoutDirection = LocalLayoutDirection.current
    val scaledContentPadding = PaddingValues(
        start = contentPadding.calculateLeftPadding(layoutDirection) * buttonScaleFactor,
        top = contentPadding.calculateTopPadding() * buttonScaleFactor,
        end = contentPadding.calculateRightPadding(layoutDirection) * buttonScaleFactor,
        bottom = contentPadding.calculateBottomPadding() * buttonScaleFactor,
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val activePressed = pressed && customization.pressFeedback != com.directorx.editor.engine.UiPressFeedback.NONE
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.disabledSurface
            activePressed -> colors.accentSecondary
            else -> colors.accent
        },
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast), easing = Motion.StandardEasing),
        label = "primaryButtonContainer"
    )
    Button(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(customization.buttonRadiusDp.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = colors.onAccent,
            disabledContainerColor = containerColor,
            disabledContentColor = colors.disabledText
        ),
        contentPadding = scaledContentPadding,
        modifier = modifier
            .minimumInteractiveComponentSize()
            // Keep the clickable semantics bounds at their full measured size.
            // Scaling the Material Button itself shrinks its reported touch target
            // while pressed (48dp becomes <48dp), which fails accessibility checks.
            .semantics { contentDescription = text }
            .defaultMinSize(minWidth = TouchTarget.minimum, minHeight = TouchTarget.minimum)
            // Keep the clickable surface itself comfortably above the 48dp
            // accessibility minimum. A parent-constrained 52dp target was reported
            // below 48dp by API 35's accessibility validator.
            .requiredSizeIn(minHeight = if (compact) TouchTarget.minimum else TouchTarget.minimum + 16.dp)
            .requiredHeightIn(min = if (compact) TouchTarget.minimum else TouchTarget.minimum + 16.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (!enabled) colors.disabledText else colors.onAccent,
                modifier = Modifier.size(18.dp * buttonScaleFactor)
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(Spacing.sm * (customization.spacingScalePercent / 100f)))
        }
        Text(
            text = text,
            color = if (!enabled) colors.disabledText else colors.onAccent,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DirectorXSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    contentColor: Color = Color.Unspecified,
    enabled: Boolean = true,
    contentPadding: PaddingValues = PaddingValues(horizontal = Spacing.lg, vertical = 16.dp),
    compact: Boolean = false,
) {
    val colors = LocalDirectorXColors.current
    val customization = LocalUiCustomization.current
    val buttonScaleFactor = customization.buttonScalePercent / 100f
    val layoutDirection = LocalLayoutDirection.current
    val scaledContentPadding = PaddingValues(
        start = contentPadding.calculateLeftPadding(layoutDirection) * buttonScaleFactor,
        top = contentPadding.calculateTopPadding() * buttonScaleFactor,
        end = contentPadding.calculateRightPadding(layoutDirection) * buttonScaleFactor,
        bottom = contentPadding.calculateBottomPadding() * buttonScaleFactor,
    )
    val resolvedContentColor = if (contentColor == Color.Unspecified) colors.text else contentColor
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val activePressed = pressed && customization.pressFeedback != com.directorx.editor.engine.UiPressFeedback.NONE
    val containerColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.disabledSurface.copy(alpha = 0.28f)
            activePressed -> colors.panelHighest.copy(alpha = if (colors.highContrast) 0.96f else 0.66f)
            else -> colors.panelHighest.copy(alpha = if (colors.highContrast) 0.88f else 0.42f)
        },
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast), easing = Motion.StandardEasing),
        label = "secondaryButtonContainer"
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            !enabled -> colors.cardStroke.copy(alpha = 0.55f)
            activePressed -> resolvedContentColor.copy(alpha = if (colors.highContrast) 0.86f else 0.42f)
            else -> colors.cardStrokeStrong
        },
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast), easing = Motion.StandardEasing),
        label = "secondaryButtonBorder"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (enabled && activePressed && customization.pressFeedback == com.directorx.editor.engine.UiPressFeedback.RIPPLE) 0.985f else 1f,
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast)),
        label = "secondaryButtonScale"
    )
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        interactionSource = interactionSource,
        shape = RoundedCornerShape(customization.buttonRadiusDp.dp),
        border = BorderStroke(1.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = resolvedContentColor,
            disabledContainerColor = containerColor,
            disabledContentColor = colors.disabledText
        ),
        contentPadding = scaledContentPadding,
        modifier = modifier
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = buttonScale
                scaleY = buttonScale
            }
            .semantics(mergeDescendants = true) { contentDescription = text }
            .defaultMinSize(minWidth = TouchTarget.minimum, minHeight = TouchTarget.minimum)
            .requiredSizeIn(
                minWidth = TouchTarget.minimum + 4.dp,
                minHeight = if (compact) TouchTarget.minimum else TouchTarget.minimum + 4.dp,
            )
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (enabled) resolvedContentColor else colors.disabledText,
                modifier = Modifier.size(18.dp * buttonScaleFactor)
            )
            androidx.compose.foundation.layout.Spacer(modifier = Modifier.width(Spacing.sm))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun DirectorXStatusTag(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) {
    val colors = LocalDirectorXColors.current
    val controlColors = DirectorXThemeDefaults.accentControlColors(colors, accent)
    Surface(
        modifier = modifier,
        color = controlColors.container,
        shape = RoundedCornerShape(Radius.xs),
        border = BorderStroke(1.dp, accent.copy(alpha = if (colors.highContrast) 0.95f else 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = Spacing.sm, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = controlColors.content,
                    modifier = Modifier.size(13.dp)
                )
            }
            Text(
                text = text,
                color = controlColors.content,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun DirectorXMetricPill(
    text: String,
    accent: Color,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null
) = DirectorXStatusTag(text = text, accent = accent, modifier = modifier, icon = icon)

@Composable
fun DirectorXFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Color.Unspecified,
    enabled: Boolean = true,
    icon: ImageVector? = null
) {
    val colors = LocalDirectorXColors.current
    val resolvedAccent = if (accent == Color.Unspecified) colors.accent else accent
    val controlColors = DirectorXThemeDefaults.accentControlColors(colors, resolvedAccent)
    FilterChip(
        selected = selected,
        enabled = enabled,
        onClick = onClick,
        modifier = modifier.requiredHeightIn(min = TouchTarget.minimum),
        label = {
            // Keep the minimum inside FilterChip's clickable surface. Applying
            // it only to the outer modifier can enlarge layout without enlarging
            // the accessibility hit target.
            Box(
                modifier = Modifier.requiredSizeIn(
                    minWidth = TouchTarget.minimum,
                    minHeight = TouchTarget.minimum,
                ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        leadingIcon = if (icon != null) {
            {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else {
            null
        },
        shape = RoundedCornerShape(LocalUiCustomization.current.chipRadiusDp.dp),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = colors.panelHighest,
            labelColor = colors.subtext,
            selectedContainerColor = controlColors.container,
            selectedLabelColor = controlColors.content,
            selectedLeadingIconColor = controlColors.content
        ),
        border = FilterChipDefaults.filterChipBorder(
            enabled = enabled,
            selected = selected,
            borderColor = colors.cardStroke,
            selectedBorderColor = if (colors.highContrast) colors.cardStrokeStrong else resolvedAccent.copy(alpha = 0.34f)
        )
    )
}

@Composable
fun DirectorXChromeIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
    containerColor: Color = Color.Unspecified,
    borderColor: Color = Color.Unspecified,
    shape: Shape = RoundedCornerShape(Radius.md),
    size: Dp = TouchTarget.minimum,
    iconSize: Dp = 18.dp,
    enabled: Boolean = true,
    buttonModifier: Modifier = Modifier
) {
    val colors = LocalDirectorXColors.current
    val customization = LocalUiCustomization.current
    val resolvedIconScale = customization.iconScalePercent / 100f * customization.toolbarScalePercent / 100f
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val activePressed = pressed && customization.pressFeedback != com.directorx.editor.engine.UiPressFeedback.NONE
    val resolvedContainer = if (containerColor == Color.Unspecified) colors.panelHighest else containerColor
    val resolvedBorder = if (borderColor == Color.Unspecified) colors.cardStroke else borderColor
    val resolvedTint = if (tint == Color.Unspecified) colors.subtext else tint
    val animatedContainer by animateColorAsState(
        targetValue = when {
            !enabled -> colors.panelRaised.copy(alpha = 0.46f)
            activePressed -> resolvedContainer.copy(alpha = if (colors.highContrast) 1f else 0.88f)
            else -> resolvedContainer
        },
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast), easing = Motion.StandardEasing),
        label = "chromeIconButtonContainer"
    )
    val animatedBorder by animateColorAsState(
        targetValue = when {
            !enabled -> colors.cardStroke.copy(alpha = 0.46f)
            activePressed -> if (colors.highContrast) colors.cardStrokeStrong else resolvedTint.copy(alpha = 0.48f)
            colors.highContrast && borderColor == Color.Unspecified -> colors.cardStrokeStrong
            else -> resolvedBorder
        },
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast), easing = Motion.StandardEasing),
        label = "chromeIconButtonBorder"
    )
    val animatedTint by animateColorAsState(
        targetValue = if (enabled) resolvedTint else colors.disabledText.copy(alpha = 0.72f),
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast), easing = Motion.StandardEasing),
        label = "chromeIconButtonTint"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (enabled && activePressed && customization.pressFeedback == com.directorx.editor.engine.UiPressFeedback.RIPPLE) 0.965f else 1f,
        animationSpec = tween(durationMillis = customizationMotionDuration(Motion.DurationFast)),
        label = "chromeIconButtonScale"
    )
    Box(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .then(buttonModifier)
            // Constrain the clickable node itself. Putting the size modifier after
            // clickable only enlarges its parent layout, leaving a smaller hit target.
            // Use a required outer hit target so a short or narrow parent row
            // cannot shrink the accessible action bounds below 48dp (notably at
            // large font scales on API 37 managed devices).
            // Preserve the requested visual size, but keep the actual
            // clickable/accessible hit box at least 48dp for 40/44dp chrome icons.
            .requiredSize(size.coerceAtLeast(TouchTarget.minimum))
            .clickable(
                interactionSource = interactionSource,
                indication = if (customization.pressFeedback == com.directorx.editor.engine.UiPressFeedback.RIPPLE) LocalIndication.current else null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
            )
            .semantics(mergeDescendants = true) {
                this.contentDescription = contentDescription
            },
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier
                .size(size)
                .graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                }
                .clearAndSetSemantics { },
            color = animatedContainer,
            shape = RoundedCornerShape(customization.iconButtonRadiusDp.dp),
            border = BorderStroke(1.dp, animatedBorder)
        ) {
            Box(Modifier.size(size))
        }
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = animatedTint,
            modifier = Modifier.size(iconSize * resolvedIconScale)
        )
    }
}

@Composable
fun DirectorXDialogIcon(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val colors = LocalDirectorXColors.current
    Surface(
        modifier = modifier,
        color = accent.copy(alpha = if (colors.highContrast) 0.26f else 0.14f),
        shape = RoundedCornerShape(Radius.md),
        border = BorderStroke(1.dp, accent.copy(alpha = if (colors.highContrast) 0.95f else 0.24f))
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accent,
            modifier = Modifier
                .padding(Spacing.md)
                .size(22.dp)
        )
    }
}

@Composable
fun DirectorXSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    description: String? = null,
    trailing: @Composable RowScope.() -> Unit = {}
) {
    val colors = LocalDirectorXColors.current
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.Top
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(
                text = title,
                color = colors.text,
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!description.isNullOrBlank()) {
                Text(
                    text = description,
                    color = colors.subtext,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Row(
            modifier = Modifier.defaultMinSize(minHeight = TouchTarget.minimum),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            verticalAlignment = Alignment.CenterVertically,
            content = trailing
        )
    }
}
