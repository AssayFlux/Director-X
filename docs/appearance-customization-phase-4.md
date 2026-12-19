# Appearance & Customization — Phase 4: Hardening and Verification

**Branch:** `Beta`  
**Scope:** Close implementation gaps found during the Phase 3 QA review, strengthen deterministic resolver coverage, and record the complete verification boundary.

## Delivered

### Persistence/default parity

- Aligned every missing-key fallback in `mapPreferencesToUiCustomization` with the canonical `UiCustomization()` defaults.
- Corrected button, icon-button, chip, navigation and editor-panel radii so a clean install, a partially populated store and a reset all resolve to the same documented baseline.
- Expanded the repository regression to assert dialog and bottom-sheet radii as well as the other component families.
- This also fixes reset behavior: removing customization keys now reconstructs the exact canonical default snapshot without affecting the selected theme or unrelated settings.

### Deterministic theme resolvers

- Extracted Material shape construction into the pure `customizationShapes` resolver.
- Exposed the pure typography resolver at module scope for focused JVM verification; it remains an implementation detail of the theme module rather than a UI-facing API.
- Added resolver tests for independent heading/body/label scale families, font family and weight, line height, letter spacing, and each Material shape family.
- Kept the existing selected palette, semantic color roles, 12 dp geometry ceiling, system font scaling and minimum touch-target policy intact.

## Verification review

The previous Phase 3 QA run compiled production and test sources and executed 2,001 tests, with 21 failures. The failures span several pre-existing repository contracts and Robolectric/Compose tests, not just Appearance & Customization. The run was against commit `1ad78ce297cc8e4bae77bea305aa307c881008d9`, not the current Phase 3 head.

The run exposed these groups:

- Appearance customization repository defaults/reset parity — corrected in this phase.
- Compose/Robolectric failures in visual verification, gesture accessibility, crash-report banner, dashboard and shared-button tests — require a fresh run against the current head to distinguish runtime/environment failures from code regressions.
- Dependency freshness evidence — the committed snapshot needs its authoritative review refreshed.
- Existing UI literal-budget, incoming-share lifecycle, AI tool requirements, FFmpeg model documentation and corrupt-store recovery assertions — outside the Appearance feature boundary and must not be weakened or silently rewritten as part of this phase.

## Explicit non-regression boundaries

- No new palette identities were invented. The current source still exposes ten distinct selectable themes; the two-theme catalogue discrepancy remains a separately documented product-input requirement.
- No existing theme enum identifiers or persisted preference keys were renamed.
- Customization remains limited to application chrome and does not affect media pixels, preview rendering or export output.
- No FFmpeg/native, signing, security, licensing, production-release or workflow behavior was changed.

## Completion gate

Source implementation and focused regression coverage are committed on Beta. **This phase is not marked CI-verified** until the complete `bash ./gradlew --no-daemon :app:testQaUnitTest` suite passes on the final Beta head and the Android instrumentation checks for live appearance switching and large-text layouts are run. A source review or successful compilation alone is not a passing end-to-end gate.
