#!/usr/bin/env python3
"""Deprecated & Removed Android API Auditor for DroidSample.

Scans compiled `classes.jar` against `api-versions.xml` to report every Android
class, method, and field used by DroidSample that is marked `deprecated` or
`removed` (with the exact API level where it was deprecated/removed).

Respects `targetSdk` (default: 34) and tags whether the deprecation happened
at or before `targetSdk` vs in newer SDKs (35/36).

Usage:
    python3 utils/deprecated_removed_auditor.py
    python3 utils/deprecated_removed_auditor.py --target-sdk 34 --json utils/reports/deprecated_audit.json --md utils/reports/deprecated_audit.md
"""

from __future__ import annotations

import argparse
import json
import sys
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Set, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from api_db import ApiDatabase, format_method_signature
from jvm_bytecode import iter_calls_from_jar

PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_JAR = (
    PROJECT_ROOT
    / "app-core/build/intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)


def run_audit(jar_path: Path, target_sdk: int = 34) -> Dict:
    db = ApiDatabase()
    deprecated_calls: List[Dict] = []
    removed_calls: List[Dict] = []
    hoisted_skipped = 0
    seen_dep: Set[Tuple[str, str, str]] = set()
    seen_rem: Set[Tuple[str, str, str]] = set()

    for call in iter_calls_from_jar(jar_path, package_prefix="com/example/droidsample/"):
        if not call.owner.startswith("android/"):
            continue
        if call.name in ("<clinit>", "toString", "hashCode", "equals", "getClass"):
            continue

        ci = db.classes.get(call.owner)
        if not ci:
            continue

        owner_fqn = call.owner.replace("/", ".").replace("$", ".")
        if call.kind == "method":
            res = db.lookup_method_since(call.owner, call.name, call.descriptor)
            if not res:
                continue
            _req, _resolved_owner, info = res
            member_key = f"{call.name}{call.descriptor}"
            member_display = format_method_signature(member_key)
        else:
            res = db.lookup_field_since(call.owner, call.name)
            if not res:
                continue
            _req, _resolved_owner, info = res
            member_key = call.name
            member_display = call.name

        resolved_ci = db.classes.get(_resolved_owner, ci)
        dep_api = info.deprecated if info.deprecated is not None else resolved_ci.deprecated
        rem_api = info.removed if info.removed is not None else resolved_ci.removed

        if rem_api is not None:
            # Skip false positives where the member was hoisted to a superclass/interface
            # (e.g. Bundle.getString -> BaseBundle.getString in API 21).
            if db.find_active_member_on_super(_resolved_owner, call.kind, member_key) is not None:
                hoisted_skipped += 1
                continue
            dk = (owner_fqn, member_display, call.source_file)
            if dk not in seen_rem:
                seen_rem.add(dk)
                removed_calls.append(
                    {
                        "owner": owner_fqn,
                        "member": member_display,
                        "kind": call.kind,
                        "removed_api": rem_api,
                        "source_file": call.source_file,
                        "line": call.line,
                    }
                )
        elif dep_api is not None:
            dk = (owner_fqn, member_display, call.source_file)
            if dk not in seen_dep:
                seen_dep.add(dk)
                deprecated_calls.append(
                    {
                        "owner": owner_fqn,
                        "member": member_display,
                        "kind": call.kind,
                        "deprecated_api": dep_api,
                        "at_or_before_target_sdk": dep_api <= target_sdk,
                        "source_file": call.source_file,
                        "line": call.line,
                    }
                )

    deprecated_calls.sort(key=lambda x: (x["deprecated_api"], x["owner"], x["member"]))
    removed_calls.sort(key=lambda x: (x["removed_api"], x["owner"], x["member"]))

    by_api: Dict[int, int] = defaultdict(int)
    for item in deprecated_calls:
        by_api[item["deprecated_api"]] += 1

    return {
        "summary": {
            "target_sdk": target_sdk,
            "removed_calls": len(removed_calls),
            "hoisted_to_super_skipped": hoisted_skipped,
            "deprecated_calls": len(deprecated_calls),
            "deprecated_le_target_sdk": sum(1 for x in deprecated_calls if x["at_or_before_target_sdk"]),
            "deprecated_gt_target_sdk": sum(1 for x in deprecated_calls if not x["at_or_before_target_sdk"]),
            "by_deprecated_api": {str(k): v for k, v in sorted(by_api.items())},
        },
        "removed_calls": removed_calls,
        "deprecated_calls": deprecated_calls,
    }


def write_markdown(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample Deprecated & Removed API Audit",
        "",
        f"- **targetSdk**: `{s['target_sdk']}`",
        f"- **Removed API calls**: `{s['removed_calls']}`",
        f"- **Deprecated API calls**: `{s['deprecated_calls']}`",
        f"  - Deprecated at/before API `{s['target_sdk']}`: `{s['deprecated_le_target_sdk']}`",
        f"  - Deprecated after API `{s['target_sdk']}` (35/36): `{s['deprecated_gt_target_sdk']}`",
        "",
    ]

    if report["removed_calls"]:
        lines.extend(["## Removed APIs Used (Critical)", ""])
        for item in report["removed_calls"]:
            loc = f"{item['source_file']}:{item['line']}" if item["line"] else item["source_file"]
            lines.append(
                f"- **Removed API {item['removed_api']}** — `{item['owner']}.{item['member']}` ({loc})"
            )
        lines.append("")

    lines.extend(["## Deprecated APIs Used (Top 100)", ""])
    for item in report["deprecated_calls"][:100]:
        loc = f"{item['source_file']}:{item['line']}" if item["line"] else item["source_file"]
        tag = f"<=targetSdk" if item["at_or_before_target_sdk"] else ">targetSdk"
        lines.append(
            f"- `dep API {item['deprecated_api']}` ({tag}) — `{item['owner']}.{item['member']}` ({loc})"
        )
    if len(report["deprecated_calls"]) > 100:
        lines.append(f"- _...and {len(report['deprecated_calls']) - 100} more in JSON report_")

    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Audit deprecated and removed Android APIs.")
    parser.add_argument("--jar", type=Path, default=DEFAULT_JAR)
    parser.add_argument("--target-sdk", type=int, default=34)
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--md", type=Path, default=None)
    args = parser.parse_args()

    if not args.jar.is_file():
        sys.exit(f"ERROR: Compiled jar not found: {args.jar}")

    report = run_audit(args.jar, args.target_sdk)
    s = report["summary"]
    print("=== DroidSample Deprecated & Removed API Audit ===")
    print(f"targetSdk                : {s['target_sdk']}")
    print(f"Removed API calls        : {s['removed_calls']} (hoisted-to-super skipped: {s['hoisted_to_super_skipped']})")
    print(f"Deprecated API calls     : {s['deprecated_calls']} (<=targetSdk: {s['deprecated_le_target_sdk']}, >targetSdk: {s['deprecated_gt_target_sdk']})")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"Wrote JSON report: {args.json}")
    if args.md:
        write_markdown(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
