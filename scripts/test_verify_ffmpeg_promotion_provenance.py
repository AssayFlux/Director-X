import io
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

import verify_ffmpeg_promotion_provenance as provenance


class UpstreamFfmpegProvenanceTest(unittest.TestCase):
    def setUp(self):
        self.temp_dir = tempfile.TemporaryDirectory()
        self.root = Path(self.temp_dir.name)
        self.aar = self.root / "ffmpeg-kit-next-9.0.2.aar"
        self.pom = self.root / "ffmpeg-kit-next-9.0.2.pom"
        self.aar.write_bytes(b"verified-aar")
        self.pom.write_bytes(b"verified-pom")
        self.lock = {
            "source": {
                "repository": "https://github.com/arthenica/ffmpeg-kit-next",
                "buildRunId": "44905134014",
                "buildHeadSha": "a" * 40,
            },
            "artifact": {"buildRunId": "44905134014"},
        }

    def tearDown(self):
        self.temp_dir.cleanup()

    def make_artifact_zip(self, aar_bytes=b"verified-aar", pom_bytes=b"verified-pom"):
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w") as archive:
            archive.writestr("promotion/ffmpeg-kit-next-9.0.2.aar", aar_bytes)
            archive.writestr("promotion/ffmpeg-kit-next-9.0.2.pom", pom_bytes)
        return buffer.getvalue()

    def test_upstream_run_and_exact_artifact_bytes_are_verified(self):
        run = {
            "head_repository": {"full_name": "arthenica/ffmpeg-kit-next"},
            "head_sha": "a" * 40,
            "status": "completed",
            "conclusion": "success",
            "html_url": "https://github.com/arthenica/ffmpeg-kit-next/actions/runs/44905134014",
        }
        artifacts = {
            "artifacts": [{
                "id": 123,
                "name": "android-promotion",
                "expired": False,
                "size_in_bytes": len(self.make_artifact_zip()),
                "archive_download_url": "https://example.invalid/artifact.zip",
            }]
        }
        def fake_json(url):
            return run if url.endswith("/44905134014") else artifacts

        with patch.object(provenance, "github_json", side_effect=fake_json), patch.object(
            provenance.urllib.request, "urlopen", return_value=io.BytesIO(self.make_artifact_zip())
        ):
            evidence = provenance.verify_upstream_run(
                self.lock, "44905134014", self.aar, self.pom
            )

        self.assertEqual(evidence["artifactId"], 123)
        self.assertEqual(evidence["headSha"], "a" * 40)

    def test_unavailable_upstream_run_fails_closed(self):
        with patch.object(
            provenance,
            "github_json",
            side_effect=SystemExit("upstream FFmpeg promotion run is not retrievable (404)"),
        ):
            with self.assertRaisesRegex(SystemExit, "404"):
                provenance.verify_upstream_run(
                    self.lock, "44905134014", self.aar, self.pom
                )

    def test_production_signing_is_gated_by_upstream_evidence_and_uploads_manifest(self):
        workflow = (provenance.ROOT / ".github/workflows/production-aab.yml").read_text(encoding="utf-8")
        verification = workflow.index("Verify upstream FFmpeg promotion evidence")
        signing = workflow.index("Build signed release AAB and verify signing identity")
        self.assertLess(verification, signing)
        self.assertIn("--verify-upstream", workflow[verification:signing])
        self.assertIn("NATIVE-BUILD-PROVENANCE.json", workflow)
        self.assertIn("NATIVE-BUILD-PROVENANCE.json", workflow[workflow.index("Upload signed AAB"):])

    def test_wrong_upstream_head_sha_fails(self):
        run = {
            "head_repository": {"full_name": "arthenica/ffmpeg-kit-next"},
            "head_sha": "b" * 40,
            "status": "completed",
            "conclusion": "success",
        }
        with patch.object(provenance, "github_json", return_value=run):
            with self.assertRaisesRegex(SystemExit, "head SHA"):
                provenance.verify_upstream_run(
                    self.lock, "44905134014", self.aar, self.pom
                )


if __name__ == "__main__":
    unittest.main()
