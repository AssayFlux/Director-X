#!/usr/bin/env python3
"""Render configured PNG, SVG or GIF brand artwork into Android resources."""
from __future__ import annotations
import argparse
import json
from io import BytesIO
from pathlib import Path

try:
    import cairosvg
    from PIL import Image, ImageOps
except ImportError as exc:
    raise SystemExit("Install build renderers with: python3 -m pip install CairoSVG Pillow") from exc

ROOT = Path(__file__).resolve().parents[1]
CONFIG = ROOT / "Assets" / "Branding" / "branding.json"
ASSETS = ROOT / "Assets" / "Branding"
DENSITIES = {"mdpi": (108, 48), "hdpi": (162, 72), "xhdpi": (216, 96),
             "xxhdpi": (324, 144), "xxxhdpi": (432, 192)}
_SVG_CACHE: dict[Path, Image.Image] = {}

def render_png(source: Path, width: int, height: int | None = None,
               fit_fraction: float = 0.82) -> bytes:
    """Contain artwork on a transparent canvas without stretching or cropping."""
    height = height or width
    if not 0 < fit_fraction <= 1:
        raise ValueError("fit_fraction must be in (0, 1]")
    fit_width = max(1, round(width * fit_fraction))
    fit_height = max(1, round(height * fit_fraction))
    if source.suffix.lower() == ".svg":
        # Each large source SVG is parsed only once; all density variants are
        # downsampled from this full-size raster with the SVG aspect ratio kept.
        key = source.resolve()
        cached = _SVG_CACHE.get(key)
        if cached is None:
            rendered = cairosvg.svg2png(url=str(source), output_width=720)
            cached = Image.open(BytesIO(rendered)).convert("RGBA")
            _SVG_CACHE[key] = cached
        image = cached.copy()
    else:
        with Image.open(source) as opened:
            if getattr(opened, "is_animated", False):
                opened.seek(0)
            image = opened.convert("RGBA")
    image.thumbnail((fit_width, fit_height), Image.Resampling.LANCZOS)
    canvas = Image.new("RGBA", (width, height), (0, 0, 0, 0))
    canvas.alpha_composite(image, ((width - image.width) // 2, (height - image.height) // 2))
    buffer = BytesIO()
    canvas.save(buffer, format="PNG")
    return buffer.getvalue()


def render_watermark_png(source: Path) -> bytes:
    """Render only the Director X wordmark on a transparent canvas."""
    from PIL import Image

    # The export watermark is deliberately wordmark-only; never include the app icon.
    canvas = Image.new("RGBA", (1920, 336), (0, 0, 0, 0))

    # Build-time SVG text avoids platform-dependent Android Canvas.drawText rasterization.
    wordmark_svg = b'''<svg xmlns="http://www.w3.org/2000/svg" width="1280" height="336" viewBox="0 0 1280 336">
      <text x="0" y="234" fill="#ffffff" fill-opacity="0.92"
            font-family="DejaVu Sans, sans-serif" font-size="180" font-weight="700">DIRECTOR X</text>
    </svg>'''
    wordmark_png = cairosvg.svg2png(bytestring=wordmark_svg, output_width=1280, output_height=336)
    wordmark = Image.open(BytesIO(wordmark_png)).convert("RGBA")
    canvas.alpha_composite(wordmark, (600, 0))

    buffer = BytesIO()
    canvas.save(buffer, format="PNG", optimize=True)
    return buffer.getvalue()

def render_cover_png(source: Path, width: int, height: int) -> bytes:
    """Render artwork as a center-cropped cover image without runtime browser code."""
    if source.suffix.lower() == ".svg":
        rendered = cairosvg.svg2png(url=str(source), output_width=max(width, height) * 2)
        image = Image.open(BytesIO(rendered)).convert("RGBA")
    else:
        with Image.open(source) as opened:
            if getattr(opened, "is_animated", False):
                opened.seek(0)
            image = opened.convert("RGBA")
    image = ImageOps.fit(image, (width, height), method=Image.Resampling.LANCZOS, centering=(0.5, 0.5))
    buffer = BytesIO()
    image.save(buffer, format="PNG", optimize=True)
    return buffer.getvalue()


def selected_texture_source(data: dict, assets_dir: Path = ASSETS) -> Path | None:
    """Return the configured shared texture, or None when every placement disables it.

    The current Compose artwork API exposes one shared texture drawable. Reject
    conflicting per-screen selections rather than silently rendering the wrong
    artwork for one of the screens.
    """
    placements = data.get("placements", {})
    selected = {
        placement.get("texture", "none")
        for placement in placements.values()
        if placement.get("texture", "none") != "none"
    }
    if not selected:
        return None
    if len(selected) != 1:
        raise SystemExit(
            "Brand texture selections must use one shared asset because "
            "AssayFluxTexture currently exposes one drawable."
        )
    name = selected.pop()
    if Path(name).name != name or name in ("", ".", ".."):
        raise SystemExit(f"Invalid brand texture asset name: {name!r}")
    source = assets_dir / name
    if not source.is_file() or source.stat().st_size == 0:
        raise SystemExit(f"Selected brand texture is missing or empty: {source}")
    if source.suffix.lower() not in (".svg", ".png", ".gif"):
        raise SystemExit(f"Unsupported brand texture format: {source.suffix}")
    return source


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--output", required=True, type=Path)
    output = parser.parse_args().output
    data = json.loads(CONFIG.read_text(encoding="utf-8"))
    launcher = ASSETS / data["launcher"]["asset"]
    splash_logo = ASSETS / data["splash"]["sequence"][0]["asset"]
    signature = ASSETS / data["about"]["signatureAsset"]
    for source in (launcher, splash_logo, signature):
        if not source.is_file() or source.stat().st_size == 0:
            raise SystemExit(f"Selected branding asset is missing or empty: {source}")
    if launcher.suffix.lower() not in (".png", ".svg", ".gif"):
        raise SystemExit("The launcher icon asset must be PNG, SVG or GIF.")

    texture_source = selected_texture_source(data)
    texture_output = output / "drawable-nodpi" / "assayflux_ui_texture.png"
    texture_output.parent.mkdir(parents=True, exist_ok=True)
    if texture_source is None:
        # Keep the stable Compose drawable resource available while ensuring
        # disabled branding placements render no artwork and need no source file.
        Image.new("RGBA", (720, 720), (0, 0, 0, 0)).save(
            texture_output, format="PNG", optimize=True
        )
    else:
        texture_output.write_bytes(render_cover_png(texture_source, 720, 720))

    signature_output = output / "drawable-nodpi" / "assayflux_signature.png"
    signature_output.parent.mkdir(parents=True, exist_ok=True)
    signature_output.write_bytes(render_png(signature, 720, 360, fit_fraction=0.90))

    dashboard_icon = output / "drawable-nodpi" / "directorx_dashboard_icon.png"
    dashboard_icon.write_bytes(render_png(launcher, 192, fit_fraction=0.88))

    # Android adaptive icons use a 108dp foreground canvas. Keep the supplied
    # square artwork within the centered 66dp safe circle (61.1% of the 108dp canvas) so circle and squircle
    # masks do not clip important details.
    for density, (foreground_size, legacy_size) in DENSITIES.items():
        folder = output / f"mipmap-{density}"
        folder.mkdir(parents=True, exist_ok=True)
        (folder / "ic_launcher_foreground.png").write_bytes(
            render_png(launcher, foreground_size, fit_fraction=0.61))
        (folder / "ic_launcher.png").write_bytes(
            render_png(launcher, legacy_size, fit_fraction=0.94))

    splash_folder = output / "drawable-nodpi"
    splash_folder.mkdir(parents=True, exist_ok=True)
    (splash_folder / "directorx_splash_logo.png").write_bytes(
        render_png(splash_logo, 432, fit_fraction=0.82))
    # Match the generated Compose drawable to the selected artwork's native
    # aspect ratio. The Image composable can then size itself from its intrinsic
    # dimensions and keep the complete image centered without stretching/cropping.
    if splash_logo.suffix.lower() == ".svg":
        splash_dimensions = cairosvg.svg2png(url=str(splash_logo), output_width=720)
        with Image.open(BytesIO(splash_dimensions)) as opened:
            splash_width, splash_height = opened.size
    else:
        with Image.open(splash_logo) as opened:
            if getattr(opened, "is_animated", False):
                opened.seek(0)
            splash_width, splash_height = opened.size
    compose_width = 720
    compose_height = max(1, round(compose_width * splash_height / splash_width))
    (splash_folder / "directorx_compose_logo.png").write_bytes(
        render_png(splash_logo, compose_width, compose_height, fit_fraction=0.98))
    (splash_folder / "directorx_watermark.png").write_bytes(render_watermark_png(splash_logo))

    values = output / "values"
    values.mkdir(parents=True, exist_ok=True)
    background = data["splash"]["background"]
    (values / "ic_launcher_colors.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        f'<resources><color name="ic_launcher_background">{background}</color></resources>\n',
        encoding="utf-8")
    adaptive = ('<?xml version="1.0" encoding="utf-8"?>\n'
        '<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">\n'
        '    <background android:drawable="@color/ic_launcher_background" />\n'
        '    <foreground android:drawable="@mipmap/ic_launcher_foreground" />\n'
        '</adaptive-icon>\n')
    folder = output / "mipmap-anydpi-v26"
    folder.mkdir(parents=True, exist_ok=True)
    for name in ("ic_launcher.xml", "ic_launcher_round.xml"):
        (folder / name).write_text(adaptive, encoding="utf-8")

if __name__ == "__main__":
    main()
