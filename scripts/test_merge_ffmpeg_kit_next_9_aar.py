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
            "armeabi-v7a-neon": "armeabi-v7a-neon",
            "arm64-v8a": "arm64-v8a",
            "x86": "x86",
            "x86_64": "x86_64",
        }
        for abi, directory in self.abis.items():
            folder = self.inputs / f"ffmpeg-abi-{abi}"
            folder.mkdir()
            with zipfile.ZipFile(folder / "ffmpeg-kit-next-9.0.2.aar", "w") as archive:
                archive.writestr("AndroidManifest.xml", b"<manifest/>")
                archive.writestr("classes.jar", b"identical-java-api")
                archive.writestr(f"jni/{directory}/libavcodec.so", abi.encode())
            (folder / "ffmpeg-kit-next-9.0.2.pom").write_text(
                "<project><artifactId>ffmpeg-kit-next</artifactId><version>9.0.2</version></project>",
                encoding="utf-8",
            )

    def tearDown(self):
        self.temp.cleanup()

    def run_merge(self):
        merger.main()

    def test_merges_all_five_abis_and_emits_checksums(self):
        import sys
        old = sys.argv
        try:
            sys.argv = ["merge", "--input-root", str(self.inputs), "--output-dir", str(self.output)]
            self.run_merge()
        finally:
            sys.argv = old
        with zipfile.ZipFile(self.output / "ffmpeg-kit-next-9.0.2.aar") as archive:
            abis = {name.split("/")[1] for name in archive.namelist() if name.startswith("jni/")}
        self.assertEqual(abis, set(self.abis.values()))
        self.assertTrue((self.output / "SHA256SUMS").is_file())
        self.assertTrue((self.output / "native-build-metadata.json").is_file())

    def test_missing_abi_fails_closed(self):
        (self.inputs / "ffmpeg-abi-x86").rename(self.inputs / "unexpected-x86")
        import sys
        old = sys.argv
        try:
            sys.argv = ["merge", "--input-root", str(self.inputs), "--output-dir", str(self.output)]
            with self.assertRaisesRegex(SystemExit, "unexpected ABI|missing ABI"):
                self.run_merge()
        finally:
            sys.argv = old

    def test_different_java_payload_fails_closed(self):
        path = self.inputs / "ffmpeg-abi-x86_64" / "ffmpeg-kit-next-9.0.2.aar"
        replacement = path.with_suffix(".replacement.aar")
        with zipfile.ZipFile(path, "r") as source, zipfile.ZipFile(replacement, "w") as target:
            for name in source.namelist():
                target.writestr(name, b"different" if name == "classes.jar" else source.read(name))
        replacement.replace(path)
        import sys
        old = sys.argv
        try:
            sys.argv = ["merge", "--input-root", str(self.inputs), "--output-dir", str(self.output)]
            with self.assertRaisesRegex(SystemExit, "non-native AAR contents differ"):
                self.run_merge()
        finally:
            sys.argv = old


if __name__ == "__main__":
    unittest.main()
