#!/usr/bin/env python3
"""
Generate the committed Google Play listing PNG assets from deterministic SVGs.

This script is intentionally optional for CI. The generated PNGs are committed,
while scripts/validate_play_listing_assets.py performs the release gate with
only the Python standard library.
"""
from __future__ import annotations

import hashlib
import json
import os
from pathlib import Path

import cairosvg
from PIL import Image, ImageOps


ROOT = Path(__file__).resolve().parents[1]
IMAGES = ROOT / "fastlane" / "metadata" / "android" / "en-US" / "images"
SOURCE = IMAGES / "_source"


PALETTE = {
    "bg": "#F5F0E6",
    "panel": "#EAE3D2",
    "panel2": "#E2D8C5",
    "line": "#C9BEAC",
    "text": "#2C2621",
    "muted": "#8C8275",
    "cyan": "#C29B38",
    "coral": "#8C8275",
    "rose": "#D8C9B5",
    "green": "#5A6B57",
    "amber": "#C29B38",
    "blue": "#7B9295",
    "red": "#A7473A",
}


def esc(value: str) -> str:
    return (
        value.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace('"', "&quot;")
    )


def text(x: int, y: int, value: str, size: int, fill: str = "text", weight: int = 600) -> str:
    return (
        f'<text x="{x}" y="{y}" fill="{PALETTE[fill]}" '
        f'font-family="Inter,Segoe UI,Arial,sans-serif" font-size="{size}" '
        f'font-weight="{weight}">{esc(value)}</text>'
    )


def rect(x: int, y: int, w: int, h: int, fill: str, rx: int = 0, stroke: str | None = None) -> str:
    stroke_attr = f' stroke="{PALETTE[stroke]}" stroke-width="2"' if stroke else ""
    return f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="{rx}" fill="{PALETTE[fill]}"{stroke_attr}/>'


def line(x1: int, y1: int, x2: int, y2: int, fill: str = "line", width: int = 3) -> str:
    return f'<line x1="{x1}" y1="{y1}" x2="{x2}" y2="{y2}" stroke="{PALETTE[fill]}" stroke-width="{width}"/>'


def logo_mark(cx: int, cy: int, scale: float = 1.0) -> str:
    x = cx - 118 * scale
    y = cy - 118 * scale
    return f"""<g transform="translate({x:.2f},{y:.2f}) scale({scale:.4f})">
      <rect x="5" y="20" width="226" height="196" rx="30" fill="#EAE3D2" stroke="#8C8275" stroke-width="4"/>
      <rect x="25" y="58" width="186" height="124" rx="20" fill="#2C2621"/>
      <circle cx="118" cy="120" r="48" fill="#C29B38" stroke="#F5F0E6" stroke-width="5"/>
      <circle cx="118" cy="120" r="31" fill="#2C2621" stroke="#F5F0E6" stroke-width="3"/>
      <path d="M118 92 L126 111 L146 112 L131 125 L136 145 L118 134 L100 145 L105 125 L90 112 L110 111 Z" fill="#5A6B57" stroke="#F5F0E6" stroke-width="2"/>
      <circle cx="118" cy="120" r="7" fill="#C29B38"/>
      <path d="M188 20 L195 39 L214 46 L195 53 L188 72 L181 53 L162 46 L181 39 Z" fill="#C29B38"/>
    </g>"""


def frame_svg(width: int, height: int, body: str, background: str = "bg") -> str:
    return f"""<svg xmlns="http://www.w3.org/2000/svg" width="{width}" height="{height}" viewBox="0 0 {width} {height}">
  <rect width="{width}" height="{height}" fill="{PALETTE[background]}"/>
  {body}
</svg>
"""


def phone_chrome(title: str, body: str) -> str:
    return "\n".join(
        [
            rect(46, 56, 988, 1808, "bg", 54, "line"),
            rect(46, 56, 988, 104, "panel", 54),
            text(86, 124, "Director X", 34, "text", 700),
            text(816, 124, title, 24, "muted", 500),
            rect(502, 92, 76, 10, "line", 5),
            body,
        ]
    )


def tablet_chrome(title: str, body: str) -> str:
    return "\n".join(
        [
            rect(42, 42, 1836, 996, "bg", 38, "line"),
            rect(42, 42, 1836, 86, "panel", 38),
            text(82, 98, "Director X", 30, "text", 700),
            text(1520, 98, title, 22, "muted", 500),
            body,
        ]
    )


def gallery_phone() -> str:
    cards = []
    for i, (name, color) in enumerate(
        [("Travel cut", "cyan"), ("Creator reel", "coral"), ("Client review", "green")]
    ):
        y = 338 + i * 260
        cards += [
            rect(86, y, 908, 214, "panel", 24, "line"),
            rect(118, y + 34, 220, 146, color, 18),
            text(372, y + 82, name, 34, "text", 700),
            text(372, y + 128, "12 clips - 4K timeline - autosaved", 22, "muted", 500),
            rect(372, y + 152, 150, 26, "panel2", 13),
            rect(544, y + 152, 120, 26, "panel2", 13),
        ]
    return frame_svg(
        1080,
        1920,
        phone_chrome(
            "Projects",
            "\n".join(
                [
                    text(86, 252, "Projects", 58, "text", 750),
                    text(86, 302, "Local editing, no account required", 25, "muted", 500),
                    *cards,
                    rect(734, 1632, 260, 78, "coral", 28),
                    text(772, 1684, "New project", 28, "bg", 800),
                ]
            ),
        ),
    )


def editor_phone() -> str:
    timeline = []
    for i, color in enumerate(["cyan", "coral", "green", "rose", "blue"]):
        x = 118 + i * 166
        timeline += [rect(x, 1300, 144, 96, color, 14), rect(x, 1430, 144, 42, "panel2", 12)]
    return frame_svg(
        1080,
        1920,
        phone_chrome(
            "Editor",
            "\n".join(
                [
                    rect(86, 208, 908, 620, "panel", 28),
                    rect(132, 254, 816, 462, "panel2", 20),
                    logo_mark(540, 485, 1.05),
                    text(132, 770, "Preview ready - 4K HEVC", 25, "muted", 500),
                    rect(86, 884, 908, 328, "panel", 24, "line"),
                    text(122, 938, "Tools", 30, "text", 700),
                    rect(122, 974, 152, 66, "cyan", 22),
                    rect(298, 974, 152, 66, "coral", 22),
                    rect(474, 974, 152, 66, "green", 22),
                    rect(650, 974, 152, 66, "rose", 22),
                    text(146, 1017, "Cut", 24, "bg", 800),
                    text(326, 1017, "Color", 24, "bg", 800),
                    text(500, 1017, "Audio", 24, "bg", 800),
                    text(674, 1017, "Titles", 24, "bg", 800),
                    rect(86, 1250, 908, 298, "panel", 24),
                    *timeline,
                    line(504, 1246, 504, 1536, "red", 5),
                ]
            ),
        ),
    )


def export_phone() -> str:
    return frame_svg(
        1080,
        1920,
        phone_chrome(
            "Export",
            "\n".join(
                [
                    rect(86, 214, 908, 392, "panel", 28),
                    text(126, 292, "Export confidence", 42, "text", 750),
                    rect(126, 338, 230, 58, "green", 20),
                    text(154, 377, "Ready", 25, "bg", 800),
                    text(126, 454, "HEVC 4K - HDR metadata preserved", 27, "text", 650),
                    text(126, 502, "Audio loudness and codec checks passed", 23, "muted", 500),
                    rect(86, 674, 908, 646, "panel", 28, "line"),
                    text(126, 746, "Format", 30, "text", 700),
                    rect(126, 786, 240, 62, "cyan", 18),
                    text(158, 828, "H.265", 26, "bg", 800),
                    text(126, 930, "Resolution", 30, "text", 700),
                    rect(126, 970, 240, 62, "coral", 18),
                    text(158, 1012, "4K", 26, "bg", 800),
                    text(126, 1114, "Destinations", 30, "text", 700),
                    rect(126, 1154, 280, 62, "panel2", 18),
                    rect(430, 1154, 280, 62, "panel2", 18),
                    text(158, 1196, "Gallery", 24, "text", 650),
                    text(462, 1196, "Share sheet", 24, "text", 650),
                    rect(734, 1588, 260, 82, "green", 28),
                    text(802, 1642, "Export", 28, "bg", 800),
                ]
            ),
        ),
    )


def privacy_phone() -> str:
    rows = []
    for i, (name, color) in enumerate(
        [("Project content", "cyan"), ("Crash records", "coral"), ("ML models", "rose"), ("Cloud tools off", "green")]
    ):
        y = 370 + i * 180
        rows += [
            rect(86, y, 908, 132, "panel", 24, "line"),
            rect(124, y + 38, 56, 56, color, 16),
            text(208, y + 72, name, 28, "text", 700),
            text(208, y + 108, "Export - delete - local controls", 20, "muted", 500),
        ]
    return frame_svg(
        1080,
        1920,
        phone_chrome(
            "Privacy",
            "\n".join(
                [
                    text(86, 254, "Privacy dashboard", 48, "text", 750),
                    text(86, 304, "What Director X stores and how to clear it", 24, "muted", 500),
                    *rows,
                    rect(86, 1212, 908, 256, "panel", 24),
                    text(126, 1280, "Model downloads are optional", 32, "text", 700),
                    text(126, 1328, "Core editing stays local. Optional network prompts.", 23, "muted", 500),
                ]
            ),
        ),
    )


def tablet_editor() -> str:
    return frame_svg(
        1920,
        1080,
        tablet_chrome(
            "Tablet editor",
            "\n".join(
                [
                    rect(82, 164, 330, 804, "panel", 24, "line"),
                    text(116, 220, "Media", 30, "text", 700),
                    rect(116, 258, 250, 120, "cyan", 18),
                    rect(116, 404, 250, 120, "coral", 18),
                    rect(116, 550, 250, 120, "green", 18),
                    rect(456, 164, 954, 568, "panel", 24),
                    rect(514, 218, 838, 440, "panel2", 18),
                    logo_mark(933, 438, 1.1),
                    rect(456, 766, 1380, 202, "panel", 24),
                    rect(500, 820, 252, 76, "cyan", 14),
                    rect(774, 820, 252, 76, "coral", 14),
                    rect(1048, 820, 252, 76, "green", 14),
                    rect(1322, 820, 252, 76, "rose", 14),
                    line(960, 752, 960, 964, "red", 4),
                    rect(1448, 164, 388, 568, "panel", 24, "line"),
                    text(1488, 224, "Inspector", 30, "text", 700),
                    text(1488, 280, "Transform", 24, "muted", 500),
                    text(1488, 338, "Color", 24, "muted", 500),
                    text(1488, 396, "Audio", 24, "muted", 500),
                ]
            ),
        ),
    )


def tablet_media() -> str:
    return frame_svg(
        1920,
        1080,
        tablet_chrome(
            "Media manager",
            "\n".join(
                [
                    text(82, 190, "Relink, verify, and organize sources", 42, "text", 750),
                    rect(82, 246, 1756, 660, "panel", 26, "line"),
                    text(126, 318, "Source", 26, "muted", 600),
                    text(734, 318, "Status", 26, "muted", 600),
                    text(1134, 318, "Action", 26, "muted", 600),
                    *[
                        rect(126, 372 + i * 120, 540, 72, "panel2", 16)
                        + rect(734, 372 + i * 120, 220, 72, color, 16)
                        + rect(1134, 372 + i * 120, 300, 72, "bg", 16, "line")
                        for i, color in enumerate(["green", "amber", "cyan", "coral"])
                    ],
                    text(762, 418, "Verified", 24, "bg", 800),
                    text(762, 538, "Missing", 24, "bg", 800),
                    text(762, 658, "Local", 24, "bg", 800),
                    text(762, 778, "Proxy", 24, "bg", 800),
                ]
            ),
        ),
    )


def tablet_captions() -> str:
    return frame_svg(
        1920,
        1080,
        tablet_chrome(
            "Captions and AI",
            "\n".join(
                [
                    rect(82, 164, 830, 804, "panel", 24, "line"),
                    text(126, 226, "Caption review", 34, "text", 750),
                    rect(126, 280, 724, 110, "panel2", 18),
                    rect(126, 420, 724, 110, "panel2", 18),
                    rect(126, 560, 724, 110, "panel2", 18),
                    text(166, 346, "Speaker 1: tighten intro timing", 25, "text", 600),
                    text(166, 486, "Speaker 2: keep SDH tag separate", 25, "text", 600),
                    text(166, 626, "Review translated target row", 25, "text", 600),
                    rect(956, 164, 880, 804, "panel", 24, "line"),
                    text(1000, 226, "AI tools", 34, "text", 750),
                    rect(1000, 286, 330, 92, "cyan", 22),
                    rect(1362, 286, 330, 92, "coral", 22),
                    rect(1000, 422, 330, 92, "green", 22),
                    rect(1362, 422, 330, 92, "rose", 22),
                    text(1040, 344, "Auto captions", 25, "bg", 800),
                    text(1402, 344, "Smart crop", 25, "bg", 800),
                    text(1040, 480, "Denoise", 25, "bg", 800),
                    text(1402, 480, "Model gate", 25, "bg", 800),
                    text(1000, 626, "Every model shows source, license, size, and install state.", 25, "muted", 500),
                ]
            ),
        ),
    )


def tablet_export() -> str:
    return frame_svg(
        1920,
        1080,
        tablet_chrome(
            "Export review",
            "\n".join(
                [
                    rect(82, 164, 520, 804, "panel", 24, "line"),
                    text(126, 226, "Presets", 34, "text", 750),
                    rect(126, 282, 360, 76, "cyan", 20),
                    rect(126, 386, 360, 76, "panel2", 20),
                    rect(126, 490, 360, 76, "panel2", 20),
                    text(158, 330, "YouTube 4K", 25, "bg", 800),
                    text(158, 434, "TikTok 1080p", 25, "text", 650),
                    text(158, 538, "Audio only", 25, "text", 650),
                    rect(646, 164, 1190, 804, "panel", 24, "line"),
                    text(694, 232, "Release checks", 40, "text", 750),
                    rect(694, 300, 306, 76, "green", 20),
                    rect(1030, 300, 306, 76, "green", 20),
                    rect(1366, 300, 306, 76, "amber", 20),
                    text(734, 348, "Codec ready", 24, "bg", 800),
                    text(1070, 348, "HDR safe", 24, "bg", 800),
                    text(1406, 348, "Review AI", 24, "bg", 800),
                    rect(694, 446, 900, 90, "panel2", 18),
                    rect(694, 568, 900, 90, "panel2", 18),
                    rect(694, 690, 900, 90, "panel2", 18),
                    text(734, 502, "No missing media references", 25, "text", 600),
                    text(734, 624, "Loudness and bitrate fit target platform", 25, "text", 600),
                    text(734, 746, "AI disclosure sidecar and manual platform reminders", 25, "text", 600),
                ]
            ),
        ),
    )


def feature_graphic() -> str:
    return frame_svg(
        1024,
        500,
        "\n".join(
            [
                rect(0, 0, 1024, 500, "bg"),
                '<circle cx="810" cy="88" r="176" fill="#EAE3D2"/>',
                '<circle cx="104" cy="430" r="180" fill="#E2D8C5"/>',
                logo_mark(188, 250, 0.92),
                text(352, 176, "Director X", 60, "text", 800),
                text(356, 230, "Private Android video editing", 28, "cyan", 700),
                rect(356, 274, 164, 52, "cyan", 18),
                rect(540, 274, 188, 52, "panel2", 18),
                rect(748, 274, 150, 52, "green", 18),
                text(386, 309, "Timeline", 21, "text", 800),
                text(570, 309, "AI tools", 21, "text", 800),
                text(780, 309, "Export", 21, "bg", 800),
                rect(356, 364, 534, 6, "line", 3),
                rect(356, 388, 402, 6, "line", 3),
            ]
        ),
    )


def icon_svg() -> str:
    return """<svg xmlns="http://www.w3.org/2000/svg" width="512" height="512" viewBox="0 0 512 512">
  <rect x="0" y="0" width="512" height="512" rx="112" fill="#F5F0E6"/>
  <rect x="20" y="20" width="472" height="472" rx="88" fill="#EAE3D2" stroke="#8C8275" stroke-width="4"/>
  <rect x="88" y="150" width="336" height="224" rx="34" fill="#2C2621"/>
  <g fill="#F5F0E6">
    <rect x="112" y="170" width="20" height="20" rx="5"/><rect x="158" y="170" width="20" height="20" rx="5"/><rect x="354" y="170" width="20" height="20" rx="5"/><rect x="400" y="170" width="20" height="20" rx="5"/>
    <rect x="112" y="334" width="20" height="20" rx="5"/><rect x="158" y="334" width="20" height="20" rx="5"/><rect x="354" y="334" width="20" height="20" rx="5"/><rect x="400" y="334" width="20" height="20" rx="5"/>
  </g>
  <circle cx="256" cy="267" r="79" fill="#C29B38" stroke="#F5F0E6" stroke-width="6"/>
  <circle cx="256" cy="267" r="52" fill="#2C2621" stroke="#F5F0E6" stroke-width="4"/>
  <path d="M256 223 L268 250 L296 251 L275 270 L282 298 L256 282 L230 298 L237 270 L216 251 L244 250 Z" fill="#5A6B57" stroke="#F5F0E6" stroke-width="3"/>
  <circle cx="256" cy="267" r="14" fill="#C29B38"/>
  <path d="M385 90 L393 112 L415 120 L393 128 L385 150 L377 128 L355 120 L377 112 Z" fill="#C29B38"/>
</svg>
"""


GENERATED_ASSETS = [
    ("featureGraphic.png", (1024, 500), feature_graphic, "PNG24", "Director X feature graphic", "Feature graphic for the main store listing."),
]

# Genuine captures supplied by the owner in Assets/Play Console Publishing Screenshots.
# The selected eight are copied byte-for-byte to preserve their original pixels,
# phone aspect ratio, and JPEG quality. Three redundant/non-UI captures are omitted.
CAPTURE_ASSETS = [
    ("phoneScreenshots/01-home.jpg", "Assets/Play Console Publishing Screenshots/20261124_075536.jpg", "preserve", "Director X home screen with project creation, import, and built-in templates.", "Home screen and built-in project templates."),
    ("phoneScreenshots/02-new-project.jpg", "Assets/Play Console Publishing Screenshots/20261124_075817.jpg", "preserve", "New Project screen showing built-in video project templates.", "Start a project from a built-in template."),
    ("phoneScreenshots/03-editor.jpg", "Assets/Play Console Publishing Screenshots/20261124_075845.jpg", "preserve", "Director X editor workspace with preview, timeline tracks, and editing tools.", "Multi-track editor workspace."),
    ("phoneScreenshots/04-export.jpg", "Assets/Play Console Publishing Screenshots/20261124_075909.jpg", "preserve", "Export screen with output format, resolution, codec, and delivery options.", "Export settings and delivery options."),
    ("phoneScreenshots/05-ai-models.jpg", "Assets/Play Console Publishing Screenshots/20261124_075724.jpg", "preserve", "AI Models settings for optional on-device model downloads and storage.", "Optional on-device AI models."),
    ("phoneScreenshots/06-timeline-settings.jpg", "Assets/Play Console Publishing Screenshots/20261124_075637.jpg", "preserve", "Timeline settings for autosave, proxy editing, waveforms, snapping, and track height.", "Timeline and editing preferences."),
    ("phoneScreenshots/07-appearance.jpg", "Assets/Play Console Publishing Screenshots/20261124_075742.jpg", "preserve", "Appearance and editor preferences in Director X settings.", "Appearance and editor preferences."),
    ("phoneScreenshots/08-export-defaults.jpg", "Assets/Play Console Publishing Screenshots/20261124_075616.jpg", "preserve", "Export defaults for resolution, frame rate, aspect ratio, codec, and notifications.", "Export defaults and notification controls."),
]


def sha256_of(path: Path) -> str:
    return hashlib.sha256(path.read_bytes()).hexdigest()


def render(source: Path, target: Path, png_type: str) -> None:
    """Rasterize an SVG and write a Play-compatible, optimized 8-bit PNG."""
    target.parent.mkdir(parents=True, exist_ok=True)
    cairosvg.svg2png(url=str(source), write_to=str(target))
    with Image.open(target) as rendered:
        mode = "RGBA" if png_type == "PNG32" else "RGB"
        rendered.convert(mode).save(
            target,
            format="PNG",
            optimize=True,
            compress_level=9,
        )


def render_capture(source: Path, target: Path, orientation: str) -> tuple[int, int]:
    """Copy or normalize genuine device captures without inventing or redrawing UI."""
    if not source.is_file():
        raise SystemExit(f"device capture is missing: {source}")
    target.parent.mkdir(parents=True, exist_ok=True)
    if orientation == "preserve":
        if source.suffix.lower() not in (".jpg", ".jpeg") or target.suffix.lower() not in (".jpg", ".jpeg"):
            raise SystemExit("preserve mode currently accepts original JPEG captures only")
        with Image.open(source) as original:
            if original.format != "JPEG":
                raise SystemExit(f"preserve source is not a JPEG: {source}")
            width, height = original.size
            if original.mode not in ("RGB", "L"):
                raise SystemExit(f"JPEG capture has unexpected color mode {original.mode}: {source}")
        target.write_bytes(source.read_bytes())
        return width, height

    with Image.open(source) as original:
        image = original.convert("RGB")
        if orientation == "portrait":
            size = (1080, 1920)
        elif orientation == "landscape":
            image = image.rotate(90, expand=True)
            size = (1920, 1080)
        else:
            raise SystemExit(f"unsupported capture orientation: {orientation}")
        ImageOps.fit(
            image,
            size,
            method=Image.Resampling.LANCZOS,
            centering=(0.5, 0.5),
        ).save(
            target,
            format="PNG",
            optimize=True,
            compress_level=9,
        )
        return size


def inventory_source(path: Path) -> str:
    return Path(os.path.relpath(path, IMAGES)).as_posix()


def main() -> int:
    SOURCE.mkdir(parents=True, exist_ok=True)
    inventory = {
        "schema": "org.assayflux.directorx.play-listing-assets.v1",
        "updated": "2026-11-24",
        "assets": [],
    }

    # Reuse the owner-approved launcher icon for the Play listing; do not draw a second mark.
    branding = json.loads((ROOT / "branding" / "branding.json").read_text(encoding="utf-8"))
    icon_source = ROOT / branding["launcher"]["sourceDirectory"] / branding["launcher"]["asset"]
    if not icon_source.is_file():
        raise SystemExit(f"selected launcher icon is missing: {icon_source}")
    icon_target = IMAGES / "icon.png"
    icon_target.parent.mkdir(parents=True, exist_ok=True)
    with Image.open(icon_source) as original:
        icon = ImageOps.contain(original.convert("RGBA"), (512, 512), method=Image.Resampling.LANCZOS)
        canvas = Image.new("RGBA", (512, 512), (0, 0, 0, 0))
        canvas.alpha_composite(icon, ((512 - icon.width) // 2, (512 - icon.height) // 2))
        canvas.save(icon_target, format="PNG", optimize=True, compress_level=9)
    inventory["assets"].append({
        "path": "icon.png", "width": 512, "height": 512,
        "altText": "Director X app icon",
        "caption": "The same approved launcher artwork used by the Android app.",
        "sourceType": "selected-branding-asset",
        "source": inventory_source(icon_source),
        "sourceSha256": sha256_of(icon_source),
    })

    for relative, dimensions, svg_factory, png_type, alt, caption in GENERATED_ASSETS:
        svg_path = SOURCE / (relative.replace("/", "_").removesuffix(".png") + ".svg")
        png_path = IMAGES / relative
        # An explicit LF newline keeps generation byte-identical on Windows,
        # which the sourceSha256 freshness gate depends on.
        svg_path.write_text(svg_factory(), encoding="utf-8", newline="\n")
        render(svg_path, png_path, png_type)
        inventory["assets"].append(
            {
                "path": relative,
                "width": dimensions[0],
                "height": dimensions[1],
                "altText": alt,
                "caption": caption,
                "sourceType": "generated-svg",
                "source": inventory_source(svg_path),
                # Recorded so the release gate can tell a stale committed PNG
                # from a regenerated one: editing a source SVG without re-running
                # this generator leaves the hash pointing at the old source.
                "sourceSha256": sha256_of(svg_path),
            }
        )

    for relative, source_relative, orientation, alt, caption in CAPTURE_ASSETS:
        source_path = ROOT / source_relative
        png_path = IMAGES / relative
        width, height = render_capture(source_path, png_path, orientation)
        inventory["assets"].append(
            {
                "path": relative,
                "width": width,
                "height": height,
                "altText": alt,
                "caption": caption,
                "sourceType": "device-capture",
                "source": inventory_source(source_path),
                "sourceSha256": sha256_of(source_path),
                "transform": "none" if orientation == "preserve" else ("center-crop" if orientation == "portrait" else "rotate-90-and-center-crop"),
            }
        )

    (IMAGES / "asset_inventory.json").write_text(
        json.dumps(inventory, indent=2, sort_keys=True) + "\n",
        encoding="utf-8",
        newline="\n",
    )
    print(f"generated {len(GENERATED_ASSETS) + len(CAPTURE_ASSETS)} Play listing PNG assets")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
