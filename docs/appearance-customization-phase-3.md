# Appearance & Customization — Phase 3: Settings Destination Migration

**Branch:** `Beta`  
**Scope:** Dedicated Appearance & Customization settings destination, theme-picker relocation, navigation and regression coverage.

## Delivered

- Added a dedicated **Appearance & Customization** category to the Settings overview.
- Moved the existing theme selector out of **App & Preferences** into the new destination.
- Moved the Phase 2 customization controls into the same destination, below the theme selector.
- Kept the existing theme-selection callback and DataStore preference key unchanged. Selecting a theme still calls `SettingsViewModel.setAppearanceMode()` and persists through the existing repository.
- Kept customization actions and persistence unchanged: preset, individual edits and reset still use the Phase 1 ViewModel/repository contract.
- Left App & Preferences focused on application-level settings; no duplicate theme picker or customization panel remains there.
- Added stable Compose test tags for the new category, theme selector region and customization region.
- Updated the Settings navigation regression test to cover the new destination and confirm the App category remains independently navigable.
- Added Spanish strings for the new destination title and description.

## Theme catalogue integrity

The current Beta source exposes ten distinct selectable palette entries in `DirectorXThemeDefaults.availableThemes`. The enum also retains legacy identifiers, and the repository documents Vintage Cream / High Contrast Cream compatibility labels, but the legacy identifiers normalize to existing modes and are not two additional distinct palettes.

This phase deliberately does not invent two themes, relabel duplicates as new themes, change persisted enum names, or weaken the existing distinctness test. The reported 12-theme product expectation remains a catalogue-reconciliation item requiring the two missing theme definitions or a historical/source reference. All currently selectable palette identities remain available in the new destination.

## Compatibility and preservation

- No appearance preference key, enum identifier, palette definition or palette resolver behavior was changed.
- Existing theme values and customization values remain independent.
- The new category is navigational only; it does not reset or migrate saved settings.
- Existing App, Export, Editing, AI & Project Storage and Membership destinations remain available.
- No FFmpeg/native, signing, security, licensing or production workflow files were changed.

## Verification

- Added/updated the Compose navigation regression to assert the dedicated category contains both the theme selector and customization panel, and that App & Preferences still contains its editor settings.
- The first Phase 2 compile run exposed missing `LocalUiCustomization` imports; those were added. A subsequent compile exposed that the pure shadow-elevation resolver was unnecessarily marked `@Composable`; the annotation has now been removed and its existing unit tests can call the resolver directly.
- A fresh full JVM QA run on the final Phase 3 head is required before this phase can be marked build-verified. No passing Gradle build or device instrumentation result is claimed by this source record.
