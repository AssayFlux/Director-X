from __future__ import annotations

import tempfile
import unittest
from unittest import mock
from pathlib import Path

import run_api37_qa


def write_results(directory: str, cases: str) -> Path:
    path = Path(directory) / "TEST-device.xml"
    path.write_text(f'<testsuite tests="1">{cases}</testsuite>', encoding="utf-8")
    return path


class Api37QaClassifierTest(unittest.TestCase):
    def test_runner_targets_the_declared_managed_device(self) -> None:
        gradle = Path(__file__).resolve().parents[1].joinpath("app/build.gradle.kts").read_text(encoding="utf-8")
        self.assertIn('create("directorXApi37")', gradle)
        self.assertIn('testedAbi = "x86_64"', gradle)
        self.assertEqual(run_api37_qa.DEVICE_NAME, "directorXApi37")
        self.assertEqual(run_api37_qa.GRADLE_TASK, ":app:directorXApi37QaAndroidTest")

    def test_runner_invokes_posix_gradle_wrapper_through_bash(self) -> None:
        with mock.patch.object(run_api37_qa, "build_environment", return_value={}), mock.patch.object(
            run_api37_qa.subprocess, "Popen"
        ) as popen:
            popen.return_value.wait.return_value = 0
            self.assertEqual(
                run_api37_qa.run_gradle(Path("/repo"), timeout_seconds=123), 0
            )
        self.assertEqual(popen.call_args.args[0][:2], ["bash", "/repo/gradlew"])
        self.assertTrue(popen.call_args.kwargs["start_new_session"])
        popen.return_value.wait.assert_called_once_with(timeout=123)

    def test_runner_terminates_process_group_when_timeout_expires(self) -> None:
        with mock.patch.object(run_api37_qa, "build_environment", return_value={}), mock.patch.object(
            run_api37_qa.subprocess, "Popen"
        ) as popen, mock.patch.object(run_api37_qa.os, "killpg") as killpg:
            popen.return_value.pid = 123
            popen.return_value.wait.side_effect = [
                run_api37_qa.subprocess.TimeoutExpired("gradle", 1),
                run_api37_qa.subprocess.TimeoutExpired("gradle", 15),
                -9,
            ]
            self.assertEqual(
                run_api37_qa.run_gradle(Path("/repo"), timeout_seconds=1), 124
            )
        self.assertEqual(killpg.call_count, 2)

    def test_finds_managed_device_junit_in_gradle_report_tree(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            result = (
                Path(directory)
                / "app/build/reports/androidTests/managedDevice/qa"
                / run_api37_qa.DEVICE_NAME
                / "TEST-managed-device.xml"
            )
            result.parent.mkdir(parents=True)
            result.write_text("<testsuite/>", encoding="utf-8")

            self.assertEqual(run_api37_qa.find_result(Path(directory)), result)

    def test_finds_managed_device_junit_in_gradle_output_tree(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            result = (
                Path(directory)
                / "app/build/outputs/androidTest-results/managedDevice/qa"
                / run_api37_qa.DEVICE_NAME
                / "TEST-managed-device.xml"
            )
            result.parent.mkdir(parents=True)
            result.write_text("<testsuite/>", encoding="utf-8")

            self.assertEqual(run_api37_qa.find_result(Path(directory)), result)

    def test_combines_multiple_junit_suites_from_preferred_output_tree(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            root = Path(directory)
            result_dir = (
                root
                / "app/build/outputs/androidTest-results/managedDevice/qa"
                / run_api37_qa.DEVICE_NAME
            )
            result_dir.mkdir(parents=True)
            first = result_dir / "TEST-first.xml"
            second = result_dir / "TEST-second.xml"
            first.write_text(
                '<testsuite><testcase classname="example.First" name="passes"/></testsuite>',
                encoding="utf-8",
            )
            second.write_text(
                '<testsuite><testcase classname="example.Second" name="passes"/></testsuite>',
                encoding="utf-8",
            )
            mirrored = (
                root
                / "app/build/reports/androidTests/managedDevice/qa"
                / run_api37_qa.DEVICE_NAME
                / "TEST-mirror.xml"
            )
            mirrored.parent.mkdir(parents=True)
            mirrored.write_text("<testsuite/>", encoding="utf-8")

            candidates = run_api37_qa.result_candidates(root)
            results = run_api37_qa.parse_result_files(candidates)

            self.assertEqual(set(candidates), {first, second})
            self.assertEqual(
                {result.test_id for result in results},
                {"example.First.passes", "example.Second.passes"},
            )

    def test_ignores_junit_from_other_variants_and_devices(self) -> None:
        with tempfile.TemporaryDirectory() as directory:
            wrong = (
                Path(directory)
                / "app/build/reports/androidTests/managedDevice/debug"
                / run_api37_qa.DEVICE_NAME
                / "TEST-debug.xml"
            )
            wrong.parent.mkdir(parents=True)
            wrong.write_text("<testsuite/>", encoding="utf-8")

            with self.assertRaises(FileNotFoundError):
                run_api37_qa.find_result(Path(directory))

    def test_device_only_export_timeout_is_an_explicit_known_skip(self) -> None:
        test_id = (
            "com.directorx.editor.ui.editor.ExportServiceInterruptionInstrumentationTest."
            "aServiceTimeoutKeepsAResumablePartialAndResumeFinishesTheExport"
        )
        self.assertIn(test_id, run_api37_qa.EXCLUDED_TESTS)
        self.assertIn(test_id, run_api37_qa.KNOWN_SKIPS)

    def test_baseline_includes_large_text_viewport_matrix(self) -> None:
        large_text_tests = {
            test_id
            for test_id in run_api37_qa.EXPECTED_TESTS
            if ".LargeTextLayoutTest." in test_id
        }

        gesture_tests = {
            test_id
            for test_id in run_api37_qa.EXPECTED_TESTS
            if ".QaTimelineGestureTest." in test_id or ".MaskHandleDragInstrumentationTest." in test_id
        }

        fcpxml_tests = {
            test_id
            for test_id in run_api37_qa.EXPECTED_TESTS
            if ".FcpxmlDeviceParserInstrumentationTest." in test_id
        }

        self.assertEqual(len(run_api37_qa.EXPECTED_TESTS), 39)
        self.assertEqual(len(gesture_tests), 7)
        self.assertEqual(len(fcpxml_tests), 3)
        self.assertIn(
            "com.directorx.editor.DirectorXSmokeTest.highContrastPhoneAndDesktopEditorSurfacesRender",
            run_api37_qa.EXPECTED_TESTS,
        )
        self.assertNotIn(
            "com.directorx.editor.ClearCutSmokeTest.highContrastPhoneAndDesktopEditorSurfacesRender",
            run_api37_qa.EXPECTED_TESTS,
        )
        self.assertIn(
            "com.directorx.editor.QaTimelineInstrumentationTest.importEditUndoRedoAndRelaunchStayInsideQaStorage",
            run_api37_qa.EXPECTED_TESTS,
        )
        self.assertEqual(len(large_text_tests), 6)
        device_only_test = (
            "com.directorx.editor.engine.InpaintingDeviceAcceptanceTest."
            "stillAndAudioVideoObjectRemovalProduceUsableOutputs"
        )
        self.assertNotIn(device_only_test, run_api37_qa.EXPECTED_TESTS)
        self.assertIn(device_only_test, run_api37_qa.EXCLUDED_TESTS)

    def test_known_failure_is_reported_without_becoming_a_regression(self) -> None:
        test_id = "example.DeviceTest.codecFixture"
        assumption = run_api37_qa.KnownAssumption(
            classification="emulator-codec",
            assumption="The emulator codec rejects this fixture.",
            required_fragments=("Codec exception", "goldfish"),
        )
        with tempfile.TemporaryDirectory() as directory:
            results = run_api37_qa.parse_results(
                write_results(
                    directory,
                    '<testcase classname="example.DeviceTest" name="codecFixture">'
                    '<failure message="Codec exception">goldfish decoder</failure>'
                    "</testcase>",
                )
            )

        report = run_api37_qa.evaluate(
            results,
            expected_tests=frozenset({test_id}),
            known_failures={test_id: assumption},
            known_skips={},
        )

        self.assertEqual(report["outcome"], "pass-with-assumptions")
        self.assertEqual(report["summary"]["regressions"], 0)
        self.assertEqual(report["tests"][0]["status"], "known-assumption")

    def test_changed_failure_signature_is_a_regression(self) -> None:
        test_id = "example.DeviceTest.codecFixture"
        assumption = run_api37_qa.KnownAssumption(
            classification="emulator-codec",
            assumption="Known decoder limitation.",
            required_fragments=("goldfish",),
        )
        with tempfile.TemporaryDirectory() as directory:
            results = run_api37_qa.parse_results(
                write_results(
                    directory,
                    '<testcase classname="example.DeviceTest" name="codecFixture">'
                    '<failure message="New crash">unexpected renderer failure</failure>'
                    "</testcase>",
                )
            )

        report = run_api37_qa.evaluate(
            results,
            expected_tests=frozenset({test_id}),
            known_failures={test_id: assumption},
            known_skips={},
        )

        self.assertEqual(report["outcome"], "regression")
        self.assertEqual(report["summary"]["regressions"], 1)

    def test_cfr_assumption_requires_the_recorded_encoder_fingerprint(self) -> None:
        test_id = (
            "com.directorx.editor.engine.Media3ExportRobustnessInstrumentationTest."
            "constantFrameRateExportNormalizesVariableInputCadence"
        )
        with tempfile.TemporaryDirectory() as directory:
            result_path = write_results(
                directory,
                '<testcase classname="com.directorx.editor.engine.'
                'Media3ExportRobustnessInstrumentationTest" '
                'name="constantFrameRateExportNormalizesVariableInputCadence">'
                '<failure message="CFR export reported an error">'
                "Constant frame-rate normalization failed"
                "</failure></testcase>",
            )
            (Path(directory) / (
                "logcat-com.directorx.editor.engine."
                "Media3ExportRobustnessInstrumentationTest-"
                "constantFrameRateExportNormalizesVariableInputCadence.txt"
            )).write_text(
                "c2.android.avc.encoder\n"
                "Error submitting video frame to the encoder\n"
                "Error flushing encoder: Try again\n",
                encoding="utf-8",
            )
            results = run_api37_qa.parse_results(result_path)

        report = run_api37_qa.evaluate(
            results,
            expected_tests=frozenset({test_id}),
            known_failures={test_id: run_api37_qa.KNOWN_FAILURES[test_id]},
            known_skips={},
        )

        self.assertEqual(report["outcome"], "pass-with-assumptions")
        self.assertEqual(report["summary"]["knownAssumptions"], 1)

    def test_missing_baseline_test_is_a_regression(self) -> None:
        report = run_api37_qa.evaluate(
            [],
            expected_tests=frozenset({"example.DeviceTest.requiredFixture"}),
            known_failures={},
            known_skips={},
        )

        self.assertEqual(report["outcome"], "regression")
        self.assertEqual(
            report["missingBaselineTests"], ["example.DeviceTest.requiredFixture"]
        )


if __name__ == "__main__":
    unittest.main()
