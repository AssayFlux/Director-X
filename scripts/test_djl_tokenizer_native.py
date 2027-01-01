"""Tests for the pinned DJL native tokenizer preparation script."""
import hashlib
import struct
import unittest

from prepare_djl_tokenizer_native import verify_native_binary


def synthetic_arm64_elf(alignment: int = 16384) -> bytes:
    data = bytearray(64 + 56 * 4)
    data[:4] = b"\x7fELF"
    data[4] = 2
    data[5] = 1
    struct.pack_into("<H", data, 18, 183)  # EM_AARCH64
    struct.pack_into("<Q", data, 32, 64)
    struct.pack_into("<H", data, 54, 56)
    struct.pack_into("<H", data, 56, 4)
    for index in range(4):
        offset = 64 + index * 56
        struct.pack_into("<I", data, offset, 1)  # PT_LOAD
        struct.pack_into("<Q", data, offset + 8, 0)
        struct.pack_into("<Q", data, offset + 16, 0)
        struct.pack_into("<Q", data, offset + 48, alignment)
    return bytes(data)


class DjlTokenizerNativeTests(unittest.TestCase):
    def entry_for(self, data: bytes, alignment: int = 16384) -> dict:
        return {
            "bytes": len(data),
            "sha256": hashlib.sha256(data).hexdigest(),
            "elf_machine": 183,
            "load_alignments": [alignment] * 4,
            "minimum_load_alignment": 16384,
        }

    def test_verified_arm64_binary_passes(self):
        data = synthetic_arm64_elf()
        self.assertEqual(verify_native_binary(data, self.entry_for(data)), [16384] * 4)

    def test_wrong_sha256_fails(self):
        data = synthetic_arm64_elf()
        entry = self.entry_for(data)
        entry["sha256"] = "0" * 64
        with self.assertRaisesRegex(ValueError, "SHA-256"):
            verify_native_binary(data, entry)

    def test_wrong_machine_fails(self):
        data = synthetic_arm64_elf()
        entry = self.entry_for(data)
        entry["elf_machine"] = 62
        with self.assertRaisesRegex(ValueError, "machine"):
            verify_native_binary(data, entry)

    def test_misaligned_binary_fails(self):
        data = synthetic_arm64_elf(4096)
        entry = self.entry_for(data, alignment=4096)
        with self.assertRaisesRegex(ValueError, "16 KB"):
            verify_native_binary(data, entry)


if __name__ == "__main__":
    unittest.main()
