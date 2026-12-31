#!/usr/bin/env python3
"""Android Intent / Broadcast / Settings Action Coverage Auditor for DroidSample.

Because `ACTION_*` constants are compile-time `static final String` constants,
kotlinc/javac inlines them in bytecode. This script scans Kotlin source files
AND `AndroidManifest.xml` `<intent-filter><action .../></intent-filter>` entries
against all active non-UI `ACTION_*` constants in `api-versions.xml`.

Usage:
    python3 utils/intent_action_auditor.py
    python3 utils/intent_action_auditor.py --json utils/reports/intent_actions.json --md utils/reports/intent_actions.md
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Set

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from api_db import ApiDatabase, is_ui_excluded

PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_SRC_DIR = PROJECT_ROOT / "app-core/src/main/kotlin"
DEFAULT_MANIFESTS = [
    PROJECT_ROOT / "app/src/main/AndroidManifest.xml",
    PROJECT_ROOT / "app-core/src/main/AndroidManifest.xml",
]
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

_RE_ACTION_CONST = re.compile(r"\b(ACTION_[A-Z0-9_]+)\b")


def _scan_sources(src_dir: Path) -> Set[str]:
    found: Set[str] = set()
    if not src_dir.is_dir():
        return found
    for kt in src_dir.rglob("*.kt"):
        text = kt.read_text(encoding="utf-8", errors="replace")
        found.update(_RE_ACTION_CONST.findall(text))
    return found


def _scan_manifest_actions(manifests: List[Path]) -> Set[str]:
    actions: Set[str] = set()
    for mf in manifests:
        if not mf.is_file():
            continue
        root = ET.parse(mf).getroot()
        for el in root.iter("action"):
            name = el.attrib.get(f"{ANDROID_NS}name")
            if name:
                actions.add(name)
    return actions


def run_audit(src_dir: Path, manifests: List[Path], target_sdk: int = 34) -> Dict:
    db = ApiDatabase()
    code_consts = _scan_sources(src_dir)
    manifest_actions = _scan_manifest_actions(manifests)
    # Also match short suffix names from manifest action strings (e.g. ".BATTERY_CHANGED" -> "ACTION_BATTERY_CHANGED")
    manifest_suffixes = {
        f"ACTION_{a.rsplit('.', 1)[-1]}" for a in manifest_actions if "." in a
    }

    by_class: Dict[str, Dict] = {}
    total = 0
    used = 0
    le_target_total = 0
    le_target_used = 0

    for cname, ci in sorted(db.classes.items()):
        if not cname.startswith("android/") or is_ui_excluded(cname):
            continue
        if ci.deprecated is not None or ci.removed is not None:
            continue

        actions = [
            (fname, fi.since)
            for fname, fi in sorted(ci.fields.items())
            if fname.startswith("ACTION_") and fi.deprecated is None and fi.removed is None
        ]
        if not actions:
            continue

        hit: List[str] = []
        miss: List[Dict] = []
        for fname, since in actions:
            is_used = fname in code_consts or fname in manifest_suffixes
            total += 1
            if since <= target_sdk:
                le_target_total += 1
            if is_used:
                used += 1
                if since <= target_sdk:
                    le_target_used += 1
                hit.append(fname)
            else:
                miss.append({"action": fname, "since": since})

        by_class[ci.fqn] = {
            "class": ci.fqn,
            "total": len(actions),
            "used": len(hit),
            "missing_count": len(miss),
            "missing": miss,
        }

    ranked = sorted(by_class.values(), key=lambda x: (-x["total"], -x["missing_count"]))
    return {
        "summary": {
            "target_sdk": target_sdk,
            "manifest_intent_filter_actions": len(manifest_actions),
            "classes_with_actions": len(ranked),
            "total_actions": total,
            "used_actions": used,
            "coverage_pct": round(100.0 * used / total, 2) if total else 0.0,
            "target_sdk_actions_used": le_target_used,
            "target_sdk_actions_total": le_target_total,
            "target_sdk_coverage_pct": round(100.0 * le_target_used / le_target_total, 2) if le_target_total else 0.0,
        },
        "classes": ranked,
    }


def write_markdown(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample Intent / Broadcast / Settings Action Audit",
        "",
        f"- **targetSdk**: `{s['target_sdk']}`",
        f"- **Manifest `<intent-filter>` actions**: `{s['manifest_intent_filter_actions']}`",
        f"- **All non-UI `ACTION_*` constants**: `{s['used_actions']} / {s['total_actions']}` (**{s['coverage_pct']}%**)",
        f"- **`<= targetSdk ({s['target_sdk']})` actions**: `{s['target_sdk_actions_used']} / {s['target_sdk_actions_total']}` (**{s['target_sdk_coverage_pct']}%**)",
        "",
        "## Top Classes by `ACTION_*` Count",
        "",
        "| Class | Used / Total | Missing |",
        "|-------|--------------|---------|",
    ]
    for c in report["classes"][:30]:
        lines.append(f"| `{c['class']}` | {c['used']}/{c['total']} | {c['missing_count']} |")

    lines.extend(["", "## Missing Actions in Key Classes (Top 10)", ""])
    for c in report["classes"][:10]:
        if not c["missing"]:
            continue
        lines.append(f"### `{c['class']}` ({c['missing_count']} missing)")
        for m in c["missing"][:20]:
            lines.append(f"- `API {m['since']}` — `{m['action']}`")
        if len(c["missing"]) > 20:
            lines.append(f"- _...and {len(c['missing']) - 20} more in JSON report_")
        lines.append("")

    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Audit Android ACTION_* constants coverage.")
    parser.add_argument("--src", type=Path, default=DEFAULT_SRC_DIR)
    parser.add_argument("--target-sdk", type=int, default=34)
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--md", type=Path, default=None)
    args = parser.parse_args()

    report = run_audit(args.src, DEFAULT_MANIFESTS, args.target_sdk)
    s = report["summary"]
    print("=== DroidSample Intent / Action Audit ===")
    print(f"Manifest filter actions : {s['manifest_intent_filter_actions']}")
    print(f"All ACTION_* used       : {s['used_actions']} / {s['total_actions']} ({s['coverage_pct']}%)")
    print(f"<= targetSdk {s['target_sdk']} used     : {s['target_sdk_actions_used']} / {s['target_sdk_actions_total']} ({s['target_sdk_coverage_pct']}%)")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"Wrote JSON report: {args.json}")
    if args.md:
        write_markdown(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
