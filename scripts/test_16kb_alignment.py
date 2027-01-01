"""Tests for Android 16 KB ELF alignment checks and Qualcomm DSP exemptions."""
import contextlib
import io
import struct
import tempfile
import unittest
from pathlib import Path

from check_16kb_alignment import check, _is_qnn_hexagon_dsp_skeleton


def synthetic_elf(machine: int, alignment: int) -> bytes:
    data = bytearray(64 + 56)
    data[:4] = b"\\x7fELF"
    data[4] = 2  # ELFCLASS64
    data[5] = 1  # little-endian
    struct.pack_into("<H", data, 18, machine)
    struct.pack_into("<Q", data, 32, 64)  # e_phoff
    struct.pack_into("<H", data, 54, 56)  # e_phentsize
    struct.pack_into("<H", data, 56, 1)   # e_phnum
    struct.pack_into("<I", data, 64, 1)   # PT_LOAD
    struct.pack_into("<Q", data, 72, 0)   # p_offset
    struct.pack_into("<Q", data, 80, 0)   # p_vaddr
    struct.pack_into("<Q", data, 112, alignment)
    return bytes(data)


class AlignmentPolicyTests(unittest.TestCase):
    def run_check(self, relative_path: str, blob: bytes) -> int:
        with tempfile.TemporaryDirectory() as directory:
            target = Path(directory)
            path = target / relative_path
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(blob)
            with contextlib.redirect_stdout(io.StringIO()):
                return check(target)

    def test_arm64_library_with_4kb_load_alignment_fails(self):
        blob = synthetic_elf(183, 4096)
        self.assertEqual(
            self.run_check("base/lib/arm64-v8a/libdjl_tokenizer.so", blob),
            1,
        )

    def test_arm64_library_with_16kb_load_alignment_passes(self):
        blob = synthetic_elf(183, 16384)
        self.assertEqual(
            self.run_check("base/lib/arm64-v8a/libdjl_tokenizer.so", blob),
            0,
        )

    def test_qnn_hexagon_skeleton_is_exempt_from_android_alignment_gate(self):
        blob = synthetic_elf(164, 4096)
        self.assertTrue(
            _is_qnn_hexagon_dsp_skeleton(
                "siglip2runtime/lib/arm64-v8a/libQnnHtpV81Skel.so",
                blob,
            )
        )
        self.assertEqual(
            self.run_check(
                "siglip2runtime/lib/arm64-v8a/libQnnHtpV81Skel.so",
                blob,
            ),
            0,
        )

    def test_unexpected_hexagon_library_is_not_exempt(self):
        blob = synthetic_elf(164, 4096)
        self.assertFalse(
            _is_qnn_hexagon_dsp_skeleton(
                "siglip2runtime/lib/arm64-v8a/libQnnHtp.so",
                blob,
            )
        )
        self.assertEqual(
            self.run_check(
                "siglip2runtime/lib/arm64-v8a/libQnnHtp.so",
                blob,
            ),
            1,
        )


if __name__ == "__main__":
    unittest.main()
