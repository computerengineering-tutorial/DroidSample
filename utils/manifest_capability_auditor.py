#!/usr/bin/env python3
"""Manifest Capability & System Service Coverage Auditor for DroidSample.

Compares `AndroidManifest.xml` declarations and compiled bytecode calls against:
1. All active `android.Manifest$permission` constants in api-versions.xml
2. All active `android.content.pm.PackageManager.FEATURE_*` constants
3. All active `android.content.Context.*_SERVICE` constants
4. Manifest component breakdown (`service`, `foregroundServiceType`, `receiver`, `provider`, `activity`)

Usage:
    python3 utils/manifest_capability_auditor.py
    python3 utils/manifest_capability_auditor.py --json utils/reports/manifest_audit.json --md utils/reports/manifest_audit.md
"""

from __future__ import annotations

import argparse
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Dict, List, Set

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from api_db import ApiDatabase

PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_JAR = (
    PROJECT_ROOT
    / "app-core/build/intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)
DEFAULT_SRC_DIR = PROJECT_ROOT / "app-core/src/main/kotlin"
DEFAULT_MANIFESTS = [
    PROJECT_ROOT / "app/src/main/AndroidManifest.xml",
    PROJECT_ROOT / "app-core/src/main/AndroidManifest.xml",
]
ANDROID_NS = "{http://schemas.android.com/apk/res/android}"

_RE_SERVICE_CONST = re.compile(r"\b([A-Z][A-Z0-9_]*_SERVICE)\b")
_RE_FEATURE_CONST = re.compile(r"\b(FEATURE_[A-Z0-9_]+)\b")


def _parse_manifests(manifests: List[Path]) -> Dict:
    permissions: Set[str] = set()
    features: Set[str] = set()
    services: List[Dict] = []
    receivers: Set[str] = set()
    providers: Set[str] = set()
    activities: Set[str] = set()
    fgs_types: Set[str] = set()

    for mf in manifests:
        if not mf.is_file():
            continue
        root = ET.parse(mf).getroot()
        for tag in ("uses-permission", "uses-permission-sdk-23"):
            for el in root.findall(tag):
                name = el.attrib.get(f"{ANDROID_NS}name")
                if name:
                    permissions.add(name)
        for el in root.findall("uses-feature"):
            name = el.attrib.get(f"{ANDROID_NS}name")
            if name:
                features.add(name)
        app_el = root.find("application")
        if app_el is None:
            continue
        for el in app_el.findall("service"):
            name = el.attrib.get(f"{ANDROID_NS}name", "")
            fgs = el.attrib.get(f"{ANDROID_NS}foregroundServiceType", "")
            services.append({"name": name, "foregroundServiceType": fgs})
            for t in fgs.split("|"):
                if t.strip():
                    fgs_types.add(t.strip())
        for el in app_el.findall("receiver"):
            name = el.attrib.get(f"{ANDROID_NS}name")
            if name:
                receivers.add(name)
        for el in app_el.findall("provider"):
            name = el.attrib.get(f"{ANDROID_NS}name")
            if name:
                providers.add(name)
        for el in app_el.findall("activity"):
            name = el.attrib.get(f"{ANDROID_NS}name")
            if name:
                activities.add(name)

    return {
        "permissions": permissions,
        "features": features,
        "services": services,
        "fgs_types": sorted(fgs_types),
        "receivers": sorted(receivers),
        "providers": sorted(providers),
        "activities": sorted(activities),
    }


def run_audit(jar_path: Path, manifests: List[Path], src_dir: Path = DEFAULT_SRC_DIR) -> Dict:
    db = ApiDatabase()
    mf = _parse_manifests(manifests)

    # Note: Context.*_SERVICE and PackageManager.FEATURE_* are compile-time `static final String`
    # constants, so kotlinc/javac inlines them as string literals in bytecode (no getstatic).
    # We scan Kotlin sources directly for accurate usage counts.
    used_services: Set[str] = set()
    used_features_in_code: Set[str] = set()
    if src_dir.is_dir():
        for kt in src_dir.rglob("*.kt"):
            text = kt.read_text(encoding="utf-8", errors="replace")
            used_services.update(_RE_SERVICE_CONST.findall(text))
            used_features_in_code.update(_RE_FEATURE_CONST.findall(text))

    # All active Context.*_SERVICE constants
    ctx_cls = db.classes.get("android/content/Context")
    all_services: List[Dict] = []
    if ctx_cls:
        for fname, fi in sorted(ctx_cls.fields.items()):
            if fname.endswith("_SERVICE") and fi.deprecated is None and fi.removed is None:
                all_services.append(
                    {"constant": fname, "since": fi.since, "used": fname in used_services}
                )

    # All active PackageManager.FEATURE_* constants
    pm_cls = db.classes.get("android/content/pm/PackageManager")
    all_features: List[Dict] = []
    if pm_cls:
        for fname, fi in sorted(pm_cls.fields.items()):
            if fname.startswith("FEATURE_") and fi.deprecated is None and fi.removed is None:
                all_features.append(
                    {
                        "constant": fname,
                        "since": fi.since,
                        "used_in_code": fname in used_features_in_code,
                    }
                )

    # All active Manifest$permission constants
    perm_cls = db.classes.get("android/Manifest$permission")
    all_perms_count = 0
    declared_short_names = {p.rsplit(".", 1)[-1] for p in mf["permissions"] if p.startswith("android.permission.")}
    matched_perms = 0
    missing_perms: List[Dict] = []
    if perm_cls:
        for fname, fi in sorted(perm_cls.fields.items()):
            if fi.deprecated is not None or fi.removed is not None:
                continue
            all_perms_count += 1
            if fname in declared_short_names:
                matched_perms += 1
            else:
                missing_perms.append({"permission": f"android.permission.{fname}", "since": fi.since})

    svc_used_count = sum(1 for s in all_services if s["used"])
    feat_used_count = sum(1 for f in all_features if f["used_in_code"])

    return {
        "summary": {
            "manifest_permissions_declared": len(mf["permissions"]),
            "sdk_active_permissions_matched": f"{matched_perms}/{all_perms_count}",
            "manifest_features_declared": len(mf["features"]),
            "manifest_services": len(mf["services"]),
            "manifest_receivers": len(mf["receivers"]),
            "manifest_providers": len(mf["providers"]),
            "manifest_activities": len(mf["activities"]),
            "foreground_service_types": mf["fgs_types"],
            "system_services_used": svc_used_count,
            "system_services_total": len(all_services),
            "system_services_pct": round(100.0 * svc_used_count / len(all_services), 2) if all_services else 0.0,
            "pm_features_referenced": feat_used_count,
            "pm_features_total": len(all_features),
            "pm_features_pct": round(100.0 * feat_used_count / len(all_features), 2) if all_features else 0.0,
        },
        "missing_system_services": [s for s in all_services if not s["used"]],
        "used_system_services": [s for s in all_services if s["used"]],
        "missing_pm_features_sample": [f for f in all_features if not f["used_in_code"]][:100],
        "missing_sdk_permissions_count": len(missing_perms),
        "services": mf["services"],
    }


def write_markdown(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample Manifest Capability & System Services Audit",
        "",
        f"- **Declared `<uses-permission>`**: `{s['manifest_permissions_declared']}` (SDK match: `{s['sdk_active_permissions_matched']}`)",
        f"- **Declared `<uses-feature>`**: `{s['manifest_features_declared']}`",
        f"- **Components**: `{s['manifest_services']}` services, `{s['manifest_receivers']}` receivers, `{s['manifest_providers']}` providers, `{s['manifest_activities']}` activities",
        f"- **Foreground service types**: `{', '.join(s['foreground_service_types']) or 'none'}`",
        f"- **`Context.*_SERVICE` coverage**: `{s['system_services_used']} / {s['system_services_total']}` (**{s['system_services_pct']}%**)",
        f"- **`PackageManager.FEATURE_*` checked in code**: `{s['pm_features_referenced']} / {s['pm_features_total']}` (**{s['pm_features_pct']}%**)",
        "",
        "## Missing `Context.*_SERVICE` Constants (Unused System Services)",
        "",
        "| Constant | Since API |",
        "|----------|-----------|",
    ]
    for svc in report["missing_system_services"]:
        lines.append(f"| `{svc['constant']}` | API {svc['since']} |")

    lines.extend(["", "## Sample Missing `PackageManager.FEATURE_*` Constants", ""])
    for f in report["missing_pm_features_sample"][:50]:
        lines.append(f"- `{f['constant']}` (API {f['since']})")

    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Audit AndroidManifest capabilities and system services.")
    parser.add_argument("--jar", type=Path, default=DEFAULT_JAR)
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--md", type=Path, default=None)
    args = parser.parse_args()

    if not args.jar.is_file():
        sys.exit(f"ERROR: Compiled jar not found: {args.jar}")

    report = run_audit(args.jar, DEFAULT_MANIFESTS)
    s = report["summary"]
    print("=== DroidSample Manifest & System Services Audit ===")
    print(f"Manifest permissions      : {s['manifest_permissions_declared']} (SDK match: {s['sdk_active_permissions_matched']})")
    print(f"Context.*_SERVICE used    : {s['system_services_used']} / {s['system_services_total']} ({s['system_services_pct']}%)")
    print(f"PM FEATURE_* checked      : {s['pm_features_referenced']} / {s['pm_features_total']} ({s['pm_features_pct']}%)")
    print(f"Services / Receivers      : {s['manifest_services']} / {s['manifest_receivers']}")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"Wrote JSON report: {args.json}")
    if args.md:
        write_markdown(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
