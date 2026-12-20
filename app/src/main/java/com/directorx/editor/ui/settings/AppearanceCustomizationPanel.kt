package com.directorx.editor.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import kotlin.math.atan2
import kotlin.math.min
import kotlin.math.PI
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.directorx.editor.R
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
import com.directorx.editor.ui.DirectorXTestTags
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AppearanceCustomizationPanel(
    value: UiCustomization,
    onChange: (UiCustomization) -> Unit,
    onPreset: (CustomizationPreset) -> Unit,
    onReset: () -> Unit,
) {
    val colors = LocalDirectorXColors.current
    val customization = value
    val layoutScale = customization.overallScalePercent / 100f *
        customization.spacingScalePercent / 100f *
        when (customization.density) {
            UiDensity.COMPACT -> 0.9f
            UiDensity.STANDARD -> 1f
            UiDensity.SPACIOUS -> 1.1f
        }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp * layoutScale), modifier = Modifier.fillMaxWidth()) {
        CustomizationGroup("Quick presets", "Presets are starting points. Editing any value switches the selection to Custom.") {
            EnumChoices(
                selected = value.preset.name,
                options = CustomizationPreset.entries.filterNot { it == CustomizationPreset.CUSTOM }.map { it.name },
                onSelected = { name -> onPreset(CustomizationPreset.valueOf(name)) },
                testTagPrefix = DirectorXTestTags.SETTINGS_CUSTOMIZATION_PRESET_PREFIX,
            )
            Text(stringResource(R.string.appearance_current_format, value.preset.displayName()), color = colors.subtext)
        }
        CustomizationGroup("Scale & density", "Adjust the overall interface and individual control families.") {
            CustomizationSlider("Overall interface", value.overallScalePercent, 85..125) { onChange(value.copy(overallScalePercent = it)) }
            CustomizationSlider("Text", value.textScalePercent, 85..130) { onChange(value.copy(textScalePercent = it)) }
            CustomizationSlider("Buttons", value.buttonScalePercent, 85..120) { onChange(value.copy(buttonScalePercent = it)) }
            CustomizationSlider("Icons", value.iconScalePercent, 85..125) { onChange(value.copy(iconScalePercent = it)) }
            CustomizationSlider("Spacing", value.spacingScalePercent, 80..125) { onChange(value.copy(spacingScalePercent = it)) }
            CustomizationSlider("Card padding", value.cardPaddingScalePercent, 80..125) { onChange(value.copy(cardPaddingScalePercent = it)) }
            CustomizationSlider("Toolbar", value.toolbarScalePercent, 85..120) { onChange(value.copy(toolbarScalePercent = it)) }
            EnumChoices(value.density.name, UiDensity.entries.map { it.name }) { onChange(value.copy(density = UiDensity.valueOf(it))) }
        }
        CustomizationGroup("Component shapes", "Set independent corner radii. 0 dp is square; 12 dp is the current maximum.") {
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
        CustomizationGroup("Typography", "Font preferences apply to Material typography throughout the app.") {
            Text(stringResource(R.string.appearance_font_family), color = colors.text)
            EnumChoices(value.fontFamily.name, UiFontFamily.entries.map { it.name }) { onChange(value.copy(fontFamily = UiFontFamily.valueOf(it))) }
            Text(stringResource(R.string.appearance_font_weight), color = colors.text)
            EnumChoices(value.fontWeight.name, UiFontWeight.entries.map { it.name }) { onChange(value.copy(fontWeight = UiFontWeight.valueOf(it))) }
            CustomizationSlider("Letter spacing", value.letterSpacingScalePercent, 75..150) { onChange(value.copy(letterSpacingScalePercent = it)) }
            CustomizationSlider("Line height", value.lineHeightScalePercent, 90..150) { onChange(value.copy(lineHeightScalePercent = it)) }
            CustomizationSlider("Headings", value.headingScalePercent, 85..130) { onChange(value.copy(headingScalePercent = it)) }
            CustomizationSlider("Body text", value.bodyScalePercent, 85..130) { onChange(value.copy(bodyScalePercent = it)) }
            CustomizationSlider("Labels", value.labelScalePercent, 85..130) { onChange(value.copy(labelScalePercent = it)) }
        }
        CustomizationGroup("Motion & effects", "Reduce or remove interface motion independently of video playback and export.") {
            Text(stringResource(R.string.appearance_motion), color = colors.text)
            EnumChoices(value.motion.name, UiMotion.entries.map { it.name }) { onChange(value.copy(motion = UiMotion.valueOf(it))) }
            CustomizationSlider("Motion intensity", value.motionIntensityPercent, 0..100) { onChange(value.copy(motionIntensityPercent = it)) }
            CustomizationSlider("Transition duration", value.transitionDurationScalePercent, 50..200) { onChange(value.copy(transitionDurationScalePercent = it)) }
            Text(stringResource(R.string.appearance_press_feedback), color = colors.text)
            EnumChoices(value.pressFeedback.name, UiPressFeedback.entries.map { it.name }) { onChange(value.copy(pressFeedback = UiPressFeedback.valueOf(it))) }
            Text(stringResource(R.string.appearance_shadows), color = colors.text)
            EnumChoices(value.shadow.name, UiShadow.entries.map { it.name }) { onChange(value.copy(shadow = UiShadow.valueOf(it))) }
        }
        CustomizationGroup("Color overrides", "Leave a field blank to inherit that color from the selected theme. Enter #RRGGBB or #AARRGGBB.") {
            CustomizationColorField("Primary accent", value.accentColorHex, "accent") { onChange(value.copy(accentColorHex = it)) }
            CustomizationColorField("Secondary accent", value.secondaryAccentColorHex, "secondary-accent") { onChange(value.copy(secondaryAccentColorHex = it)) }
            CustomizationColorField("Background", value.backgroundColorHex, "background") { onChange(value.copy(backgroundColorHex = it)) }
            CustomizationColorField("Surface", value.surfaceColorHex, "surface") { onChange(value.copy(surfaceColorHex = it)) }
            CustomizationColorField("Card", value.cardColorHex, "card") { onChange(value.copy(cardColorHex = it)) }
            CustomizationColorField("Border", value.borderColorHex, "border") { onChange(value.copy(borderColorHex = it)) }
            CustomizationColorField("Selected state", value.selectedColorHex, "selected") { onChange(value.copy(selectedColorHex = it)) }
        }
        androidx.compose.material3.TextButton(
            onClick = onReset,
            modifier = Modifier.fillMaxWidth().testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_RESET),
        ) {
            Text(stringResource(R.string.appearance_reset_customization))
        }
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
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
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
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) {
        OutlinedTextField(
            value = draft,
            onValueChange = { candidate ->
                draft = candidate
                if (candidate.isBlank()) onCommit(null)
                else if (candidate.matches(Regex("^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$"))) onCommit(candidate)
            },
            modifier = Modifier.weight(1f).testTag(DirectorXTestTags.SETTINGS_CUSTOMIZATION_COLOR_PREFIX + testTagSuffix),
            label = { Text(label) },
            singleLine = true,
            isError = !valid,
            supportingText = {
                Text(if (valid) "Blank = theme default" else "Use #RRGGBB or #AARRGGBB.")
            },
        )
        CustomizationHueWheel(
            selectedHex = draft.takeIf { it.matches(Regex("^#(?:[0-9a-fA-F]{6}|[0-9a-fA-F]{8})$")) },
            onColorSelected = { hex -> draft = hex; onCommit(hex) },
        )
    }
}

@Composable
private fun CustomizationHueWheel(
    selectedHex: String?,
    onColorSelected: (String) -> Unit,
) {
    val wheelColors = listOf(
        Color.Red, Color.Yellow, Color.Green, Color.Cyan,
        Color.Blue, Color.Magenta, Color.Red,
    )
    fun selectAt(point: Offset, size: androidx.compose.ui.geometry.Size) {
        val center = Offset(size.width / 2f, size.height / 2f)
        val hue = ((atan2(point.y - center.y, point.x - center.x) * 180f / PI.toFloat()) + 360f) % 360f
        val argb = Color.hsv(hue, 0.88f, 0.92f).toArgb()
        val hex = "#%06X".format(argb and 0x00FFFFFF)
        onColorSelected(hex)
    }
    Canvas(
        modifier = Modifier
            .size(76.dp)
            .pointerInput(Unit) {
                detectTapGestures { point -> selectAt(point, this.size.toSize()) }
            }
            .pointerInput(Unit) {
                detectDragGestures { change, _ ->
                    selectAt(change.position, this.size.toSize())
                    change.consume()
                }
            },
    ) {
        val radius = min(size.width, size.height) * 0.46f
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(brush = Brush.sweepGradient(wheelColors), radius = radius, center = center)
        drawCircle(color = Color(0xFF777777), radius = radius, center = center, style = Stroke(width = 1.dp.toPx()))
        drawCircle(color = Color.White, radius = radius * 0.60f, center = center)
        selectedHex?.let { hex ->
            val digits = hex.removePrefix("#").takeLast(6)
            val selected = runCatching { Color(0xFF000000.toInt() or digits.toLong(16).toInt()) }.getOrDefault(Color.Gray)
            drawCircle(color = selected, radius = radius * 0.43f, center = center)
        }
    }
}

private fun String.displayName(): String = lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }
private fun CustomizationPreset.displayName(): String = name.displayName()
