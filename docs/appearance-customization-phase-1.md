# Appearance & Customization — Phase 1: Data and Persistence

**Branch:** `Beta`  
**Phase:** 1 — typed customization model and persistence foundation  
**Scope:** Data model, safe defaults, normalization, Preferences DataStore mapping, repository APIs, ViewModel state/actions and JVM regression tests.  
**Not included:** Compose theme resolution, visual consumers, settings screen UI, theme-picker relocation or editor layout changes. Those belong to later phases.

## 1. Typed model

Implemented in `app/src/main/java/com/directorx/editor/engine/UiCustomization.kt`.

The immutable `UiCustomization` snapshot includes **37 typed properties**:

- Seven percentage controls: overall, text, buttons, icons, spacing, card padding and toolbar.
- Nine independent radius values: buttons, icon buttons, cards, fields, chips, dialogs, bottom sheets, navigation surfaces and editor panels.
- Font family and weight.
- Letter-spacing, line-height, heading, body and label scales.
- Density, motion style, animation intensity, transition-duration scale, press-feedback style and shadow preferences.
- Seven optional semantic color overrides: primary/secondary accent, background, surface, card, border and selected state.

All percentage values are persisted as integers, avoiding float drift. Color overrides accept only normalized `#RRGGBB` or `#AARRGGBB` values; null means the selected theme remains responsible for that semantic color.

### Validation ranges

| Preference | Accepted range |
|---|---:|
| Overall scale | 85–125% |
| Text scale | 85–130% |
| Button scale | 85–120% |
| Icon scale | 85–125% |
| Spacing scale | 80–125% |
| Card padding scale | 80–125% |
| Toolbar scale | 85–120% |
| Component corner radii | 0–12 dp |
| Letter spacing scale | 75–150% |
| Line height scale | 90–150% |\n| Motion intensity | 0–100% |\n| Transition duration scale | 50–200% |
| Heading/body/label scale | 85–130% |

The 12 dp radius ceiling intentionally preserves the existing source-level geometry policy. Expanding it or adding pill geometry requires a separately reviewed policy change in a later phase.

## 2. Presets

The model provides deterministic default snapshots for:

- Classic — matches today's fixed defaults.
- Compact Studio — compact spacing, padding and control sizes.
- Comfort Studio — larger typography and controls with spacious density.
- Minimal Geometry — restrained 4 dp geometry, no shadow and reduced motion.
- Soft Studio — 12 dp geometry and subtle shadows.
- Custom — explicit user-defined values.

Selecting a preset through the repository writes its complete snapshot atomically. Repository updates automatically mark a snapshot as `CUSTOM` when its values diverge from the selected named preset.

## 3. Persistence

The existing `directorx_settings` Preferences DataStore remains the only source of truth. No new DataStore file or database was introduced.

`AppSettings.uiCustomization` is mapped field-by-field. Missing or invalid enum values use defaults; out-of-range numeric values are clamped; malformed colors are discarded independently without wiping unrelated settings.

Repository API:

- `updateUiCustomization(value)` — normalize and atomically write a complete snapshot.
- `updateCustomizationPreset(preset)` — write the preset's deterministic defaults.
- `resetUiCustomization()` — remove customization keys so the model resolves to original defaults.

Theme selection remains stored separately under the existing `appearance_mode` key. Updating or resetting customization does not change the selected theme or other app preferences.

## 4. ViewModel contract

`SettingsViewModel` exposes a typed `uiCustomization` StateFlow derived from the existing settings stream and provides setter, preset and reset actions. This is the state/action contract for the later Appearance & Customization screen; it does not add placeholder controls or visual behavior in Phase 1.

## 5. Regression coverage

Added `UiCustomizationRepositoryTest.kt` with coverage for:

- Current-appearance defaults and no implicit color overrides.
- Clamping of all numeric families and validation of colors.
- Deterministic, distinct preset defaults.
- Field-by-field fallback for malformed stored enum/color values.
- Full snapshot DataStore round-trip.
- Preset application and reset while preserving theme and unrelated settings.
- Repository-side normalization before persistence.

The existing `SettingsConsumerRatchetTest` sees the typed customization property through the ViewModel's dedicated state stream. Visual behavior tests will be added when the resolver and UI consumers are implemented in later phases.

## 6. Compatibility and safety

- Existing `AppearanceMode` values and legacy parsing are unchanged.
- No theme definitions, names or selectable theme count were changed.
- Existing DataStore file name and migration path are unchanged.
- New preferences have defaults matching the current appearance.
- UI customization is explicitly scoped to application chrome; media pixels, editor content and export output are outside this model.
- Existing system font scaling and 48 dp touch-target requirements remain constraints for the future UI consumer.

## 7. Validation status

Source changes and tests are committed on Beta. The GitHub connector available for this task can read and write repository contents and inspect Actions runs, but it does not expose a workflow-dispatch operation. Therefore the JVM suite could not be started directly from this session. Do not interpret source review as a passing Gradle build. Run `bash ./gradlew --no-daemon :app:testQaUnitTest` on Beta before treating Phase 1 as CI-verified.
