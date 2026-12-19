# Appearance & Customization — Phase 2

**Branch:** `Beta`  
**Phase:** 2 — Compose theme resolution and user-facing controls

## Delivered

- Added the Appearance & Customization panel inside the existing App settings destination.
- Exposed all 37 Phase 1 customization properties through grouped controls: presets, scale/density, nine independent radii, typography, motion/feedback/shadows, and seven semantic color overrides.
- Named presets remain deterministic. The Custom state is selected automatically after editing; it is not offered as a destructive preset that resets the current values.
- Wired the persisted `AppSettings.uiCustomization` snapshot into `DirectorXTheme` at the application root.
- Resolved typography family/weight, overall/text/heading/body/label sizes, line height and letter spacing.
- Resolved the semantic accent, background, surface, card, border and selected-state color overrides while preserving the selected named palette as the fallback.
- Resolved Material shapes, shared buttons/chips/icon buttons, dialogs, bottom sheets, settings category surfaces and editor tool surfaces from their independent radii.
- Applied scale, density, card-padding, toolbar-icon, motion, press-feedback and shadow preferences to the shared chrome/settings consumers.
- Kept the 48 dp minimum touch target intact; customization does not shrink the interactive hit area below the accessibility floor.
- Added deterministic JVM tests for supported color formats, motion policy and shadow policy.
- Updated the tracked-file audit allowlist to reflect the approved modular workflows and the appearance phase audit documents.

## Compatibility boundaries

- Existing `AppearanceMode` palette definitions and the existing theme selector are unchanged in this phase.
- Custom colors are optional. Blank values inherit the selected theme's semantic role.
- UI customization affects application chrome only; it does not alter video pixels, project media, preview rendering or export output.
- Theme-picker relocation is intentionally deferred to the next planned phase, after the customization system is established.

## Verification

The earlier Phase 1 JVM run compiled production and test Kotlin sources, then reported seven unrelated contract/catalog/documentation test failures. The new Phase 2 sources still require a fresh compile/test run on the final Beta head; no passing result is claimed here.
