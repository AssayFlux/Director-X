#!/usr/bin/env python3
"""Regression tests for protected Android localization content."""

from __future__ import annotations

import unittest

from localize_android_strings import (
    placeholders,
    resource_values,
    translate_node_text,
    validate_translation,
)


def parse_xml_text(value: str):
    import xml.etree.ElementTree as ET
    return ET.fromstring(value)


class HallucinatingPlaceholderTranslator:
    def translate(self, value: str) -> str:
        return value + " %s"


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

    def test_escaped_apostrophe_is_not_a_format_placeholder(self) -> None:
        source = parse_xml_text(r'<resources><string name="label">AUTHOR\'S SECTION</string></resources>')
        target = parse_xml_text('<resources><string name="label">SECTION OF AUTHOR</string></resources>')
        self.assertEqual(placeholders(r"AUTHOR\'S SECTION"), ())
        validate_translation(source, target, "test")

    def test_unexpected_translator_format_tokens_are_removed(self) -> None:
        source = "Imported %1$d markers"
        translated = translate_node_text(
            source, HallucinatingPlaceholderTranslator(), {}
        )
        self.assertEqual(translated, "Imported %1$d markers")
        self.assertEqual(placeholders(translated), ("%1$d",))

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


    def test_resource_values_cover_strings_arrays_and_plurals(self) -> None:
        root = parse_xml_text(
            '<resources>'
            '<string name="title">Hello %1$s</string>'
            '<string-array name="items"><item>One</item><item>Two %d</item></string-array>'
            '<plurals name="clips"><item quantity="one">%d clip</item>'
            '<item quantity="other">%d clips</item></plurals>'
            '</resources>'
        )
        values = resource_values(root)
        self.assertEqual(
            set(values),
            {
                "string:title",
                "string-array:items[0]",
                "string-array:items[1]",
                "plurals:clips[one]",
                "plurals:clips[other]",
            },
        )
        self.assertEqual(placeholders(values["string:title"]), ("%1$s",))

    def test_translation_validation_rejects_missing_or_changed_placeholders(self) -> None:
        source = parse_xml_text('<resources><string name="label">Keep %1$s</string></resources>')
        missing = parse_xml_text('<resources/>')
        with self.assertRaisesRegex(RuntimeError, "resource key mismatch"):
            validate_translation(source, missing, "test")
        changed = parse_xml_text('<resources><string name="label">Keep %2$s</string></resources>')
        with self.assertRaisesRegex(RuntimeError, "placeholder mismatch"):
            validate_translation(source, changed, "test")


if __name__ == "__main__":
    unittest.main()
