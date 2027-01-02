#!/usr/bin/env python3
"""Regression checks for the promoted FFmpeg Android ABI package policy."""

import hashlib
import json
import re
import unittest
from pathlib import Path


ROOT = Path(__file__).resolve().parents[1]
APP_GRADLE = ROOT / "app/build.gradle.kts"
ABI_NAMES = ("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
RUNTIME_LIBRARIES = (
    "avutil",
    "swresample",
    "swscale",
    "avcodec",
    "avformat",
    "avfilter",
    "ass",
    "freetype",
    "fribidi",
)


class FfmpegAbiPolicyTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls):
        app_gradle = APP_GRADLE.read_text(encoding="utf-8")
        match = re.search(r"val\s+directorXMinSdk\s*=\s*(\d+)", app_gradle)
        if match is None:
            raise AssertionError("app/build.gradle.kts must declare directorXMinSdk")
        cls.min_sdk = int(match.group(1))

    def test_all_promoted_abis_match_the_native_api_and_runtime_contract(self):
        manifests = []
        for abi in ABI_NAMES:
            package_dir = ROOT / "app/src/main/jniLibs" / abi
            manifest_path = package_dir / "directorx-ffmpeg-build-manifest.json"
            self.assertTrue(manifest_path.is_file(), f"Missing FFmpeg manifest for {abi}")
            manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
            manifests.append(manifest)

            self.assertEqual(abi, manifest.get("abi"))
            self.assertEqual("9.1.git", manifest.get("ffmpegRelease"))
            self.assertEqual(3, manifest.get("schemaVersion"))
            self.assertEqual(
                "LGPL-only; GPL/version3/nonfree disabled; libass ISC; "
                "FreeType FTL; FriBidi LGPL-2.1+; HarfBuzz MIT/ISC",
                manifest.get("licenseProfile"),
            )
            api = manifest.get("androidApi")
            self.assertIsInstance(api, int, f"{abi}: androidApi must be an integer")
            self.assertGreaterEqual(api, 26, f"{abi}: unsupported NDK API")
            self.assertLessEqual(
                api,
                self.min_sdk,
                f"{abi}: native binaries target API {api}, above app minSdk {self.min_sdk}",
            )

            hashes = manifest.get("librariesSha256", {})
            sonames = manifest.get("librariesSoname", {})
            self.assertEqual(set(RUNTIME_LIBRARIES), set(hashes))
            self.assertEqual(set(RUNTIME_LIBRARIES), set(sonames))
            config_path = (
                ROOT / "app/src/main/cpp/third_party/ffmpeg" / abi / "include/config.h"
            )
            self.assertTrue(config_path.is_file(), f"{abi}: missing configured FFmpeg header")
            config = config_path.read_text(encoding="utf-8")
            self.assertIn(
                f"-D__ANDROID_API__={api}",
                config,
                f"{abi}: configure provenance does not match manifest API",
            )
            for component in RUNTIME_LIBRARIES:
                expected = hashes[component]
                self.assertRegex(expected, r"^[0-9a-f]{64}$")
                library = package_dir / f"lib{component}.so"
                soname = package_dir / sonames[component]
                self.assertTrue(library.is_file(), f"{abi}: missing {library.name}")
                self.assertTrue(soname.is_file(), f"{abi}: missing loader SONAME {soname.name}")
                self.assertEqual(expected, hashlib.sha256(library.read_bytes()).hexdigest())
                self.assertEqual(expected, hashlib.sha256(soname.read_bytes()).hexdigest())

        first = manifests[0]
        for manifest in manifests[1:]:
            self.assertEqual(first["sourceTreeSha"], manifest["sourceTreeSha"])
            self.assertEqual(first["ffmpegRelease"], manifest["ffmpegRelease"])
            self.assertEqual(first["ndkVersion"], manifest["ndkVersion"])
            self.assertEqual(first["androidApi"], manifest["androidApi"])

    def test_native_alignment_is_checked_in_all_release_paths(self):
        workflows = (
            ".github/workflows/ffmpeg-abi.yml",
            ".github/workflows/code-quality.yml",
            ".github/workflows/release-aab.yml",
            ".github/workflows/firebase-billing-symbol-audit.yml",
        )
        for relative in workflows:
            workflow = (ROOT / relative).read_text(encoding="utf-8")
            self.assertIn(
                "scripts/check_16kb_alignment.py",
                workflow,
                f"{relative} must enforce 16 KB native alignment",
            )


if __name__ == "__main__":
    unittest.main()
