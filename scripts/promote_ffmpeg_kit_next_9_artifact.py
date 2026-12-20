#!/usr/bin/env python3
"""Promote a verified FFmpegKitNext 9.0.2 CI artifact into the pinned app dependency."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
WRAPPER_COMMIT = "9f04bf1e3c97def70b98e198cb80a57b43ef5b45"
FFMPEG_COMMIT = "946fcce07b6dcd0331c8cc609192aeff5e1924f8"
OLD_AAR = "third_party/ffmpeg-kit-next/ffmpeg-kit-next-8.1.0.aar"
OLD_POM = "third_party/ffmpeg-kit-next/ffmpeg-kit-next-8.1.0.pom"
NEW_AAR = "third_party/ffmpeg-kit-next/ffmpeg-kit-next-9.0.2.aar"
NEW_POM = "third_party/ffmpeg-kit-next/ffmpeg-kit-next-9.0.2.pom"
OLD_AAR_SHA = "7971240aff84ce59a4ab28400bb4af59d24c20ce68c25525d41d910246ccff62"


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def replace_text(relative: str, old: str, new: str, expected: int | None = None) -> None:
    path = ROOT / relative
    text = path.read_text(encoding="utf-8")
    count = text.count(old)
    if count == 0:
        if new in text:
            return
        raise SystemExit(f"{relative}: neither the expected old nor new text was found: {old!r}")
    if expected is not None and count != expected:
        raise SystemExit(f"{relative}: expected {expected} occurrence(s) of {old!r}, found {count}")
    path.write_text(text.replace(old, new), encoding="utf-8")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--artifact-dir", required=True)
    parser.add_argument("--run-id", required=True)
    parser.add_argument("--head-sha", required=True)
    parser.add_argument("--built-at", required=True)
    parser.add_argument("--branch", required=True)
    parser.add_argument("--artifact-id", required=True)
    parser.add_argument("--artifact-sha256", required=True)
    parser.add_argument("--artifact-size", required=True, type=int)
    args = parser.parse_args()

    artifact_dir = Path(args.artifact_dir)
    output_dir = artifact_dir / "build-output"
    if not output_dir.is_dir():
        output_dir = artifact_dir
    aar_source = output_dir / "ffmpeg-kit-next-9.0.2.aar"
    pom_source = output_dir / "ffmpeg-kit-next-9.0.2.pom"
    if not aar_source.is_file() or not pom_source.is_file():
        raise SystemExit("Successful native workflow artifact is missing the 9.0.2 AAR or POM")
    metadata_path = output_dir / "native-build-metadata.json"
    if not metadata_path.is_file():
        raise SystemExit("Native evidence is missing native-build-metadata.json")
    metadata = json.loads(metadata_path.read_text(encoding="utf-8"))
    expected_metadata = {
        "schemaVersion": 1,
        "artifactVersion": "9.0.2",
        "abis": ["arm64-v8a", "armeabi-v7a", "x86", "x86_64"],
        "buildVariants": ["armeabi-v7a", "armeabi-v7a-neon", "arm64-v8a", "x86", "x86_64"],
        "armv7PackagedVariant": "armeabi-v7a-neon",
        "nativeLibraryCount": 40,
        "wrapperCommit": WRAPPER_COMMIT,
        "ffmpegCommit": FFMPEG_COMMIT,
        "runId": str(args.run_id),
        "headSha": args.head_sha,
        "branch": args.branch,
        "workflowPath": ".github/workflows/ffmpeg-native-build-9.0.2.yml",
    }
    for key, value in expected_metadata.items():
        if metadata.get(key) != value:
            raise SystemExit(f"Native workflow evidence mismatch: {key}")
    if metadata.get("aarSha256") != sha256(aar_source) or metadata.get("pomSha256") != sha256(pom_source):
        raise SystemExit("Native workflow metadata hashes do not match the downloaded AAR/POM")
    pom_text = pom_source.read_text(encoding="utf-8")
    if "<version>9.0.2</version>" not in pom_text or "<artifactId>ffmpeg-kit-next</artifactId>" not in pom_text:
        raise SystemExit("Native POM does not identify the FFmpegKitNext 9.0.2 artifact")

    # Validate every source byte and checksum before mutating the checkout.
    aar_hash = sha256(aar_source)
    pom_hash = sha256(pom_source)
    sums_path = output_dir / "SHA256SUMS"
    if not sums_path.is_file():
        raise SystemExit("Native evidence is missing SHA256SUMS")
    sums = {}
    for line in sums_path.read_text(encoding="utf-8").splitlines():
        parts = line.split(maxsplit=1)
        if len(parts) != 2:
            raise SystemExit("Native evidence SHA256SUMS is malformed")
        sums[Path(parts[1].strip().lstrip("*")).name] = parts[0]
    if sums.get(aar_source.name) != aar_hash or sums.get(pom_source.name) != pom_hash:
        raise SystemExit("Promoted AAR/POM hashes do not match the native workflow SHA256SUMS")
    aar_size = aar_source.stat().st_size
    pom_size = pom_source.stat().st_size
    if aar_hash == OLD_AAR_SHA:
        raise SystemExit("Promoted AAR unexpectedly has the previous 8.1.0 checksum")

    aar_target = ROOT / NEW_AAR
    pom_target = ROOT / NEW_POM
    aar_target.parent.mkdir(parents=True, exist_ok=True)
    shutil.copy2(aar_source, aar_target)
    shutil.copy2(pom_source, pom_target)
    for old in (OLD_AAR, OLD_POM):
        old_path = ROOT / old
        if old_path.exists():
            old_path.unlink()
    lock_path = ROOT / "third_party/ffmpeg-kit-next/native-lock.json"
    lock = json.loads(lock_path.read_text(encoding="utf-8"))
    lock["artifact"].update({
        "buildArtifactName": "ffmpeg-kit-next-9.0.2-native-promotion",
        "buildArtifactId": str(args.artifact_id),
        "promotionArtifactSha256": args.artifact_sha256,
        "promotionArtifactSize": args.artifact_size,
        "path": NEW_AAR,
        "size": aar_size,
        "sha256": aar_hash,
        "pomPath": NEW_POM,
        "pomSize": pom_size,
        "pomSha256": pom_hash,
        "buildRunId": str(args.run_id),
    })
    lock["source"].update({
        "repository": "https://github.com/AssayFlux/Director-X",
        "buildWorkflow": ".github/workflows/ffmpeg-native-build-9.0.2.yml",
        "buildBranch": args.branch,
        "commit": WRAPPER_COMMIT,
        "ffmpegRevision": FFMPEG_COMMIT,
        "ffmpegVersion": "9.0.2",
        "builtAt": args.built_at,
        "buildRunId": str(args.run_id),
        "buildHeadSha": args.head_sha,
    })
    lock["source"]["securityPatchSha256"] = sha256(ROOT / lock["source"]["securityPatch"])
    lock["build"]["abis"] = ["armeabi-v7a", "armeabi-v7a-neon", "arm64-v8a", "x86", "x86_64"]
    lock["build"]["command"] = (
        "nix develop .#android-r27d -c ./android.sh --arch=<ABI> --enable-lib-libass "
        "--enable-lib-libjxl --enable-lib-android-media-codec --enable-lib-android-zlib "
        "--enable-lib-openh264 --jobs=8"
    )
    for component in lock["components"]:
        if component["name"] == "ffmpeg-kit-next":
            component.update({
                "version": "9.0.2",
                "commit": WRAPPER_COMMIT,
                "purl": f"pkg:github/arthenica/ffmpeg-kit-next@{WRAPPER_COMMIT}",
            })
        elif component["name"] == "FFmpeg":
            component.update({
                "version": "9.0.2",
                "commit": FFMPEG_COMMIT,
                "purl": f"pkg:generic/ffmpeg@9.0.2",
            })
    for advisory in lock["advisories"]:
        if advisory["id"] == "CVE-2026-8461":
            advisory["fixedVersion"] = "9.0.2"
            advisory["rationale"] = "The shipped FFmpeg 9.0.2 source includes the upstream fix."
    prep = (ROOT / "scripts/prepare_ffmpeg_kit_next_9_source.sh").read_text(encoding="utf-8")
    match = re.search(r"FFMPEG_SECURITY_COMMITS=\(\s*(.*?)\s*\)", prep, re.S)
    if not match:
        raise SystemExit("Could not read the pinned FFmpeg security backport inventory")
    commits = re.findall(r"(?m)^\s*([0-9a-f]{40})\s*$", match.group(1))
    lock["security"]["backportedCommits"] = commits + [
        "96eea3824100b195294ebba9570c6a66427a4920",
        "439b452f9fe916a9f7d8788ab6afee8fac846b0b",
    ]
    lock["security"]["backportMethod"] = (
        "Pinned upstream commits plus an idempotent source-equivalent ProRes slice-reserve port; "
        "review horizon remains unchanged pending full advisory review."
    )
    lock_path.write_text(json.dumps(lock, indent=2) + "\n", encoding="utf-8")

    gradle_path = ROOT / "app/build.gradle.kts"
    gradle_text = gradle_path.read_text(encoding="utf-8")
    if NEW_AAR not in gradle_text:
        raise SystemExit("app/build.gradle.kts does not reference the expected FFmpegKitNext 9.0.2 AAR")
    gradle_text, hash_count = re.subn(
        r'(?m)^(\\s*val ffmpegKitAarSha256 = ")[0-9a-f]{64}("$)',
        rf"\\g<1>{aar_hash}\\2",
        gradle_text,
    )
    if hash_count != 1:
        raise SystemExit(f"app/build.gradle.kts: expected one FFmpegKitNext checksum declaration, found {hash_count}")
    gradle_path.write_text(gradle_text, encoding="utf-8")

    registry_path = ROOT / "scripts/capability_registry.json"
    registry = json.loads(registry_path.read_text(encoding="utf-8"))
    ffmpeg_entry = next(item for item in registry["dependencies"] if item["id"] == "ffmpeg")
    ffmpeg_entry["version"] = "9.0.2 (FFmpeg 9.0.2)"
    ffmpeg_entry["coordinate"] = NEW_AAR
    ffmpeg_entry["notice"]["sourceOfferText"] = (
        "Exact corresponding-source recipe for this LGPL v3.0-or-later build:\n"
        f"https://github.com/arthenica/ffmpeg-kit-next/tree/{WRAPPER_COMMIT}\n"
        f"FFmpeg source revision {FFMPEG_COMMIT}; configure command: "
        "nix develop .#android-r27d -c ./android.sh --arch=<ABI> --enable-lib-libass --enable-lib-libjxl "
        "--enable-lib-android-media-codec --enable-lib-android-zlib --enable-lib-openh264 --jobs=8\n"
        "The security patch at third_party/ffmpeg-kit-next/directorx-security.patch, complete recipe, checksums, "
        "disabled components, and source revisions are recorded in third_party/ffmpeg-kit-next/native-lock.json "
        "and the installed source-offer resource."
    )
    registry_path.write_text(json.dumps(registry, indent=2) + "\n", encoding="utf-8")

    offer_path = ROOT / "app/src/main/res/raw/ffmpeg_kit_next_source_offer.txt"
    offer_text = offer_path.read_text(encoding="utf-8")
    old_build_revision = "b68e23d9c72384e005b546cd4b2bed3ece0cd48d"
    if old_build_revision not in offer_text:
        raise SystemExit("Source offer does not contain the expected previous Director X build revision")
    offer_text = offer_text.replace(old_build_revision, args.head_sha, 1)
    old_aar_hash = "44e96b4cb4a1b35e7a38d8cdc1a9707aaae17fffd83cee7f1da56663bd87b2f6"
    if old_aar_hash not in offer_text:
        raise SystemExit("Source offer does not contain the expected previous AAR checksum")
    offer_text = offer_text.replace(old_aar_hash, aar_hash, 1)
    offer_text, pom_count = re.subn(
        r"(?m)^(The POM checksum is\\s*)[0-9a-f]{64}(\\.)$",
        rf"\\g<1>{pom_hash}\\2",
        offer_text,
    )
    if pom_count == 0:
        offer_text, pom_count = re.subn(
            r"(?m)^(.*POM checksum is\\s*)[0-9a-f]{64}(\\.)$",
            rf"\\g<1>{pom_hash}\\2",
            offer_text,
        )
    if pom_count != 1:
        raise SystemExit("Source offer must contain exactly one POM checksum")
    old_command = "./nix-android.sh -p android-r27d --arch=arm-v7a"
    new_command = "nix develop .#android-r27d -c ./android.sh --arch=<ABI>"
    if old_command not in offer_text:
        raise SystemExit("Source offer is missing the previously documented native build command")
    offer_text = offer_text.replace(old_command, new_command, 1)
    offer_path.write_text(offer_text, encoding="utf-8")

    acknowledgments_path = ROOT / "ACKNOWLEDGMENTS.md"
    acknowledgments = acknowledgments_path.read_text(encoding="utf-8")
    acknowledgments = acknowledgments.replace(
        "- FFmpegKitNext / FFmpeg and bundled native components:",
        "- FFmpegKitNext 9.0.2 / FFmpeg 9.0.2 and bundled native components:",
        1,
    )
    acknowledgments_path.write_text(acknowledgments, encoding="utf-8")

    import subprocess, sys
    subprocess.run([sys.executable, "scripts/generate_capability_registry.py"], cwd=ROOT, check=True)

    models_path = ROOT / "docs/models.md"
    models_text = models_path.read_text(encoding="utf-8")
    old_row = next((line for line in models_text.splitlines() if "ffmpeg-kit-next-8.1.0.aar" in line), None)
    if old_row is None:
        old_row = next((line for line in models_text.splitlines() if "ffmpeg-kit-next-9.0.2.aar" in line), None)
    if old_row is None:
        raise SystemExit("docs/models.md is missing the active FFmpeg native dependency row")
    new_row = (
        f"| `ffmpeg-kit-next-9.0.2.aar` / FFmpeg 9.0.2 | Active source-pinned native dep | "
        f"Vendored build from `arthenica/ffmpeg-kit-next@{WRAPPER_COMMIT}`; exact recipe and component revisions in "
        f"`third_party/ffmpeg-kit-next/native-lock.json` | Five Android build targets; 16 KB LOAD alignment verified "
        f"for arm64-v8a and x86_64 | LGPL-3.0-or-later build; advisory reconciliation recorded 2026-11-21, review horizon 2027-02-19 | "
        f"The recorded artifact is {aar_size:,}-byte AAR with SHA-256 `{aar_hash}`; native SBOM is generated from the updated lock. |"
    )
    models_path.write_text(models_text.replace(old_row, new_row), encoding="utf-8")

    print(f"Promoted FFmpegKitNext 9.0.2: AAR={aar_size} bytes sha256={aar_hash}; POM={pom_size} bytes sha256={pom_hash}; artifact={args.artifact_id}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
