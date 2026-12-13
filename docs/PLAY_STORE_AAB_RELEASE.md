# Google Play production AAB release

The dedicated production bundle workflow is `.github/workflows/production-play-aab.yml`. It builds a signed AAB from an immutable commit on `Alpha`, checks the signing identity against `app/release-signing-identity.json`, verifies the JAR signature, and uploads the AAB with SHA-256 and signer metadata.

**It does not upload to Google Play Console or publish a track/release.** The artifact is downloaded from GitHub Actions and uploaded manually in Play Console. A successful workflow is not, by itself, proof that the app is policy-approved or safe to roll out.

## Required one-time GitHub setup

1. Open **Settings → Environments** in the repository.
2. Create an Environment named exactly `play-production`.
3. Add at least one required reviewer (the app owner/release approver). Prevent self-review if the repository's plan/settings support it.
4. Restrict deployment branches to `Alpha` (or the approved release branch policy).
5. Add these four secrets to the `play-production` Environment, not as general repository secrets:

| Secret | Purpose |
|---|---|
| `DIRECTORX_KEYSTORE_BASE64` | Base64-encoded PKCS#12 upload keystore |
| `DIRECTORX_STORE_PASSWORD` | Keystore password |
| `DIRECTORX_KEY_ALIAS` | Upload-key alias |
| `DIRECTORX_KEY_PASSWORD` | Private-key password |

Never commit or paste private keystores, passwords, tokens or private signing material. Keep a protected offline backup. The workflow only exposes signing passwords to the Gradle signing step and requires the protected Environment approval before any job step runs.

## Confirm the correct signing key

The pinned SHA-256 in `app/release-signing-identity.json` is:

`dd9f5d45d1b51d6e02971453dc9b821cd3b9749223c79fddfd15ffd39bbc48cd`

Before running the workflow, confirm this is the **Upload key certificate** fingerprint in Play Console, not merely the **App signing key certificate**. With Play App Signing enabled, the AAB submitted by the developer is signed with the upload key. The workflow fails closed if the private PKCS#12 keystore's selected alias does not match the pinned certificate. The committed DER file is public certificate metadata, not a signing key.

## Release candidate requirements

Before requesting the production signing approval:

- Select a full 40-character commit SHA that is on `Alpha`; the workflow rejects any SHA not reachable from `Alpha`.
- Run the complete acceptance suite on that exact SHA. JVM, API 35, API 37, lint, repository policy and security checks must pass. Do not use a candidate with outstanding release-blocking failures.
- Confirm `applicationId=com.directorx.editor`.
- Check Play Console's highest version code across all tracks and ensure the candidate's version code is strictly greater. The current source has historically used `versionCode = 1`; do not upload until the source version code has been advanced to an unused value.
- Confirm target SDK, manifest permissions, privacy/Data Safety answers, content rating, audience, ads, app access, store listing, license/source-offer obligations and any billing flows are correct for the exact candidate.
- Resolve the open 16 KB native alignment and bundle-derived APK validation work tracked in issue [#18](https://github.com/AssayFlux/Director-X/issues/18), plus remaining release blockers. The workflow's signature check does not replace device/installability validation.

## Run the dedicated workflow

1. Open **Actions → Director X — Production Play Store AAB**.
2. Choose **Run workflow** on branch `Alpha`.
3. Enter the full reviewed 40-character `release_commit` SHA.
4. Enter a short internal `release_notes` description.
5. Submit the run and approve the `play-production` Environment deployment when prompted.
6. Wait for every step to pass. A missing secret, invalid PKCS#12 file, certificate mismatch, invalid signature or non-Alpha commit must fail the job.
7. Download the artifact named `directorx-production-aab-...`.

The artifact contains:
- The signed `.aab` for Play Console.
- `SHA256SUMS` — bundle SHA-256.
- `SIGNER-SHA256.txt` — signing certificate SHA-256.
- `RELEASE-METADATA.json` — source commit, package ID, release note, bundle hash and signer hash.

Keep the workflow run URL, source SHA, artifact SHA-256 and approval record with the release record. The workflow removes its temporary keystore from the runner at job completion.

## Upload and publish in Play Console

1. Download and retain the artifact and verify its SHA-256 locally.
2. In Play Console, open the Director X app and create an **Internal testing** release first.
3. Upload the `.aab`; review any Play Console validation or policy warnings.
4. Add release notes, save, and roll out to internal testers.
5. Test clean install and upgrade, project save/reopen, media import, editing, export, supported devices, crashes/ANRs and any billing flow.
6. Resolve pre-launch report and policy issues before promoting to closed/open testing or production.
7. Publish only after the app owner reviews the exact uploaded artifact and release declarations.

A successful AAB workflow produces a signed upload candidate. Google Play's own validation, policy review, testing and the owner's explicit publication action remain required.
