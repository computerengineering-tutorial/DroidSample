#!/usr/bin/env python3
"""Android SDK annotations.zip Permission & Threading Auditor for DroidSample.

Reads official Android SDK `data/annotations.zip` (same metadata Android Studio uses)
and cross-references every compiled call in `classes.jar` against declared
`<uses-permission>` entries in AndroidManifest.xml files.

Reports:
1. Called APIs requiring permissions MISSING from AndroidManifest.xml
2. Called APIs whose required permissions ARE declared (for runtime flow check)
3. Called APIs annotated @WorkerThread / @MainThread / @UiThread

Usage:
    python3 utils/permission_annotation_auditor.py
    python3 utils/permission_annotation_auditor.py --json utils/reports/permission_audit.json --md utils/reports/permission_audit.md
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
import zipfile
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from api_db import find_default_api_versions_xml, format_method_signature
from jvm_bytecode import iter_calls_from_jar

PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_JAR = (
    PROJECT_ROOT
    / "app-core/build/intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)
DEFAULT_MANIFESTS = [
    PROJECT_ROOT / "app/src/main/AndroidManifest.xml",
    PROJECT_ROOT / "app-core/src/main/AndroidManifest.xml",
]
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

_RE_ITEM = re.compile(r"^([a-zA-Z0-9_.$]+)\s+(?:[^\s(]+\s+)?([a-zA-Z0-9_<>]+)\(([^)]*)\)(?:\s+\d+)?$")
_RE_QUOTED = re.compile(r'"([^"]+)"')


def find_annotations_zip() -> Path:
    api_xml = find_default_api_versions_xml()
    ann = api_xml.parent / "annotations.zip"
    if not ann.is_file():
        raise FileNotFoundError(f"annotations.zip not found next to {api_xml}")
    return ann


def parse_manifest_permissions(manifests: List[Path]) -> Set[str]:
    perms: Set[str] = set()
    for mf in manifests:
        if not mf.is_file():
            continue
        root = ET.parse(mf).getroot()
        for tag in ("uses-permission", "uses-permission-sdk-23"):
            for el in root.findall(tag):
                name = el.attrib.get(f"{ANDROID_NS}name")
                if name:
                    perms.add(name)
    return perms


def load_annotations(zip_path: Path) -> Tuple[Dict[Tuple[str, str], Dict], Dict[Tuple[str, str], Set[str]]]:
    """Load @RequiresPermission and thread annotations keyed by (fqn_class, method_name)."""
    perm_map: Dict[Tuple[str, str], Dict] = {}
    thread_map: Dict[Tuple[str, str], Set[str]] = defaultdict(set)

    with zipfile.ZipFile(zip_path, "r") as zf:
        for info in zf.infolist():
            if not info.filename.endswith("annotations.xml"):
                continue
            try:
                root = ET.fromstring(zf.read(info.filename))
            except ET.ParseError:
                continue
            for item in root.findall("item"):
                raw_name = item.attrib.get("name", "")
                m = _RE_ITEM.match(raw_name.strip())
                if not m:
                    continue
                cls_fqn, method_name, _params = m.group(1), m.group(2), m.group(3)
                # Skip parameter-level items (they end with trailing parameter index)
                if raw_name.strip()[-1].isdigit() and ") " in raw_name:
                    continue
                key = (cls_fqn, method_name)
                for ann in item.findall("annotation"):
                    aname = ann.attrib.get("name", "")
                    if "RequiresPermission" in aname:
                        single: List[str] = []
                        any_of: List[str] = []
                        all_of: List[str] = []
                        for val in ann.findall("val"):
                            vn = val.attrib.get("name", "")
                            vv = val.attrib.get("val", "")
                            found = [
                                s for s in _RE_QUOTED.findall(vv) if s.startswith("android.permission.")
                            ]
                            if vn == "value":
                                single.extend(found)
                            elif vn == "anyOf":
                                any_of.extend(found)
                            elif vn == "allOf":
                                all_of.extend(found)
                        if single or any_of or all_of:
                            perm_map[key] = {
                                "single": sorted(set(single)),
                                "anyOf": sorted(set(any_of)),
                                "allOf": sorted(set(all_of)),
                            }
                    elif aname in (
                        "androidx.annotation.WorkerThread",
                        "androidx.annotation.MainThread",
                        "androidx.annotation.UiThread",
                        "androidx.annotation.BinderThread",
                    ):
                        thread_map[key].add(aname.rsplit(".", 1)[-1])
    return perm_map, thread_map


def run_audit(jar_path: Path, manifests: List[Path], ann_zip: Optional[Path] = None) -> Dict:
    zip_path = ann_zip or find_annotations_zip()
    declared = parse_manifest_permissions(manifests)
    perm_map, thread_map = load_annotations(zip_path)

    missing_issues: List[Dict] = []
    declared_hits: List[Dict] = []
    worker_thread_calls: List[Dict] = []
    seen_missing: Set[Tuple[str, str]] = set()
    seen_declared: Set[Tuple[str, str]] = set()
    seen_worker: Set[Tuple[str, str]] = set()

    for call in iter_calls_from_jar(jar_path, package_prefix="com/example/droidsample/"):
        if not call.owner.startswith("android/") or call.kind != "method":
            continue
        cls_fqn = call.owner.replace("/", ".").replace("$", ".")
        key = (cls_fqn, call.name)

        if key in perm_map:
            req = perm_map[key]
            missing: List[str] = []
            # Check single / allOf (every permission required)
            for p in req["single"] + req["allOf"]:
                if p not in declared:
                    missing.append(p)
            # Check anyOf (at least one required)
            if req["anyOf"] and not any(p in declared for p in req["anyOf"]):
                missing.append(" | ".join(req["anyOf"]))

            sig = format_method_signature(f"{call.name}{call.descriptor}")
            if missing:
                dk = (cls_fqn, call.name)
                if dk not in seen_missing:
                    seen_missing.add(dk)
                    missing_issues.append(
                        {
                            "class": cls_fqn,
                            "method": sig,
                            "source_file": call.source_file,
                            "line": call.line,
                            "missing_permissions": sorted(set(missing)),
                        }
                    )
            else:
                dk = (cls_fqn, call.name)
                if dk not in seen_declared:
                    seen_declared.add(dk)
                    declared_hits.append(
                        {
                            "class": cls_fqn,
                            "method": sig,
                            "source_file": call.source_file,
                            "line": call.line,
                            "required": req,
                        }
                    )

        if key in thread_map and "WorkerThread" in thread_map[key]:
            dk = (cls_fqn, call.name)
            if dk not in seen_worker:
                seen_worker.add(dk)
                worker_thread_calls.append(
                    {
                        "class": cls_fqn,
                        "method": format_method_signature(f"{call.name}{call.descriptor}"),
                        "source_file": call.source_file,
                        "line": call.line,
                    }
                )

    missing_issues.sort(key=lambda x: (x["class"], x["method"]))
    declared_hits.sort(key=lambda x: (x["class"], x["method"]))
    worker_thread_calls.sort(key=lambda x: (x["class"], x["method"]))

    all_missing_perms = sorted(
        {p for item in missing_issues for p in item["missing_permissions"] if " | " not in p}
    )

    return {
        "summary": {
            "annotations_zip": str(zip_path),
            "declared_manifest_permissions": len(declared),
            "methods_with_missing_permission": len(missing_issues),
            "methods_with_declared_permission": len(declared_hits),
            "unique_missing_permissions": len(all_missing_perms),
            "worker_thread_methods_called": len(worker_thread_calls),
        },
        "missing_permissions_list": all_missing_perms,
        "missing_permission_calls": missing_issues,
        "declared_permission_calls": declared_hits,
        "worker_thread_calls": worker_thread_calls,
    }


def write_markdown(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample Permission & Annotation Audit Report",
        "",
        f"- **Annotations DB**: `{s['annotations_zip']}`",
        f"- **Declared `<uses-permission>` entries**: `{s['declared_manifest_permissions']}`",
        f"- **Called APIs missing permission in Manifest**: `{s['methods_with_missing_permission']}`",
        f"- **Unique missing permission names**: `{s['unique_missing_permissions']}`",
        f"- **Called APIs with declared permissions**: `{s['methods_with_declared_permission']}`",
        f"- **`@WorkerThread` APIs called**: `{s['worker_thread_methods_called']}`",
        "",
        "## Unique Missing Permissions",
        "",
    ]
    for p in report["missing_permissions_list"]:
        lines.append(f"- `{p}`")

    lines.extend(["", "## Called APIs Missing Manifest Permissions", ""])
    for item in report["missing_permission_calls"][:80]:
        perms = ", ".join(f"`{p}`" for p in item["missing_permissions"])
        loc = f"{item['source_file']}:{item['line']}" if item["line"] else item["source_file"]
        lines.append(f"- `{item['class']}.{item['method']}` ({loc}) → needs {perms}")
    if len(report["missing_permission_calls"]) > 80:
        lines.append(f"- _...and {len(report['missing_permission_calls']) - 80} more in JSON report_")

    if report["worker_thread_calls"]:
        lines.extend(["", "## `@WorkerThread` APIs Called (Verify Off-Main-Thread)", ""])
        for item in report["worker_thread_calls"][:50]:
            loc = f"{item['source_file']}:{item['line']}" if item["line"] else item["source_file"]
            lines.append(f"- `{item['class']}.{item['method']}` ({loc})")

    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Audit @RequiresPermission & threading annotations.")
    parser.add_argument("--jar", type=Path, default=DEFAULT_JAR)
    parser.add_argument("--annotations", type=Path, default=None)
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--md", type=Path, default=None)
    args = parser.parse_args()

    if not args.jar.is_file():
        sys.exit(f"ERROR: Compiled jar not found: {args.jar}")

    report = run_audit(args.jar, DEFAULT_MANIFESTS, args.annotations)
    s = report["summary"]
    print("=== DroidSample Permission & Annotation Audit ===")
    print(f"Declared permissions      : {s['declared_manifest_permissions']}")
    print(f"Missing permission calls  : {s['methods_with_missing_permission']}")
    print(f"Unique missing perms      : {s['unique_missing_permissions']}")
    print(f"Declared permission calls : {s['methods_with_declared_permission']}")
    print(f"@WorkerThread calls       : {s['worker_thread_methods_called']}")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"Wrote JSON report: {args.json}")
    if args.md:
        write_markdown(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
