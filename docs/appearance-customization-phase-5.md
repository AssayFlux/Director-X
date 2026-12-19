# Appearance & Customization — Phase 5: End-to-End Acceptance

**Branch:** `Beta`  
**Scope:** Validate the actual Settings journey, durable preset persistence, reset behavior, and large-text accessibility of the customization destination.

## Delivered

### Stable UI test hooks

- Added stable Compose tags for each named preset chip and the reset action.
- Kept tags in the existing central `DirectorXTestTags` registry; no user-facing copy or preference keys were changed.

### Device-level settings journey

Added `AppearanceCustomizationEndToEndTest` to exercise the production `MainActivity` and Settings UI:

1. Reset customization to a known canonical baseline.
2. Open Settings → Appearance & Customization.
3. Select Compact Studio through the real preset chip.
4. Await the DataStore-backed settings flow and assert the selected preset is persisted.
5. Recreate the Activity and assert the preset remains selected in the repository.
6. Reset customization and assert the full typed model returns to canonical defaults.

### Large-text acceptance

Extended the existing API 37 large-text matrix (200% and 300% system font scale across phone, large-screen and desktop viewport profiles) to enter Appearance & Customization, bring its reset action into view, and run the same surface-bounds, overlap and accessibility checks used by the other critical settings surfaces.

## Acceptance boundaries

- Theme selection and UI customization remain separate persisted preferences.
- Reset affects customization only; it does not reset the selected named theme or unrelated settings.
- System font scale remains additive to the app's typography preferences.
- No theme identifiers or catalogue entries were invented or renamed.
- No FFmpeg/native, signing, security, licensing, production-release or workflow behavior is changed by the feature implementation.

## Verification status

The test coverage is committed, but passing status must come from GitHub Actions on the final Beta head:

- Full JVM QA suite: ` :app:testQaUnitTest `
- API 35 and API 36 connected instrumentation suites.
- API 37 Pixel 6 managed-device QA, including the large-text matrix.

The earlier Phase 4 JVM run was still in progress at the last observation and is not evidence of a pass. Phase 5 is not marked fully verified until the current-head runs complete successfully. Any failure must be triaged from its report and fixed without weakening unrelated regression assertions.
