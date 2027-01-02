#!/usr/bin/env python3
"""Regression tests for protected Android localization tokens."""

from __future__ import annotations

import re
import unittest

from localize_android_strings import PLACEHOLDER_RE, mask_text, translate_node_text


class UppercaseTranslator:
    def __init__(self) -> None:
        self.inputs: list[str] = []

    def translate(self, value: str) -> str:
        self.inputs.append(value)
        return value.upper()


class ProtectedTokenTests(unittest.TestCase):
    def test_mask_tokens_are_non_linguistic_and_restored_verbatim(self) -> None:
        source = "Keep %1$s on Director X."
        masked, protected = mask_text(source)

        self.assertTrue(protected)
        for token in protected:
            self.assertFalse(re.search(r"[A-Za-z]", token))
            self.assertTrue(token.startswith("###"))
            self.assertTrue(token.endswith("###"))
            self.assertIsNone(PLACEHOLDER_RE.search(token))
        self.assertNotIn("%1$s", masked)
        self.assertNotIn("Director X", masked)

        translator = UppercaseTranslator()
        translated = translate_node_text(source, translator, {})
        self.assertIsNotNone(translated)
        self.assertIn("%1$s", translated)
        self.assertIn("Director X", translated)
        self.assertIn("KEEP", translated)
        self.assertTrue(all(any(token in segment for segment in translator.inputs) for token in protected))
        self.assertFalse(any("%1$s" in segment or "Director X" in segment for segment in translator.inputs))

    def test_escaped_apostrophe_and_format_placeholders_survive(self) -> None:
        source = "This plan can\\'t confirm %1$s is HDR."
        translated = translate_node_text(source, UppercaseTranslator(), {})
        self.assertIsNotNone(translated)
        self.assertIn("\\'t", translated)
        self.assertIn("%1$s", translated)


if __name__ == "__main__":
    unittest.main()
