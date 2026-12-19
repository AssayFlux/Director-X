# Appearance & Customization — Stage 6: Accessibility and Finish

**Branch:** `Beta`  
**Scope:** Final usability hardening of custom semantic colors, clear invalid-input feedback, and deterministic accessibility regression coverage.

## Delivered

### Contrast-safe custom colors

- Centralized customized foreground selection in `resolveReadableCustomizationText`.
- Composites translucent user-selected surface colors over their corresponding palette fallback before evaluating contrast; this avoids evaluating an alpha color as if it were opaque.
- Keeps the preferred semantic foreground when it already meets WCAG AA's 4.5:1 text contrast target.
- When it does not, selects whichever of opaque black or white gives the stronger contrast.
- Applies the resolver to the customized background, surface, card, accent, secondary accent and selected-state Material foreground roles, including the surface-variant and action-container labels.

### Color editor feedback

- Added inline validation to all seven optional custom color fields.
- Accepts only `#RRGGBB` and `#AARRGGBB`; invalid drafts remain visible with an explanatory error and are not persisted.
- Clearing a field restores inheritance from the selected theme.
- Added stable tags for all color inputs to support robust UI testing.

### Regression coverage

- JVM tests cover a range of dark, light, saturated and mid-tone surfaces, checking that resolved text reaches at least 4.5:1.
- Added an alpha-compositing regression so translucent overrides are evaluated against their actual palette-backed surface.
- Android Compose instrumentation checks invalid input, valid input commit and clearing back to theme inheritance.

## Compatibility boundaries

- Existing theme palette identities, theme identifiers, preference keys and DataStore schema remain unchanged.
- No automatic palette replacement, media-pixel transformation or export behavior is introduced.
- No workflow definitions, FFmpeg/native build behavior, signing, security or release configuration is changed.
- The source catalogue remains ten distinct selectable themes. The previously documented 12-theme expectation still requires the two missing definitions or a historical reference; this stage does not fabricate duplicate palettes.

## Verification gate

- The first Stage 5 API 37 attempt exposed a Kotlin trailing-lambda binding regression in the preset/typography/motion choice helper. The optional test-tag parameter was moved before the callback so existing trailing-lambda call sites resolve to `onSelected` again. The corrected source is included in the current Stage 6 verification runs.

Stage 6 implementation and regression coverage are committed on Beta. A final clean-head JVM and device run is required before marking the stage CI-verified. In particular, the API 37 managed-device run must include the existing large-text matrix and the new color-input instrumentation. Earlier runs were queued or still in progress and are not treated as passes.
