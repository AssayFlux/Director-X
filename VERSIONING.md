# Director X versioning

The repository-root `version.properties` file is the single source of truth for the Android release identity. The current values are:

```properties
versionName=v0.1.4
versionCode=5
```

## Release procedure

1. Check the maximum version code already uploaded to every Google Play track. The next code must be strictly greater.
2. Update only `version.properties` for the new `versionName` and `versionCode`.
3. Add matching Fastlane changelogs at `fastlane/metadata/android/en-US/changelogs/<versionCode>.txt` and `fastlane/metadata/android/es-ES/changelogs/<versionCode>.txt`.
4. Keep Gradle, Kotlin, README and release documents free of independent build-time version constants.
5. Run `python scripts/validate_version_consistency.py` and the Android unit/CI suites.
6. Inspect the generated APK/AAB and verify its manifest version name/code before upload.

Gradle reads the properties and assigns them to every Android variant. The Settings screen displays `BuildConfig.VERSION_NAME`. The JVM test locks the current release identity, and the repository validator checks the documentation, workflow label and localized Play changelogs. Never reuse a version code.
