#!/usr/bin/env python3
"""Merge independently built FFmpegKitNext ABI AARs into one verified archive."""
from __future__ import annotations

import argparse
import hashlib
import json
import zipfile
from pathlib import Path

EXPECTED = {
    "armeabi-v7a": "armeabi-v7a",
    "armeabi-v7a-neon": "armeabi-v7a-neon",
    "arm64-v8a": "arm64-v8a",
    "x86": "x86",
    "x86_64": "x86_64",
}


def sha256(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as stream:
        for chunk in iter(lambda: stream.read(1024 * 1024), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input-root", required=True, type=Path)
    parser.add_argument("--output-dir", required=True, type=Path)
    args = parser.parse_args()

    aar_by_abi: dict[str, Path] = {}
    pom_by_abi: dict[str, Path] = {}
    for artifact_dir in sorted(args.input_root.iterdir()):
        if not artifact_dir.is_dir():
            continue
        name = artifact_dir.name.removeprefix("ffmpeg-abi-")
        if name not in EXPECTED:
            raise SystemExit(f"unexpected ABI artifact directory: {artifact_dir.name}")
        aars = list(artifact_dir.rglob("ffmpeg-kit-next-9.0.2.aar"))
        poms = list(artifact_dir.rglob("ffmpeg-kit-next-9.0.2.pom"))
        if len(aars) != 1 or len(poms) != 1:
            raise SystemExit(f"{name}: expected exactly one AAR and POM, found {len(aars)} and {len(poms)}")
        aar_by_abi[name] = aars[0]
        pom_by_abi[name] = poms[0]

    if set(aar_by_abi) != set(EXPECTED):
        missing = sorted(set(EXPECTED) - set(aar_by_abi))
        raise SystemExit(f"missing ABI build artifacts: {', '.join(missing)}")

    pom_bytes = {path.read_bytes() for path in pom_by_abi.values()}
    if len(pom_bytes) != 1:
        raise SystemExit("ABI builds produced different Maven POM files")
    pom_data = next(iter(pom_bytes))
    if b"<version>9.0.2</version>" not in pom_data or b"<artifactId>ffmpeg-kit-next</artifactId>" not in pom_data:
        raise SystemExit("POM does not identify FFmpegKitNext 9.0.2")

    base_entries: dict[str, bytes] | None = None
    native_entries: dict[str, bytes] = {}
    for abi, path in aar_by_abi.items():
        with zipfile.ZipFile(path) as archive:
            entries = {info.filename: archive.read(info) for info in archive.infolist() if not info.is_dir()}
        current_native = {name: data for name, data in entries.items() if name.startswith("jni/")}
        current_abis = {name.split("/")[1] for name in current_native if name.count("/") >= 2}
        if current_abis != {EXPECTED[abi]}:
            raise SystemExit(f"{abi}: AAR contains ABI directories {sorted(current_abis)}, expected only {EXPECTED[abi]}")
        if not current_native or any(not name.endswith(".so") for name in current_native):
            raise SystemExit(f"{abi}: unexpected or empty JNI payload")
        non_native = {name: data for name, data in entries.items() if not name.startswith("jni/")}
        if base_entries is None:
            base_entries = non_native
        elif non_native != base_entries:
            raise SystemExit(f"{abi}: non-native AAR contents differ from the other ABI builds")
        overlap = set(native_entries).intersection(current_native)
        if overlap:
            raise SystemExit(f"{abi}: duplicate native library paths: {sorted(overlap)}")
        native_entries.update(current_native)

    assert base_entries is not None
    merged = {**base_entries, **native_entries}
    all_abis = {name.split("/")[1] for name in native_entries}
    if all_abis != set(EXPECTED.values()):
        raise SystemExit(f"merged AAR ABI inventory mismatch: {sorted(all_abis)}")

    args.output_dir.mkdir(parents=True, exist_ok=True)
    aar_out = args.output_dir / "ffmpeg-kit-next-9.0.2.aar"
    pom_out = args.output_dir / "ffmpeg-kit-next-9.0.2.pom"
    with zipfile.ZipFile(aar_out, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for name, data in sorted(merged.items()):
            archive.writestr(name, data)
    pom_out.write_bytes(pom_data)

    # Re-open the final archive and verify its complete ABI inventory.
    with zipfile.ZipFile(aar_out) as archive:
        final_abis = {
            name.split("/")[1]
            for name in archive.namelist()
            if name.startswith("jni/") and name.count("/") >= 2
        }
        if final_abis != set(EXPECTED.values()):
            raise SystemExit("final AAR failed its ABI inventory re-check")

    sums = [
        f"{sha256(aar_out)}  {aar_out.name}",
        f"{sha256(pom_out)}  {pom_out.name}",
    ]
    (args.output_dir / "SHA256SUMS").write_text("\n".join(sums) + "\n", encoding="utf-8")
    (args.output_dir / "native-build-metadata.json").write_text(
        json.dumps({
            "schemaVersion": 1,
            "artifactVersion": "9.0.2",
            "abis": ["armeabi-v7a", "armeabi-v7a-neon", "arm64-v8a", "x86", "x86_64"],
            "aarSha256": sha256(aar_out),
            "pomSha256": sha256(pom_out),
            "nativeLibraryCount": len(native_entries),
        }, indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )
    print(f"Merged {len(native_entries)} native libraries for {len(final_abis)} ABIs.")
    print(f"AAR SHA-256: {sha256(aar_out)}")
    print(f"POM SHA-256: {sha256(pom_out)}")


if __name__ == "__main__":
    main()
