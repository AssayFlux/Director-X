#!/usr/bin/env python3
"""Generate Android string resources for every language offered in Settings.

Uses pinned Argos Translate model packages at build/maintenance time. The app
ships the generated XML resources, not the translation engine or its models.
All Android format placeholders, escaped control characters, inline markup,
resource references, URLs and product/model names are protected during
translation and verified after generation.
"""
from __future__ import annotations

import argparse
import collections
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
SOURCE = ROOT / "app/src/main/res/values/strings.xml"

# Android BCP-47 resource qualifiers are required for script/region tags.
TARGETS = {
    "hi": ("hi", "1.1", "values-hi"),
    "bn": ("bn", "1.9", "values-bn"),
    "pt-BR": ("pt", "1.9", "values-b+pt+BR"),
    "fr": ("fr", "1.9", "values-fr"),
    "de": ("de", "1.3", "values-de"),
    "ja": ("ja", "1.1", "values-ja"),
    "ko": ("ko", "1.1", "values-ko"),
    "zh-Hans": ("zh", "1.9", "values-b+zh+Hans"),
    "ar": ("ar", "1.0", "values-ar"),
    "id": ("id", "1.9", "values-id"),
    "ru": ("ru", "1.9", "values-ru"),
    "tr": ("tr", "1.5", "values-tr"),
    "it": ("it", "1.0", "values-it"),
}

PLACEHOLDER_RE = re.compile(
    r"%(?:\d+\$)?[-+#0 ]*\d*(?:\.\d+)?[a-zA-Z]|%%|"
    r"\\(?:[ntr\\'\" ]|u[0-9A-Fa-f]{4})|"
    r"\$\{[^}]+\}|\{\d+\}|"
    r"@[A-Za-z0-9_./:]+|https?://[^\s]+|"
    r"<[^>]+>"
)
PRODUCT_RE = re.compile(
    r"(?i)\b(?:Director X|Whisper|Kokoro|Piper|SAM 2\.1|Granite|"
    r"MediaPipe|FFmpeg|ONNX Runtime|ONNX|Android|Google Play|YouTube|"
    r"TikTok|Instagram|OpenAI|H\.264|H\.265|HEVC|VP9|AV1|AAC|MP3|"
    r"SRT|VTT|LUT|FPS|HDR|4K|8K|GPU|CPU|SDR|Dolby|ProRes|EXIF|JSON|"
    r"XML|CSV|MP4|MOV|MKV|WEBM|WAV|FLAC|PNG|JPEG|GIF|WebP)\b"
)
# Excludes escaped apostrophes: contractions are translated as prose, then
# Android's required backslash escaping is restored after translation.
PRINTF_PLACEHOLDER_RE = re.compile(r"%(?:\\d+\\$)?[-+#0 ]*\\d*(?:\\.\\d+)?[a-zA-Z]")
TRANSLATION_PLACEHOLDER_RE = re.compile(
    r"%(?:\d+\$)?[-+#0 ]*\d*(?:\.\d+)?[a-zA-Z]|%%|"
    r"\\(?:[ntr\\\" ]|u[0-9A-Fa-f]{4})|"
    r"\$\{[^}]+\}|\{\d+\}|"
    r"@[A-Za-z0-9_./:]+|https?://[^\s]+|"
    r"<[^>]+>"
)



def parse_xml(path: Path) -> ET.Element:
    parser = ET.XMLParser(target=ET.TreeBuilder(insert_comments=True))
    return ET.parse(path, parser=parser).getroot()


def translate_plain_segment(value: str, translator) -> str:
    """Translate ordinary prose while preserving Android apostrophe escaping."""
    if not value:
        return value
    leading = value[: len(value) - len(value.lstrip())]
    trailing = value[len(value.rstrip()):] if value.strip() else ""
    core_end = len(value) - len(trailing) if trailing else len(value)
    core = value[len(leading):core_end]
    if not re.search(r"[A-Za-z]", core):
        return value

    core = core.replace("\\'", "'")
    # Argos' default sentence detector can fetch Stanza metadata at runtime.
    # Split short UI copy ourselves and keep each CTranslate2 input below its cap.
    translated_segments = []
    for segment in re.split(r"(?<=[.!?])\s+", core):
        words = segment.split()
        if len(words) <= 100:
            translated_segments.append(translator.translate(segment))
        else:
            translated_segments.extend(
                translator.translate(" ".join(words[index:index + 80]))
                for index in range(0, len(words), 80)
            )
    translated = " ".join(translated_segments)
    return leading + translated.replace("'", "\\'") + trailing


def translate_node_text(value: str | None, translator, cache: dict[str, str]) -> str | None:
    if value is None or not value.strip() or not re.search(r"[A-Za-z]", value):
        return value
    if value in cache:
        return cache[value]

    matches = sorted(
        [*PRODUCT_RE.finditer(value), *TRANSLATION_PLACEHOLDER_RE.finditer(value)],
        key=lambda match: (match.start(), -match.end()),
    )
    parts: list[str] = []
    cursor = 0
    for match in matches:
        if match.start() < cursor:
            continue
        parts.append(translate_plain_segment(value[cursor:match.start()], translator))
        parts.append(match.group(0))
        cursor = match.end()
    parts.append(translate_plain_segment(value[cursor:], translator))
    translated = "".join(parts)
    # Argos can occasionally hallucinate printf-looking fragments (for example
    # an extra "%s") inside otherwise translated prose. Such fragments would
    # make Android String.format treat a non-parameter as a runtime argument.
    # Keep exactly the source format arguments; discard only unexpected format
    # tokens introduced by the translation engine. Validation remains strict.
    expected = collections.Counter(PRINTF_PLACEHOLDER_RE.findall(value))
    observed: collections.Counter[str] = collections.Counter()

    def keep_expected_format_token(match: re.Match[str]) -> str:
        token = match.group(0)
        observed[token] += 1
        return token if observed[token] <= expected[token] else ""

    translated = PRINTF_PLACEHOLDER_RE.sub(keep_expected_format_token, translated)
    cache[value] = translated
    return translated


def translate_resource_tree(root: ET.Element, translator, cache: dict[str, str]) -> None:
    def walk(element: ET.Element, parent_tag: str | None = None) -> None:
        if not isinstance(element.tag, str):
            return
        translatable = element.attrib.get("translatable", "true").lower() != "false"
        is_value = element.tag == "string" or (
            element.tag == "item" and parent_tag in {"plurals", "string-array", "array"}
        )
        if translatable and is_value:
            element.text = translate_node_text(element.text, translator, cache)

        for child in list(element):
            # xliff:g contains a runtime placeholder/example and must remain literal.
            is_xliff_placeholder = (
                isinstance(child.tag, str) and
                (child.tag == "g" or child.tag.endswith("}g"))
            )
            if not is_xliff_placeholder:
                walk(child, element.tag)
            child.tail = translate_node_text(child.tail, translator, cache)

    walk(root)


def resource_values(root: ET.Element) -> dict[str, str]:
    """Flatten translatable Android string resources into stable validation keys."""
    values: dict[str, str] = {}
    for element in list(root):
        if not isinstance(element.tag, str):
            continue
        name = element.attrib.get("name")
        if not name:
            continue
        if element.tag == "string":
            values[f"string:{name}"] = "".join(element.itertext())
        elif element.tag in {"string-array", "array"}:
            for index, item in enumerate(element.findall("item")):
                values[f"{element.tag}:{name}[{index}]"] = "".join(item.itertext())
        elif element.tag == "plurals":
            for item in element.findall("item"):
                quantity = item.attrib.get("quantity", "other")
                values[f"plurals:{name}[{quantity}]"] = "".join(item.itertext())
    return values


def placeholders(value: str) -> tuple[str, ...]:
    """Return all protected Android tokens, preserving duplicate occurrences."""
    # Android's \\' escape is punctuation, not a format argument. Translators
    # may express the possessive without an apostrophe (for example, “author section”).
    # Keep true format/resource/control tokens strict, but don't require this glyph.
    return tuple(sorted(token for token in PLACEHOLDER_RE.findall(value) if token != chr(92) + chr(39)))


def validate_translation(source_root: ET.Element, target_root: ET.Element, locale: str) -> None:
    source_values = resource_values(source_root)
    target_values = resource_values(target_root)
    if source_values.keys() != target_values.keys():
        missing = sorted(source_values.keys() - target_values.keys())[:12]
        extra = sorted(target_values.keys() - source_values.keys())[:12]
        raise RuntimeError(f"{locale}: resource key mismatch; missing={missing}, extra={extra}")

    for key, source_value in source_values.items():
        target_value = target_values[key]
        if placeholders(source_value) != placeholders(target_value):
            raise RuntimeError(
                f"{locale}: placeholder mismatch for {key}: "
                f"{placeholders(source_value)} != {placeholders(target_value)}"
            )


def install_argos_translator(target_code: str, version: str):
    import argostranslate.package
    import argostranslate.translate
    from argostranslate import settings as argos_settings

    available = argostranslate.package.get_available_packages()
    package = next(
        (
            item for item in available
            if item.from_code == "en"
            and item.to_code == target_code
            and str(item.package_version) == version
        ),
        None,
    )
    if package is None:
        raise RuntimeError(
            f"No pinned Argos package found for en->{target_code} version {version}"
        )
    package_path = package.download()
    print(
        f"Downloaded Argos package en->{target_code} type={getattr(package, 'type', None)} "
        f"version={package.package_version} path={package_path}",
        flush=True,
    )
    argostranslate.package.install_from_path(package_path)
    installed_packages = argostranslate.package.get_installed_packages()
    installed_pair = [
        item for item in installed_packages
        if item.from_code == "en" and item.to_code == target_code
    ]
    installed_languages = argostranslate.translate.get_installed_languages()
    print(f"Argos chunk type: {argos_settings.chunk_type}", flush=True)
    installed_codes = sorted(language.code for language in installed_languages)
    print(
        f"Installed Argos packages for en->{target_code}: {len(installed_pair)}; "
        f"installed languages={installed_codes}",
        flush=True,
    )
    translator = argostranslate.translate.get_translation_from_codes("en", target_code)
    if translator is None and installed_pair:
        # Build the direct package translator as a fallback for Argos releases
        # whose installed-language route cache is not refreshed after install.
        from_lang = argostranslate.translate.Language(
            installed_pair[0].from_code, installed_pair[0].from_name
        )
        to_lang = argostranslate.translate.Language(
            installed_pair[0].to_code, installed_pair[0].to_name
        )
        translator = argostranslate.translate.PackageTranslation(
            from_lang, to_lang, installed_pair[0]
        )
    if translator is None:
        raise RuntimeError(
            f"Argos translator en->{target_code} did not install; "
            f"chunk_type={argos_settings.chunk_type}; "
            f"installed package metadata={[(item.from_code, item.to_code, getattr(item, 'type', None)) for item in installed_pair]}"
        )
    print(f"Using Argos translator en->{target_code} with chunk_type={argos_settings.chunk_type}", flush=True)
    return translator


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--force", action="store_true", help="Regenerate existing locale resources")
    parser.add_argument("--validate-only", action="store_true", help="Validate all generated locale files")
    args = parser.parse_args()

    source_root = parse_xml(SOURCE)
    if args.validate_only:
        for locale, (_, _, directory) in TARGETS.items():
            target_path = ROOT / "app/src/main/res" / directory / "strings.xml"
            if not target_path.is_file():
                raise RuntimeError(f"{locale}: missing {target_path}")
            validate_translation(source_root, parse_xml(target_path), locale)
        print(f"Validated {len(TARGETS)} locale resources against {len(resource_values(source_root))} source entries.")
        return 0

    for locale, (target_code, version, directory) in TARGETS.items():
        target_dir = ROOT / "app/src/main/res" / directory
        target_path = target_dir / "strings.xml"
        if target_path.exists() and not args.force:
            validate_translation(source_root, parse_xml(target_path), locale)
            print(f"{locale}: already present and valid; skipped (use --force to regenerate).")
            continue

        print(f"{locale}: installing Argos en->{target_code} package {version}", flush=True)
        translator = install_argos_translator(target_code, version)
        target_root = parse_xml(SOURCE)
        cache: dict[str, str] = {}
        translate_resource_tree(target_root, translator, cache)
        validate_translation(source_root, target_root, locale)
        target_dir.mkdir(parents=True, exist_ok=True)
        ET.indent(target_root, space="    ")
        xml = ET.tostring(target_root, encoding="utf-8", xml_declaration=True)
        target_path.write_bytes(xml + b"\n")
        print(f"{locale}: wrote {target_path} ({len(cache)} unique strings translated).", flush=True)

    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except Exception as exc:
        print(f"localization failed: {exc}", file=sys.stderr)
        raise
