#!/usr/bin/env python3
"""Validate Director X OTIO output with the official OpenTimelineIO adapter.

Usage:
    python scripts/verify_otio_exports.py app/build/exports
    python scripts/verify_otio_exports.py path/to/one.otio path/to/another.otio
    python scripts/verify_otio_exports.py --self-test

The Android unit suite validates the Kotlin round-trip contract. This small
release-side gate proves the generated JSON is also consumable by the official
ASWF/Python adapter, without making OpenTimelineIO an Android runtime
dependency.
"""

from __future__ import annotations

import argparse
import json
import sys
import tempfile
from pathlib import Path
from typing import Iterable

OTIO_ROOT_SCHEMA = "Timeline.1"
SUPPORTED_OTIO_SCHEMA_VERSIONS = {"0.15", "0.16"}
OTIO_ADAPTER_RANGE = "0.15-0.16"
OTIO_SCHEMA_METADATA_KEY = "clearcut_otio_schema_version"
OTIO_ADAPTER_METADATA_KEY = "clearcut_otio_adapter_range"


def load_otio():
    try:
        import opentimelineio as otio
    except ImportError as exc:  # pragma: no cover - environment-dependent
        raise SystemExit(
            "OpenTimelineIO is required for this gate and is not installed, so the "
            "gate cannot vouch for anything. Install the pinned version with: "
            "python -m pip install -r scripts/requirements.txt"
        ) from exc
    return otio


def candidate_files(inputs: Iterable[str]) -> list[Path]:
    paths: list[Path] = []
    for raw in inputs:
        path = Path(raw)
        if path.is_dir():
            paths.extend(sorted(path.rglob("*.otio")))
        elif path.is_file():
            paths.append(path)
        else:
            raise SystemExit(f"OTIO input does not exist: {path}")
    return list(dict.fromkeys(paths))


def validate_file(otio, path: Path) -> None:
    # Parse the raw JSON first so the error names malformed JSON separately
    # from an OTIO schema/adapter failure.
    root = json.loads(path.read_text(encoding="utf-8"))
    if root.get("OTIO_SCHEMA", "") != OTIO_ROOT_SCHEMA:
        raise ValueError(f"{path}: root OTIO_SCHEMA must be {OTIO_ROOT_SCHEMA}")
    validate_contract_metadata(root, path)
    timeline = otio.adapters.read_from_file(str(path), media_linker_name=None)
    if not isinstance(timeline, otio.schema.Timeline):
        raise ValueError(f"{path}: adapter returned {type(timeline).__name__}, not Timeline")
    if timeline.tracks is None:
        raise ValueError(f"{path}: Timeline.tracks is missing")
    validate_structure(otio, timeline, root, path)


def _rational_time_shape(value) -> tuple | None:
    if value is None:
        return None
    return (round(float(value.value), 9), round(float(value.rate), 9))


def _time_range_shape(value) -> tuple | None:
    if value is None:
        return None
    return (
        _rational_time_shape(value.start_time),
        _rational_time_shape(value.duration),
    )


def _metadata_shape(value) -> str:
    metadata = getattr(value, "metadata", None) or {}
    return json.dumps(metadata, sort_keys=True, separators=(",", ":"), default=str)


def _effect_shape(effect) -> tuple:
    return (
        type(effect).__name__,
        getattr(effect, "name", None),
        getattr(effect, "effect_name", None),
        getattr(effect, "time_scalar", None),
        _metadata_shape(effect),
    )


def _marker_shape(marker) -> tuple:
    return (
        type(marker).__name__,
        getattr(marker, "name", None),
        _time_range_shape(getattr(marker, "marked_range", None)),
        str(getattr(marker, "color", None)),
        _metadata_shape(marker),
    )


def _media_reference_shape(reference) -> tuple | None:
    if reference is None:
        return None
    return (
        type(reference).__name__,
        getattr(reference, "name", None),
        getattr(reference, "target_url", None),
        _time_range_shape(getattr(reference, "available_range", None)),
        _metadata_shape(reference),
    )


def _item_shape(child) -> tuple:
    return (
        type(child).__name__,
        getattr(child, "name", None),
        _time_range_shape(getattr(child, "source_range", None)),
        tuple(_effect_shape(effect) for effect in (getattr(child, "effects", None) or [])),
        tuple(_marker_shape(marker) for marker in (getattr(child, "markers", None) or [])),
        _media_reference_shape(getattr(child, "media_reference", None)),
        _rational_time_shape(getattr(child, "in_offset", None)),
        _rational_time_shape(getattr(child, "out_offset", None)),
        str(getattr(child, "transition_type", None)),
        _metadata_shape(child),
    )


def timeline_shape(timeline) -> tuple:
    """Capture the edit data that must survive an official-adapter round trip.

    This deliberately includes more than track and clip counts: rational source
    ranges, transition handles, effect parameters, markers, media references and
    Director X metadata are all part of an editable timeline. Comparing only
    duration/counts would allow a lossy adapter round trip to pass.
    """
    tracks = []
    for track in timeline.tracks:
        tracks.append((
            type(track).__name__,
            track.name,
            str(track.kind),
            bool(getattr(track, "enabled", True)),
            _time_range_shape(getattr(track, "source_range", None)),
            tuple(_item_shape(child) for child in track),
            tuple(_marker_shape(marker) for marker in (getattr(track, "markers", None) or [])),
            _metadata_shape(track),
        ))
    return (
        type(timeline).__name__,
        timeline.name,
        _metadata_shape(timeline),
        tuple(tracks),
    )


def validate_structure(otio, timeline, root: dict, path: Path) -> None:
    """Round-trip a Director X export through the adapter and prove nothing was lost.

    Comparing the parsed timeline against the same file's JSON would be a tautology:
    both sides come from the same bytes, so any file agrees with itself. The real
    question is whether the official adapter preserves Director X's edit through a
    write and re-read, which is what an interchange claim actually rests on. Only
    Director X's own exports are round-tripped, so third-party OTIO stays readable.
    """
    metadata = root.get("metadata") or {}
    if OTIO_SCHEMA_METADATA_KEY not in metadata:
        return

    before = timeline_shape(timeline)
    reserialized = otio.adapters.write_to_string(timeline, "otio_json")
    after = timeline_shape(otio.adapters.read_from_string(reserialized, "otio_json"))
    if before != after:
        raise ValueError(
            f"{path}: the official adapter did not preserve this timeline across a "
            f"write and re-read.\n  wrote: {before}\n  read:  {after}"
        )


def validate_contract_metadata(root: dict, path: Path) -> None:
    """Validate Director X's optional metadata without rejecting third-party OTIO."""
    metadata = root.get("metadata") or {}
    declared_version = metadata.get(OTIO_SCHEMA_METADATA_KEY)
    declared_range = metadata.get(OTIO_ADAPTER_METADATA_KEY)
    if declared_version is None and declared_range is None:
        return
    if declared_version not in SUPPORTED_OTIO_SCHEMA_VERSIONS:
        raise ValueError(
            f"{path}: Director X OTIO schema version metadata must be one of "
            f"{sorted(SUPPORTED_OTIO_SCHEMA_VERSIONS)}, got {declared_version!r}"
        )
    if declared_range != OTIO_ADAPTER_RANGE:
        raise ValueError(
            f"{path}: Director X OTIO adapter range metadata must be {OTIO_ADAPTER_RANGE!r}, "
            f"got {declared_range!r}"
        )


def _rational_time(frames: float, rate: float) -> dict:
    return {"OTIO_SCHEMA": "RationalTime.1", "value": frames, "rate": rate}


def _time_range(start: float, duration: float, rate: float) -> dict:
    return {
        "OTIO_SCHEMA": "TimeRange.1",
        "start_time": _rational_time(start, rate),
        "duration": _rational_time(duration, rate),
    }


def directorx_export_fixture(rate: float = 24.0) -> dict:
    """A timeline shaped like a real Director X export.

    The gate used to self-test against a Timeline whose stack had no children, which
    proved the adapter could load but nothing about Director X's actual output. This
    mirrors what `TimelineExchangeEngine.buildOtioStack` emits: a video track carrying
    a clip with an external reference, an intentional gap, a speed effect and a
    transition, plus a separate audio track.
    """
    def clip(name: str, effects: list) -> dict:
        return {
            "OTIO_SCHEMA": "Clip.1",
            "name": name,
            "effects": effects,
            "markers": [],
            "enabled": True,
            "source_range": _time_range(0, 48, rate),
            "media_reference": {
                "OTIO_SCHEMA": "ExternalReference.1",
                "name": name,
                "target_url": f"content://media/external/video/media/{name}",
                "available_range": _time_range(0, 240, rate),
                "metadata": {},
            },
            "metadata": {"clearcut_clip_id": name},
        }

    speed = {
        "OTIO_SCHEMA": "LinearTimeWarp.1",
        "name": "Speed 2.0x",
        "effect_name": "LinearTimeWarp",
        "time_scalar": 2.0,
        "metadata": {},
    }
    gap = {
        "OTIO_SCHEMA": "Gap.1",
        "name": "Director X gap",
        "effects": [],
        "markers": [],
        "enabled": True,
        "source_range": _time_range(0, 24, rate),
    }
    transition = {
        "OTIO_SCHEMA": "Transition.1",
        "name": "Cross Dissolve",
        "transition_type": "SMPTE_Dissolve",
        "in_offset": _rational_time(12, rate),
        "out_offset": _rational_time(12, rate),
        "metadata": {"clearcut_transition_role": "tail"},
    }

    return {
        "OTIO_SCHEMA": "Timeline.1",
        "name": "Director X OTIO gate fixture",
        "metadata": {
            "clearcut_version": "3.0.0",
            "export_format": "otio",
            OTIO_SCHEMA_METADATA_KEY: "0.15",
            OTIO_ADAPTER_METADATA_KEY: OTIO_ADAPTER_RANGE,
            "clearcut_timebase_numerator": 24,
            "clearcut_timebase_denominator": 1,
        },
        "tracks": {
            "OTIO_SCHEMA": "Stack.1",
            "name": "tracks",
            "children": [
                {
                    "OTIO_SCHEMA": "Track.1",
                    "name": "Track 1",
                    "kind": "Video",
                    "children": [clip("opening", []), gap, transition, clip("closing", [speed])],
                    "metadata": {"clearcut_track_type": "VIDEO"},
                },
                {
                    "OTIO_SCHEMA": "Track.1",
                    "name": "Track 2",
                    "kind": "Audio",
                    "children": [clip("voiceover", [])],
                    "metadata": {"clearcut_track_type": "AUDIO"},
                },
            ],
        },
    }


def self_test(otio) -> None:
    with tempfile.TemporaryDirectory(prefix="clearcut-otio-") as directory:
        path = Path(directory) / "fixture.otio"
        path.write_text(json.dumps(directorx_export_fixture(), indent=2), encoding="utf-8")
        validate_file(otio, path)

        # Prove the comparison notices loss in edit-critical fields, not merely
        # dropped tracks. Each mutation models a distinct class of adapter damage.
        timeline = otio.adapters.read_from_file(str(path), media_linker_name=None)
        intact = timeline_shape(timeline)

        transition_timeline = otio.adapters.read_from_string(
            otio.adapters.write_to_string(timeline, "otio_json"), "otio_json"
        )
        transition_timeline.tracks[0][2].in_offset = otio.opentime.RationalTime(6, 24)
        if timeline_shape(transition_timeline) == intact:
            raise AssertionError("timeline_shape did not notice changed transition handles")

        effect_timeline = otio.adapters.read_from_string(
            otio.adapters.write_to_string(timeline, "otio_json"), "otio_json"
        )
        effect_timeline.tracks[0][3].effects[0].time_scalar = 1.5
        if timeline_shape(effect_timeline) == intact:
            raise AssertionError("timeline_shape did not notice changed speed effect parameters")

        media_timeline = otio.adapters.read_from_string(
            otio.adapters.write_to_string(timeline, "otio_json"), "otio_json"
        )
        media_timeline.tracks[0][0].media_reference.target_url = "file:///different/source.mp4"
        if timeline_shape(media_timeline) == intact:
            raise AssertionError("timeline_shape did not notice a changed media reference")

        metadata_timeline = otio.adapters.read_from_string(
            otio.adapters.write_to_string(timeline, "otio_json"), "otio_json"
        )
        metadata_timeline.tracks[0].metadata["directorx_test"] = "lost"
        if timeline_shape(metadata_timeline) == intact:
            raise AssertionError("timeline_shape did not notice changed track metadata")

        del timeline.tracks[-1]
        if timeline_shape(timeline) == intact:
            raise AssertionError("timeline_shape did not notice a dropped track")


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("paths", nargs="*", help="OTIO files or directories to validate")
    parser.add_argument("--self-test", action="store_true", help="validate a built-in minimal OTIO fixture")
    args = parser.parse_args()
    otio = load_otio()
    if args.self_test:
        self_test(otio)
        print("OTIO official-adapter self-test passed")
        return 0

    inputs = args.paths or ["app/build"]
    files = candidate_files(inputs)
    if not files:
        raise SystemExit("No .otio files found; pass an export file or directory")
    for path in files:
        validate_file(otio, path)
        print(f"OTIO valid: {path}")
    return 0


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (ValueError, json.JSONDecodeError) as exc:
        print(f"OTIO validation failed: {exc}", file=sys.stderr)
        raise SystemExit(1) from exc
