"""Regression tests for optional branding texture generation."""
from __future__ import annotations

from io import BytesIO
import tempfile
import unittest
from pathlib import Path

from generate_launcher_icons import render_cover_png, render_png, render_watermark_png, selected_texture_source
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

    def test_enabled_gif_texture_is_supported(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            assets = Path(temporary)
            texture = assets / "Brand Texture.gif"
            first = Image.new("RGBA", (8, 8), (255, 0, 0, 255))
            second = Image.new("RGBA", (8, 8), (0, 0, 255, 255))
            first.save(texture, format="GIF", save_all=True, append_images=[second], duration=100, loop=0)
            config = {"placements": {"dashboard": {"texture": texture.name}}}
            self.assertEqual(selected_texture_source(config, assets), texture)
            rendered = Image.open(BytesIO(render_cover_png(texture, 8, 8))).convert("RGBA")
            self.assertEqual(rendered.getpixel((4, 4)), (255, 0, 0, 255))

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
            rendered = Image.open(BytesIO(render_png(source, 108, fit_fraction=0.61)))
            self.assertEqual(rendered.size, (108, 108))
            self.assertEqual(rendered.getchannel("A").getbbox(), (21, 21, 87, 87))


class WatermarkArtworkTest(unittest.TestCase):
    def test_watermark_is_wordmark_only_and_keeps_transparent_canvas(self) -> None:
        with tempfile.TemporaryDirectory() as temporary:
            source = Path(temporary) / "unused.png"
            Image.new("RGBA", (100, 100), (255, 255, 255, 255)).save(source)
            rendered = Image.open(BytesIO(render_watermark_png(source))).convert("RGBA")
            self.assertEqual(rendered.size, (1920, 336))
            self.assertEqual(rendered.getpixel((10, 10))[3], 0)
            self.assertIsNone(rendered.getchannel("A").crop((0, 0, 520, 336)).getbbox())
            self.assertIsNotNone(rendered.getchannel("A").crop((520, 0, 1920, 336)).getbbox())


if __name__ == "__main__":
    unittest.main()
