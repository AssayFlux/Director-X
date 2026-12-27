# Director X version control

The repository-root `version.properties` file is the single source of truth for Android and Google Play release identity:

- `versionName`: user-facing semantic version in `vMAJOR.MINOR.PATCH` format.
- `versionCode`: positive, monotonically increasing Android/Google Play integer.

## Release update procedure

1. Check the highest version code already uploaded to every Google Play track.
2. Increase `versionCode` above that value; never reuse a code.
3. Update `versionName` in the same `version.properties` file.
4. Add localized Fastlane changelogs named with the new version code.
5. Run `python scripts/validate_version_consistency.py` and the Android QA/build workflows.
6. Inspect the generated APK/AAB metadata and verify the name and code.
7. Record the exact commit and artifact checksum in the release record.

`app/build.gradle.kts` reads these values into Android `defaultConfig`; the in-app Settings screen uses generated `BuildConfig.VERSION_NAME`. The validation script checks the Gradle wiring, README, Play release documents, audit workflow label and localized changelogs.

Changing source metadata does not publish a release or prove Play Console will accept the code. Track availability, signing identity, release review and device acceptance remain separate gates.
