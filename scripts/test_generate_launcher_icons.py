"""Regression tests for optional branding texture generation."""
from __future__ import annotations

import tempfile
import unittest
from pathlib import Path

from generate_launcher_icons import selected_texture_source


class SelectedTextureSourceTest(unittest.TestCase):
    def test_disabled_texture_does_not_require_deleted_asset(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            assets = Path(temporary)
            config = {
                "placements": {
                    "dashboard": {"texture": "none"},
                    "settings": {"texture": "none"},
                    "editor": {"texture": "none"},
                }
            }
            self.assertIsNone(selected_texture_source(config, assets))

    def test_enabled_texture_resolves_configured_asset(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            assets = Path(temporary)
            texture = assets / "Brand Texture.svg"
            texture.write_text("<svg/>", encoding="utf-8")
            config = {
                "placements": {
                    "dashboard": {"texture": "Brand Texture.svg"},
                    "settings": {"texture": "none"},
                    "editor": {"texture": "Brand Texture.svg"},
                }
            }
            self.assertEqual(selected_texture_source(config, assets), texture)

    def test_enabled_missing_texture_fails_with_selected_path(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            config = {
                "placements": {
                    "dashboard": {"texture": "Missing Texture.svg"},
                    "settings": {"texture": "none"},
                    "editor": {"texture": "none"},
                }
            }
            with self.assertRaisesRegex(SystemExit, "Selected brand texture is missing"):
                selected_texture_source(config, Path(temporary))

    def test_conflicting_screen_textures_are_rejected(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            config = {
                "placements": {
                    "dashboard": {"texture": "A.svg"},
                    "settings": {"texture": "B.png"},
                    "editor": {"texture": "none"},
                }
            }
            with self.assertRaisesRegex(SystemExit, "one shared asset"):
                selected_texture_source(config, Path(temporary))


if __name__ == "__main__":
    unittest.main()
