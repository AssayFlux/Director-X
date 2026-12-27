#!/usr/bin/env python3
"""Validate canonical app version metadata across build and release files."""
from __future__ import annotations
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

class VersionConsistencyError(RuntimeError):
    pass

def validate(root: Path = ROOT) -> tuple[str, int]:
    values = {}
    for raw in (root / "version.properties").read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith(("#", "!")):
            continue
        if "=" not in line:
            raise VersionConsistencyError(f"Invalid version.properties line: {raw}")
        key, value = line.split("=", 1)
        values[key.strip()] = value.strip()
    version_name = values.get("versionName", "")
    try:
        version_code = int(values.get("versionCode", ""))
    except ValueError as error:
        raise VersionConsistencyError("versionCode must be an integer") from error
    if not re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", version_name):
        raise VersionConsistencyError("versionName must use vMAJOR.MINOR.PATCH")
    if version_code < 1 or version_code > 2_100_000_000:
        raise VersionConsistencyError("versionCode must be between 1 and Android's maximum 2,100,000,000")
    gradle = (root / "app" / "build.gradle.kts").read_text(encoding="utf-8")
    if "versionCode = directorXVersionCode" not in gradle or "versionName = directorXVersionName" not in gradle:
        raise VersionConsistencyError("Android Gradle configuration must consume version.properties")
    readme = (root / "README.md").read_text(encoding="utf-8")
    if f"RELEASE-{version_name}-" not in readme or "Current repository version" not in readme or version_name not in readme or f"Google Play version code:** `{version_code}`" not in readme:
        raise VersionConsistencyError("README release badge/current version does not match version.properties")
    release_doc = (root / "docs" / "PLAY_STORE_AAB_RELEASE.md").read_text(encoding="utf-8")
    if f"versionName = {version_name}" not in release_doc or f"versionCode = {version_code}" not in release_doc:
        raise VersionConsistencyError("Play Store release guide does not match version.properties")
    checklist = (root / "docs" / "GOOGLE_PLAY_RELEASE_MASTER_CHECKLIST.md").read_text(encoding="utf-8")
    if f"versionName = {version_name}" not in checklist or f"versionCode = {version_code}" not in checklist:
        raise VersionConsistencyError("Google Play release master checklist does not match version.properties")
    workflow = (root / ".github" / "workflows" / "firebase-billing-symbol-audit.yml").read_text(encoding="utf-8")
    if f"default: {version_name} (Play code {version_code})" not in workflow:
        raise VersionConsistencyError("Firebase/billing audit default label does not match version.properties")
    app_version = (root / "app" / "src" / "main" / "java" / "com" / "directorx" / "editor" / "engine" / "AppVersion.kt").read_text(encoding="utf-8")
    if f"current repository version: `{version_name}`" not in app_version:
        raise VersionConsistencyError("AppVersion.kt release-version documentation does not match version.properties")
    for policy_path in ("VERSIONING.md", "docs/VERSIONING.md"):
        versioning_doc = (root / policy_path).read_text(encoding="utf-8")
        if f"versionName={version_name}" not in versioning_doc or f"versionCode={version_code}" not in versioning_doc:
            raise VersionConsistencyError(f"{policy_path} does not document the canonical version.properties values")
    for locale in ("en-US", "es-ES"):
        changelog = root / "fastlane" / "metadata" / "android" / locale / "changelogs" / f"{version_code}.txt"
        if not changelog.is_file() or not changelog.read_text(encoding="utf-8").startswith(f"Director X {version_name}"):
            raise VersionConsistencyError(f"Missing or mismatched {locale} changelog for version code {version_code}")
    return version_name, version_code

def main() -> int:
    try:
        name, code = validate()
    except (OSError, VersionConsistencyError) as error:
        print(f"version consistency validation failed: {error}", file=sys.stderr)
        return 1
    print(f"Director X version metadata is consistent: {name} (versionCode {code}).")
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
