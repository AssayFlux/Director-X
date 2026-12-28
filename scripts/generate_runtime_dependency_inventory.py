#!/usr/bin/env python3
"""Render the resolved Gradle runtime notices JSON as a complete Markdown inventory.

This is deliberately a generated release-classpath inventory, not a source-code,
native-library, submodule, model-weight, font, media or dataset rights audit.
"""
from __future__ import annotations

import argparse
import json
import os
from collections import Counter
from pathlib import Path


DEFAULT_INPUT = Path("app/build/reports/runtime-notices/runtime-notices.json")
DEFAULT_OUTPUT = Path("app/build/reports/runtime-notices/DEPENDENCY_INVENTORY.md")


def md(value: object) -> str:
    return str(value or "").replace("|", "\\|").replace("\r", " ").replace("\n", " ").strip()


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--input", type=Path, default=DEFAULT_INPUT)
    parser.add_argument("--output", type=Path, default=DEFAULT_OUTPUT)
    args = parser.parse_args()

    if not args.input.is_file():
        raise SystemExit(f"Runtime notices input does not exist: {args.input}")

    data = json.loads(args.input.read_text(encoding="utf-8"))
    notices = data.get("notices")
    if not isinstance(notices, list):
        raise SystemExit("Runtime notices JSON must contain a notices array")

    declared_count = int(data.get("runtimeComponentCount", -1))
    if declared_count != len(notices):
        raise SystemExit(
            f"Runtime component count mismatch: declared={declared_count}, notices={len(notices)}"
        )

    seen: set[str] = set()
    missing: list[str] = []
    for item in notices:
        artifact = str(item.get("artifact", "")).strip()
        if not artifact:
            missing.append("<missing artifact>")
            continue
        if artifact in seen:
            missing.append(f"{artifact} (duplicate)")
        seen.add(artifact)
        for field in ("version", "license", "licenseUrl"):
            if not str(item.get(field, "")).strip():
                missing.append(f"{artifact} (missing {field})")
    if missing:
        raise SystemExit("Incomplete runtime notices: " + "; ".join(missing[:30]))

    counts = Counter(str(item["license"]) for item in notices)
    source_sha = os.environ.get("GITHUB_SHA", "not-provided")
    release_config = md(data.get("releaseConfiguration", "unknown"))
    native_count = int(data.get("nativeComponentCount", 0))

    lines = [
        "# Resolved Android runtime dependency inventory",
        "",
        f"- **Release configuration:** `{release_config}`",
        f"- **Source commit:** `{source_sha}`",
        f"- **Resolved runtime components:** {len(notices)}",
        f"- **Native components represented by this report:** {native_count}",
        "- **Generation:** Gradle runtime-notice metadata; generated during Code Quality CI.",
        "",
        "This inventory enumerates resolved Android Gradle runtime components only. It is not a complete inventory of native/static libraries, vendored source, Git submodules, model weights, tokenizers, voices, fonts, icons, media, datasets or build tools. Those require separate artifact-level inventories and rights review. A listed license does not itself establish that every distribution obligation has been satisfied.",
        "",
        "## License summary",
        "",
        "| Declared license | Components |",
        "|---|---:|",
    ]
    for license_name, count in sorted(counts.items(), key=lambda pair: pair[0].casefold()):
        lines.append(f"| {md(license_name)} | {count} |")
    lines += [
        "",
        "## Complete component list",
        "",
        "| Artifact | Version | Declared license | License text | Project |",
        "|---|---|---|---|---|",
    ]

    for item in sorted(notices, key=lambda row: str(row.get("artifact", "")).casefold()):
        license_url = str(item.get("licenseUrl", "")).strip()
        project_url = str(item.get("projectUrl", "")).strip()
        license_link = f"[License]({license_url})" if license_url else "Not supplied"
        project_link = f"[Project]({project_url})" if project_url else "Not supplied"
        lines.append(
            f"| `{md(item.get('artifact'))}` | {md(item.get('version'))} | "
            f"{md(item.get('license'))} | {license_link} | {project_link} |"
        )

    lines += [
        "",
        "## Release reconciliation still required",
        "",
        "1. Compare this exact variant's inventory with the signed APK/AAB and its packaged native libraries.",
        "2. Reconcile vendored source, submodules, nested notices and static/dynamic native link inputs.",
        "3. Reconcile bundled/downloadable models and every non-code asset against pinned source, license and redistribution terms.",
        "4. Confirm full license texts, copyright notices, source offers and relinking obligations in the shipped application.",
        "5. Archive this generated report with the exact release commit and package hashes.",
        "",
    ]

    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text("\n".join(lines), encoding="utf-8")
    print(
        f"Wrote {args.output}: {len(notices)} unique runtime components; "
        f"{len(counts)} declared license labels; native report entries={native_count}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
