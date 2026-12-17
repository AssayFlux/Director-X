#!/usr/bin/env python3
"""Bind the vendored FFmpegKitNext AAR to a successful Director X native build."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import pathlib
import subprocess
import urllib.error
import urllib.parse
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
REPOSITORY = "AssayFlux/Director-X"
WORKFLOW_PATH = ".github/workflows/ffmpeg-native-build.yml"
ARTIFACT_NAME = "ffmpeg-kit-next-9.0.2-native-promotion"
WRAPPER_COMMIT = "9f04bf1e3c97def70b98e198cb80a57b43ef5b45"
FFMPEG_COMMIT = "946fcce07b6dcd0331c8cc609192aeff5e1924f8"
BUILD_VARIANTS = ["armeabi-v7a", "armeabi-v7a-neon", "arm64-v8a", "x86", "x86_64"]
PACKAGED_ABIS = ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"]
ARMV7_PACKAGED_VARIANT = "armeabi-v7a-neon"
FILES = [
    "third_party/ffmpeg-kit-next/directorx-security.patch",
    "scripts/prepare_ffmpeg_kit_next_9_source.sh",
    "scripts/merge_ffmpeg_kit_next_9_aar.py",
    WORKFLOW_PATH,
]
MAX_ARTIFACT_BYTES = 300 * 1024 * 1024
USER_AGENT = "Director-X-FFmpeg-Provenance/2.0"


def sha256(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def lock_digest(lock: dict) -> str:
    return sha256(json.dumps(lock, sort_keys=True, separators=(",", ":"), ensure_ascii=False).encode())


def show(revision: str, path: str) -> bytes:
    try:
        return subprocess.check_output(["git", "show", f"{revision}:{path}"], cwd=ROOT, stderr=subprocess.PIPE)
    except subprocess.CalledProcessError as exc:
        detail = exc.stderr.decode("utf-8", errors="replace").strip()
        raise SystemExit(f"required provenance input {path!r} is unavailable at {revision}: {detail}") from None


def github_json(url: str) -> dict:
    headers = {"Accept": "application/vnd.github+json", "User-Agent": USER_AGENT,
               "X-GitHub-Api-Version": "2022-11-28"}
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=45) as response:
            return json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        raise SystemExit(f"could not verify Director X native build evidence ({exc.code}): {url}") from None
    except (urllib.error.URLError, TimeoutError, ValueError) as exc:
        raise SystemExit(f"could not verify Director X native build evidence: {exc}") from None


def download_artifact(url: str) -> bytes:
    headers = {"User-Agent": USER_AGENT, "Accept": "application/vnd.github+json"}
    token = os.environ.get("GH_TOKEN") or os.environ.get("GITHUB_TOKEN")
    if token:
        headers["Authorization"] = f"Bearer {token}"
    request = urllib.request.Request(url, headers=headers)
    try:
        with urllib.request.urlopen(request, timeout=120) as response:
            chunks, total = [], 0
            while True:
                chunk = response.read(1024 * 1024)
                if not chunk:
                    break
                total += len(chunk)
                if total > MAX_ARTIFACT_BYTES:
                    raise SystemExit("native build artifact exceeds the verification size limit")
                chunks.append(chunk)
            return b"".join(chunks)
    except urllib.error.HTTPError as exc:
        raise SystemExit(f"could not download Director X native build artifact ({exc.code})") from None
    except urllib.error.URLError as exc:
        raise SystemExit(f"could not download Director X native build artifact: {exc}") from None


def verify_directorx_run(lock: dict, run_id: str, aar: pathlib.Path, pom: pathlib.Path) -> dict:
    source, artifact_lock = lock["source"], lock["artifact"]
    if str(source.get("buildRunId", "")) != run_id or str(artifact_lock.get("buildRunId", "")) != run_id:
        raise SystemExit("requested native run ID does not match native-lock.json")
    build_repository = source.get("buildRepository", source.get("repository", "")).rstrip("/")
    if build_repository != f"https://github.com/{REPOSITORY}":
        raise SystemExit("native lock must identify the Director X repository as build provenance")
    if source.get("buildWorkflow") != WORKFLOW_PATH or artifact_lock.get("buildArtifactName") != ARTIFACT_NAME:
        raise SystemExit("native lock workflow/artifact identity is missing or incorrect")
    expected_head = source.get("buildHeadSha", "")
    if len(expected_head) != 40 or any(c not in "0123456789abcdef" for c in expected_head):
        raise SystemExit("native lock buildHeadSha is invalid")

    api = f"https://api.github.com/repos/{REPOSITORY}"
    run_url = f"{api}/actions/runs/{run_id}"
    run = github_json(run_url)
    repo = (run.get("repository") or {}).get("full_name", "")
    if repo.lower() != REPOSITORY.lower():
        raise SystemExit("native workflow run belongs to a different repository")
    if run.get("head_sha") != expected_head:
        raise SystemExit("Director X native workflow head SHA does not match native-lock buildHeadSha")
    if run.get("path") != WORKFLOW_PATH:
        raise SystemExit("native workflow run did not execute the pinned FFmpeg build workflow")
    if run.get("event") != "workflow_dispatch":
        raise SystemExit("native build must be explicitly workflow_dispatch-triggered")
    if run.get("status") != "completed" or run.get("conclusion") != "success":
        raise SystemExit("Director X native build workflow has not completed successfully")
    if run.get("head_branch") != source.get("buildBranch"):
        raise SystemExit("native workflow branch does not match native-lock buildBranch")
    if run.get("created_at") != source.get("builtAt"):
        raise SystemExit("native lock builtAt does not match the native workflow run creation time")

    # Verify that the exact recipe and workflow used by the native build are
    # the same reviewed files present in the release source tree.
    for relative in FILES:
        remote = github_json(
            f"{api}/contents/{urllib.parse.quote(relative, safe='/')}?ref={expected_head}"
        )
        if remote.get("encoding") != "base64" or not isinstance(remote.get("content"), str):
            raise SystemExit(f"native build source file could not be verified: {relative}")
        try:
            remote_bytes = __import__("base64").b64decode(remote["content"], validate=False)
        except (ValueError, TypeError):
            raise SystemExit(f"native build source file is malformed at build head: {relative}") from None
        try:
            source_bytes = subprocess.check_output(
                ["git", "show", f"{expected_head}:{relative}"], cwd=ROOT, stderr=subprocess.PIPE
            )
        except subprocess.CalledProcessError:
            raise SystemExit(f"native build source snapshot is unavailable: {relative}") from None
        normalize = lambda data: data.replace(b"\\r\\n", b"\\n")
        if sha256(normalize(remote_bytes)) != sha256(normalize(source_bytes)):
            raise SystemExit(f"GitHub source at the native build head does not match its commit: {relative}")

    artifacts = github_json(f"{api}/actions/runs/{run_id}/artifacts?per_page=100").get("artifacts", [])
    matches = [item for item in artifacts if item.get("name") == ARTIFACT_NAME]
    if len(matches) != 1:
        raise SystemExit("native run must contain exactly one complete five-ABI promotion artifact")
    item = matches[0]
    if item.get("expired") or not item.get("archive_download_url"):
        raise SystemExit("Director X native promotion artifact is expired or unavailable")
    size = int(item.get("size_in_bytes") or 0)
    if size <= 0 or size > MAX_ARTIFACT_BYTES:
        raise SystemExit("Director X native promotion artifact has an invalid size")
    payload = download_artifact(item["archive_download_url"])
    if len(payload) > MAX_ARTIFACT_BYTES:
        raise SystemExit("Director X native promotion artifact exceeds the size limit")

    import io
    try:
        with zipfile.ZipFile(io.BytesIO(payload)) as bundle:
            entries = {}
            for info in bundle.infolist():
                if info.is_dir():
                    continue
                name = info.filename.rsplit("/", 1)[-1]
                if name in entries:
                    raise SystemExit(f"duplicate file in native promotion artifact: {name}")
                entries[name] = bundle.read(info)
    except zipfile.BadZipFile:
        raise SystemExit("Director X native promotion artifact is not a valid ZIP archive") from None

    required = {"ffmpeg-kit-next-9.0.2.aar", "ffmpeg-kit-next-9.0.2.pom", "SHA256SUMS", "native-build-metadata.json"}
    if not required.issubset(entries):
        raise SystemExit("Director X native promotion artifact is missing required promotion files")
    aar_bytes, pom_bytes = entries["ffmpeg-kit-next-9.0.2.aar"], entries["ffmpeg-kit-next-9.0.2.pom"]
    if aar_bytes != aar.read_bytes() or pom_bytes != pom.read_bytes():
        raise SystemExit("vendored AAR/POM bytes do not match the retained Director X native build artifact")

    checksums = {}
    for line in entries["SHA256SUMS"].decode("utf-8").splitlines():
        parts = line.split(maxsplit=1)
        if len(parts) != 2:
            raise SystemExit("malformed native promotion SHA256SUMS")
        checksums[pathlib.PurePosixPath(parts[1].lstrip("*")).name] = parts[0]
    if checksums.get("ffmpeg-kit-next-9.0.2.aar") != sha256(aar_bytes) or checksums.get("ffmpeg-kit-next-9.0.2.pom") != sha256(pom_bytes):
        raise SystemExit("native promotion artifact SHA256SUMS does not match its AAR/POM")

    metadata_bytes = entries["native-build-metadata.json"]
    # The retained successful build has a literal backslash-n suffix after its
    # JSON document. Strip only that exact terminal defect before strict parsing.
    if metadata_bytes.endswith(b"\\\\n"):
        metadata_bytes = metadata_bytes[:-2]
    metadata = json.loads(metadata_bytes.decode("utf-8"))
    expected_metadata = {
        "schemaVersion": 1,
        "artifactVersion": "9.0.2",
        # `abis` describes the four Android JNI directories in the AAR.
        # `buildVariants` records all five separately compiled inputs.
        "abis": PACKAGED_ABIS,
        "buildVariants": BUILD_VARIANTS,
        "armv7PackagedVariant": ARMV7_PACKAGED_VARIANT,
        "aarSha256": sha256(aar_bytes),
        "pomSha256": sha256(pom_bytes),
        "wrapperCommit": WRAPPER_COMMIT,
        "ffmpegCommit": FFMPEG_COMMIT,
        "runId": run_id,
        "headSha": expected_head,
        "branch": source["buildBranch"],
        "workflowPath": WORKFLOW_PATH,
    }
    for key, value in expected_metadata.items():
        if metadata.get(key) != value:
            raise SystemExit(f"native build artifact metadata mismatch: {key}")
    return {"runUrl": run.get("html_url", run_url), "headSha": expected_head,
            "artifactId": item.get("id"), "artifactName": item.get("name"),
            "workflowPath": WORKFLOW_PATH, "repository": REPOSITORY}


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--create", action="store_true")
    parser.add_argument("--verify", action="store_true")
    parser.add_argument("--verify-directorx", action="store_true")
    parser.add_argument("--revision", required=True)
    parser.add_argument("--run-id", required=True)
    parser.add_argument("--built-at", default="")
    parser.add_argument("--manifest", default="build-output/native-build-provenance.json")
    parser.add_argument("--aar")
    parser.add_argument("--pom")
    args = parser.parse_args()
    if args.create == args.verify:
        raise SystemExit("choose exactly one of --create or --verify")
    if len(args.revision) != 40 or any(c not in "0123456789abcdef" for c in args.revision):
        raise SystemExit("invalid release source revision")
    if not args.run_id.isdigit():
        raise SystemExit("invalid native workflow run ID")

    lock = json.loads((ROOT / "third_party/ffmpeg-kit-next/native-lock.json").read_text(encoding="utf-8"))
    for relative in FILES:
        committed = show(args.revision, relative)
        working_path = ROOT / relative
        if not working_path.is_file() or sha256(committed.replace(b"\r\n", b"\n")) != sha256(working_path.read_bytes().replace(b"\r\n", b"\n")):
            raise SystemExit(f"source checkout mismatch for provenance input {relative}")
    if lock["source"]["commit"] != WRAPPER_COMMIT or lock["source"]["ffmpegRevision"] != FFMPEG_COMMIT:
        raise SystemExit("native lock does not pin the reviewed FFmpegKitNext/FFmpeg source revisions")
    if lock["source"]["securityPatchSha256"] != sha256((ROOT / lock["source"]["securityPatch"]).read_bytes().replace(b"\r\n", b"\n")):
        raise SystemExit("native lock security patch digest mismatch")
    if lock["build"]["abis"] != BUILD_VARIANTS:
        raise SystemExit("native lock ABI inventory mismatch")

    manifest_path = pathlib.Path(args.manifest)
    aar = pathlib.Path(args.aar) if args.aar else manifest_path.parent / "ffmpeg-kit-next-9.0.2.aar"
    pom = pathlib.Path(args.pom) if args.pom else manifest_path.parent / "ffmpeg-kit-next-9.0.2.pom"
    if not aar.is_file() or not pom.is_file():
        raise SystemExit("assembled AAR/POM missing for provenance binding")
    hashes = {"aarSha256": sha256(aar.read_bytes()), "pomSha256": sha256(pom.read_bytes())}
    if hashes["aarSha256"] != lock["artifact"]["sha256"] or hashes["pomSha256"] != lock["artifact"]["pomSha256"]:
        raise SystemExit("assembled AAR/POM does not match native-lock.json")

    native_lock_sha = lock_digest(lock)
    if args.create:
        if args.built_at != lock["source"].get("builtAt"):
            raise SystemExit("requested builtAt does not match native-lock source record")
        data = {"schemaVersion": 2, "runId": args.run_id, "releaseRevision": args.revision,
                "builtAt": args.built_at, "nativeLockSha256": native_lock_sha, **hashes}
        manifest_path.parent.mkdir(parents=True, exist_ok=True)
        manifest_path.write_text(json.dumps(data, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print("Created local FFmpeg binding; Director X Actions evidence remains a separate mandatory gate")
        return

    data = json.loads(manifest_path.read_text(encoding="utf-8"))
    expected = {"schemaVersion": 2, "runId": args.run_id, "releaseRevision": args.revision,
                "builtAt": lock["source"]["builtAt"], "nativeLockSha256": native_lock_sha, **hashes}
    for key, value in expected.items():
        if data.get(key) != value:
            raise SystemExit(f"native provenance mismatch: {key}")
    if args.verify_directorx:
        evidence = verify_directorx_run(lock, args.run_id, aar, pom)
        data["directorxBuild"] = evidence
        manifest_path.write_text(json.dumps(data, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print("Verified successful Director X native workflow, exact run head, retained five-ABI artifact bytes, checksums, source pins and security recipe")
    else:
        print("Verified local native lock, pinned sources, security patch, build recipe and vendored AAR/POM")


if __name__ == "__main__":
    main()
