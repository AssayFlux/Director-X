#!/usr/bin/env python3
"""Create/verify local FFmpeg promotion binding and upstream Actions evidence."""
from __future__ import annotations

import argparse
import hashlib
import json
import pathlib
import subprocess
import tempfile
import urllib.error
import urllib.parse
import urllib.request
import zipfile

ROOT = pathlib.Path(__file__).resolve().parents[1]
FILES = [
    "third_party/ffmpeg-kit-next/directorx-security.patch",
    "scripts/prepare_ffmpeg_kit_next_9_source.sh",
]
MAX_UPSTREAM_ARTIFACT_BYTES = 300 * 1024 * 1024
USER_AGENT = "Director-X-FFmpeg-Provenance/1.0"


def digest(data: bytes) -> str:
    return hashlib.sha256(data.replace(b"\r\n", b"\n")).hexdigest()


def lock_digest(lock: dict) -> str:
    encoded = json.dumps(
        lock, sort_keys=True, separators=(",", ":"), ensure_ascii=False
    ).encode("utf-8")
    return hashlib.sha256(encoded).hexdigest()


def show(revision: str, path: str) -> bytes:
    try:
        return subprocess.check_output(
            ["git", "show", f"{revision}:{path}"],
            cwd=ROOT,
            stderr=subprocess.PIPE,
        )
    except subprocess.CalledProcessError as exc:
        detail = exc.stderr.decode("utf-8", errors="replace").strip()
        raise SystemExit(
            f"required provenance input {path!r} is unavailable at revision {revision}: {detail}"
        ) from None


def github_json(url: str) -> dict:
    request = urllib.request.Request(
        url,
        headers={
            "Accept": "application/vnd.github+json",
            "User-Agent": USER_AGENT,
            "X-GitHub-Api-Version": "2022-11-28",
        },
    )
    try:
        with urllib.request.urlopen(request, timeout=45) as response:
            return json.loads(response.read().decode("utf-8"))
    except urllib.error.HTTPError as exc:
        if exc.code == 404:
            raise SystemExit(
                f"upstream FFmpeg promotion run is not retrievable (404): {url}; "
                "regenerate the promotion record from a retained successful upstream run"
            ) from None
        raise SystemExit(
            f"could not verify upstream FFmpeg run ({exc.code}): {url}"
        ) from None
    except (urllib.error.URLError, TimeoutError, ValueError) as exc:
        raise SystemExit(f"could not verify upstream FFmpeg run: {exc}") from None


def verify_upstream_run(lock: dict, run_id: str, aar: pathlib.Path, pom: pathlib.Path) -> dict:
    source = lock["source"]
    artifact_lock = lock["artifact"]
    if str(source.get("buildRunId", "")) != run_id:
        raise SystemExit("requested upstream run ID does not match native-lock source.buildRunId")
    if str(artifact_lock.get("buildRunId", "")) != run_id:
        raise SystemExit("requested upstream run ID does not match native-lock artifact.buildRunId")

    parsed = urllib.parse.urlsplit(source["repository"])
    if parsed.scheme != "https" or parsed.netloc.lower() != "github.com":
        raise SystemExit("native-lock upstream repository must be an HTTPS github.com URL")
    repository = parsed.path.strip("/")
    if len(repository.split("/")) != 2:
        raise SystemExit("native-lock upstream repository URL is invalid")

    api_root = f"https://api.github.com/repos/{repository}"
    run_url = f"{api_root}/actions/runs/{run_id}"
    run = github_json(run_url)
    actual_repository = (
        (run.get("head_repository") or {}).get("full_name")
        or (run.get("repository") or {}).get("full_name")
        or ""
    )
    if actual_repository.lower() != repository.lower():
        raise SystemExit("upstream workflow run belongs to a different repository")
    if run.get("head_sha") != source.get("buildHeadSha"):
        raise SystemExit("upstream workflow head SHA does not match native-lock buildHeadSha")
    if run.get("status") != "completed" or run.get("conclusion") != "success":
        raise SystemExit("upstream native build workflow has not completed successfully")

    artifacts_url = f"{api_root}/actions/runs/{run_id}/artifacts?per_page=100"
    artifacts = github_json(artifacts_url).get("artifacts", [])
    aar_name = aar.name
    pom_name = pom.name
    for artifact in artifacts:
        if artifact.get("expired") or not artifact.get("archive_download_url"):
            continue
        size = int(artifact.get("size_in_bytes") or 0)
        if size <= 0 or size > MAX_UPSTREAM_ARTIFACT_BYTES:
            continue
        request = urllib.request.Request(
            artifact["archive_download_url"],
            headers={"User-Agent": USER_AGENT},
        )
        try:
            with urllib.request.urlopen(request, timeout=90) as response, tempfile.TemporaryFile() as archive:
                total = 0
                while True:
                    chunk = response.read(1024 * 1024)
                    if not chunk:
                        break
                    total += len(chunk)
                    if total > MAX_UPSTREAM_ARTIFACT_BYTES:
                        raise SystemExit("upstream artifact exceeds the verification size limit")
                    archive.write(chunk)
                archive.seek(0)
                try:
                    with zipfile.ZipFile(archive) as bundle:
                        names = {entry.filename.rsplit("/", 1)[-1]: entry for entry in bundle.infolist()}
                        if aar_name not in names or pom_name not in names:
                            continue
                        aar_hash = hashlib.sha256(bundle.read(names[aar_name])).hexdigest()
                        pom_hash = hashlib.sha256(bundle.read(names[pom_name])).hexdigest()
                except zipfile.BadZipFile:
                    continue
        except urllib.error.HTTPError as exc:
            if exc.code in (401, 403, 404):
                continue
            raise SystemExit(f"could not download upstream artifact ({exc.code})") from None
        except urllib.error.URLError as exc:
            raise SystemExit(f"could not download upstream artifact: {exc}") from None

        if (
            aar_hash == hashlib.sha256(aar.read_bytes()).hexdigest()
            and pom_hash == hashlib.sha256(pom.read_bytes()).hexdigest()
        ):
            return {
                "runUrl": run.get("html_url", run_url),
                "headSha": run["head_sha"],
                "artifactId": artifact.get("id"),
                "artifactName": artifact.get("name"),
            }

    raise SystemExit(
        "no retained artifact from the upstream run contains AAR and POM bytes "
        "matching the checked-in promotion artifacts"
    )


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--create", action="store_true")
    parser.add_argument("--verify", action="store_true")
    parser.add_argument("--verify-upstream", action="store_true")
    parser.add_argument("--revision", required=True)
    parser.add_argument("--run-id", required=True)
    parser.add_argument("--built-at", default="")
    parser.add_argument("--manifest", default="build-output/native-build-provenance.json")
    parser.add_argument("--aar")
    parser.add_argument("--pom")
    args = parser.parse_args()

    if args.create == args.verify:
        raise SystemExit("choose exactly one of --create or --verify")
    if len(args.revision) != 40 or any(char not in "0123456789abcdef" for char in args.revision):
        raise SystemExit("invalid source revision")
    if not args.run_id.isdigit():
        raise SystemExit("invalid native workflow run ID")

    entries = {}
    for relative_path in FILES:
        committed = show(args.revision, relative_path)
        working_path = ROOT / relative_path
        if not working_path.is_file():
            raise SystemExit(f"required provenance input is missing from the working tree: {relative_path}")
        working = working_path.read_bytes()
        if digest(committed) != digest(working):
            raise SystemExit(f"source checkout mismatch for {relative_path}")
        entries[relative_path] = digest(committed)

    lock = json.loads(
        (ROOT / "third_party/ffmpeg-kit-next/native-lock.json").read_text(encoding="utf-8")
    )
    if (
        lock["source"]["commit"] != "9f04bf1e3c97def70b98e198cb80a57b43ef5b45"
        or lock["source"]["ffmpegRevision"] != "946fcce07b6dcd0331c8cc609192aeff5e1924f8"
    ):
        raise SystemExit("current native lock does not pin the promoted FFmpeg 9.0.2 sources")
    if lock["source"]["securityPatchSha256"] != entries["third_party/ffmpeg-kit-next/directorx-security.patch"]:
        raise SystemExit("native lock security patch digest mismatch")
    if lock["build"]["abis"] != ["armeabi-v7a", "armeabi-v7a-neon", "arm64-v8a", "x86", "x86_64"]:
        raise SystemExit("native lock ABI inventory mismatch")

    native_lock_sha = lock_digest(lock)
    manifest_path = pathlib.Path(args.manifest)
    aar = pathlib.Path(args.aar) if args.aar else manifest_path.parent / "ffmpeg-kit-next-9.0.2.aar"
    pom = pathlib.Path(args.pom) if args.pom else manifest_path.parent / "ffmpeg-kit-next-9.0.2.pom"
    if not aar.is_file() or not pom.is_file():
        raise SystemExit("assembled AAR/POM missing for provenance binding")
    artifact_hashes = {
        "aarSha256": hashlib.sha256(aar.read_bytes()).hexdigest(),
        "pomSha256": hashlib.sha256(pom.read_bytes()).hexdigest(),
    }
    if (
        artifact_hashes["aarSha256"] != lock["artifact"]["sha256"]
        or artifact_hashes["pomSha256"] != lock["artifact"]["pomSha256"]
    ):
        raise SystemExit("assembled AAR/POM does not match the fully reviewed native lock")

    if args.create:
        data = {
            "schemaVersion": 1,
            "runId": args.run_id,
            "headSha": args.revision,
            "builtAt": args.built_at,
            "files": entries,
            "wrapperCommit": "9f04bf1e3c97def70b98e198cb80a57b43ef5b45",
            "ffmpegCommit": "946fcce07b6dcd0331c8cc609192aeff5e1924f8",
            "nativeLockSha256": native_lock_sha,
            **artifact_hashes,
        }
        manifest_path.parent.mkdir(parents=True, exist_ok=True)
        manifest_path.write_text(json.dumps(data, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print("Created local FFmpeg promotion binding; upstream build evidence is a separate release gate")
        return

    data = json.loads(manifest_path.read_text(encoding="utf-8"))
    expected = {
        "schemaVersion": 1,
        "runId": args.run_id,
        "headSha": args.revision,
        "files": entries,
        "wrapperCommit": "9f04bf1e3c97def70b98e198cb80a57b43ef5b45",
        "ffmpegCommit": "946fcce07b6dcd0331c8cc609192aeff5e1924f8",
        "nativeLockSha256": native_lock_sha,
        **artifact_hashes,
    }
    for key, value in expected.items():
        if data.get(key) != value:
            raise SystemExit(f"native provenance mismatch: {key}")
    if not data.get("builtAt"):
        raise SystemExit("native provenance missing builtAt")
    if args.verify_upstream:
        if data.get("builtAt") != lock["source"].get("builtAt"):
            raise SystemExit("native provenance builtAt does not match native-lock promotion record")
        upstream = verify_upstream_run(lock, args.run_id, aar, pom)
        data["upstream"] = upstream
        manifest_path.write_text(json.dumps(data, indent=2, sort_keys=True) + "\n", encoding="utf-8")
        print(
            "Verified upstream FFmpeg Actions run, source head SHA, retained AAR/POM artifact bytes, "
            "native lock, security patch, build recipe and vendored artifacts"
        )
    else:
        print(
            "Verified local native source revision, complete native-lock digest, advisories, wrapper/FFmpeg pins, "
            "security patch, build recipe and AAR/POM; upstream workflow evidence was not queried"
        )


if __name__ == "__main__":
    main()
