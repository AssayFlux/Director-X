# Appearance & Customization — Phase 0 Repository Audit

**Repository:** `AssayFlux/Director-X`  
**Audit branch:** `Beta`  
**Baseline branch:** `Alpha`  
**Baseline commit:** `41bd942b9d2bc5d41babf15787f41f8b3c54e721`  
**Audit date:** 2026-12-19  
**Phase:** 0 — discovery, inventory, constraints and implementation baseline  
**Implementation status:** No application code changed in this phase.

## 1. Executive findings

The repository already has a centralized Compose appearance system, semantic color roles, shared design tokens, a DataStore-backed settings repository, and existing appearance/accessibility regression tests. The customization feature should extend these systems rather than replace them.

The largest implementation constraint is that the current checked-in source does **not** expose 12 selectable themes:

- `DirectorXThemeDefaults.availableThemes` contains **10** entries.
- `DirectorXAppearancePolicyTest.appearanceMenuOffersTenDistinctThemes()` explicitly asserts 10 selectable, distinct themes.
- `AppearanceMode` contains 13 enum identifiers: 10 current selectable identifiers plus 3 legacy identifiers (`HIGH_CONTRAST`, `DARK`, `HIGH_CONTRAST_DARK`).
- The Settings dropdown is populated directly from `availableThemes`, so it currently offers 10 entries.
- The legacy identifiers are not extra selectable entries. The current source maps them through compatibility logic; the Settings label function marks them as legacy.

This is a verified source-level discrepancy with the stated 12-theme product requirement. **Do not silently treat legacy enum identifiers as two missing themes, do not delete or rename anything, and do not invent two new themes.** Before implementation changes the catalogue, reconcile the two additional themes against the user's expected names, previous app build/screenshots, or historical source. Until that is resolved, preserve all current theme identifiers and all 10 currently selectable palettes.

## 2. Audited source map

| Area | Source | Current responsibility |
|---|---|---|
| Settings model and persistence | `app/src/main/java/com/directorx/editor/engine/SettingsRepository.kt` | `AppSettings`, `AppearanceMode`, Preferences DataStore keys, validation, appearance persistence and startup cache |
| Settings UI | `app/src/main/java/com/directorx/editor/ui/settings/SettingsScreen.kt` | Settings category navigation and current appearance dropdown |
| Settings actions | `app/src/main/java/com/directorx/editor/ui/settings/SettingsViewModel.kt` | ViewModel-to-repository update methods |
| Theme and palette resolver | `app/src/main/java/com/directorx/editor/ui/theme/Theme.kt` | Palette definitions, semantic colors, Material color scheme, typography and Compose shapes |
| Shared UI tokens | `app/src/main/java/com/directorx/editor/ui/theme/Tokens.kt` | Spacing, radius, elevation, motion and touch-target tokens |
| Shared chrome | `app/src/main/java/com/directorx/editor/ui/theme/AppChrome.kt` | Shared buttons, cards, chips, icon controls, dialogs and section headers |
| Root theme application | `app/src/main/java/com/directorx/editor/MainActivity.kt` | Collects settings, applies `DirectorXTheme`, synchronizes system-bar appearance |
| Theme policy tests | `app/src/test/java/com/directorx/editor/ui/theme/DirectorXAppearancePolicyTest.kt` | Theme count/distinctness, legacy resolution, contrast and radius invariants |
| Semantic source policy | `app/src/test/java/com/directorx/editor/ui/theme/SemanticThemeSourcePolicyTest.kt` | Prevents raw palette bypasses and oversized rounded geometry |
| Settings consumer ratchet | `app/src/test/java/com/directorx/editor/engine/SettingsConsumerRatchetTest.kt` | Detects persisted settings without a source-level consumer |
| Repository tests | `app/src/test/java/com/directorx/editor/engine/SettingsRepositoryTest.kt` | Invalid-value fallback, migration and settings-store behavior |
| Runtime appearance test | `app/src/androidTest/java/com/directorx/editor/DirectorXAppearanceSwitchTest.kt` | Live theme switching and semantic/shared chrome updates |
| Large text test | `app/src/androidTest/java/com/directorx/editor/LargeTextLayoutTest.kt` | 200%/300% system font scale on phone, large-screen and desktop viewports |
| Editor smoke/accessibility | `app/src/androidTest/java/com/directorx/editor/DirectorXSmokeTest.kt` | Editor interaction and accessibility checks, including high-contrast modes |

## 3. Theme catalogue audit

### 3.1 Current selectable themes

The current `availableThemes` list, in source order, is:

1. Primary Brand
2. Midnight Cinema
3. Forest Atelier
4. Burgundy Editorial
5. Ocean Studio
6. Graphite Luxe
7. Sandstone
8. Lavender Film
9. Copper Studio
10. Arctic Minimal

The palette resolver has dedicated branches for the nine non-default selectable themes; Primary Brand uses the default/fallback palette. The source comment describes the catalogue as ten independent palettes.

### 3.2 Compatibility identifiers

The enum additionally contains:

- `HIGH_CONTRAST`
- `DARK`
- `HIGH_CONTRAST_DARK`

These are documented in source as legacy persisted identifiers. `resolveMode()` maps them to Primary Brand for the base palette, while high-contrast handling can alter semantic accessibility treatment. The Settings display-label function labels these values as legacy; they are not in `availableThemes`.

The repository comment refers to Vintage Cream and High Contrast Cream in the history/compatibility description, but the current selector does not expose them as separate entries. This is why the source count cannot substantiate the requested 12.

### 3.3 Preservation rules

- Keep every existing enum identifier stable; persisted strings are compatibility contracts.
- Keep current palette definitions and semantic role behavior intact.
- Do not reuse an existing identifier for a different visual identity.
- Do not delete legacy parsing or compatibility paths as part of customization.
- Reconcile the two expected additional themes before any catalogue-count change.
- Update count/distinctness/accessibility tests only after the verified catalogue is agreed; never weaken the test merely to make a count pass.

## 4. Current appearance architecture

### 4.1 Theme resolution

`Theme.kt` centralizes:

- `DirectorXThemeDefaults.availableThemes`
- Palette selection and legacy resolution
- `DirectorXSemanticColors` and `LocalDirectorXColors`
- Material 3 `ColorScheme`
- Semantic accent contrast adjustment
- Static Director X typography
- Static Material 3 shapes
- Root `DirectorXTheme` composition

`MainActivity` collects `AppSettings.appearanceMode` and wraps the app content in `DirectorXTheme`. It also uses the selected semantic background to synchronize status/navigation bar icon contrast and colors.

This is the correct integration point for a resolved appearance configuration. Avoid introducing a second root theme wrapper or parallel palette registry.

### 4.2 Current settings location

`SettingsScreen.kt` currently defines five categories: Export, Editing, AI/Storage, App and Membership.

The appearance dropdown is inside the App category. It reads `DirectorXThemeDefaults.availableThemes` and writes the selected value through `SettingsViewModel.setAppearanceMode()`.

The requested later relocation should therefore be a deliberate Settings navigation change: add an Appearance & Customization destination, move the existing theme picker into it, and remove the old selector only after the new destination is complete and verified. Do not keep two independent theme selectors.

### 4.3 Persistence and startup

`SettingsRepository.kt` already owns a Preferences DataStore named `directorx_settings` and maps preferences into the `AppSettings` data class.

Appearance has:
- A typed `AppearanceMode` property in `AppSettings`.
- A string preference key, `appearance_mode`.
- Invalid/unknown value fallback to Primary Brand.
- Legacy identifier parsing.
- A small SharedPreferences bootstrap mirror used to render the saved appearance on the first Compose frame before DataStore emits.

`SettingsViewModel` delegates appearance updates to `SettingsRepository.updateAppearanceMode()`. That method writes DataStore and refreshes the startup cache.

**Architecture decision:** add customization preferences to this existing repository/DataStore and typed settings flow. Do not create another settings store. Keep the startup mirror narrowly scoped to the information needed for first-frame theme resolution; do not turn it into a second source of truth.

## 5. Existing design tokens and constraints

### 5.1 Tokens already present

`Tokens.kt` defines:

- Spacing: 2, 4, 8, 12, 16, 20, 24 and 32 dp.
- Radius: 4, 6, 8, 10 and 12 dp (with the top-level token capped at 12 dp).
- Elevation: 0, 1, 3, 6 and 8 dp.
- Motion easing and 120, 200, 280 and 400 ms duration constants.
- Touch targets: 48 dp minimum and 56 dp comfortable.

These existing tokens are a useful foundation, but they are currently fixed values rather than a user-resolved customization configuration.

### 5.2 Shape policy is currently restrictive

Two source-level tests enforce a 12 dp maximum:

- `DirectorXAppearancePolicyTest.radiusTokensStayWithinProfessionalGeometryCap()`
- `SemanticThemeSourcePolicyTest.roundedGeometryStaysWithinTheTwelveDpScale()`

The semantic source policy explicitly describes the allowed radius scale as 0/4/6/8/10/12 dp and rejects capsule/pill-style geometry in the token documentation.

The shared chrome also uses explicit shape arguments in multiple places. Examples include `DirectorXPrimaryButton`, `DirectorXSecondaryButton`, `DirectorXHeroCard`, chips, icon controls and dialog icon surfaces.

**Implementation implication:** shape customization must be designed against this existing geometry policy. A safe first implementation can expose square-to-rounded radius choices within 0–12 dp, with separate component-family values. A pill option or radii above 12 dp would be a deliberate design-policy change requiring explicit product approval and corresponding test/policy updates—not an accidental side effect.

### 5.3 Typography is static today

`Theme.kt` defines a fixed `DirectorXTypography` with Sans Serif body/labels, Serif display/headline styles, fixed font weights, font sizes, line heights and letter spacing. `DirectorXTheme` always supplies this fixed typography.

There is no existing user-facing typography customization model. Future customization should derive a complete, internally consistent Material typography set from the baseline rather than scaling only a few text styles. It must continue to respect Android system font scaling and the existing large-text behavior.

### 5.4 Shared chrome is partly centralized, not fully token-driven

`AppChrome.kt` centralizes high-value components, but some dimensions, padding, icon sizes, minimum heights and shape choices are explicit in component implementations. This is a strong migration seam: update shared components first and keep their public APIs stable where possible.

Do not assume that changing `MaterialTheme.shapes` alone will update every component; several shared components pass explicit `RoundedCornerShape` values.

## 6. Existing safeguards and regression coverage

| Existing guard | What it protects | Customization implication |
|---|---|---|
| Appearance policy test | 10 distinct selectable palettes, legacy behavior and contrast | Reconcile catalogue before changing count; extend coverage to every verified theme |
| Semantic source policy | Semantic color use, fixed content-color allowlist and radius ceiling | Preserve semantic roles; distinguish app chrome from media-content colors |
| Settings consumer ratchet | Settings properties must have a consumer beyond the settings screen/repository | Every new setting must change real UI behavior, not just persist/display |
| Settings repository tests | Invalid values fall back safely; settings migration retains old data | Add typed parsing, clamping, defaults and migration tests for customization |
| Appearance switch instrumentation | Live theme changes update semantic colors/shared chrome | Extend to live customization changes and combinations |
| Large text instrumentation | 2x/3x system font scale across three viewport classes | Test custom text scale together with system font scale |
| Editor smoke tests | Editor interactions and accessibility checks | Run after component geometry changes |
| Existing touch-target tokens/semantics | 48 dp minimum target baseline | Visual scaling must not shrink the actual interactive target below accessibility requirements |

The source-level ratchet is useful but not sufficient on its own: it can detect a setting without a consumer, but it cannot prove that a consumer does not read and then discard/override the value. Runtime behavior tests remain required.

## 7. Editor-specific boundaries

The editor UI is a large, modular Compose surface under `app/src/main/java/com/directorx/editor/ui/editor/`. Relevant areas include:

- `EditorScreen.kt`, `AdaptiveEditorLayout.kt`, `EditorPreviewTimelineLayout.kt`
- `PreviewPanel.kt`, `DesktopSidebar.kt`, `ToolPanel.kt`
- `Timeline.kt`, `TimelineChrome.kt`, `TimelineDrawing.kt`, `TimelineEditing.kt`
- `TimelineClipLayout.kt`, `TimelineInteractionPolicy.kt`, `TimelineToolbar.kt`, `TimelineTrimControls.kt`
- `TransformOverlay.kt`, `CaptionPreviewOverlay.kt`, `MotionPathOverlay.kt`

The source already separates some timeline interaction and layout policies. Customization must not mutate the editor's content-coordinate systems.

**Safe to customize:** surrounding chrome, panel/card surfaces, toolbar button shape, icon presentation, text styles, non-semantic spacing, and panel density where layout constraints permit.

**Protected:** clip time-to-pixel mapping, playhead and trim coordinates, snapping thresholds, gesture hit testing, transform/overlay coordinate mapping, media preview pixels, waveform/scope signal colors, caption/video content, and export/render output.

Any scaling applied to editor controls must preserve minimum hit targets and must not silently change gesture semantics or timeline geometry. Treat timeline track height as an editing/layout behavior with existing semantics, not as a generic UI-density preference.

## 8. Phase 1 implementation decisions prepared by this audit

1. **One immutable customization model.** Strongly typed enums for shape families, density, font choices and motion preferences; validated numeric values for scale/radius/spacing; nullable color overrides only where explicitly supported.
2. **One persistence source.** Extend `AppSettings` and existing DataStore mapping/update methods. Define defaults to reproduce today's UI exactly.
3. **One resolved appearance object.** Resolve selected theme + customization into semantic colors, typography, shapes, dimensions, motion and density. Provide it through the existing root Compose theme/composition locals.
4. **Theme identity is independent.** Keep theme selection separate from optional per-role overrides. A reset of customization must not unexpectedly change the selected theme unless the user chooses a full appearance reset.
5. **Shared components first.** Migrate `AppChrome.kt` and Material theme shapes/typography before sweeping feature screens.
6. **Accessibility is a hard constraint.** Preserve 48 dp minimum touch targets, system font scale, contrast guarantees, focus/selected/disabled states and reduced-motion behavior.
7. **Editor boundary is explicit.** Customize UI chrome, not media pixels, render/export output or timeline coordinate math.
8. **Theme catalogue is a prerequisite gate.** Resolve the user's 12-theme expectation before any catalogue migration or UI relocation.

## 9. Proposed implementation sequence after Phase 0

1. Resolve the 10-versus-12 catalogue discrepancy and record the canonical theme inventory.
2. Design the typed customization schema, defaults, ranges and reset semantics.
3. Add DataStore persistence, validation and repository/ViewModel APIs.
4. Implement the resolved appearance engine and token derivation.
5. Migrate shared chrome components and add component-level tests.
6. Build the Appearance & Customization Settings destination with live preview and reset.
7. Move the existing verified theme picker into that destination and remove its old location.
8. Migrate editor chrome in bounded groups, protecting editing/rendering behavior.
9. Run unit, instrumentation, accessibility, screenshot/regression and existing CI checks.

## 10. Baseline status and limitations

- The audit used the GitHub source at Alpha commit `41bd942b9d2bc5d41babf15787f41f8b3c54e721`.
- Beta was created from that exact Alpha commit before this report was added.
- Source files were inspected; no Kotlin, Gradle, resource, workflow or existing test files were modified.
- Tests listed above were inspected as existing safeguards; they were **not executed** during this source-only Phase 0 audit.
- No emulator screenshot baseline or local Gradle build was produced in this phase.
- The report records the current source truth, not an assertion about a different installed APK or an uninspected historical build.

## 11. Phase 0 exit checklist

- [x] Create isolated Beta branch from current Alpha.
- [x] Inventory current theme enum, selectable list, palette resolver and Settings selector.
- [x] Identify and document the 10-versus-12 discrepancy.
- [x] Map Settings UI, ViewModel, repository, DataStore and startup appearance flow.
- [x] Map theme, semantic colors, typography, shapes, shared chrome and design tokens.
- [x] Identify existing contrast, radius, source-policy, settings-consumer and accessibility tests.
- [x] Identify editor surfaces and protected coordinate/rendering boundaries.
- [x] Record implementation architecture and migration order.
- [x] Keep application implementation untouched.
- [ ] Reconcile the two additional expected themes before Phase 1 changes the theme catalogue.

**Phase 0 is complete as a repository audit and baseline. The unresolved theme-count reconciliation is a documented product/source discrepancy and a gate for catalogue-changing work, not a reason to block the independent customization architecture work indefinitely.**
