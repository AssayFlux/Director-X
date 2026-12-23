# Beta release security hardening

## R8 and release artifacts

The Android application release build already enables both R8 minification and
resource shrinking. The app-specific rules are in
`app/proguard-rules.pro`. They are intentionally narrow: generated Android
components and library consumer rules handle their own reflection needs; the
application retains its explicit Room lookup, optional Class.forName probes,
Firebase App Check provider factories, and JNI bridge.

Every successful signed release build must retain the exact matching
`app/build/outputs/mapping/release/mapping.txt`. The
`Beta — Signed release bundle and R8 mapping` workflow builds
`:app:bundleRelease` and uploads the AAB and mapping together as one
90-day GitHub Actions artifact. Download and archive that artifact securely
for every published version. Upload the matching mapping file to Play Console
when publishing so Java/Kotlin crash reports can be de-obfuscated. Never reuse
a mapping file from another build.

The workflow runs after changes to the release build, R8 rules, or app-language
implementation are pushed to `Beta`. It uses the protected GitHub Environment
`directorx-production-signing-v2`. Configure these environment secrets in that GitHub Environment before
the protected Beta build is approved:

- `DIRECTORX_KEYSTORE_BASE64`: base64-encoded PKCS#12 upload keystore.
- `DIRECTORX_STORE_PASSWORD`
- `DIRECTORX_KEY_ALIAS`
- `DIRECTORX_KEY_PASSWORD`
- `DIRECTORX_FIREBASE_APP_ID`
- `DIRECTORX_FIREBASE_API_KEY`
- `DIRECTORX_FIREBASE_PROJECT_ID`

The keystore is decoded only into the ephemeral runner's temporary directory
and removed at the end of the job. Secrets are passed as environment variables
to the relevant steps; the workflow does not print them. Do not add keystores,
passwords, API credentials, or generated mapping files to git.

The Gradle release signing configuration continues to accept either a
gitignored `keystore.properties` file or the documented environment variables.
The existing `verifyReleaseSigningIdentity` dependency checks the signing
certificate against `app/release-signing-identity.json` before release
packaging. A failed identity check must be treated as a hard stop.

## What obfuscation does and does not do

R8 makes static analysis and symbol recovery harder and strips verbose,
debug, and info Android log calls in release. It does not make the application
unanalyzable. Native C++ libraries can also be reverse engineered. Never ship
server credentials, private signing material, purchase verification secrets,
or other trust anchors in the app. Firebase client configuration values
compiled into BuildConfig are extractable and must not be treated as secrets.
Authorization and purchase entitlement decisions belong on trusted servers.

## Play Integrity / App Check

The release app installs Firebase App Check with the Play Integrity provider.
That client integration alone does not prove that every production callable
backend endpoint enforces App Check or that tokens are verified server-side.
Before production launch, confirm App Check enforcement for the relevant
Firebase services/functions, test valid and invalid attestation paths, and
ensure entitlement and purchase decisions remain server-authoritative. Play
Integrity is not a substitute for backend authorization.

## Reflection and runtime QA

R8 keep rules should be added only for demonstrated reflection/JNI edges.
After each minified release build, install the exact signed artifact on
supported Android versions and exercise app startup, Hilt injection, Room
database open/migrations, WorkManager scheduling, Firebase App Check
initialization, billing restore/checkout, navigation, locale changes, media
import/export, and native JNI operations. Verify Java/Kotlin crash symbolication
using the mapping file paired with that exact build.

## App-wise languages

The app currently ships complete English and Spanish resource sets only.
The in-app language selector and Android per-app language list now expose only
those translated locales plus "Follow device language". Additional languages
must not be offered until their complete translations are reviewed and added
under the matching Android resource directory.
