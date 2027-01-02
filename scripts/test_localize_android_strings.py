#!/usr/bin/env python3
"""Regression tests for protected Android localization content."""

from __future__ import annotations

import unittest

from localize_android_strings import translate_node_text


class UppercaseTranslator:
    def __init__(self) -> None:
        self.inputs: list[str] = []

    def translate(self, value: str) -> str:
        self.inputs.append(value)
        return value.upper()


class ProtectedContentTests(unittest.TestCase):
    def test_product_names_and_format_placeholders_never_reach_translator(self) -> None:
        source = "Keep %1$s on Director X."
        translator = UppercaseTranslator()
        translated = translate_node_text(source, translator, {})

        self.assertIsNotNone(translated)
        self.assertIn("%1$s", translated)
        self.assertIn("Director X", translated)
        self.assertIn("KEEP", translated)
        joined_inputs = " ".join(translator.inputs)
        self.assertNotIn("%1$s", joined_inputs)
        self.assertNotIn("Director X", joined_inputs)

    def test_escaped_apostrophe_and_format_placeholders_survive(self) -> None:
        source = "This plan can\\'t confirm %1$s is HDR."
        translator = UppercaseTranslator()
        translated = translate_node_text(source, translator, {})

        self.assertIsNotNone(translated)
        self.assertIn("\\'T", translated)
        self.assertIn("%1$s", translated)
        self.assertIn("HDR", translated)
        joined_inputs = " ".join(translator.inputs)
        self.assertNotIn("%1$s", joined_inputs)
        self.assertNotIn("HDR", joined_inputs)
        self.assertIn("can't", joined_inputs)

    def test_resource_references_and_urls_are_preserved(self) -> None:
        source = "Open @string/settings_title at https://example.com/help."
        translator = UppercaseTranslator()
        translated = translate_node_text(source, translator, {})

        self.assertIsNotNone(translated)
        self.assertIn("@string/settings_title", translated)
        self.assertIn("https://example.com/help.", translated)
        joined_inputs = " ".join(translator.inputs)
        self.assertNotIn("@string/settings_title", joined_inputs)
        self.assertNotIn("https://example.com/help.", joined_inputs)


if __name__ == "__main__":
    unittest.main()
