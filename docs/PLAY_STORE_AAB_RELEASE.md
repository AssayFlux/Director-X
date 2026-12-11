# Google Play AAB release workflow

The manual GitHub Actions workflow at `.github/workflows/android-release-aab.yml` creates a **signed Android App Bundle (.aab)** for Google Play. It does not upload to Play Console or publish a release.

## One-time signing setup

Director X deliberately refuses to sign a release with a different certificate from the one recorded in `app/release-signing-identity.json`. Do not generate a replacement key for an existing Play listing. Losing the matching key can prevent updates to existing installations.

Add these repository Actions secrets under **Settings → Secrets and variables → Actions**:

| Secret | Value |
|---|---|
| `DIRECTORX_KEYSTORE_BASE64` | Base64-encoded PKCS#12 keystore containing the existing release/upload key |
| `DIRECTORX_STORE_PASSWORD` | Keystore password |
| `DIRECTORX_KEY_ALIAS` | Alias of the signing key |
| `DIRECTORX_KEY_PASSWORD` | Key password |

Create the base64 value locally without committing the keystore:

```bash
base64 -w 0 directorx-upload.p12
```

On macOS, use `base64 directorx-upload.p12 | tr -d '\\n'`. Paste the output into the secret value. Keep the original keystore and a secure backup offline. Never put passwords or keystore files in Git, issues, logs, or artifacts.

The workflow writes the decoded keystore to the runner's temporary directory, restricts its file permissions, and removes it at the end of the job. The Gradle release task also runs `:app:verifyReleaseSigningIdentity` through `preReleaseBuild`, comparing the certificate SHA-256 against the repository's release identity record.

## Build an AAB

1. Open **Actions → Android Play Store AAB** in the GitHub repository.
2. Select **Run workflow**.
3. Choose the source branch/tag/commit (normally the reviewed release commit on `Alpha`).
4. Keep **Retain the signed AAB as a workflow artifact** enabled.
5. Start the run and wait for the signing check and Gradle build to finish.
6. Download the `directorx-play-store-aab-...` artifact from the successful run. It contains the `.aab` and its SHA-256 checksum.

The expected output is under `app/build/outputs/bundle/release/`.

## Before uploading to Google Play

- Confirm the release candidate has passed the complete Android verification workflow, including JVM, API 35 instrumentation, API 37 managed-device, lint, and native checks. The AAB workflow is a packaging/signing workflow; a successful bundle alone is not proof that the app is release-ready.
- Confirm the package ID is `com.directorx.editor`, and that versionCode is greater than the last version already uploaded to Play Console.
- Confirm the signing certificate is the expected existing certificate. If Play App Signing is enabled, use the matching upload key for the Play listing.
- Review the merged manifest, permissions, Data safety answers, privacy policy, content rating, target API requirements, store listing, and app access declarations in Play Console.
- Upload the AAB to an internal testing track first. Test install/update, media import, editing, export, billing/entitlement behavior, and supported device/ABI coverage before promoting it.

Google Play Console submission, Billing integration, and security/privacy declarations are intentionally not automated by this workflow.
