#!/usr/bin/env python3
"""Run and classify Director X's API 37 managed-device QA baseline."""

from __future__ import annotations

import argparse
import json
import os
import signal
import subprocess
import sys
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from xml.etree import ElementTree

BASELINE_NAME = "api37-qa"
DEVICE_NAME = "directorXApi37"
GRADLE_TASK = ":app:directorXApi37QaAndroidTest"
DEFAULT_TIMEOUT_SECONDS = 55 * 60

EXPECTED_TESTS = frozenset(
    {
        "com.directorx.editor.DirectorXSmokeTest.highContrastPhoneAndDesktopEditorSurfacesRender",
        "com.directorx.editor.DirectorXSmokeTest.projectEditorExportAndSettingsSurfacesOpen",
        "com.directorx.editor.DirectorXSmokeTest.pseudoLocalesRenderExpandedAndRtlExportSurfaces",
        "com.directorx.editor.QaTimelineGestureTest.draggingAClipAlongItsTrackSlidesItAndRecordsOneUndoEntry",
        "com.directorx.editor.QaTimelineGestureTest.draggingAKeyframeHandleMovesItAndRecordsOneUndoEntry",
        "com.directorx.editor.QaTimelineGestureTest.draggingATrimEdgeTrimsTheClipAndRecordsOneUndoEntry",
        "com.directorx.editor.QaTimelineGestureTest.pinchingTheTimelineZoomsInWithoutAnUndoEntry",
        "com.directorx.editor.QaTimelineGestureTest.swipingTheTimelineScrollsItWithoutAnUndoEntry",
        "com.directorx.editor.QaTimelineInstrumentationTest.importEditUndoRedoAndRelaunchStayInsideQaStorage",
        "com.directorx.editor.LargeTextLayoutTest.fontScale200_desktopSurfacesRemainUsable",
        "com.directorx.editor.LargeTextLayoutTest.fontScale200_largeScreenSurfacesRemainUsable",
        "com.directorx.editor.LargeTextLayoutTest.fontScale200_phoneSurfacesRemainUsable",
        "com.directorx.editor.LargeTextLayoutTest.fontScale300_desktopSurfacesRemainUsable",
        "com.directorx.editor.LargeTextLayoutTest.fontScale300_largeScreenSurfacesRemainUsable",
        "com.directorx.editor.LargeTextLayoutTest.fontScale300_phoneSurfacesRemainUsable",
        "com.directorx.editor.ui.editor.EffectAdjustmentPanelLayoutTest.effectsLibraryRemainsScrollableInCompactViewport",
        "com.directorx.editor.ui.editor.EffectAdjustmentPanelLayoutTest.narrowShortViewportKeepsEveryEffectParameterReachable",
        "com.directorx.editor.engine.AudioOnlyExportContractTest.audioOnlyExportProducesTrackVerifiedM4a",
        "com.directorx.editor.engine.AudioOnlyExportContractTest.verifierRejectsRequestedVideoCodecMismatch",
        "com.directorx.editor.engine.AudioOnlyExportContractTest.verifierRejectsVideoOutputWhenAudioOnlyExpected",
        "com.directorx.editor.engine.AudioRenderGoldenInstrumentationTest.panAndDspRemainDeterministicAcrossMedia3Buffers",
        "com.directorx.editor.engine.FailureClassDeviceAcceptanceTest.failureClassFixturesStayWithinDeviceContracts",
        "com.directorx.editor.engine.FcpxmlDeviceParserInstrumentationTest.aNestedEntityBombIsRefusedWithoutExpanding",
        "com.directorx.editor.engine.FcpxmlDeviceParserInstrumentationTest.anExportedFcpxmlImportsBackThroughTheDeviceParser",
        "com.directorx.editor.engine.FcpxmlDeviceParserInstrumentationTest.anExternalEntityNeverReadsALocalFile",
        "com.directorx.editor.engine.Media3ExportRobustnessInstrumentationTest.batchSourceRangeExportsOnlyTheQueuedSourceInterval",
        "com.directorx.editor.engine.Media3ExportRobustnessInstrumentationTest.constantFrameRateExportNormalizesVariableInputCadence",
        "com.directorx.editor.engine.Media3ExportRobustnessInstrumentationTest.speedExportRemainsValidAndDoesNotAdvertiseBalloonedFrameRate",
        "com.directorx.editor.engine.Media3TrimOptimizationInstrumentationTest.pureTrimOutputPassesTheExistingVerifier",
        "com.directorx.editor.engine.OnnxSessionFactoryInstrumentationTest.xnnpackRegistrationProbeIsSafeAndReportsCapability",
        "com.directorx.editor.engine.PreviewCompositionPlayerTest.gapOnlyCompositionReplacesStaleVisualContent",
        "com.directorx.editor.engine.PreviewCompositionPlayerTest.trimmedAndExtendedCompositionsDecodeTheirBoundaryFrames",
        "com.directorx.editor.engine.PreviewCompositionPlayerTest.twoVisualSequencesPrepareAndSeekOnOneAbsoluteTimeline",
        "com.directorx.editor.engine.StabilizationDeviceAcceptanceTest.analysisCancellationStopsWithoutProducingAResult",
        "com.directorx.editor.engine.StabilizationDeviceAcceptanceTest.analysisProducesReversibleMotionDataAndSharedKeyframes",
        "com.directorx.editor.engine.db.ProjectDatabaseMigrationTest.committedSchemaVersionsMigrateToCurrentWithoutProjectLoss",
        "com.directorx.editor.ui.editor.MaskHandleDragInstrumentationTest.aDragThatMissesEveryHandleLeavesTheMaskAndTheUndoStackAlone",
        "com.directorx.editor.ui.editor.MaskHandleDragInstrumentationTest.draggingAHandleMovesThatPointAndOpensAndClosesOneGesture",
        "com.directorx.editor.ui.editor.MediaStoreExportClassificationInstrumentationTest.publishedMp4IsVideoWithDurationAndTimeMetadata",
    }
)


@dataclass(frozen=True)
class KnownAssumption:
    classification: str
    assumption: str
    required_fragments: tuple[str, ...]


KNOWN_FAILURES = {
    "com.directorx.editor.engine.Media3ExportRobustnessInstrumentationTest.batchSourceRangeExportsOnlyTheQueuedSourceInterval": KnownAssumption(
        "emulator-codec",
        "The API 37 goldfish H.264 decoder fails while Media3 reads the generated AVC fixture.",
        ("Codec exception", "c2.goldfish.h264.decoder"),
    ),
    "com.directorx.editor.engine.Media3ExportRobustnessInstrumentationTest.constantFrameRateExportNormalizesVariableInputCadence": KnownAssumption(
        "emulator-codec",
        "The API 37 managed image's MediaCodec encoder rejects the CFR pre-render frame.",
        (
            "Constant frame-rate normalization failed",
            "c2.android.avc.encoder",
            "Error submitting video frame to the encoder",
            "Error flushing encoder: Try again",
        ),
    ),
    "com.directorx.editor.engine.Media3ExportRobustnessInstrumentationTest.speedExportRemainsValidAndDoesNotAdvertiseBalloonedFrameRate": KnownAssumption(
        "emulator-codec",
        "The API 37 goldfish H.264 decoder fails while Media3 reads the generated AVC fixture.",
        ("Codec exception", "c2.goldfish.h264.decoder"),
    ),
    "com.directorx.editor.engine.Media3TrimOptimizationInstrumentationTest.pureTrimOutputPassesTheExistingVerifier": KnownAssumption(
        "emulator-codec",
        "The API 37 goldfish H.264 decoder fails before the trim verifier can inspect its output.",
        ("Codec exception", "c2.goldfish.h264.decoder"),
    ),
    "com.directorx.editor.engine.PreviewCompositionPlayerTest.trimmedAndExtendedCompositionsDecodeTheirBoundaryFrames": KnownAssumption(
        "emulator-preview",
        "The API 37 goldfish player cannot decode the preview fixture's requested boundary frame.",
        ("trimmed preview failed", "error from player 0"),
    ),
    "com.directorx.editor.engine.PreviewCompositionPlayerTest.twoVisualSequencesPrepareAndSeekOnOneAbsoluteTimeline": KnownAssumption(
        "emulator-preview",
        "The API 37 goldfish player reports three preview errors while preparing two visual sequences.",
        ("expected:<0> but was:<3>",),
    ),
}

EXCLUDED_TESTS = {
    "com.directorx.editor.ui.editor.ExportServiceInterruptionInstrumentationTest.aServiceTimeoutKeepsAResumablePartialAndResumeFinishesTheExport": (
        "The test is annotated @RequiresDevice because it validates real Media3 AVC export and resume; the managed goldfish codec fails before the timeout scenario starts."
    ),
    "com.directorx.editor.engine.InpaintingDeviceAcceptanceTest.stillAndAudioVideoObjectRemovalProduceUsableOutputs": (
        "The test is annotated @RequiresDevice and is intentionally excluded from managed emulators."
    )
}

KNOWN_SKIPS = {
    "com.directorx.editor.ui.editor.ExportServiceInterruptionInstrumentationTest.aServiceTimeoutKeepsAResumablePartialAndResumeFinishesTheExport": (
        "The test is annotated @RequiresDevice and is intentionally excluded from managed emulators; run it on a physical device before release."
    ),
    "com.directorx.editor.engine.InpaintingDeviceAcceptanceTest.stillAndAudioVideoObjectRemovalProduceUsableOutputs": (
        "The test is annotated @RequiresDevice and is not expected to execute on managed emulators."
    )
}


@dataclass(frozen=True)
class TestResult:
    test_id: str
    status: str
    detail: str


def parse_results(path: Path) -> list[TestResult]:
    root = ElementTree.parse(path).getroot()
    results: list[TestResult] = []
    for testcase in root.findall(".//testcase"):
        class_name = testcase.attrib.get("classname", "")
        test_name = testcase.attrib.get("name", "")
        test_id = f"{class_name}.{test_name}"
        failure = testcase.find("failure")
        error = testcase.find("error")
        skipped = testcase.find("skipped")
        problem = failure if failure is not None else error
        if problem is not None:
            detail_parts = [
                part.strip()
                for part in (
                    problem.attrib.get("message", ""),
                    "".join(problem.itertext()),
                )
                if part.strip()
            ]
            logcat_path = path.parent / f"logcat-{class_name}-{test_name}.txt"
            if logcat_path.is_file():
                detail_parts.append(
                    logcat_path.read_text(encoding="utf-8", errors="replace")
                )
            detail = " ".join(detail_parts)
            status = "failed"
        elif skipped is not None:
            detail = " ".join(skipped.itertext()).strip()
            status = "skipped"
        else:
            detail = ""
            status = "passed"
        results.append(TestResult(test_id=test_id, status=status, detail=detail))
    return results


def evaluate(
    results: list[TestResult],
    *,
    expected_tests: frozenset[str] = EXPECTED_TESTS,
    known_failures: dict[str, KnownAssumption] = KNOWN_FAILURES,
    known_skips: dict[str, str] = KNOWN_SKIPS,
) -> dict[str, object]:
    observed = {result.test_id for result in results}
    missing = sorted(expected_tests - observed)
    duplicate_ids = sorted(
        test_id
        for test_id in observed
        if sum(result.test_id == test_id for result in results) > 1
    )
    regressions: list[dict[str, str]] = []
    classified: list[dict[str, str]] = []

    for result in sorted(results, key=lambda candidate: candidate.test_id):
        entry = {"id": result.test_id, "status": result.status}
        if result.status == "failed":
            assumption = known_failures.get(result.test_id)
            if assumption is not None and all(
                fragment in result.detail for fragment in assumption.required_fragments
            ):
                entry.update(
                    status="known-assumption",
                    classification=assumption.classification,
                    assumption=assumption.assumption,
                )
            else:
                entry["detail"] = result.detail[:2000]
                regressions.append(entry.copy())
        elif result.status == "skipped":
            reason = known_skips.get(result.test_id)
            if reason is not None:
                entry.update(
                    status="known-skip",
                    classification="optional-fixture",
                    assumption=reason,
                )
            else:
                entry["detail"] = result.detail[:2000]
                regressions.append(entry.copy())
        elif result.test_id in known_failures:
            entry["classification"] = "resolved-assumption"
        classified.append(entry)

    if missing:
        regressions.append(
            {
                "id": "baseline-manifest",
                "status": "missing-tests",
                "detail": ", ".join(missing),
            }
        )
    if duplicate_ids:
        regressions.append(
            {
                "id": "result-integrity",
                "status": "duplicate-tests",
                "detail": ", ".join(duplicate_ids),
            }
        )

    known_count = sum(
        entry["status"] in {"known-assumption", "known-skip"} for entry in classified
    )
    outcome = (
        "regression"
        if regressions
        else "pass-with-assumptions"
        if known_count
        else "green"
    )
    return {
        "schemaVersion": 1,
        "baseline": BASELINE_NAME,
        "device": {
            "name": DEVICE_NAME,
            "apiLevel": 37,
            "profile": "Pixel 6",
            "systemImageSource": "google",
        },
        "generatedAt": datetime.now(timezone.utc).isoformat(),
        "outcome": outcome,
        "summary": {
            "observed": len(results),
            "passed": sum(result.status == "passed" for result in results),
            "knownAssumptions": sum(
                entry["status"] == "known-assumption" for entry in classified
            ),
            "knownSkips": sum(entry["status"] == "known-skip" for entry in classified),
            "regressions": len(regressions),
        },
        "missingBaselineTests": missing,
        "excludedTests": [
            {"id": test_id, "reason": reason}
            for test_id, reason in sorted(EXCLUDED_TESTS.items())
        ],
        "tests": classified,
        "regressions": regressions,
    }


def write_report(
    report: dict[str, object], report_directory: Path, source: Path
) -> None:
    report_directory.mkdir(parents=True, exist_ok=True)
    json_path = report_directory / f"{BASELINE_NAME}.json"
    text_path = report_directory / f"{BASELINE_NAME}.txt"
    payload = dict(report)
    payload["source"] = str(source.resolve())
    json_path.write_text(json.dumps(payload, indent=2) + "\n", encoding="utf-8")

    summary = report["summary"]
    assert isinstance(summary, dict)
    lines = [
        f"Director X API 37 QA baseline: {str(report['outcome']).upper()}",
        f"Observed: {summary['observed']}",
        f"Passed: {summary['passed']}",
        f"Known assumptions: {summary['knownAssumptions']}",
        f"Known skips: {summary['knownSkips']}",
        f"Regressions: {summary['regressions']}",
        f"Excluded by design: {len(EXCLUDED_TESTS)}",
        "",
    ]
    excluded = report["excludedTests"]
    assert isinstance(excluded, list)
    for entry in excluded:
        assert isinstance(entry, dict)
        lines.append(f"[EXCLUDED] {entry['id']}: {entry['reason']}")
    lines.append("")
    tests = report["tests"]
    assert isinstance(tests, list)
    for entry in tests:
        assert isinstance(entry, dict)
        line = f"[{str(entry['status']).upper()}] {entry['id']}"
        if entry.get("assumption"):
            line += f": {entry['assumption']}"
        lines.append(line)
    text_path.write_text("\n".join(lines) + "\n", encoding="utf-8")
    print(text_path.read_text(encoding="utf-8"), end="")
    print(f"JSON report: {json_path}")


def result_candidates(root: Path) -> list[Path]:
    """Find managed-device JUnit XML in both Gradle output and report trees.

    Android Gradle Plugin versions may publish the XML under
    outputs/androidTest-results or reports/androidTests. Do not assume the
    output directory is the only canonical location.
    """
    build_directory = root / "app" / "build"
    candidates = [
        candidate
        for candidate in build_directory.rglob("TEST-*.xml")
        if "managedDevice" in candidate.parts
        and "qa" in candidate.parts
        and DEVICE_NAME in candidate.parts
        and candidate.is_file()
    ]
    output_candidates = [
        candidate
        for candidate in candidates
        if "androidTest-results" in candidate.parts
    ]
    # AGP can mirror XML into both locations. Prefer the canonical test-results
    # tree when it exists; otherwise consume the report tree, avoiding duplicate
    # test IDs from the same device run.
    selected = output_candidates or [
        candidate for candidate in candidates if "androidTests" in candidate.parts
    ]
    return sorted(selected, key=lambda candidate: candidate.stat().st_mtime_ns)


def find_result(root: Path) -> Path:
    candidates = result_candidates(root)
    if not candidates:
        managed_reports = root / "app" / "build" / "reports" / "androidTests" / "managedDevice"
        managed_outputs = root / "app" / "build" / "outputs" / "androidTest-results" / "managedDevice"
        raise FileNotFoundError(
            "managed-device JUnit result not found. Searched "
            f"{managed_reports} and {managed_outputs} for QA/{DEVICE_NAME}/TEST-*.xml"
        )
    return candidates[-1]


def parse_result_files(paths: list[Path]) -> list[TestResult]:
    """Combine all XML suites emitted for this managed-device invocation."""
    return [
        result
        for path in paths
        for result in parse_results(path)
    ]


def java_major(home: Path) -> int | None:
    release_file = home / "release"
    if not release_file.is_file():
        return None
    for line in release_file.read_text(encoding="utf-8", errors="replace").splitlines():
        if line.startswith("JAVA_VERSION="):
            value = line.partition("=")[2].strip().strip('"')
            first = value.split(".", maxsplit=1)[0]
            return int(first) if first.isdigit() else None
    return None


def build_environment() -> dict[str, str]:
    environment = os.environ.copy()
    java_candidates: list[Path] = []
    if environment.get("JAVA_HOME"):
        java_candidates.append(Path(environment["JAVA_HOME"]))
    if os.name == "nt":
        java_candidates.extend(
            sorted(
                Path("C:/Program Files/Eclipse Adoptium").glob("jdk-21*"),
                reverse=True,
            )
        )
    java_home = next(
        (candidate for candidate in java_candidates if java_major(candidate) == 21),
        None,
    )
    if java_home is None:
        raise RuntimeError("JDK 21 not found; set JAVA_HOME to a JDK 21 installation")
    environment["JAVA_HOME"] = str(java_home)

    if not environment.get("ANDROID_HOME") and not environment.get("ANDROID_SDK_ROOT"):
        default_sdk = Path.home() / "AppData" / "Local" / "Android" / "Sdk"
        if default_sdk.is_dir():
            environment["ANDROID_HOME"] = str(default_sdk)
    return environment


def run_gradle(root: Path, timeout_seconds: int = DEFAULT_TIMEOUT_SECONDS) -> int:
    wrapper = root / ("gradlew.bat" if os.name == "nt" else "gradlew")
    command = [
        *([str(wrapper)] if os.name == "nt" else ["bash", str(wrapper)]),
        GRADLE_TASK,
        "--no-daemon",
        "--no-configuration-cache",
        "--console=plain",
    ]
    process = subprocess.Popen(
        command,
        cwd=root,
        env=build_environment(),
        start_new_session=(os.name != "nt"),
    )
    try:
        return process.wait(timeout=timeout_seconds)
    except subprocess.TimeoutExpired:
        print(
            f"API 37 managed-device Gradle task exceeded {timeout_seconds}s; terminating process tree.",
            file=sys.stderr,
        )
        if os.name == "nt":
            process.kill()
        else:
            try:
                os.killpg(process.pid, signal.SIGTERM)
                process.wait(timeout=15)
            except subprocess.TimeoutExpired:
                os.killpg(process.pid, signal.SIGKILL)
            except ProcessLookupError:
                pass
        process.wait()
        return 124


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument(
        "--skip-run",
        action="store_true",
        help="classify the latest existing JUnit result",
    )
    parser.add_argument(
        "--root", type=Path, default=Path(__file__).resolve().parents[1]
    )
    parser.add_argument("--results", type=Path, help="classify this JUnit XML result")
    parser.add_argument(
        "--report-dir", type=Path, help="override the generated report directory"
    )
    parser.add_argument(
        "--timeout-seconds",
        type=int,
        default=DEFAULT_TIMEOUT_SECONDS,
        help="maximum duration for the managed-device Gradle run",
    )
    args = parser.parse_args()

    root = args.root.resolve()
    gradle_exit_code = 0
    if not args.skip_run and args.results is None:
        # Remove stale XML from both AGP result locations before starting.
        # Otherwise a failed Gradle invocation could accidentally classify an
        # earlier run as if it belonged to this device execution.
        for prior in result_candidates(root):
            prior.unlink()
        if args.timeout_seconds < 1:
            parser.error("--timeout-seconds must be positive")
        gradle_exit_code = run_gradle(root, timeout_seconds=args.timeout_seconds)

    try:
        result_paths = [args.results.resolve()] if args.results else result_candidates(root)
        if not result_paths:
            # Reuse the detailed location error from the public finder.
            find_result(root)
        result_path = result_paths[-1]
        report = evaluate(parse_result_files(result_paths))
    except (FileNotFoundError, ElementTree.ParseError, OSError, RuntimeError) as error:
        print(f"error: {error}", file=sys.stderr)
        report = evaluate([])
        regressions = report["regressions"]
        summary = report["summary"]
        assert isinstance(regressions, list)
        assert isinstance(summary, dict)
        regressions.append({
            "id": "managed-device-junit-results",
            "status": "missing-results",
            "detail": str(error)[:2000],
        })
        summary["regressions"] = len(regressions)
        report["outcome"] = "regression"
        result_path = Path("JUnit XML unavailable")

    if gradle_exit_code:
        regressions = report["regressions"]
        summary = report["summary"]
        assert isinstance(regressions, list)
        assert isinstance(summary, dict)
        regressions.append(
            {
                "id": "managed-device-gradle-task",
                "status": "gradle-failed",
                "detail": f"Gradle task exited with code {gradle_exit_code}.",
            }
        )
        summary["regressions"] = len(regressions)
        report["outcome"] = "regression"

    report_directory = (
        args.report_dir or root / "app" / "build" / "reports" / "connected-qa"
    )
    write_report(report, report_directory, result_path)
    return 1 if report["outcome"] == "regression" else 0


if __name__ == "__main__":
    raise SystemExit(main())
