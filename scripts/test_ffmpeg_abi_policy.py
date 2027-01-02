#!/usr/bin/env python3
"""Regression checks for the promoted FFmpeg Android ABI package policy."""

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
        match = re.search(r"val\\s+directorXMinSdk\\s*=\\s*(\\d+)", app_gradle)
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

            self.assertEqual(set(RUNTIME_LIBRARIES), set(manifest.get("librariesSha256", {})))
            self.assertEqual(set(RUNTIME_LIBRARIES), set(manifest.get("librariesSoname", {})))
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
                expected = manifest["librariesSha256"][component]
                library = package_dir / f"lib{component}.so"
                self.assertTrue(library.is_file(), f"{abi}: missing {library.name}")
                self.assertRegex(expected, r"^[0-9a-f]{64}$")
                self.assertEqual(
                    expected,
                    manifest["librariesSha256"][component],
                    f"{abi}/{component}: malformed SHA-256",
                )

        first = manifests[0]
        for manifest in manifests[1:]:
            self.assertEqual(first["sourceTreeSha"], manifest["sourceTreeSha"])
            self.assertEqual(first["ffmpegRelease"], manifest["ffmpegRelease"])
            self.assertEqual(first["ndkVersion"], manifest["ndkVersion"])
            self.assertEqual(first["androidApi"], manifest["androidApi"])


if __name__ == "__main__":
    unittest.main()
