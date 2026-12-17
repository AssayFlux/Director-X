import base64
import hashlib
import io
import json
import sys
import tempfile
import unittest
import zipfile
from pathlib import Path
from unittest.mock import patch

sys.path.insert(0, str(Path(__file__).resolve().parent))
import verify_ffmpeg_promotion_provenance as provenance


class DirectorXNativeProvenanceTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.root = Path(self.temp.name)
        self.aar = self.root / "ffmpeg-kit-next-9.0.2.aar"
        self.pom = self.root / "ffmpeg-kit-next-9.0.2.pom"
        self.aar.write_bytes(b"built-five-abi-aar")
        self.pom.write_bytes(b"<project><artifactId>ffmpeg-kit-next</artifactId><version>9.0.2</version></project>")
        self.run_id = "123456789"
        self.head = "a" * 40
        self.built_at = "2026-12-16T00:00:00Z"
        self.lock = {
            "source": {
                "repository": "https://github.com/AssayFlux/Director-X",
                "buildRunId": self.run_id,
                "buildHeadSha": self.head,
                "buildWorkflow": provenance.WORKFLOW_PATH,
                "buildBranch": "fix/ffmpeg-native-provenance",
                "builtAt": self.built_at,
            },
            "artifact": {
                "buildRunId": self.run_id,
                "buildArtifactName": provenance.ARTIFACT_NAME,
            },
        }
        self.source_snapshot_patch = patch.object(
            provenance.subprocess, "check_output", side_effect=self.fake_git_show
        )
        self.source_snapshot_patch.start()
        self.metadata = {
            "schemaVersion": 1,
            "artifactVersion": "9.0.2",
            "abis": provenance.PACKAGED_ABIS,
            "buildVariants": provenance.BUILD_VARIANTS,
            "armv7PackagedVariant": provenance.ARMV7_PACKAGED_VARIANT,
            "aarSha256": hashlib.sha256(self.aar.read_bytes()).hexdigest(),
            "pomSha256": hashlib.sha256(self.pom.read_bytes()).hexdigest(),
            "wrapperCommit": provenance.WRAPPER_COMMIT,
            "ffmpegCommit": provenance.FFMPEG_COMMIT,
            "runId": self.run_id,
            "headSha": self.head,
            "branch": "fix/ffmpeg-native-provenance",
            "workflowPath": provenance.WORKFLOW_PATH,
        }

    def fake_git_show(self, command, cwd=None, stderr=None):
        revision_path = command[-1]
        _, relative = revision_path.split(":", 1)
        return (provenance.ROOT / relative).read_bytes()

    def tearDown(self):
        self.source_snapshot_patch.stop()
        self.temp.cleanup()

    def artifact_zip(self, aar=None, pom=None, metadata=None):
        aar = self.aar.read_bytes() if aar is None else aar
        pom = self.pom.read_bytes() if pom is None else pom
        metadata = self.metadata if metadata is None else metadata
        sums = (
            f"{hashlib.sha256(aar).hexdigest()}  ffmpeg-kit-next-9.0.2.aar\n"
            f"{hashlib.sha256(pom).hexdigest()}  ffmpeg-kit-next-9.0.2.pom\n"
        )
        buffer = io.BytesIO()
        with zipfile.ZipFile(buffer, "w") as archive:
            archive.writestr("ffmpeg-kit-next-9.0.2.aar", aar)
            archive.writestr("ffmpeg-kit-next-9.0.2.pom", pom)
            archive.writestr("SHA256SUMS", sums)
            archive.writestr("native-build-metadata.json", json.dumps(metadata))
        return buffer.getvalue()

    def api_responses(self):
        run = {
            "repository": {"full_name": "AssayFlux/Director-X"},
            "head_sha": self.head,
            "head_branch": "fix/ffmpeg-native-provenance",
            "path": provenance.WORKFLOW_PATH,
            "event": "workflow_dispatch",
            "created_at": self.built_at,
            "status": "completed",
            "conclusion": "success",
            "html_url": f"https://github.com/AssayFlux/Director-X/actions/runs/{self.run_id}",
        }
        artifacts = {"artifacts": [{
            "id": 77,
            "name": provenance.ARTIFACT_NAME,
            "expired": False,
            "size_in_bytes": 2048,
            "archive_download_url": "https://example.invalid/native.zip",
        }]}
        return run, artifacts

    def fake_api(self, url, run, artifacts):
        if url.endswith(f"/actions/runs/{self.run_id}"):
            return run
        if url.endswith(f"/actions/runs/{self.run_id}/artifacts?per_page=100"):
            return artifacts
        relative = url.split("/contents/", 1)[1].split("?ref=", 1)[0]
        data = (provenance.ROOT / relative).read_bytes()
        return {"content": base64.b64encode(data).decode("ascii"), "encoding": "base64"}

    def test_successful_directorx_run_and_exact_bytes_pass(self):
        run, artifacts = self.api_responses()
        with patch.object(provenance, "github_json", side_effect=lambda url: self.fake_api(url, run, artifacts)), patch.object(
            provenance, "download_artifact", return_value=self.artifact_zip()
        ):
            evidence = provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)
        self.assertEqual(evidence["artifactId"], 77)
        self.assertEqual(evidence["headSha"], self.head)
        self.assertEqual(evidence["repository"], "AssayFlux/Director-X")

    def test_wrong_repository_fails(self):
        run, _ = self.api_responses()
        run["repository"]["full_name"] = "attacker/Director-X"
        with patch.object(provenance, "github_json", return_value=run):
            with self.assertRaisesRegex(SystemExit, "different repository"):
                provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)

    def test_wrong_head_fails(self):
        run, _ = self.api_responses()
        run["head_sha"] = "b" * 40
        with patch.object(provenance, "github_json", return_value=run):
            with self.assertRaisesRegex(SystemExit, "head SHA"):
                provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)

    def test_wrong_workflow_or_non_manual_event_fails(self):
        for key, value in (("path", ".github/workflows/other.yml"), ("event", "push")):
            run, _ = self.api_responses()
            run[key] = value
            with patch.object(provenance, "github_json", return_value=run):
                with self.assertRaises(SystemExit):
                    provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)

    def test_wrong_run_timestamp_fails(self):
        run, _ = self.api_responses()
        run["created_at"] = "2026-12-15T00:00:00Z"
        with patch.object(provenance, "github_json", return_value=run):
            with self.assertRaisesRegex(SystemExit, "creation time"):
                provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)

    def test_failed_run_fails(self):
        run, _ = self.api_responses()
        run["conclusion"] = "failure"
        with patch.object(provenance, "github_json", return_value=run):
            with self.assertRaisesRegex(SystemExit, "not completed successfully"):
                provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)

    def test_missing_or_expired_artifact_fails(self):
        run, artifacts = self.api_responses()
        artifacts["artifacts"] = []
        fake = lambda url: self.fake_api(url, run, artifacts)
        with patch.object(provenance, "github_json", side_effect=fake):
            with self.assertRaisesRegex(SystemExit, "exactly one"):
                provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)
        run, artifacts = self.api_responses()
        artifacts["artifacts"][0]["expired"] = True
        fake = lambda url: self.fake_api(url, run, artifacts)
        with patch.object(provenance, "github_json", side_effect=fake):
            with self.assertRaisesRegex(SystemExit, "expired"):
                provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)

    def test_artifact_bytes_and_metadata_are_checked(self):
        run, artifacts = self.api_responses()
        fake = lambda url: self.fake_api(url, run, artifacts)
        with patch.object(provenance, "github_json", side_effect=fake), patch.object(
            provenance, "download_artifact", return_value=self.artifact_zip(aar=b"tampered")
        ):
            with self.assertRaisesRegex(SystemExit, "bytes do not match"):
                provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)
        invalid_metadata = (
            dict(self.metadata, wrapperCommit="0" * 40),
            dict(self.metadata, abis=provenance.BUILD_VARIANTS),
            dict(self.metadata, buildVariants=provenance.PACKAGED_ABIS),
            dict(self.metadata, armv7PackagedVariant="armeabi-v7a"),
        )
        for bad_metadata in invalid_metadata:
            with patch.object(provenance, "github_json", side_effect=fake), patch.object(
                provenance, "download_artifact", return_value=self.artifact_zip(metadata=bad_metadata)
            ):
                with self.assertRaisesRegex(SystemExit, "metadata mismatch"):
                    provenance.verify_directorx_run(self.lock, self.run_id, self.aar, self.pom)

    def test_production_signing_remains_after_evidence_gate(self):
        workflow = (provenance.ROOT / ".github/workflows/production-aab.yml").read_text(encoding="utf-8")
        verify = workflow.index("Verify Director X FFmpeg promotion evidence")
        signing = workflow.index("Build signed release AAB and verify signing identity")
        self.assertLess(verify, signing)
        self.assertIn("--verify-directorx", workflow[verify:signing])
        self.assertIn("GH_TOKEN:", workflow[verify:signing])
        self.assertIn("NATIVE-BUILD-PROVENANCE.json", workflow)


if __name__ == "__main__":
    unittest.main()
