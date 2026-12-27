# Director X versioning

The repository-root `version.properties` file is the **single source of truth** for the Android application release identity:

```properties
versionName=v0.1.4
versionCode=5
```

## Release update procedure

1. Edit only `version.properties` to set the next semantic `versionName` and a strictly increasing integer `versionCode`. Never reuse a Play version code, including one used on an internal or closed-testing track.
2. Add the matching Fastlane changelog at `fastlane/metadata/android/<locale>/changelogs/<versionCode>.txt` for every maintained locale.
3. Update release-facing documentation and the manual audit label when a release-specific value is displayed: `README.md`, `docs/PLAY_STORE_AAB_RELEASE.md`, `docs/GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md`, and `.github/workflows/firebase-billing-symbol-audit.yml`.
4. Keep the app's semantic-version parsing documentation in `AppVersion.kt` synchronized; do not hardcode version values in Gradle. `app/build.gradle.kts` must load both values from `version.properties`.
5. Run `python scripts/validate_version_consistency.py` and the normal Alpha CI. The code-quality workflow runs this validator to reject drift across the build, README, release guides, audit workflow, Kotlin documentation and localized changelogs.

The version validator checks consistency only. It does not query Google Play Console, reserve a version code, sign an AAB, or authorize a release. The release owner must confirm that the chosen code has not already been used and must inspect the final signed bundle.
