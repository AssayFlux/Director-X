#!/usr/bin/env python3
"""Validation helpers for the standalone FFmpeg Android runtime package."""
from __future__ import annotations

import re

CORE_LIBRARIES = {
    "libavcodec.so",
    "libavfilter.so",
    "libavformat.so",
    "libavutil.so",
    "libswresample.so",
    "libswscale.so",
}

# ELF e_ident[EI_CLASS], e_machine
ABI_ELF_IDENTITIES = {
    "armeabi-v7a": (1, 40),       # ELFCLASS32, EM_ARM
    "armeabi-v7a-neon": (1, 40),
    "arm64-v8a": (2, 183),        # ELFCLASS64, EM_AARCH64
    "x86": (1, 3),                # ELFCLASS32, EM_386
    "x86_64": (2, 62),            # ELFCLASS64, EM_X86_64
}


def elf_identity(data: bytes) -> tuple[int, int]:
    """Return (ELF class, machine), rejecting truncated or malformed headers."""
    if len(data) < 20 or data[:4] != b"\x7fELF":
        raise ValueError("Payload is not a complete ELF header")
    elf_class, data_encoding = data[4], data[5]
    if elf_class not in (1, 2):
        raise ValueError(f"Unsupported ELF class: {elf_class}")
    if data_encoding != 1:
        raise ValueError("Only little-endian Android ELF payloads are supported")
    return elf_class, int.from_bytes(data[18:20], "little")


def validate_elf_identity(data: bytes, abi: str) -> tuple[int, int]:
    expected = ABI_ELF_IDENTITIES.get(abi)
    if expected is None:
        raise ValueError(f"Unsupported Android ABI: {abi}")
    actual = elf_identity(data)
    if actual != expected:
        raise ValueError(f"ELF identity mismatch for {abi}: expected {expected}, got {actual}")
    return actual


def load_segment_alignments(readelf_output: str) -> list[int]:
    """Parse LOAD segment alignment values from readelf -lW output."""
    alignments: list[int] = []
    for line in readelf_output.splitlines():
        fields = line.split()
        if fields and fields[0] == "LOAD":
            try:
                alignments.append(int(fields[-1], 0))
            except (ValueError, IndexError) as error:
                raise ValueError(f"Invalid LOAD segment alignment: {line}") from error
    return alignments


def validate_page_alignment(alignments: list[int], page_size: int = 16384) -> None:
    if not alignments:
        raise ValueError("ELF contains no LOAD segment alignment records")
    if page_size <= 0 or any(value < page_size or value % page_size != 0 for value in alignments):
        raise ValueError(f"All LOAD segments must be aligned to at least {page_size} bytes")


def aar_library_name(library_name: str, build_variant: str) -> str:
    if library_name not in CORE_LIBRARIES:
        raise ValueError(f"Unexpected FFmpeg library: {library_name}")
    if build_variant == "armeabi-v7a-neon":
        return library_name.removesuffix(".so") + "_neon.so"
    if build_variant in ABI_ELF_IDENTITIES:
        return library_name
    raise ValueError(f"Unsupported FFmpeg build variant: {build_variant}")
