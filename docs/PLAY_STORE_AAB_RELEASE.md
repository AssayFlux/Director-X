# Google Play AAB release workflow

The AAB build is an optional job in `.github/workflows/director-x-acceptance.yml`, not a separate `android-release-aab.yml` workflow. It builds/signs an Android App Bundle; it does not upload to Play Console, complete declarations or publish a release.

## Current status — 12 December 2026

**NO-GO: do not use the current Alpha head as a Play release candidate.**

- Reviewed Alpha source: `ac334ea02c2fea30d426940ae15043c61dba3143`.
- Latest acceptance run [48985898987](https://github.com/AssayFlux/Director-X/actions/runs/48985898987): JVM, CodeQL, repository policy, native advisory and QA APK alignment passed; API 35 ran 57 tests with 6 failures; API 37 recorded 52 passed, 10 failed and 1 known-assumption.
- The signed-AAB job was skipped in that run. It produced no AAB or AAB SHA-256 evidence.
- The workflow dispatch input is `build_release_aab`; it does not currently require a reviewed immutable ref or protected Environment approval. Signing secrets are job-scoped. Issue [#12](https://github.com/AssayFlux/Director-X/issues/12) blocks production signing until this trust boundary is fixed.
- QA APK 16 KB alignment passed, but the exact release AAB and bundle-derived APK splits still need 16 KB alignment and installability verification. See issue [#18](https://github.com/AssayFlux/Director-X/issues/18).
- Preserve the owner's previously supplied AAB SHA-256/build procedure. The FFmpeg native AAR checksum is a separate artifact checksum and must not be substituted.

## Signing setup

The workflow expects these GitHub Actions secrets:

| Secret | Purpose |
|---|---|
| `DIRECTORX_KEYSTORE_BASE64` | Base64-encoded PKCS#12 upload keystore |
| `DIRECTORX_STORE_PASSWORD` | Keystore password |
| `DIRECTORX_KEY_ALIAS` | Upload-key alias |
| `DIRECTORX_KEY_PASSWORD` | Private-key password |

Never commit keystore files, passwords, tokens or private signing material. Keep an encrypted backup and recovery procedure outside GitHub. Compare the actual certificate fingerprint with the upload certificate in Play Console and the repository's pinned release identity. Do not generate a replacement key without understanding Play App Signing and update continuity.

## Build procedure

1. Select an immutable, reviewed Alpha commit.
2. Confirm the application ID remains `com.directorx.editor`.
3. Confirm the version code is greater than every version code already uploaded to every Play track.
4. Confirm the expected Play upload certificate and all four signing secrets are available.
5. Run the complete CI acceptance checks on that same SHA. JVM, API 35 and API 37 must pass; current Alpha has failures tracked in issues #13, #16 and #17.
6. The active workflow is **Actions → Director X Acceptance** in `.github/workflows/director-x-acceptance.yml`; set `build_release_aab=true`. The workflow currently has no required immutable `release_ref` input or protected Environment approval. Do not use it for production signing until issue #12 is resolved.
7. Confirm the signed-AAB job actually starts and completes; a skipped/zero-job run is not an AAB build.
8. Verify the expected AAB count, signature/certificate, bundle contents, 16 KB alignment, bundletool per-device download size and all bundle-derived APK splits; retain its SHA-256. See issues #18 and #22.
9. Preserve workflow run URL, source SHA, artifact SHA-256, signing certificate, version values, SBOM, upstream provenance, native alignment and license notices in the private release record. Preserve the owner-supplied AAB checksum/procedure; do not substitute the FFmpeg AAR hash.

### Existing AAB SHA-256 step — preserved

The current workflow's existing AAB checksum code is unchanged:

```bash
sha256sum "${bundles[0]}" | tee app/build/outputs/bundle/release/SHA256SUMS
```

It runs after `:app:bundleRelease` and signature verification, then the AAB and `SHA256SUMS` are uploaded together. This job was skipped in run 48985898987, so that run produced neither file.

## Before uploading to Play Console

- Inspect the release merged manifest and resolved runtime SDK inventory.
- Complete privacy policy and Data Safety reconciliation against observed release-build network behavior.
- Complete content rating, target audience, ads, app access and permissions declarations.
- Confirm store listing assets and claims accurately represent the submitted build.
- Confirm licenses, attribution, native source-offer obligations and model rights.
- If paid tiers are offered, complete and test the full Play Billing lifecycle and premium enforcement. Otherwise ensure the release is genuinely free-only without misleading paid unlocks.
- Upload to internal testing first; test clean install, upgrade, media import, project save/reopen, export, crash/ANR, supported devices and any billing flow.
- Resolve Play pre-launch report and policy issues before staged rollout.

A successful AAB build is only a packaging milestone, not proof of release readiness. See [Google Play Release Master Checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md).
