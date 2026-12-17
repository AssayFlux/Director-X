#!/usr/bin/env python3
"""Merge five FFmpeg build variants into four Android ABI directories.

Android has no distinct armeabi-v7a-neon ABI. Both ARMv7 variants target
the armeabi-v7a ABI; the NEON build is selected for the packaged ARMv7
payload while the baseline build remains a separately compiled/tested gate.
"""
from __future__ import annotations

import argparse
import hashlib
import json
import zipfile
from pathlib import Path

# Artifact directory -> actual Android ABI directory in the AAR.
EXPECTED = {
    "armeabi-v7a": "armeabi-v7a",
    "armeabi-v7a-neon": "armeabi-v7a",
    "arm64-v8a": "arm64-v8a",
    "x86": "x86",
    "x86_64": "x86_64",
}
# Both ARMv7 builds are compiled, but they cannot coexist as separate JNI
# directories in an Android AAR. Prefer the NEON-optimized build output.
PACKAGE_VARIANT = {
    "armeabi-v7a": False,
    "armeabi-v7a-neon": True,
    "arm64-v8a": True,
    "x86": True,
    "x86_64": True,
}
PACKAGED_ABIS = sorted(set(EXPECTED.values()))
BUILD_VARIANTS = list(EXPECTED)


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

    if not args.input_root.is_dir():
        raise SystemExit(f"ABI artifact input directory does not exist: {args.input_root}")

    aar_by_variant: dict[str, Path] = {}
    pom_by_variant: dict[str, Path] = {}
    for artifact_dir in sorted(args.input_root.iterdir()):
        if not artifact_dir.is_dir():
            continue
        variant = artifact_dir.name.removeprefix("ffmpeg-abi-")
        if variant not in EXPECTED:
            raise SystemExit(f"unexpected ABI artifact directory: {artifact_dir.name}")
        if variant in aar_by_variant:
            raise SystemExit(f"duplicate ABI build variant artifact: {variant}")
        aars = list(artifact_dir.rglob("ffmpeg-kit-next-9.0.2.aar"))
        poms = list(artifact_dir.rglob("ffmpeg-kit-next-9.0.2.pom"))
        if len(aars) != 1 or len(poms) != 1:
            raise SystemExit(f"{variant}: expected exactly one AAR and POM, found {len(aars)} and {len(poms)}")
        aar_by_variant[variant] = aars[0]
        pom_by_variant[variant] = poms[0]

    if set(aar_by_variant) != set(EXPECTED):
        missing = sorted(set(EXPECTED) - set(aar_by_variant))
        raise SystemExit(f"missing ABI build artifacts: {', '.join(missing)}")

    pom_bytes = {path.read_bytes() for path in pom_by_variant.values()}
    if len(pom_bytes) != 1:
        raise SystemExit("ABI builds produced different Maven POM files")
    pom_data = next(iter(pom_bytes))
    if b"<version>9.0.2</version>" not in pom_data or b"<artifactId>ffmpeg-kit-next</artifactId>" not in pom_data:
        raise SystemExit("POM does not identify FFmpegKitNext 9.0.2")

    base_entries: dict[str, bytes] | None = None
    native_by_variant: dict[str, dict[str, bytes]] = {}
    for variant, path in aar_by_variant.items():
        with zipfile.ZipFile(path) as archive:
            entries = {info.filename: archive.read(info) for info in archive.infolist() if not info.is_dir()}
        current_native = {name: data for name, data in entries.items() if name.startswith("jni/")}
        expected_abi = EXPECTED[variant]
        current_abis = {
            name.split("/")[1] for name in current_native
            if name.count("/") >= 2 and len(name.split("/")) >= 3
        }
        if current_abis != {expected_abi}:
            raise SystemExit(
                f"{variant}: AAR contains ABI directories {sorted(current_abis)}, "
                f"expected Android ABI directory {expected_abi}"
            )
        if not current_native or any(not name.endswith(".so") for name in current_native):
            raise SystemExit(f"{variant}: unexpected or empty JNI payload")
        non_native = {name: data for name, data in entries.items() if not name.startswith("jni/")}
        if base_entries is None:
            base_entries = non_native
        elif non_native != base_entries:
            raise SystemExit(f"{variant}: non-native AAR contents differ from the other ABI builds")
        native_by_variant[variant] = current_native

    # The baseline and NEON builds share one Android ABI path. Package only
    # the NEON variant, while requiring both builds to pass before assembly.
    selected_variants = [variant for variant in BUILD_VARIANTS if PACKAGE_VARIANT[variant]]
    selected_native: dict[str, bytes] = {}
    for variant in selected_variants:
        current_native = native_by_variant[variant]
        overlap = set(selected_native).intersection(current_native)
        if overlap:
            raise SystemExit(f"{variant}: duplicate native library paths: {sorted(overlap)}")
        selected_native.update(current_native)

    assert base_entries is not None
    merged = {**base_entries, **selected_native}
    final_abis = {
        name.split("/")[1] for name in selected_native
        if name.startswith("jni/") and name.count("/") >= 2
    }
    if final_abis != set(PACKAGED_ABIS):
        raise SystemExit(
            f"merged AAR ABI inventory mismatch: {sorted(final_abis)}, "
            f"expected {PACKAGED_ABIS}"
        )

    args.output_dir.mkdir(parents=True, exist_ok=True)
    aar_out = args.output_dir / "ffmpeg-kit-next-9.0.2.aar"
    pom_out = args.output_dir / "ffmpeg-kit-next-9.0.2.pom"
    with zipfile.ZipFile(aar_out, "w", compression=zipfile.ZIP_DEFLATED, compresslevel=9) as archive:
        for name, data in sorted(merged.items()):
            archive.writestr(name, data)
    pom_out.write_bytes(pom_data)

    # Re-open the output and verify every JNI path, not just directory names.
    with zipfile.ZipFile(aar_out) as archive:
        final_entries = [name for name in archive.namelist() if name.startswith("jni/")]
        verified_abis = {
            name.split("/")[1] for name in final_entries
            if name.count("/") >= 2 and len(name.split("/")) >= 3
        }
        if verified_abis != set(PACKAGED_ABIS):
            raise SystemExit("final AAR failed its ABI inventory re-check")
        if len(final_entries) != len(set(final_entries)):
            raise SystemExit("final AAR contains duplicate JNI library paths")

    sums = [
        f"{sha256(aar_out)}  {aar_out.name}",
        f"{sha256(pom_out)}  {pom_out.name}",
    ]
    (args.output_dir / "SHA256SUMS").write_text("\n".join(sums) + "\n", encoding="utf-8")
    (args.output_dir / "native-build-metadata.json").write_text(
        json.dumps({
            "schemaVersion": 1,
            "artifactVersion": "9.0.2",
            "abis": PACKAGED_ABIS,
            "buildVariants": BUILD_VARIANTS,
            "armv7PackagedVariant": "armeabi-v7a-neon",
            "aarSha256": sha256(aar_out),
            "pomSha256": sha256(pom_out),
            "nativeLibraryCount": len(selected_native),
        }, indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
    )
    print(
        f"Merged {len(selected_native)} native libraries for {len(final_abis)} Android ABIs "
        f"from {len(BUILD_VARIANTS)} successful build variants."
    )
    print(f"ARMv7 package selection: armeabi-v7a-neon -> jni/armeabi-v7a/")
    print(f"AAR SHA-256: {sha256(aar_out)}")
    print(f"POM SHA-256: {sha256(pom_out)}")


if __name__ == "__main__":
    main()
