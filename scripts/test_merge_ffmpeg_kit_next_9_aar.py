import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import merge_ffmpeg_kit_next_9_aar as merger


class MergeFfmpegAarTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.inputs = self.root / "inputs"
        self.inputs.mkdir()
        self.output = self.root / "output"
        self.abis = {
            "armeabi-v7a": "armeabi-v7a",
            "armeabi-v7a-neon": "armeabi-v7a",
            "arm64-v8a": "arm64-v8a",
            "x86": "x86",
            "x86_64": "x86_64",
        }
        for variant, android_abi in self.abis.items():
            folder = self.inputs / f"ffmpeg-abi-{variant}"
            folder.mkdir()
            with zipfile.ZipFile(folder / "ffmpeg-kit-next-9.0.2.aar", "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("classes.jar", b"identical-java-api")
                # Different payload bytes prove the NEON build is selected.
                archive.writestr(
                    f"jni/{android_abi}/libavcodec.so",
                    (variant + "-native").encode(),
                )
            (folder / "ffmpeg-kit-next-9.0.2.pom").write_text(
                "<project><artifactId>ffmpeg-kit-next</artifactId><version>9.0.2</version></project>",
                encoding="utf-8",
            )

    def tearDown(self):
        self.temp.cleanup()

    def run_merge(self):
        old = sys.argv
        try:
            sys.argv = ["merge", "--input-root", str(self.inputs), "--output-dir", str(self.output)]
            merger.main()
        finally:
            sys.argv = old

    def test_merges_five_build_variants_into_four_android_abis_and_selects_neon(self):
        self.run_merge()
        with zipfile.ZipFile(self.output / "ffmpeg-kit-next-9.0.2.aar") as archive:
            entries = {name: archive.read(name) for name in archive.namelist()}
        abis = {
            name.split("/")[1] for name in entries
            if name.startswith("jni/") and name.count("/") >= 2
        }
        self.assertEqual(abis, {"armeabi-v7a", "arm64-v8a", "x86", "x86_64"})
        self.assertEqual(
            entries["jni/armeabi-v7a/libavcodec.so"],
            b"armeabi-v7a-neon-native",
        )
        metadata = json.loads((self.output / "native-build-metadata.json").read_text())
        self.assertEqual(metadata["abis"], ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"])
        self.assertEqual(metadata["buildVariants"], list(self.abis))
        self.assertEqual(metadata["armv7PackagedVariant"], "armeabi-v7a-neon")
        self.assertTrue((self.output / "SHA256SUMS").is_file())

    def test_missing_build_variant_fails_closed(self):
        (self.inputs / "ffmpeg-abi-x86").rename(self.inputs / "unexpected-x86")
        with self.assertRaisesRegex(SystemExit, "unexpected ABI|missing ABI"):
            self.run_merge()

    def test_different_java_payload_fails_closed(self):
        path = self.inputs / "ffmpeg-abi-x86_64" / "ffmpeg-kit-next-9.0.2.aar"
        replacement = path.with_suffix(".replacement.aar")
        with zipfile.ZipFile(path, "r") as source, zipfile.ZipFile(replacement, "w") as target:
            for name in source.namelist():
                target.writestr(name, b"different" if name == "classes.jar" else source.read(name))
        replacement.replace(path)
        with self.assertRaisesRegex(SystemExit, "non-native AAR contents differ"):
            self.run_merge()

    def test_wrong_android_abi_directory_fails_closed(self):
        path = self.inputs / "ffmpeg-abi-armeabi-v7a-neon" / "ffmpeg-kit-next-9.0.2.aar"
        replacement = path.with_suffix(".replacement.aar")
        with zipfile.ZipFile(path, "r") as source, zipfile.ZipFile(replacement, "w") as target:
            for name in source.namelist():
                renamed = name.replace("jni/armeabi-v7a/", "jni/armeabi-v7a-neon/")
                target.writestr(renamed, source.read(name))
        replacement.replace(path)
        with self.assertRaisesRegex(SystemExit, "expected Android ABI directory armeabi-v7a"):
            self.run_merge()


if __name__ == "__main__":
    unittest.main()
