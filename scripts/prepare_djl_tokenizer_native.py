#!/usr/bin/env python3
"""Fetch and verify the pinned 16 KB-aligned DJL tokenizer native library."""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import tempfile
import urllib.parse
import urllib.request
from pathlib import Path

from check_16kb_alignment import _read_elf_load_segments, _read_elf_machine


ROOT = Path(__file__).resolve().parents[1]
DEFAULT_MANIFEST = ROOT / "Models/Vision/SigLIP2W8A16/djl-tokenizer-native-source.json"
DEFAULT_OUTPUT = ROOT / "siglip2runtime/build/generated/djlTokenizerJniLibs"


def verify_native_binary(data: bytes, entry: dict) -> list[int]:
    if len(data) != int(entry["bytes"]):
        raise ValueError(f"DJL tokenizer size mismatch: expected {entry['bytes']}, got {len(data)}")
    digest = hashlib.sha256(data).hexdigest()
    if digest != entry["sha256"]:
        raise ValueError(f"DJL tokenizer SHA-256 mismatch: expected {entry['sha256']}, got {digest}")
    machine = _read_elf_machine(data)
    if machine != int(entry["elf_machine"]):
        raise ValueError(f"DJL tokenizer ELF machine mismatch: expected {entry['elf_machine']}, got {machine}")
    segments = list(_read_elf_load_segments(data))
    if not segments:
        raise ValueError("DJL tokenizer has no valid ELF PT_LOAD segments")
    alignments = [segment.align for segment in segments]
    expected_alignments = [int(value) for value in entry["load_alignments"]]
    if alignments != expected_alignments:
        raise ValueError(f"DJL tokenizer ELF alignment mismatch: expected {expected_alignments}, got {alignments}")
    minimum = int(entry["minimum_load_alignment"])
    if any(value < minimum for value in alignments):
        raise ValueError(f"DJL tokenizer is not 16 KB aligned: {alignments}")
    for segment in segments:
        if segment.align <= 0 or (segment.vaddr - segment.offset) % segment.align != 0:
            raise ValueError("DJL tokenizer ELF PT_LOAD offset/vaddr alignment is invalid")
    return alignments


def download_verified(manifest_path: Path, output_root: Path) -> Path:
    manifest = json.loads(manifest_path.read_text(encoding="utf-8"))
    if manifest.get("verification", {}).get("status") != "passed":
        raise ValueError("DJL tokenizer source manifest is not marked verified")
    base_url = manifest["source_base_url"].rstrip("/")
    parsed = urllib.parse.urlparse(base_url)
    if parsed.scheme != "https" or parsed.hostname != "publish.djl.ai":
        raise ValueError("DJL tokenizer source must use the official HTTPS publish.djl.ai host")
    supported = manifest.get("supported_abis", [])
    if supported != ["arm64-v8a"]:
        raise ValueError(f"Unexpected SigLIP2 tokenizer ABI contract: {supported}")
    abi = "arm64-v8a"
    entry = manifest["native_libraries"][abi]
    file_name = entry["file"]
    if file_name != "libdjl_tokenizer.so":
        raise ValueError(f"Unexpected DJL tokenizer native filename: {file_name}")
    url = f"{base_url}/{abi}/{file_name}"
    destination = output_root / abi / file_name
    destination.parent.mkdir(parents=True, exist_ok=True)

    if destination.is_file():
        try:
            verify_native_binary(destination.read_bytes(), entry)
            print(f"Using verified cached DJL tokenizer: {destination}")
            return destination
        except ValueError:
            destination.unlink()

    request = urllib.request.Request(
        url,
        headers={"User-Agent": "Director-X-DJL-Tokenizer-Integrity/1.0"},
    )
    with urllib.request.urlopen(request, timeout=180) as response:
        data = response.read()
    alignments = verify_native_binary(data, entry)

    fd, temporary_name = tempfile.mkstemp(
        prefix="libdjl_tokenizer.",
        suffix=".tmp",
        dir=destination.parent,
    )
    try:
        with os.fdopen(fd, "wb") as output:
            output.write(data)
            output.flush()
            os.fsync(output.fileno())
        os.replace(temporary_name, destination)
    except Exception:
        try:
            os.unlink(temporary_name)
        except FileNotFoundError:
            pass
        raise

    verify_native_binary(destination.read_bytes(), entry)
    print(
        f"Prepared {destination} ({len(data)} bytes, "
        f"sha256={hashlib.sha256(data).hexdigest()}, LOAD alignments={alignments})"
    )
    return destination


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--manifest", type=Path, default=DEFAULT_MANIFEST)
    parser.add_argument("--output-root", type=Path, default=DEFAULT_OUTPUT)
    args = parser.parse_args()
    download_verified(args.manifest, args.output_root)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
