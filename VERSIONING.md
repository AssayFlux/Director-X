# Director X versioning

The root `version.properties` file is the single source of truth for Android `versionName` and `versionCode`.

Current checked-in values at this documentation refresh baseline:
```properties
versionName=v0.1.4
versionCode=5
```

Before a release, check the maximum version code uploaded to every Google Play track, increment `versionCode` (never reuse a code), update `versionName`, add matching localized Fastlane changelogs, run the version-consistency validator and CI, then inspect the built APK/AAB manifest and signature.

Do not maintain independent version constants in Gradle, README badges or release scripts. See [Build, test and release](docs/BUILD_TEST_AND_RELEASE.md).
