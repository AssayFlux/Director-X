#!/usr/bin/env python3
"""Verify Firebase/Play Billing source wiring and the contents of a signed release AAB."""
from __future__ import annotations

import argparse
import hashlib
import json
import re
import sys
import zipfile
from pathlib import Path

from check_16kb_alignment import REQUIRED_ALIGNMENT, _read_elf_load_segments, _read_elf_machine, check as check_16kb_alignment

ROOT = Path(__file__).resolve().parents[1]

PLANS = ("plus-monthly", "plus-yearly", "pro-monthly", "pro-yearly", "watermark-free-export")
PRODUCTS = ("directorx", "watermark_free_export")
ANDROID_CALLABLES = (
    "preparePlayPurchaseAccount",
    "verifyPlayPurchase",
    "restorePlayPurchases",
    "getMyEntitlements",
    "verifyWatermarkFreeRental",
)
# This backend maintenance callable is deliberately not required in Android DEX:
# R8 correctly removes its currently unused client wrapper from release builds.
BACKEND_EXPORTS = ANDROID_CALLABLES + ("prepareWatermarkRentalRepurchase", "playRtdn")


def require(text: str, needles: tuple[str, ...], label: str) -> None:
    missing = [needle for needle in needles if needle not in text]
    if missing:
        raise RuntimeError(f"{label} is missing required entries: {', '.join(missing)}")


def verify_sources() -> None:
    app_gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    versions = (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    app = (ROOT / "app/src/main/java/com/directorx/editor/DirectorXApp.kt").read_text(encoding="utf-8")
    app_check = (ROOT / "app/src/main/java/com/directorx/editor/engine/firebase/FirebaseAppCheckInstaller.kt").read_text(encoding="utf-8")
    billing = (ROOT / "app/src/main/java/com/directorx/editor/engine/billing/PlayBillingRepository.kt").read_text(encoding="utf-8")
    firebase_client = (ROOT / "app/src/main/java/com/directorx/editor/engine/billing/FirebasePaymentBackend.kt").read_text(encoding="utf-8")
    backend = (ROOT / "backend/functions/src/index.ts").read_text(encoding="utf-8")
    domain = (ROOT / "backend/functions/src/domain.ts").read_text(encoding="utf-8")
    backend_package = (ROOT / "backend/functions/package.json").read_text(encoding="utf-8")
    model_installer = (ROOT / "app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt").read_text(encoding="utf-8")
    firebase_config = (ROOT / "firebase.json").read_text(encoding="utf-8")
    rules = (ROOT / "firestore.rules").read_text(encoding="utf-8")
    feature_gradle = (ROOT / "siglip2runtime/build.gradle.kts").read_text(encoding="utf-8")
    feature_manifest = (ROOT / "siglip2runtime/src/main/AndroidManifest.xml").read_text(encoding="utf-8")

    require(app_gradle, (
        'applicationId = "com.directorx.editor"',
        "implementation(libs.billing)",
        "implementation(libs.firebase.auth)",
        "implementation(libs.firebase.functions)",
        "implementation(libs.firebase.appcheck)",
        'debugSymbolLevel = "SYMBOL_TABLE"',
        'buildConfigField("String", "FIREBASE_APP_ID"',
        'buildConfigField("String", "FIREBASE_API_KEY"',
        'buildConfigField("String", "FIREBASE_PROJECT_ID"',
    ), "Android release configuration")
    require(versions, (
        'billing = "9.2.1"',
        'name = "billing", version.ref = "billing"',
        'firebase-bom = { group = "com.google.firebase"',
    ), "Google Play Billing/Firebase dependencies")
    require(app, (
        "initializeFirebaseIfConfigured()",
        "FirebaseApp.initializeApp(this, options)",
        "FirebaseAppCheckInstaller.install(app)",
    ), "Application Firebase bootstrap")
    require(app_check, (
        "PlayIntegrityAppCheckProviderFactory",
        "FirebaseAppCheck.getInstance(app).installAppCheckProviderFactory(factory)",
    ), "Release Firebase App Check")
    require(firebase_client, (
        "FirebaseAuth.getInstance(it)",
        "FirebaseFunctions.getInstance(it, BuildConfig.FIREBASE_FUNCTIONS_REGION)",
        "signInAnonymously()",
        "getHttpsCallable(name).call(data)",
        "val isConfigured: Boolean get() = auth != null && functions != null",
    ), "Firebase billing client")
    require(billing, PRODUCTS + PLANS + (
        "BillingClient.ProductType.SUBS",
        "BillingClient.ProductType.INAPP",
        "queryProductDetailsAsync",
        "launchBillingFlow",
        "queryPurchasesAsync",
        "backend.verifyPurchase",
        "backend.restorePurchases",
        "purchaseWatermarkFreeSubscription",
        "watermarkOffer",
        "isWatermarkFreeSubscriptionOffer",
        "watermark-free-export",
        "backend.verifyWatermarkRental",
    ), "Android Play Billing lifecycle")
    require(domain, ("isWatermarkFreeSubscription", '"watermark-free-export"'), "Backend subscription domain mapping")
    require(backend, tuple(f"export const {name} =" for name in BACKEND_EXPORTS) + (
        "isWatermarkFreeSubscription",
        "isSupportedWatermarkRentalOption",
        'optionId === "buy"',
        "configuredOption.buyOption",
    ), "Firebase callable/RTDN backend")
    model_payloads = re.findall(r'Payload\(\s*"([^"]+)"\s*,\s*"[^"]+"\s*,\s*"([0-9a-f]{64})"\s*,?\s*\)', model_installer)
    if len(model_payloads) != 17:
        raise RuntimeError(f"Expected 17 SHA-256-pinned Android model payloads; found {len(model_payloads)}.")
    if len({path for path, _ in model_payloads}) != len(model_payloads):
        raise RuntimeError("Bundled model installer contains duplicate asset paths.")
    require(firebase_config, (
        '"source": "backend/functions"',
        '"rules": "firestore.rules"',
        '"indexes": "firestore.indexes.json"',
    ), "Firebase project deployment configuration")
    require(backend_package, (
        '"node": "22"',
        '"test": "npm run build && node --test lib/*.test.js"',
    ), "Firebase backend test configuration")
    require(rules, (
        "match /purchases/{document=**} { allow read, write: if false; }",
        "match /entitlements/{grantId}",
        "allow create, update, delete: if false;",
    ), "Firestore purchase/entitlement write protection")
    require(app_gradle, ('dynamicFeatures += setOf(":siglip2runtime")',), "SigLIP2 dynamic feature inclusion")
    require(app, ("SplitCompat.install(this)",), "Dynamic feature SplitCompat bootstrap")
    require(feature_manifest, ("<dist:on-demand />", '<dist:fusing dist:include="false" />'), "SigLIP2 on-demand/no-fusing delivery")
    require(feature_gradle, ("implementation(libs.qualcomm.qnn.ep)", "implementation(libs.qualcomm.qnn.runtime)", "externalNativeBuild"), "SigLIP2 QNN runtime/native bridge")
    print("PASS: Firebase bootstrap/App Check, Firebase Auth/Functions client, Play Billing catalogue and purchase/restore flow, backend callable exports, Firebase project config, Firestore protections, and the on-demand SigLIP2 feature contract.")


def verify_aab(
    path: Path,
    firebase_app_id: str,
    firebase_api_key: str,
    firebase_project_id: str,
    mapping_file: Path,
    symbol_manifest: Path,
) -> None:
    if not path.is_file() or path.stat().st_size == 0:
        raise RuntimeError(f"Signed AAB does not exist or is empty: {path}")
    if not all((firebase_app_id, firebase_api_key, firebase_project_id)):
        raise RuntimeError("Firebase app ID, API key and project ID must be supplied for AAB verification.")

    if check_16kb_alignment(path) != 0:
        raise RuntimeError("AAB contains native libraries that violate Android 16 KB page-size requirements.")

    with zipfile.ZipFile(path) as archive:
        names = archive.namelist()
        feature_manifest_path = "siglip2runtime/manifest/AndroidManifest.xml"
        if feature_manifest_path not in names:
            raise RuntimeError("AAB is missing the on-demand siglip2runtime feature manifest.")
        required_feature_entries = (
            "siglip2runtime/dex/classes.dex",
            "siglip2runtime/lib/arm64-v8a/libsiglip2_tensor_bridge.so",
            "siglip2runtime/lib/arm64-v8a/libonnxruntime_providers_qnn.so",
            "siglip2runtime/lib/arm64-v8a/libdjl_tokenizer.so",
            "siglip2runtime/lib/arm64-v8a/libQnnSystem.so",
            "siglip2runtime/lib/arm64-v8a/libQnnHtpPrepare.so",
            "siglip2runtime/lib/arm64-v8a/libQnnDsp.so",
        )
        missing_feature_entries = [name for name in required_feature_entries if name not in names]
        if missing_feature_entries:
            raise RuntimeError("AAB is missing SigLIP2 on-demand feature entries: " + ", ".join(missing_feature_entries))

        native_path = "siglip2runtime/lib/arm64-v8a/libdjl_tokenizer.so"
        native_data = archive.read(native_path)
        native_manifest = json.loads(
            (ROOT / "Models/Vision/SigLIP2W8A16/djl-tokenizer-native-source.json").read_text(encoding="utf-8")
        )
        native_expected = native_manifest["native_libraries"]["arm64-v8a"]
        native_sha256 = hashlib.sha256(native_data).hexdigest()
        if len(native_data) != native_expected["bytes"] or native_sha256 != native_expected["sha256"]:
            raise RuntimeError("AAB DJL tokenizer native library does not match its pinned size/SHA-256")
        if _read_elf_machine(native_data) != native_expected["elf_machine"]:
            raise RuntimeError("AAB DJL tokenizer native library has the wrong ELF machine")
        native_segments = list(_read_elf_load_segments(native_data))
        native_alignments = [segment.align for segment in native_segments]
        if not native_segments or native_alignments != native_expected["load_alignments"]:
            raise RuntimeError("AAB DJL tokenizer native library LOAD alignments differ from the pinned manifest")
        if any(
            segment.align < REQUIRED_ALIGNMENT or
            (segment.vaddr - segment.offset) % segment.align != 0
            for segment in native_segments
        ):
            raise RuntimeError("AAB DJL tokenizer native library is not safely 16 KB LOAD-aligned")
        if any(
            name.startswith("base/lib/") and name.endswith("/libdjl_tokenizer.so")
            for name in names
        ):
            raise RuntimeError("Optional DJL tokenizer native library leaked into the base AAB module")
        qnn_htp_libraries = [
            name for name in names
            if name.startswith("siglip2runtime/lib/arm64-v8a/libQnnHtp")
        ]
        if not any(name.endswith("Skel.so") for name in qnn_htp_libraries):
            raise RuntimeError("AAB is missing Qualcomm QNN HTP DSP skeleton libraries from the on-demand feature.")
        if not any(name.endswith("Stub.so") for name in qnn_htp_libraries):
            raise RuntimeError("AAB is missing Qualcomm QNN HTP DSP stub libraries from the on-demand feature.")
        qnn_dsp_libraries = [
            name for name in names
            if name.startswith("siglip2runtime/lib/arm64-v8a/libQnnDsp")
        ]
        if not qnn_dsp_libraries:
            raise RuntimeError("AAB is missing Qualcomm QNN DSP libraries from the on-demand feature.")
        feature_library_names = {
            name.rsplit("/", 1)[-1] for name in required_feature_entries
            if "/lib/" in name
        }
        base_feature_leaks = [
            name for name in names
            if name.startswith("base/lib/")
            and (
                name.rsplit("/", 1)[-1] in feature_library_names
                or name.rsplit("/", 1)[-1].startswith("libQnnHtp")
                or name.rsplit("/", 1)[-1].startswith("libQnnDsp")
            )
        ]
        if base_feature_leaks:
            raise RuntimeError("SigLIP2 QNN native libraries leaked into the base module: " + ", ".join(base_feature_leaks))
        bundled_siglip2_payloads = [
            name for name in names
            if "SigLIP2W8A16" in name
            or "siglip2-onnx-w8a16" in name
            or name.startswith("base/assets/siglip2/")
            or "/siglip2/" in name.lower()
            or name.startswith("siglip2runtime/assets/") and name.endswith("/tokenizer.json")
        ]
        if bundled_siglip2_payloads:
            raise RuntimeError("Large SigLIP2 model/tokenizer assets must stay outside the AAB: " + ", ".join(bundled_siglip2_payloads))
        dex_names = [
            name for name in names
            if re.fullmatch(r"base/dex/classes(?:[0-9]+)?\.dex", name)
        ]
        if not dex_names:
            raise RuntimeError("AAB contains no base DEX files.")
        dex = b"".join(archive.read(name) for name in dex_names)

        required = PRODUCTS + PLANS + ANDROID_CALLABLES
        missing = [value for value in required if value.encode("utf-8") not in dex]
        if missing:
            raise RuntimeError("AAB DEX is missing billing identifiers/callables: " + ", ".join(missing))

        # These values are public Firebase Android client configuration, not
        # service-account credentials. Never print their contents in CI logs.
        firebase_values = {
            "Firebase application ID": firebase_app_id,
            "Firebase API key": firebase_api_key,
            "Firebase project ID": firebase_project_id,
        }
        missing_config = [
            label for label, value in firebase_values.items()
            if value.encode("utf-8") not in dex
        ]
        if missing_config:
            raise RuntimeError("Release AAB does not contain configured " + ", ".join(missing_config) + ".")

        # Android App Bundle base-module assets must contain the exact payloads
        # referenced by the app-private installer. Verify byte identity in the
        # distributable AAB, not only the source tree or Gradle staging directory.
        model_payloads = re.findall(
            r'Payload\(\s*"([^"]+)"\s*,\s*"[^"]+"\s*,\s*"([0-9a-f]{64})"\s*,?\s*\)',
            (ROOT / "app/src/main/java/com/directorx/editor/engine/BundledModelAssets.kt").read_text(encoding="utf-8"),
        )
        model_missing = []
        model_mismatches = []
        for asset_path, expected_sha256 in model_payloads:
            bundle_path = f"base/assets/{asset_path}"
            try:
                payload = archive.read(bundle_path)
            except KeyError:
                model_missing.append(bundle_path)
                continue
            actual_sha256 = __import__("hashlib").sha256(payload).hexdigest()
            if actual_sha256 != expected_sha256:
                model_mismatches.append(f"{bundle_path} (expected {expected_sha256}, got {actual_sha256})")
        if model_missing or model_mismatches:
            details = []
            if model_missing: details.append("missing: " + ", ".join(model_missing))
            if model_mismatches: details.append("checksum mismatch: " + "; ".join(model_mismatches))
            raise RuntimeError("AAB model payload verification failed: " + " | ".join(details))

        symbol_prefix = "BUNDLE-METADATA/com.android.tools.build.debugsymbols/"
        symbol_entries = [
            info for info in archive.infolist()
            if info.filename.startswith(symbol_prefix) and not info.is_dir()
        ]
        symbol_entries = [info for info in symbol_entries if info.file_size > 0]
        if not symbol_entries:
            raise RuntimeError(
                "AAB has no non-empty native debug-symbol payload under "
                "BUNDLE-METADATA/com.android.tools.build.debugsymbols/. "
                "Check release.ndk.debugSymbolLevel and native ABI packaging."
            )
        symbol_bytes = sum(info.file_size for info in symbol_entries)
        if symbol_bytes > 1_600_000_000:
            raise RuntimeError(f"Native debug-symbol payload exceeds Play's 1.6 GB limit: {symbol_bytes} bytes.")

        manifest_lines = [
            "Director X native debug-symbol verification",
            f"AAB: {path.name}",
            f"Symbol entry count: {len(symbol_entries)}",
            f"Uncompressed symbol bytes: {symbol_bytes}",
            "",
        ]
        manifest_lines.extend(
            f"{info.filename}\t{info.file_size} bytes" for info in symbol_entries
        )

    if not mapping_file.is_file() or mapping_file.stat().st_size == 0:
        raise RuntimeError(f"R8 mapping file is missing or empty: {mapping_file}")
    symbol_manifest.parent.mkdir(parents=True, exist_ok=True)
    symbol_manifest.write_text("\n".join(manifest_lines) + "\n", encoding="utf-8")
    print(f"PASS: signed AAB contains Firebase client configuration and all {len(required)} billing identifiers/callables.")
    print(f"PASS: signed AAB contains all {len(model_payloads)} base model payloads with pinned SHA-256 digests.")
    print("PASS: AAB contains the on-demand SigLIP2 feature and QNN/HTP native libraries, while keeping model weights/tokenizer out of the bundle and QNN libraries out of base.")
    print(f"PASS: AAB embeds {len(symbol_entries)} non-empty native debug-symbol entries ({symbol_bytes} uncompressed bytes).")
    print("PASS: non-empty R8 mapping.txt is available alongside the AAB.")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--aab", type=Path)
    parser.add_argument("--firebase-app-id", default="")
    parser.add_argument("--firebase-api-key", default="")
    parser.add_argument("--firebase-project-id", default="")
    parser.add_argument("--mapping-file", type=Path)
    parser.add_argument("--symbol-manifest", type=Path, default=Path("NATIVE-DEBUG-SYMBOLS-MANIFEST.txt"))
    args = parser.parse_args()
    try:
        verify_sources()
        if args.aab:
            if args.mapping_file is None:
                raise RuntimeError("--mapping-file is required when --aab is supplied.")
            verify_aab(
                args.aab,
                args.firebase_app_id,
                args.firebase_api_key,
                args.firebase_project_id,
                args.mapping_file,
                args.symbol_manifest,
            )
    except (OSError, RuntimeError, zipfile.BadZipFile) as error:
        print(f"FIREBASE / PLAY BILLING / AAB VERIFICATION FAILED: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
