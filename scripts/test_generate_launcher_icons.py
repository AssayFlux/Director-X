"""Regression tests for optional branding texture generation."""
from __future__ import annotations

from io import BytesIO
import tempfile
import unittest
from pathlib import Path

from generate_launcher_icons import render_png, selected_texture_source
from PIL import Image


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



class LauncherForegroundSizingTest(unittest.TestCase):
    def test_foreground_artwork_uses_configured_safe_zone_fraction(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            source = Path(temporary) / "source.png"
            Image.new("RGBA", (100, 100), (255, 255, 255, 255)).save(source)
            rendered = Image.open(BytesIO(render_png(source, 108, fit_fraction=0.60)))
            self.assertEqual(rendered.size, (108, 108))
            self.assertEqual(rendered.getchannel("A").getbbox(), (22, 22, 86, 86))


if __name__ == "__main__":
    unittest.main()
