# Stage 1 — Core Reliability and Android Acceptance

**Current status:** Partially integrated into Alpha; not yet CI-verified.  
**Alpha merge:** PR #53, merge commit `9b04a99fc38375be723f95819b815a94ca1dcada`.  
**Current follow-up:** `fix/stage1-import-retry-and-docs` (review branch; not merged).

## Integrated through PR #53

- Ten clean Stage 1 files/policies/tests.
- Nine source/test/workflow files reconciled where edits did not overlap.
- Historical assets and stale branding material excluded.
- Seven overlap-sensitive files were retained from the then-current Alpha rather than copied wholesale: MainActivity, QaTimelineGestureTest, EditorPreviewTimelineLayout, EditorScreen, ToolPanel, ProjectListScreen and EditorPreviewLayoutContractTest.

## Newly confirmed regression

PR #53's exact workflow run [49776477407](https://github.com/AssayFlux/Director-X/actions/runs/49776477407) failed because `ProjectListScreen.kt` passed a zero-argument callback to `createProjectFromImports`, whose `onFinished` contract is `(Boolean) -> Unit`. The ViewModel's Boolean distinguishes a committed import from a retryable failure. The screen also lacked the failure banner/retry-token flow expected by the integrated contract test.

The follow-up branch restores:
- Boolean-aware completion handling.
- In-memory retry state and monotonically incremented retry token.
- A visible retry affordance for failed incoming media imports.
- Stable share/project identity so retry after a commit can open the already-created project rather than duplicate it.
- Alpha's durable pending-share store and existing document-import preview/commit/dismiss paths.

This fix is not yet merged and must pass the complete workflow on its exact candidate SHA.

## Remaining Stage 1 review

The seven overlap-sensitive files still need a three-way semantic review. Do not replace current Alpha files wholesale with the historical Stage 1 versions. Port only changes that remain necessary and compatible with newer preview, navigation, project-import, accessibility and document-import code.

## Acceptance gates

- [ ] JVM suite.
- [ ] QA APK assembly and native alignment.
- [ ] Static analysis, lint, repository and supply-chain checks.
- [ ] API 35 instrumentation.
- [ ] API 36 instrumentation.
- [ ] API 37 managed-device acceptance.
- [ ] Process-death and retry tests for incoming shares.
- [ ] Editor lifecycle, touch target and preview recovery acceptance.

The previous Stage 1 run did not execute the complete test suites because compilation failed. No stage completion claim is made here.
