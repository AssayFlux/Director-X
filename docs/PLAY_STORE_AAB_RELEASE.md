> **Gamma branch note:** The production AAB workflow described below is intentionally Alpha-bound. This guide is preserved as the existing production signing procedure; it does not build or certify Gamma. Do not change the allowed release ref or dispatch this workflow from Gamma without an explicit release-process decision and a separate review.

# Google Play AAB release workflow

> **Live status — 16 December 2026:** This guide describes the production AAB workflow. Current Beta engineering and verification state is tracked in [Beta completion status](CURRENT_STATUS.md). The production workflow remains owner-controlled and must not be dispatched as proof of Beta feature acceptance.


The dedicated manual workflow is `.github/workflows/production-aab.yml`. It builds and signs one production Android App Bundle from the `Alpha` branch, verifies the upload-certificate fingerprint against `app/release-signing-identity.json`, and uploads the AAB plus SHA-256/build metadata as a GitHub Actions artifact. The release build embeds native symbol tables (`SYMBOL_TABLE`) in the AAB and verifies that the bundle contains non-empty symbol files before upload.

**It does not upload to Google Play or publish a release.** A successful AAB build is a packaging milestone, not proof that the app is ready for public release.

## Security gate — required before the first run

The workflow uses the replacement GitHub Environment named `directorx-production-signing-v2`. Create this environment and configure its required reviewers before dispatching the workflow. The workflow preflight rejects non-ASCII signing passwords and leading/trailing whitespace without printing either value.

Before running it:

1. Open the repository's **Settings → Environments**.
2. Create an environment named exactly `directorx-production-signing-v2`.
3. Enable **Required reviewers** and add the repository owner/release approver. Prevent self-review if GitHub offers that setting for the account.
4. Restrict deployment branches to `Alpha` if the environment settings offer that control.
5. Add the secrets listed below to this environment, not to source files and preferably not as broad repository-level secrets.

The environment approval is the human gate before the signing job can access the secrets. The workflow itself also refuses dispatches from a ref other than `Alpha` and requires the manual confirmation input to be checked. Do not remove the environment gate or broaden the allowed ref.

## Required GitHub Environment secrets

Add these seven secrets under **Settings → Environments → directorx-production-signing-v2 → Environment secrets**:

| Secret | Value |
|---|---|
| `DIRECTORX_KEYSTORE_BASE64` | Base64 text encoding of the private upload keystore in PKCS#12 format (`.p12`) |
| `DIRECTORX_STORE_PASSWORD` | Keystore password |
| `DIRECTORX_KEY_ALIAS` | Exact private-key alias |
| `DIRECTORX_KEY_PASSWORD` | Private-key password |
| `DIRECTORX_FIREBASE_APP_ID` | Firebase Android app ID for the production app |
| `DIRECTORX_FIREBASE_API_KEY` | Firebase API key used by the app |
| `DIRECTORX_FIREBASE_PROJECT_ID` | Firebase project ID |

The build expects a PKCS#12 keystore because the Gradle signing-identity verifier loads it as `PKCS12`. The recovered owner-held file is named `directorx-upload.jks`, but `keytool` reports its actual format as PKCS12; keep the original file unchanged. Its verified alias is `directorx-upload`, and its SHA-256 matches `app/release-signing-identity.json`. See [Android upload signing key record](ANDROID_UPLOAD_SIGNING_KEY_RECORD.md) for the verified metadata and evidence boundaries. Do not convert or replace this key casually. To produce the base64 secret locally in Termux, run `base64 -w 0 "$HOME/directorx-upload.jks"` and paste the single-line result directly into the GitHub Environment secret; if `-w` is unsupported, use `base64 "$HOME/directorx-upload.jks" | tr -d '\\n'`. Never put that output in source control or chat.

Never add a private keystore, base64 keystore text, passwords, Firebase credentials, or local paths to GitHub source files, issues, or chat. Keep an encrypted offline backup of the private keystore and its recovery information. The public `certificate.pem` is not a private key and cannot sign an AAB.

The Firebase values are required by `app/build.gradle.kts` for production release builds. A Play signing key alone is not enough to produce a configured production build.

## Run it from the GitHub Actions screen

1. Open [Director X Actions](https://github.com/AssayFlux/Director-X/actions).
2. Select **Director X production AAB**.
3. Click **Run workflow**.
4. Select branch **Alpha**.
5. Check `confirm_release_build` only after reviewing the exact Alpha commit and confirming the signing environment/secrets are configured.
6. Click **Run workflow**.
7. If GitHub asks for environment approval, review the run and approve it only if the source commit is trusted.
8. Wait for **Build and verify signed production AAB** to finish successfully.
9. Open the completed run, find **Artifacts**, and download `directorx-production-aab-<commit-sha>`.
10. Extract the ZIP. It contains the `.aab`, `SHA256SUMS`, and `BUILD-METADATA.txt`. Keep these together in the private release record.

A skipped job, failed job, missing artifact, or failed certificate check is not a successful AAB build. The workflow does not use a debug key as a fallback. Native dependencies whose debug metadata was already stripped before they entered the build cannot be reconstructed by Gradle; review the Gradle build log for extraction warnings and treat missing symbols for a particular library as a native dependency limitation.

## What the workflow verifies

- Runs only from the `Alpha` ref and requires an explicit dispatch confirmation.
- Requires approval through the `directorx-production-signing-v2` GitHub Environment before signing secrets are made available.
- Exposes signing and Firebase secrets only to the single Gradle build/verification step, not as job-wide environment variables.
- Decodes the private keystore into the ephemeral GitHub runner and removes it after a successful build.
- Runs `:app:verifyReleaseSigningIdentity` and `:app:bundleRelease`. The retired FFmpegKit AAR verification task is not part of the direct-FFmpeg build.
- Requires exactly one release AAB.
- Configures `release.ndk.debugSymbolLevel = SYMBOL_TABLE` so native function symbols are packaged into the AAB for Play Console crash symbolication.
- Inspects the built AAB for non-empty `BUNDLE-METADATA/com.android.tools.build.debugsymbols/` entries, records the files and uncompressed size in `NATIVE-DEBUG-SYMBOLS-MANIFEST.txt`, and rejects a missing symbol payload or a payload over Play's 1.6 GB limit.
- Loads the PKCS#12 keystore, attempts to unlock the private key with `DIRECTORX_KEY_PASSWORD`, and compares its certificate SHA-256 with the pinned identity before packaging.
- Verifies the AAB JAR signature and compares its embedded signer SHA-256 with the pinned identity in `app/release-signing-identity.json`.
- Writes an AAB SHA-256 checksum and build metadata, then uploads only the AAB and those sidecars for 14 days.

The private keystore is not included in the artifact. GitHub-hosted runner storage is ephemeral; keep a separate encrypted backup.

## Important limitations and remaining release checks

- The workflow has been added to the repository, but no production AAB has been built by it yet. It cannot run successfully until the owner configures the protected GitHub Environment and supplies all seven secrets.
- The repo's public `certificate.pem` cannot reconstruct a missing private key. If the upload keystore is lost, first determine whether Play App Signing is enabled and follow Google's upload-key reset process; do not replace the Google-managed app-signing key.
- The workflow's signature/fingerprint checks prove which upload key signed the bundle. They do not prove the Play Console app record accepts it, that the version code is unused, or that the app passes Play review.
- Release-AAB-specific 16 KB alignment, bundle-derived APK split/installability, device-specific download-size reporting, physical-device testing, privacy/Data Safety, licensing, and Play Console declarations remain separate release checks. Track the AAB/16 KB work in [issue #18](https://github.com/AssayFlux/Director-X/issues/18) and bundle-size reporting in [issue #22](https://github.com/AssayFlux/Director-X/issues/22).
- The canonical app version is maintained in the repository-root `version.properties` file. The current release is `versionName = v0.1.4` and `versionCode = 5`. The Gradle Android build reads both values from that file; `scripts/validate_version_consistency.py` checks the app configuration, README release badge/current-version line, this release guide, and the localized Fastlane changelogs. Before upload, confirm code 5 has not already been used on any Play track and verify the generated AAB reports `0.1.4` / code `5`.
- Plus/Pro subscriptions are not made live merely by building this AAB. Firebase deployment, Play Console products/base plans/RTDN, and real license-tester lifecycle acceptance remain independent requirements.

## Before uploading to Play Console

1. Confirm package name `com.directorx.editor` and the exact AAB version code.
2. Confirm the AAB upload certificate is the registered Play Console upload certificate.
3. Inspect the release merged manifest and resolved runtime SDK inventory.
4. Complete privacy policy and Data Safety reconciliation against observed release-build network behavior.
5. Complete content rating, target audience, ads, app access and permissions declarations.
6. Confirm store listing assets and claims accurately represent the submitted build.
7. Confirm licenses, attribution, native source-offer obligations and model rights.
8. If paid tiers are offered, complete and test the full Play Billing lifecycle and premium enforcement. Otherwise ensure the release does not advertise unavailable paid unlocks.
9. Upload to internal testing first; test clean install, upgrade, media import, project save/reopen, export, crash/ANR and supported devices.
10. Resolve Play pre-launch report and policy issues before staged rollout.

See the [Google Play Release Master Checklist](GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md).