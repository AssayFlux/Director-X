package com.directorx.editor.engine

/**
 * User-controlled UI appearance preferences. These values describe application chrome;
 * they must never be used to transform media pixels or export output.
 */
enum class CustomizationPreset {
    CLASSIC,
    COMPACT_STUDIO,
    COMFORT_STUDIO,
    MINIMAL_GEOMETRY,
    SOFT_STUDIO,
    CUSTOM,
}

enum class UiFontFamily { SYSTEM_SANS, SANS_SERIF, SERIF, MONOSPACE, ROUNDED, CURSIVE }
enum class UiFontWeight { NORMAL, MEDIUM, SEMIBOLD, BOLD }
enum class UiDensity { COMPACT, STANDARD, SPACIOUS }
enum class UiMotion { STANDARD, REDUCED, NONE }
enum class UiPressFeedback { RIPPLE, HIGHLIGHT, NONE }
enum class UiShadow { OFF, SUBTLE, STANDARD, STRONG }

/**
 * Complete persisted customization snapshot. Percentage values are integer percentages
 * to avoid floating-point persistence drift. Corner radii are dp and are intentionally
 * capped at the current Director X 12 dp geometry policy.
 *
 * Nullable colors are optional #RRGGBB or #AARRGGBB overrides. Null means use the
 * selected theme's semantic color.
 */
data class UiCustomization(
    val preset: CustomizationPreset = CustomizationPreset.CLASSIC,
    val overallScalePercent: Int = 100,
    val textScalePercent: Int = 100,
    val buttonScalePercent: Int = 100,
    val iconScalePercent: Int = 100,
    val spacingScalePercent: Int = 100,
    val cardPaddingScalePercent: Int = 100,
    val toolbarScalePercent: Int = 100,
    val buttonRadiusDp: Int = 8,
    val iconButtonRadiusDp: Int = 8,
    val cardRadiusDp: Int = 12,
    val fieldRadiusDp: Int = 8,
    val chipRadiusDp: Int = 6,
    val dialogRadiusDp: Int = 12,
    val bottomSheetRadiusDp: Int = 12,
    val navigationRadiusDp: Int = 10,
    val editorPanelRadiusDp: Int = 12,
    val fontFamily: UiFontFamily = UiFontFamily.SYSTEM_SANS,
    val fontWeight: UiFontWeight = UiFontWeight.NORMAL,
    val letterSpacingScalePercent: Int = 100,
    val lineHeightScalePercent: Int = 100,
    val motionIntensityPercent: Int = 100,
    val transitionDurationScalePercent: Int = 100,
    val headingScalePercent: Int = 100,
    val bodyScalePercent: Int = 100,
    val labelScalePercent: Int = 100,
    val density: UiDensity = UiDensity.STANDARD,
    val motion: UiMotion = UiMotion.STANDARD,
    val pressFeedback: UiPressFeedback = UiPressFeedback.RIPPLE,
    val shadow: UiShadow = UiShadow.STANDARD,
    val accentColorHex: String? = null,
    val secondaryAccentColorHex: String? = null,
    val backgroundColorHex: String? = null,
    val surfaceColorHex: String? = null,
    val cardColorHex: String? = null,
    val borderColorHex: String? = null,
    val selectedColorHex: String? = null,
) {
    /** Clamp every persisted/user-provided value to a safe, deterministic range. */
    fun normalized(): UiCustomization = copy(
        overallScalePercent = overallScalePercent.coerceIn(85, 125),
        textScalePercent = textScalePercent.coerceIn(85, 130),
        buttonScalePercent = buttonScalePercent.coerceIn(85, 120),
        iconScalePercent = iconScalePercent.coerceIn(85, 125),
        spacingScalePercent = spacingScalePercent.coerceIn(80, 125),
        cardPaddingScalePercent = cardPaddingScalePercent.coerceIn(80, 125),
        toolbarScalePercent = toolbarScalePercent.coerceIn(85, 120),
        buttonRadiusDp = buttonRadiusDp.coerceIn(0, 12),
        iconButtonRadiusDp = iconButtonRadiusDp.coerceIn(0, 12),
        cardRadiusDp = cardRadiusDp.coerceIn(0, 12),
        fieldRadiusDp = fieldRadiusDp.coerceIn(0, 12),
        chipRadiusDp = chipRadiusDp.coerceIn(0, 12),
        dialogRadiusDp = dialogRadiusDp.coerceIn(0, 12),
        bottomSheetRadiusDp = bottomSheetRadiusDp.coerceIn(0, 12),
        navigationRadiusDp = navigationRadiusDp.coerceIn(0, 12),
        editorPanelRadiusDp = editorPanelRadiusDp.coerceIn(0, 12),
        letterSpacingScalePercent = letterSpacingScalePercent.coerceIn(75, 150),
        lineHeightScalePercent = lineHeightScalePercent.coerceIn(90, 150),
        motionIntensityPercent = motionIntensityPercent.coerceIn(0, 100),
        transitionDurationScalePercent = transitionDurationScalePercent.coerceIn(50, 200),
        headingScalePercent = headingScalePercent.coerceIn(85, 130),
        bodyScalePercent = bodyScalePercent.coerceIn(85, 130),
        labelScalePercent = labelScalePercent.coerceIn(85, 130),
        accentColorHex = accentColorHex.normalizedHexColor(),
        secondaryAccentColorHex = secondaryAccentColorHex.normalizedHexColor(),
        backgroundColorHex = backgroundColorHex.normalizedHexColor(),
        surfaceColorHex = surfaceColorHex.normalizedHexColor(),
        cardColorHex = cardColorHex.normalizedHexColor(),
        borderColorHex = borderColorHex.normalizedHexColor(),
        selectedColorHex = selectedColorHex.normalizedHexColor(),
    )

    companion object {
        /** Defaults intentionally reproduce the existing fixed Director X appearance. */
        fun defaultsFor(preset: CustomizationPreset): UiCustomization = when (preset) {
            CustomizationPreset.CLASSIC -> UiCustomization()
            CustomizationPreset.COMPACT_STUDIO -> UiCustomization(
                preset = preset,
                textScalePercent = 95,
                buttonScalePercent = 90,
                iconScalePercent = 95,
                spacingScalePercent = 85,
                cardPaddingScalePercent = 85,
                toolbarScalePercent = 90,
                buttonRadiusDp = 6,
                iconButtonRadiusDp = 6,
                cardRadiusDp = 8,
                fieldRadiusDp = 6,
                chipRadiusDp = 6,
                dialogRadiusDp = 8,
                bottomSheetRadiusDp = 8,
                navigationRadiusDp = 8,
                editorPanelRadiusDp = 8,
                density = UiDensity.COMPACT,
            )
            CustomizationPreset.COMFORT_STUDIO -> UiCustomization(
                preset = preset,
                textScalePercent = 110,
                buttonScalePercent = 110,
                iconScalePercent = 110,
                spacingScalePercent = 115,
                cardPaddingScalePercent = 115,
                toolbarScalePercent = 105,
                lineHeightScalePercent = 110,
                headingScalePercent = 110,
                bodyScalePercent = 110,
                labelScalePercent = 105,
                density = UiDensity.SPACIOUS,
            )
            CustomizationPreset.MINIMAL_GEOMETRY -> UiCustomization(
                preset = preset,
                buttonRadiusDp = 4,
                iconButtonRadiusDp = 4,
                cardRadiusDp = 4,
                fieldRadiusDp = 4,
                chipRadiusDp = 4,
                dialogRadiusDp = 4,
                bottomSheetRadiusDp = 4,
                navigationRadiusDp = 4,
                editorPanelRadiusDp = 4,
                shadow = UiShadow.OFF,
                motion = UiMotion.REDUCED,
                motionIntensityPercent = 30,
                transitionDurationScalePercent = 60,
                pressFeedback = UiPressFeedback.HIGHLIGHT,
            )
            CustomizationPreset.SOFT_STUDIO -> UiCustomization(
                preset = preset,
                buttonRadiusDp = 12,
                iconButtonRadiusDp = 12,
                cardRadiusDp = 12,
                fieldRadiusDp = 12,
                chipRadiusDp = 12,
                dialogRadiusDp = 12,
                bottomSheetRadiusDp = 12,
                navigationRadiusDp = 12,
                editorPanelRadiusDp = 12,
                shadow = UiShadow.SUBTLE,
            )
            CustomizationPreset.CUSTOM -> UiCustomization(preset = CustomizationPreset.CUSTOM)
        }
    }
}

private fun String?.normalizedHexColor(): String? {
    val value = this?.trim()?.uppercase() ?: return null
    return value.takeIf { it.matches(Regex("^#(?:[0-9A-F]{6}|[0-9A-F]{8})$")) }
}
