#!/usr/bin/env python3
"""Run all DroidSample audit tools and generate unified SCORECARD.md + ACTION_PLAN.md.

Respects project configuration:
- minSdk    : 24
- targetSdk : 34
- compileSdk: 36
"""

from __future__ import annotations

import json
import subprocess
import sys
from datetime import datetime
from pathlib import Path

SCRIPT_DIR = Path(__file__).resolve().parent
REPORTS_DIR = SCRIPT_DIR / "reports"
MIN_SDK = "24"
TARGET_SDK = "34"


def _run(cmd: list[str]) -> None:
    print(f"\n>>> Running: {' '.join(cmd)}")
    subprocess.run(cmd, check=True)


def main() -> None:
    REPORTS_DIR.mkdir(parents=True, exist_ok=True)
    py = sys.executable

    _run([
        py, str(SCRIPT_DIR / "api_mismatch_checker.py"),
        "--min-sdk", MIN_SDK, "--limit", "10",
        "--json", str(REPORTS_DIR / "api_mismatch.json"),
        "--md", str(REPORTS_DIR / "api_mismatch.md"),
    ])
    _run([
        py, str(SCRIPT_DIR / "api_gap_analyzer.py"),
        "--json", str(REPORTS_DIR / "api_gap.json"),
        "--md", str(REPORTS_DIR / "api_gap.md"),
    ])
    _run([
        py, str(SCRIPT_DIR / "permission_annotation_auditor.py"),
        "--json", str(REPORTS_DIR / "permission_audit.json"),
        "--md", str(REPORTS_DIR / "permission_audit.md"),
    ])
    _run([
        py, str(SCRIPT_DIR / "manifest_capability_auditor.py"),
        "--json", str(REPORTS_DIR / "manifest_audit.json"),
        "--md", str(REPORTS_DIR / "manifest_audit.md"),
    ])
    _run([
        py, str(SCRIPT_DIR / "ndk_gap_analyzer.py"),
        "--json", str(REPORTS_DIR / "ndk_gap.json"),
        "--md", str(REPORTS_DIR / "ndk_gap.md"),
    ])
    _run([
        py, str(SCRIPT_DIR / "deprecated_removed_auditor.py"),
        "--target-sdk", TARGET_SDK,
        "--json", str(REPORTS_DIR / "deprecated_audit.json"),
        "--md", str(REPORTS_DIR / "deprecated_audit.md"),
    ])
    _run([
        py, str(SCRIPT_DIR / "intent_action_auditor.py"),
        "--target-sdk", TARGET_SDK,
        "--json", str(REPORTS_DIR / "intent_actions.json"),
        "--md", str(REPORTS_DIR / "intent_actions.md"),
    ])
    _run([
        py, str(SCRIPT_DIR / "callback_listener_auditor.py"),
        "--target-sdk", TARGET_SDK,
        "--json", str(REPORTS_DIR / "hooks_audit.json"),
        "--md", str(REPORTS_DIR / "hooks_audit.md"),
    ])
    _run([py, str(SCRIPT_DIR / "api_target_gap_planner.py")])

    mismatch = json.loads((REPORTS_DIR / "api_mismatch.json").read_text())
    gap = json.loads((REPORTS_DIR / "api_gap.json").read_text())
    perm = json.loads((REPORTS_DIR / "permission_audit.json").read_text())
    mf = json.loads((REPORTS_DIR / "manifest_audit.json").read_text())
    ndk = json.loads((REPORTS_DIR / "ndk_gap.json").read_text())
    dep = json.loads((REPORTS_DIR / "deprecated_audit.json").read_text())
    act = json.loads((REPORTS_DIR / "intent_actions.json").read_text())
    hooks = json.loads((REPORTS_DIR / "hooks_audit.json").read_text())

    ms = mismatch["stats"]
    gs = gap["summary"]
    ps = perm["summary"]
    mfs = mf["summary"]
    ns = ndk["summary"]
    ds = dep["summary"]
    acts = act["summary"]
    hs = hooks["summary"]

    scorecard = [
        "# DroidSample Unified Capability Scorecard",
        "",
        f"_Generated: {datetime.now().strftime('%Y-%m-%d %H:%M:%S')} | `minSdk {MIN_SDK}` | `targetSdk {TARGET_SDK}` | `compileSdk 36`_",
        "",
        "| Audit Dimension | Metric | Score / Status | Report |",
        "|-----------------|--------|----------------|--------|",
        f"| **API Version Safety (`NewApi`)** | `ERROR` / `UNDER_GUARD` / `INLINED` | `{ms.get('issue_error', 0)}` / `{ms.get('issue_under_guard', 0)}` / `{ms.get('issue_inlined', 0)}` | [api_mismatch.md](api_mismatch.md) |",
        f"| **Packages Touched (Non-UI)** | Used / Total | `{gs['touched_packages']} / {gs['total_packages']}` | [api_gap.md](api_gap.md) |",
        f"| **Classes Coverage (Non-UI)** | Used / Total | `{gs['used_classes']} / {gs['total_classes']}` (**{gs['class_coverage_pct']}%**) | [api_gap.md](api_gap.md) |",
        f"| **Methods Coverage (Non-UI)** | Used / Total | `{gs['used_methods']} / {gs['total_methods']}` (**{gs['method_coverage_pct']}%**) | [api_gap.md](api_gap.md) |",
        f"| **Fields/Constants Coverage** | Used / Total | `{gs['used_fields']} / {gs['total_fields']}` (**{gs['field_coverage_pct']}%**) | [api_gap.md](api_gap.md) |",
        f"| **Return-Object Gaps** | Types with missing methods | `{len(gap['return_object_gaps'])}` | [api_gap.md](api_gap.md) |",
        f"| **Deprecated / Removed APIs** | `dep (<=34)` / `removed` | `{ds['deprecated_calls']} ({ds['deprecated_le_target_sdk']})` / `{ds['removed_calls']}` | [deprecated_audit.md](deprecated_audit.md) |",
        f"| **Permission Audit** | Calls missing Manifest perm | `{ps['methods_with_missing_permission']}` (`{ps['unique_missing_permissions']}` perms) | [permission_audit.md](permission_audit.md) |",
        f"| **Threading Audit** | `@WorkerThread` calls | `{ps['worker_thread_methods_called']}` | [permission_audit.md](permission_audit.md) |",
        f"| **System Services** | `Context.*_SERVICE` | `{mfs['system_services_used']} / {mfs['system_services_total']}` (**{mfs['system_services_pct']}%**) | [manifest_audit.md](manifest_audit.md) |",
        f"| **Feature Flags Checked** | `PackageManager.FEATURE_*` | `{mfs['pm_features_referenced']} / {mfs['pm_features_total']}` (**{mfs['pm_features_pct']}%**) | [manifest_audit.md](manifest_audit.md) |",
        f"| **Intent / Action Constants** | `ACTION_*` (`<= targetSdk 34`) | `{acts['target_sdk_actions_used']} / {acts['target_sdk_actions_total']}` (**{acts['target_sdk_coverage_pct']}%**) | [intent_actions.md](intent_actions.md) |",
        f"| **OS Hooks Implemented** | `*Service/*Callback/*Listener/...` | `{hs['used_hooks']} / {hs['total_hooks']}` (**{hs['coverage_pct']}%**) | [hooks_audit.md](hooks_audit.md) |",
        f"| **NDK / Native C++** | Major subsystems | `{ns['ndk_subsystems_used']} / {ns['ndk_subsystems_total']}` (**{ns['ndk_coverage_pct']}%**) | [ndk_gap.md](ndk_gap.md) |",
        "",
        "## Next Step",
        "Open [ACTION_PLAN.md](ACTION_PLAN.md) for the prioritized fix & gap roadmap tailored to `targetSdk 34`.",
        "",
    ]

    sc_path = REPORTS_DIR / "SCORECARD.md"
    sc_path.write_text("\n".join(scorecard), encoding="utf-8")
    print(f"\n=== Unified Scorecard written to {sc_path} ===")
    print("\n".join(scorecard))


if __name__ == "__main__":
    main()
