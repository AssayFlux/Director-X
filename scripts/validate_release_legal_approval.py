#!/usr/bin/env python3
"""Fail-closed legal/redistribution gate for production AAB packaging."""
from __future__ import annotations
import argparse, json, re, subprocess, sys
from datetime import date
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[1]
APPROVAL_PATH = Path("docs/RELEASE_LEGAL_APPROVAL.json")
REQUIRED_APPROVALS = (
    "rights_holder_authorized_project_terms",
    "project_license_placeholders_resolved",
    "upstream_software_and_sbom_reviewed",
    "ffmpeg_distribution_obligations_reviewed",
    "all_model_and_non_code_asset_rights_cleared",
    "in_app_notices_reconciled_to_release",
    "privacy_and_data_safety_verified",
    "security_review_completed",
)
PLACEHOLDER_PATTERNS = (
    r"\[CONFIRM ACTUAL COPYRIGHT HOLDER", r"\[LEGAL NAME", r"\[LEGAL NAME / COMPANY NAME\]", r"\[STATE / COUNTRY\]",
    r"\[CITY, STATE / COUNTRY\]", r"\[YOUR EMAIL\]", r"\[LIST THE FOLDERS AND FILES",
)
UNRESOLVED_RIGHTS_PATTERNS = (
    r"rights review required", r"review required",
    r"not cleared for public redistribution", r"not legally cleared",
)

class GateError(RuntimeError):
    pass

def read_text(root: Path, relative: str) -> str:
    path = root / relative
    if not path.is_file():
        raise GateError(f"required compliance record is missing: {relative}")
    return path.read_text(encoding="utf-8")

def validate(root: Path = ROOT, parent_sha: str | None = None) -> None:
    license_text = read_text(root, "Licences/DirectorX/LICENSE")
    if any(re.search(p, license_text, re.IGNORECASE) for p in PLACEHOLDER_PATTERNS):
        raise GateError("Director X project license still contains unresolved legal placeholders.")
    model_register = read_text(root, "docs/MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md")
    granite_review = read_text(root, "Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md")
    if any(re.search(p, model_register, re.IGNORECASE) or re.search(p, granite_review, re.IGNORECASE)
           for p in UNRESOLVED_RIGHTS_PATTERNS):
        raise GateError("one or more model/asset rights records remain unresolved.")
    approval_path = root / APPROVAL_PATH
    if not approval_path.is_file():
        raise GateError(f"missing explicit rights-holder approval record: {APPROVAL_PATH}")
    try:
        approval: dict[str, Any] = json.loads(approval_path.read_text(encoding="utf-8"))
    except (json.JSONDecodeError, OSError) as error:
        raise GateError(f"invalid approval JSON: {error}") from error
    if approval.get("schema_version") != 1 or approval.get("status") != "approved":
        raise GateError("release legal approval status is not approved.")
    approved_parent = approval.get("approved_source_parent_commit", "")
    if not re.fullmatch(r"[0-9a-f]{40}", approved_parent):
        raise GateError("approval must identify the reviewed 40-character source parent commit.")
    if parent_sha is None:
        try:
            result = subprocess.run(["git", "-C", str(root), "rev-parse", "HEAD^"],
                                    check=True, capture_output=True, text=True)
            parent_sha = result.stdout.strip()
        except (OSError, subprocess.CalledProcessError) as error:
            raise GateError("unable to determine the approved source parent commit.") from error
    if approved_parent != parent_sha:
        raise GateError(f"approval is not bound to this release source: expected parent {parent_sha}.")
    for field in ("approved_by", "legal_reviewer", "legal_review_reference"):
        if not isinstance(approval.get(field), str) or not approval[field].strip():
            raise GateError(f"approval record field {field!r} must be completed.")
    try:
        approval_date = date.fromisoformat(approval.get("approval_date", ""))
    except (TypeError, ValueError) as error:
        raise GateError("approval_date must be an ISO date (YYYY-MM-DD).") from error
    if approval_date > date.today():
        raise GateError("approval_date cannot be in the future.")
    channels = approval.get("approved_distribution_channels")
    if not isinstance(channels, list) or not channels or not all(
        isinstance(item, str) and item.strip() for item in channels
    ):
        raise GateError("approved_distribution_channels must list each approved release channel.")
    checks = approval.get("approvals")
    if not isinstance(checks, dict):
        raise GateError("approval record must contain the approvals object.")
    missing = [key for key in REQUIRED_APPROVALS if checks.get(key) is not True]
    if missing:
        raise GateError("required approval(s) are not affirmative: " + ", ".join(missing))

def run_self_tests() -> None:
    import tempfile
    with tempfile.TemporaryDirectory() as temporary:
        root = Path(temporary)
        (root / "Licences/DirectorX").mkdir(parents=True)
        (root / "Licences/Models/GraniteTTM").mkdir(parents=True)
        (root / "docs").mkdir()
        (root / "Licences/DirectorX/LICENSE").write_text("Approved terms; no placeholders.", encoding="utf-8")
        (root / "docs/MODEL_ASSET_RIGHTS_REGISTER_ALPHA.md").write_text(
            "All distributed model and asset rights reviewed.", encoding="utf-8")
        (root / "Licences/Models/GraniteTTM/MODEL-LICENSE-REVIEW.md").write_text(
            "Status: approved.", encoding="utf-8")
        approval = {
            "schema_version": 1, "status": "approved", "approved_source_parent_commit": "a" * 40,
            "approved_by": "Rights holder", "legal_reviewer": "Qualified counsel",
            "legal_review_reference": "LEGAL-REVIEW-001", "approval_date": "2026-12-28",
            "approved_distribution_channels": ["Google Play"],
            "approvals": {key: True for key in REQUIRED_APPROVALS},
        }
        approval_file = root / APPROVAL_PATH
        approval_file.write_text(json.dumps(approval), encoding="utf-8")
        validate(root, parent_sha="a" * 40)
        (root / "Licences/DirectorX/LICENSE").write_text(
            "[CONFIRM ACTUAL COPYRIGHT HOLDER AND LEGAL ENTITY]", encoding="utf-8")
        try:
            validate(root, parent_sha="a" * 40)
        except GateError as error:
            if "unresolved legal placeholders" not in str(error): raise
        else:
            raise GateError("self-test expected unresolved licensor placeholder to fail")
        (root / "Licences/DirectorX/LICENSE").write_text(
            "Approved terms; no placeholders.", encoding="utf-8")
        approval["approved_source_parent_commit"] = "b" * 40
        approval_file.write_text(json.dumps(approval), encoding="utf-8")
        try:
            validate(root, parent_sha="a" * 40)
        except GateError as error:
            if "not bound" not in str(error): raise
        else:
            raise GateError("self-test expected mismatched source commit to fail")
        approval["approved_source_parent_commit"] = "a" * 40
        approval["approvals"]["all_model_and_non_code_asset_rights_cleared"] = False
        approval_file.write_text(json.dumps(approval), encoding="utf-8")
        try:
            validate(root, parent_sha="a" * 40)
        except GateError as error:
            if "all_model_and_non_code_asset_rights_cleared" not in str(error): raise
        else:
            raise GateError("self-test expected incomplete asset approval to fail")

def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--self-test", action="store_true")
    args = parser.parse_args()
    try:
        if args.self_test:
            run_self_tests()
            print("release legal approval gate self-tests passed.")
        else:
            validate()
            print("Release legal and redistribution approvals verified.")
    except GateError as error:
        print(f"release legal approval gate blocked: {error}", file=sys.stderr)
        return 1
    return 0

if __name__ == "__main__":
    raise SystemExit(main())
