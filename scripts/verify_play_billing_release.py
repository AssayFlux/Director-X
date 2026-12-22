#!/usr/bin/env python3
"""Fail the signed Play AAB workflow if Android and Firebase billing contracts drift."""
from __future__ import annotations

import argparse
import re
import sys
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]

PLANS = ("plus-monthly", "plus-yearly", "pro-monthly", "pro-yearly")
PRODUCTS = ("directorx", "watermark_free_export")
ANDROID_CALLABLES = (
    "preparePlayPurchaseAccount",
    "verifyPlayPurchase",
    "restorePlayPurchases",
    "getMyEntitlements",
    "verifyWatermarkFreeRental",
    "prepareWatermarkRentalRepurchase",
)
BACKEND_EXPORTS = ANDROID_CALLABLES + ("playRtdn",)
FIREBASE_DEPLOY_CALLABLES = BACKEND_EXPORTS + (
    "createDeviceChallenge",
    "redeemSecretCode",
    "adminGenerateSecretCodes",
    "adminRevokeSecretCode",
    "deleteMyAccountData",
)


def require(text: str, needles: tuple[str, ...], label: str) -> None:
    missing = [needle for needle in needles if needle not in text]
    if missing:
        raise RuntimeError(f"{label} is missing required entries: {', '.join(missing)}")


def verify_sources() -> None:
    app_gradle = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
    versions = (ROOT / "gradle/libs.versions.toml").read_text(encoding="utf-8")
    billing = (ROOT / "app/src/main/java/com/directorx/editor/engine/billing/PlayBillingRepository.kt").read_text(encoding="utf-8")
    firebase_client = (ROOT / "app/src/main/java/com/directorx/editor/engine/billing/FirebasePaymentBackend.kt").read_text(encoding="utf-8")
    backend = (ROOT / "backend/functions/src/index.ts").read_text(encoding="utf-8")
    deploy = (ROOT / ".github/workflows/firebase-deploy.yml").read_text(encoding="utf-8")
    rules = (ROOT / "firestore.rules").read_text(encoding="utf-8")

    require(app_gradle, ('applicationId = "com.directorx.editor"', "implementation(libs.billing)"), "Android release configuration")
    require(versions, ('billing = "9.2.1"', 'name = "billing", version.ref = "billing"'), "Google Play Billing dependency")
    require(billing, PRODUCTS + PLANS + ("BillingClient.ProductType.SUBS", "BillingClient.ProductType.INAPP"), "Android billing catalogue")
    require(firebase_client, ANDROID_CALLABLES, "Android-to-Firebase callable contract")
    require(backend, tuple(f"export const {name} =" for name in BACKEND_EXPORTS), "Firebase backend exports")
    require(deploy, tuple(f"            {name}" for name in FIREBASE_DEPLOY_CALLABLES), "Firebase deployment workflow")
    require(deploy, ("PLAY_PACKAGE_NAME=com.directorx.editor", "PLAY_RTDN_TOPIC=directorx-play-rtdn"), "Firebase Play configuration")
    require(rules, ("match /purchases/{document=**} { allow read, write: if false; }",
                    "match /entitlements/{grantId}",
                    "allow create, update, delete: if false;"), "Firestore purchase/entitlement write protection")
    print("PASS: Play Billing dependency, all four subscription plans, 72-hour rental product, Android callables, backend exports, deployment list, and Firestore protections.")


def verify_aab(path: Path) -> None:
    if not path.is_file():
        raise RuntimeError(f"AAB does not exist: {path}")
    with zipfile.ZipFile(path) as archive:
        dex_names = [name for name in archive.namelist()
                     if re.fullmatch(r"base/dex/classes(?:[0-9]+)?\\.dex", name)]
        if not dex_names:
            raise RuntimeError("AAB contains no base DEX files.")
        dex = b"".join(archive.read(name) for name in dex_names)
    required = PRODUCTS + PLANS + ("preparePlayPurchaseAccount", "verifyPlayPurchase",
                                   "restorePlayPurchases", "getMyEntitlements",
                                   "verifyWatermarkFreeRental", "prepareWatermarkRentalRepurchase")
    missing = [value for value in required if value.encode("utf-8") not in dex]
    if missing:
        raise RuntimeError("Signed AAB DEX is missing billing identifiers/callables: " + ", ".join(missing))
    print(f"PASS: signed AAB contains all subscription/rental product identifiers and callable names ({len(dex_names)} DEX files).")


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--aab", type=Path)
    args = parser.parse_args()
    try:
        verify_sources()
        if args.aab:
            verify_aab(args.aab)
    except (OSError, RuntimeError, zipfile.BadZipFile) as error:
        print(f"PLAY BILLING RELEASE GATE FAILED: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
