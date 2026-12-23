package com.directorx.editor.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.PI
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.directorx.editor.R
import com.directorx.editor.engine.AppearanceMode
import com.directorx.editor.engine.CustomizationPreset
import com.directorx.editor.engine.UiCustomization
import com.directorx.editor.engine.UiDensity
import com.directorx.editor.engine.UiFontFamily
import com.directorx.editor.engine.UiFontWeight
import com.directorx.editor.engine.UiMotion
import com.directorx.editor.engine.UiPressFeedback
import com.directorx.editor.engine.UiShadow
import com.directorx.editor.ui.theme.LocalDirectorXColors
import com.directorx.editor.ui.theme.LocalUiCustomization
import com.directorx.editor.ui.theme.DirectorXThemeDefaults
import com.directorx.editor.ui.theme.roundedUiFontFamily
import com.directorx.editor.ui.DirectorXTestTags
import kotlin.math.roundToInt

internal enum class AppearanceCustomizationSection(val title: String, val description: String) {
    THEMES("Themes", "Choose the colour and visual theme for Director-X."),
    QUICK_PRESETS("Quick presets", "Choose a ready-made starting point."),
    SCALE_DENSITY("Scale & density", "Adjust interface sizing, spacing and density."),
    COMPONENT_SHAPES("Component shapes", "Set corner radii for individual interface components."),
    TYPOGRAPHY("Typography", "Choose fonts, weights and text proportions."),
    MOTION_EFFECTS("Motion & effects", "Control interface motion, feedback and shadows."),
    COLOR_OVERRIDES("Color overrides", "Set custom colors or inherit them from the active theme."),
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceCustomizationPanel(
    value: UiCustomization,
    onChange: (UiCustomization) -> Unit,
    onPreset: (CustomizationPreset) -> Unit,
    onReset: () -> Unit,
    appearanceMode: AppearanceMode = AppearanceMode.PRIMARY_BRAND,
    onAppearanceModeChange: (AppearanceMode) -> Unit = {},
    selectedSection: AppearanceCustomizationSection? = null,
    onSectionSelected: (AppearanceCustomizationSection?) -> Unit = {},
) {
    val colors = LocalDirectorXColors.current
    var confirmReset by remember { mutableStateOf(false) }
    val layoutScale = value.overallScalePercent / 100f *
        value.spacingScalePercent / 100f *
        when (value.density) {
            UiDensity.COMPACT -> 0.9f
            UiDensity.STANDARD -> 1f
            UiDensity.SPACIOUS -> 1.1f
        }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp * layoutScale),
    ) {
        if (selectedSection == null) {
            Text(
                text = stringResource(R.string.appearance_customization_intro),
                color = colors.subtext,
                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
            )
            AppearanceCustomizationSection.entries.forEach { section ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSectionSelected(section) }
                        .testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_PREFIX + section.name.lowercase()),
                    colors = CardDefaults.cardColors(containerColor = colors.panel),
                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardStroke),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = section.title,
                                style = androidx.compose.material3.MaterialTheme.typography.titleSmall,
                                color = colors.text,
                            )
                            Text(
                                text = section.description,
                                style = androidx.compose.material3.MaterialTheme.typography.bodySmall,
                                color = colors.subtext,
                            )
                        }
                        Text(stringResource(R.string.appearance_section_open), color = colors.accent, style = androidx.compose.material3.MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { confirmReset = true }
                    .testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET),
                colors = CardDefaults.cardColors(containerColor = colors.panel),
                border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardStroke),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Text(stringResource(R.string.appearance_reset_customization), color = colors.text, style = androidx.compose.material3.MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.appearance_customization_restore_defaults), color = colors.subtext, style = androidx.compose.material3.MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            TextButton(
                onClick = { onSectionSelected(null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_SECTION_BACK),
            ) {
                Text(stringResource(R.string.appearance_customization_back), color = colors.accent)
            }
            when (selectedSection) {
                AppearanceCustomizationSection.THEMES -> CustomizationGroup(
                    "Themes",
                    "Choose one of the available visual themes. Changes remain a draft until you apply them.",
                ) {
                    Column(modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_APPEARANCE_THEMES)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            DirectorXThemeDefaults.availableThemes.forEach { mode ->
                                androidx.compose.material3.FilterChip(
                                    selected = appearanceMode == mode,
                                    onClick = { onAppearanceModeChange(mode) },
                                    label = { Text(mode.displayLabel()) },
                                    modifier = Modifier.testTag(
                                        DirectorXTestTags.SETTINGS_APPEARANCE_THEME_PREFIX + mode.name.lowercase()
                                    ),
                                )
                            }
                        }
                    }
                }
                AppearanceCustomizationSection.QUICK_PRESETS -> CustomizationGroup(
                    "Quick presets",
                    "Presets are starting points. Editing any value switches the selection to Custom.",
                ) {
                    EnumChoices(
                        selected = value.preset.name,
                        options = CustomizationPreset.entries.filterNot { it == CustomizationPreset.CUSTOM }.map { it.name },
                        onSelected = { name -> onPreset(CustomizationPreset.valueOf(name)) },
                        testTagPrefix = DirectorXTestTags.SETTINGS_CUSTOMIZATION_PRESET_PREFIX,
                    )
                    Text(stringResource(R.string.appearance_current_format, value.preset.displayName()), color = colors.subtext)
                }
                AppearanceCustomizationSection.SCALE_DENSITY -> CustomizationGroup(
                    "Scale & density",
                    "Adjust the overall interface and individual control families.",
                ) {
                    CustomizationSlider("Overall interface", value.overallScalePercent, 85..125) { onChange(value.copy(overallScalePercent = it)) }
                    CustomizationSlider("Text", value.textScalePercent, 85..130) { onChange(value.copy(textScalePercent = it)) }
                    CustomizationSlider("Buttons", value.buttonScalePercent, 85..120) { onChange(value.copy(buttonScalePercent = it)) }
                    CustomizationSlider("Icons", value.iconScalePercent, 85..125) { onChange(value.copy(iconScalePercent = it)) }
                    CustomizationSlider("Spacing", value.spacingScalePercent, 80..125) { onChange(value.copy(spacingScalePercent = it)) }
                    CustomizationSlider("Card padding", value.cardPaddingScalePercent, 80..125) { onChange(value.copy(cardPaddingScalePercent = it)) }
                    CustomizationSlider("Toolbar", value.toolbarScalePercent, 85..120) { onChange(value.copy(toolbarScalePercent = it)) }
                    EnumChoices(value.density.name, UiDensity.entries.map { it.name }) { onChange(value.copy(density = UiDensity.valueOf(it))) }
                }
                AppearanceCustomizationSection.COMPONENT_SHAPES -> CustomizationGroup(
                    "Component shapes",
                    "Set independent corner radii. 0 dp is square; 12 dp is the current maximum.",
                ) {
                    CustomizationSlider("Buttons", value.buttonRadiusDp, 0..12) { onChange(value.copy(buttonRadiusDp = it)) }
                    CustomizationSlider("Icon buttons", value.iconButtonRadiusDp, 0..12) { onChange(value.copy(iconButtonRadiusDp = it)) }
                    CustomizationSlider("Cards", value.cardRadiusDp, 0..12) { onChange(value.copy(cardRadiusDp = it)) }
                    CustomizationSlider("Fields", value.fieldRadiusDp, 0..12) { onChange(value.copy(fieldRadiusDp = it)) }
                    CustomizationSlider("Chips", value.chipRadiusDp, 0..12) { onChange(value.copy(chipRadiusDp = it)) }
                    CustomizationSlider("Dialogs", value.dialogRadiusDp, 0..12) { onChange(value.copy(dialogRadiusDp = it)) }
                    CustomizationSlider("Bottom sheets", value.bottomSheetRadiusDp, 0..12) { onChange(value.copy(bottomSheetRadiusDp = it)) }
                    CustomizationSlider("Navigation surfaces", value.navigationRadiusDp, 0..12) { onChange(value.copy(navigationRadiusDp = it)) }
                    CustomizationSlider("Editor panels", value.editorPanelRadiusDp, 0..12) { onChange(value.copy(editorPanelRadiusDp = it)) }
                }
                AppearanceCustomizationSection.TYPOGRAPHY -> CustomizationGroup(
                    "Typography",
                    "Font preferences apply to Material typography throughout the app.",
                ) {
                    Text(stringResource(R.string.appearance_font_family), color = colors.text)
                    EnumChoices(value.fontFamily.name, UiFontFamily.entries.map { it.name }, testTagPrefix = DirectorXTestTags.SETTINGS_CUSTOMIZATION_FONT_PREFIX) { onChange(value.copy(fontFamily = UiFontFamily.valueOf(it))) }
                    Text(
                        text = stringResource(R.string.appearance_font_preview_sample),
                        fontFamily = previewFontFamily(value.fontFamily),
                        style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                        color = colors.text,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_FONT_PREVIEW),
                    )
                    Text(stringResource(R.string.appearance_font_weight), color = colors.text)
                    EnumChoices(value.fontWeight.name, UiFontWeight.entries.map { it.name }) { onChange(value.copy(fontWeight = UiFontWeight.valueOf(it))) }
                    CustomizationSlider("Letter spacing", value.letterSpacingScalePercent, 75..150) { onChange(value.copy(letterSpacingScalePercent = it)) }
                    CustomizationSlider("Line height", value.lineHeightScalePercent, 90..150) { onChange(value.copy(lineHeightScalePercent = it)) }
                    CustomizationSlider("Headings", value.headingScalePercent, 85..130) { onChange(value.copy(headingScalePercent = it)) }
                    CustomizationSlider("Body text", value.bodyScalePercent, 85..130) { onChange(value.copy(bodyScalePercent = it)) }
                    CustomizationSlider("Labels", value.labelScalePercent, 85..130) { onChange(value.copy(labelScalePercent = it)) }
                }
                AppearanceCustomizationSection.MOTION_EFFECTS -> CustomizationGroup(
                    "Motion & effects",
                    "Reduce or remove interface motion independently of video playback and export.",
                ) {
                    Text(stringResource(R.string.appearance_motion), color = colors.text)
                    EnumChoices(value.motion.name, UiMotion.entries.map { it.name }) { onChange(value.copy(motion = UiMotion.valueOf(it))) }
                    CustomizationSlider("Motion intensity", value.motionIntensityPercent, 0..100) { onChange(value.copy(motionIntensityPercent = it)) }
                    CustomizationSlider("Transition duration", value.transitionDurationScalePercent, 50..200) { onChange(value.copy(transitionDurationScalePercent = it)) }
                    Text(stringResource(R.string.appearance_press_feedback), color = colors.text)
                    EnumChoices(value.pressFeedback.name, UiPressFeedback.entries.map { it.name }) { onChange(value.copy(pressFeedback = UiPressFeedback.valueOf(it))) }
                    Text(stringResource(R.string.appearance_shadows), color = colors.text)
                    EnumChoices(value.shadow.name, UiShadow.entries.map { it.name }, testTagPrefix = "settings.appearance.enum.shadow.") { onChange(value.copy(shadow = UiShadow.valueOf(it))) }
                }
                AppearanceCustomizationSection.COLOR_OVERRIDES -> CustomizationGroup(
                    "Color overrides",
                    "Leave a field blank to inherit that color from the selected theme. Enter #RRGGBB or #AARRGGBB.",
                ) {
                    CustomizationColorField("Primary accent", value.accentColorHex, "accent") { onChange(value.copy(accentColorHex = it)) }
                    CustomizationColorField("Secondary accent", value.secondaryAccentColorHex, "secondary-accent") { onChange(value.copy(secondaryAccentColorHex = it)) }
                    CustomizationColorField("Background", value.backgroundColorHex, "background") { onChange(value.copy(backgroundColorHex = it)) }
                    CustomizationColorField("Surface", value.surfaceColorHex, "surface") { onChange(value.copy(surfaceColorHex = it)) }
                    CustomizationColorField("Card", value.cardColorHex, "card") { onChange(value.copy(cardColorHex = it)) }
                    CustomizationColorField("Border", value.borderColorHex, "border") { onChange(value.copy(borderColorHex = it)) }
                    CustomizationColorField("Selected state", value.selectedColorHex, "selected") { onChange(value.copy(selectedColorHex = it)) }
                }
            }
        }
    }

    if (confirmReset) {
        AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text(stringResource(R.string.appearance_customization_reset_title)) },
            text = { Text(stringResource(R.string.appearance_customization_reset_message)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmReset = false
                        onReset()
                    },
                ) { Text(stringResource(R.string.appearance_color_reset)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.cancel)) }
            },
            modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET_CONFIRM),
        )
    }
}

@Composable
private fun CustomizationGroup(
    title: String,
    description: String,
    content: @Composable () -> Unit,
) {
    val colors = LocalDirectorXColors.current
    val customization = LocalUiCustomization.current
    val paddingScale = customization.cardPaddingScalePercent / 100f
    val layoutScale = customization.spacingScalePercent / 100f
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = colors.panel),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.cardStroke),
    ) {
        Column(
            modifier = Modifier.padding(16.dp * paddingScale),
            verticalArrangement = Arrangement.spacedBy(8.dp * layoutScale),
        ) {
            Text(title, style = androidx.compose.material3.MaterialTheme.typography.titleMedium, color = colors.text)
            Text(description, style = androidx.compose.material3.MaterialTheme.typography.bodySmall, color = colors.subtext)
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EnumChoices(
    selected: String,
    options: List<String>,
    testTagPrefix: String? = null,
    onSelected: (String) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp * (LocalUiCustomization.current.spacingScalePercent / 100f)), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        options.forEach { option ->
            FilterChip(
                selected = selected == option,
                onClick = { onSelected(option) },
                label = { Text(option.displayName()) },
                modifier = if (testTagPrefix == null) Modifier else Modifier.testTag(testTagPrefix + option.lowercase()),
            )
        }
    }
}

@Composable
private fun CustomizationSlider(
    label: String,
    value: Int,
    range: IntRange,
    onCommit: (Int) -> Unit,
) {
    var sliderValue by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Column(
        modifier = Modifier.testTag("settings.appearance.slider." + label.lowercase().replace(" ", "_")),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(stringResource(R.string.appearance_slider_value_format, label, sliderValue.roundToInt()))
        Slider(
            value = sliderValue,
            onValueChange = { sliderValue = it },
            onValueChangeFinished = { onCommit(sliderValue.roundToInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
private fun CustomizationColorField(
    label: String,
    value: String?,
    testTagSuffix: String,
    onCommit: (String?) -> Unit,
) {
    var draft by remember(value) { mutableStateOf(value.orEmpty()) }
    val valid = draft.isBlank() || draft.matches(Regex("^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = { candidate ->
                draft = candidate
                if (candidate.isBlank()) onCommit(null)
                else if (candidate.matches(Regex("^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))) onCommit(candidate.uppercase())
            },
            modifier = Modifier.weight(1f).testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + testTagSuffix),
            label = { Text(label) },
            singleLine = true,
            isError = !valid,
            supportingText = {
                Text(if (valid) "Blank = theme default" else "Use #RRGGBB or #AARRGGBB.")
            },
        )
        Column(horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally) {
            CustomizationColorPicker(
                selectedHex = draft.takeIf { it.matches(Regex("^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")) },
                testTag = DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + testTagSuffix + ".picker",
                onColorSelected = { hex -> draft = hex; onCommit(hex) },
            )
            TextButton(
                onClick = { draft = ""; onCommit(null) },
                modifier = Modifier.testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + testTagSuffix + ".reset"),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp),
            ) { Text(stringResource(R.string.appearance_color_reset)) }
        }
    }
}

@Composable
private fun CustomizationColorPicker(
    selectedHex: String?,
    testTag: String,
    onColorSelected: (String) -> Unit,
) {
    var dialogOpen by remember { mutableStateOf(false) }
    var hue by remember(selectedHex) { mutableFloatStateOf(selectedHex.toHue()) }
    var saturation by remember(selectedHex) { mutableFloatStateOf(selectedHex.toSaturation()) }
    var brightness by remember(selectedHex) { mutableFloatStateOf(selectedHex.toBrightness()) }
    var alpha by remember(selectedHex) { mutableFloatStateOf(selectedHex.toAlpha()) }
    val preview = Color.hsv(hue, saturation, brightness).copy(alpha = alpha)
    TextButton(
        onClick = { dialogOpen = true },
        modifier = Modifier.testTag(testTag),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 2.dp),
    ) { Text(stringResource(R.string.appearance_color_choose)) }
    if (dialogOpen) {
        AlertDialog(
            onDismissRequest = {
                hue = selectedHex.toHue(); saturation = selectedHex.toSaturation()
                brightness = selectedHex.toBrightness(); alpha = selectedHex.toAlpha()
                dialogOpen = false
            },
            title = { Text(stringResource(R.string.appearance_color_dialog_title), modifier = Modifier.testTag(testTag + ".dialog")) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 280.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .size(136.dp)
                            .pointerInput(Unit) {
                                detectTapGestures { point ->
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    hue = ((atan2(point.y - center.y, point.x - center.x) * 180f / PI.toFloat()) + 360f) % 360f
                                }
                            }
                            .pointerInput(Unit) {
                                detectDragGestures { change, _ ->
                                    val center = Offset(size.width / 2f, size.height / 2f)
                                    hue = ((atan2(change.position.y - center.y, change.position.x - center.x) * 180f / PI.toFloat()) + 360f) % 360f
                                    change.consume()
                                }
                            },
                    ) {
                        val radius = min(size.width, size.height) * 0.46f
                        val center = Offset(size.width / 2f, size.height / 2f)
                        drawCircle(
                            brush = Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)),
                            radius = radius,
                            center = center,
                        )
                        drawCircle(color = Color.White, radius = radius * 0.62f, center = center)
                        drawCircle(color = Color.hsv(hue, saturation, brightness), radius = radius * 0.42f, center = center)
                        drawCircle(color = Color.DarkGray, radius = radius, center = center, style = Stroke(width = 1.dp.toPx()))
                    }
                    Text(stringResource(R.string.appearance_color_hue, hue.roundToInt()))
                    Slider(value = hue, onValueChange = { hue = it }, valueRange = 0f..360f)
                    Text(stringResource(R.string.appearance_color_saturation, (saturation * 100).roundToInt()))
                    Slider(value = saturation, onValueChange = { saturation = it }, valueRange = 0f..1f)
                    Text(stringResource(R.string.appearance_color_brightness, (brightness * 100).roundToInt()))
                    Slider(value = brightness, onValueChange = { brightness = it }, valueRange = 0f..1f)
                    Text(stringResource(R.string.appearance_color_opacity, (alpha * 100).roundToInt()))
                    Slider(value = alpha, onValueChange = { alpha = it }, valueRange = 0f..1f)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.size(36.dp).background(preview, androidx.compose.foundation.shape.CircleShape)
                        )
                        val previewHex = if (alpha < 0.999f) "#%08X".format(preview.toArgb()) else "#%06X".format(preview.toArgb() and 0x00FFFFFF)
                    Text(previewHex, modifier = Modifier.padding(start = 12.dp))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onColorSelected(if (alpha < 0.999f) "#%08X".format(preview.toArgb()) else "#%06X".format(preview.toArgb() and 0x00FFFFFF))
                    dialogOpen = false
                }) { Text(stringResource(R.string.appearance_color_apply)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    hue = selectedHex.toHue(); saturation = selectedHex.toSaturation()
                    brightness = selectedHex.toBrightness(); alpha = selectedHex.toAlpha()
                    dialogOpen = false
                }) { Text(stringResource(R.string.appearance_color_cancel)) }
            },
        )
    }
}

private fun String?.toHue(): Float = runCatching {
    val color = android.graphics.Color.parseColor(this)
    FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }[0]
}.getOrDefault(210f)

private fun String?.toSaturation(): Float = runCatching {
    val color = android.graphics.Color.parseColor(this)
    FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }[1]
}.getOrDefault(0.88f)

private fun String?.toAlpha(): Float = runCatching {
    android.graphics.Color.alpha(android.graphics.Color.parseColor(this)) / 255f
}.getOrDefault(1f)

private fun String?.toBrightness(): Float = runCatching {
    val color = android.graphics.Color.parseColor(this)
    FloatArray(3).also { android.graphics.Color.colorToHSV(color, it) }[2]
}.getOrDefault(0.92f)

private fun previewFontFamily(value: UiFontFamily): FontFamily = when (value) {
    UiFontFamily.SYSTEM_SANS, UiFontFamily.SANS_SERIF -> FontFamily.SansSerif
    UiFontFamily.SERIF -> FontFamily.Serif
    UiFontFamily.MONOSPACE -> FontFamily.Monospace
    UiFontFamily.ROUNDED -> roundedUiFontFamily()
    UiFontFamily.CURSIVE -> FontFamily.Cursive
}

private fun String.displayName(): String = lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
private fun CustomizationPreset.displayName(): String = name.displayName()
