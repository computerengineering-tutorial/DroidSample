#!/usr/bin/env python3
"""Prioritized Gap & Fix Action Planner for DroidSample (targetSdk 34 aware).

Combines all audit JSON reports in `utils/reports/` into a single prioritized
execution roadmap (`ACTION_PLAN.md`):
- Priority 1: Top files with `NewApi` ERROR / UNDER_GUARD mismatches
- Priority 2: Almost-complete classes (50%+ methods covered — quickest wins to 100%)
- Priority 3: Top Return-Object function gaps (<= targetSdk 34 vs 35/36)
- Priority 4: Missing `Context.*_SERVICE` system services (<= targetSdk 34)
- Priority 5: Deprecated APIs used (<= targetSdk 34)
- Priority 6: Missing `ACTION_*` constants & OS hooks (`*Service`, `*Callback`)

Usage:
    python3 utils/api_target_gap_planner.py
"""

from __future__ import annotations

import json
from collections import Counter
from pathlib import Path
from typing import Dict, List

SCRIPT_DIR = Path(__file__).resolve().parent
REPORTS_DIR = SCRIPT_DIR / "reports"


def _load(name: str) -> Dict:
    p = REPORTS_DIR / name
    return json.loads(p.read_text()) if p.is_file() else {}


def build_plan(target_sdk: int = 34) -> Path:
    mismatch = _load("api_mismatch.json")
    gap = _load("api_gap.json")
    manifest = _load("manifest_audit.json")
    deprecated = _load("deprecated_audit.json")
    perm = _load("permission_audit.json")
    hooks = _load("hooks_audit.json")
    actions = _load("intent_actions.json")

    lines: List[str] = [
        f"# DroidSample Prioritized Action Plan (`targetSdk {target_sdk}`)",
        "",
        "Generated from all `utils/reports/*.json` audit outputs so you can tackle",
        "the highest-impact fixes and API gaps first.",
        "",
    ]

    # Priority 1: API Mismatch hotspots
    issues = mismatch.get("issues", [])
    local_issues = [i for i in issues if i.get("severity") in ("ERROR", "UNDER_GUARD")]
    file_counts = Counter(i["file"] for i in local_issues)
    lines.extend(["## Priority 1 — Fix Top API Mismatch Files (`minSdk 24`)", ""])
    lines.append(f"Total local warnings: **{len(local_issues)}** (`ERROR` + `UNDER_GUARD`)")
    lines.append("")
    lines.append("| File | Warnings | Priority |")
    lines.append("|------|----------|----------|")
    for f, cnt in file_counts.most_common(15):
        lines.append(f"| `{f}` | {cnt} | High |")

    # Priority 2: Almost-complete classes (Quick Wins to 100%)
    quick_wins = []
    for cg in gap.get("used_class_gaps", []):
        tot = cg["total_methods"]
        used = cg["used_methods"]
        if tot >= 5 and used / tot >= 0.50:
            pct = 100.0 * used / tot
            # Filter missing methods <= targetSdk
            miss_le = [m for m in cg["missing_methods"] if m["since"] <= target_sdk]
            if miss_le:
                quick_wins.append((pct, cg["class"], used, tot, len(miss_le), len(cg["missing_methods"])))
    quick_wins.sort(key=lambda x: (-x[0], x[4]))
    lines.extend(["", f"## Priority 2 — Quick Wins: Almost-Complete Classes (50%+, `<= API {target_sdk}`)", ""])
    lines.append("| Class | Coverage | Missing (`<= API 34`) | Total Missing |")
    lines.append("|-------|----------|----------------------|---------------|")
    for pct, cname, used, tot, m34, mtot in quick_wins[:25]:
        lines.append(f"| `{cname}` | {used}/{tot} ({pct:.1f}%) | {m34} | {mtot} |")

    # Priority 3: Top Return-Object gaps split by <= targetSdk 34 vs 35/36
    lines.extend(["", f"## Priority 3 — Top Return-Object Gaps (`<= API {target_sdk}` vs `35/36`)", ""])
    lines.append("| Return Type | Used / Total | Missing `<= 34` | Missing `35/36` |")
    lines.append("|-------------|--------------|-----------------|-----------------|")
    for rg in gap.get("return_object_gaps", [])[:20]:
        m34 = sum(1 for m in rg["missing_methods"] if m["since"] <= target_sdk)
        m35 = len(rg["missing_methods"]) - m34
        lines.append(
            f"| `{rg['return_type']}` | {rg['used_methods']}/{rg['total_methods']} | {m34} | {m35} |"
        )

    # Priority 4: Missing Context.*_SERVICE <= targetSdk 34
    miss_svc_34 = [
        s for s in manifest.get("missing_system_services", []) if s["since"] <= target_sdk
    ]
    lines.extend(["", f"## Priority 4 — Unused System Services (`<= API {target_sdk}`: {len(miss_svc_34)})", ""])
    for svc in miss_svc_34[:30]:
        lines.append(f"- `API {svc['since']}` — `{svc['constant']}`")

    # Priority 5: Missing Manifest permissions used by code
    miss_perms = perm.get("missing_permissions_list", [])
    lines.extend(["", f"## Priority 5 — Missing Manifest Permissions ({len(miss_perms)})", ""])
    for p in miss_perms[:30]:
        lines.append(f"- `{p}`")

    # Priority 6: Deprecated APIs <= targetSdk 34
    ds = deprecated.get("summary", {})
    lines.extend([
        "",
        f"## Priority 6 — Deprecated APIs (`<= API {target_sdk}`: {ds.get('deprecated_le_target_sdk', 0)})",
        "",
        f"See full list in [deprecated_audit.md](deprecated_audit.md). "
        f"Total deprecated calls: **{ds.get('deprecated_calls', 0)}**, "
        f"removed calls: **{ds.get('removed_calls', 0)}**.",
    ])

    # Priority 7: Untouched packages summary
    untouched = [p for p in gap.get("packages", []) if p["used_classes"] == 0]
    untouched.sort(key=lambda p: -p["total_classes"])
    lines.extend(["", f"## Priority 7 — Completely Untouched Non-UI Packages ({len(untouched)})", ""])
    for p in untouched[:15]:
        lines.append(f"- `{p['package']}` ({p['total_classes']} classes, {p['total_methods']} methods)")

    out = REPORTS_DIR / "ACTION_PLAN.md"
    out.write_text("\n".join(lines) + "\n", encoding="utf-8")
    return out


def main() -> None:
    out = build_plan(target_sdk=34)
    print(f"Wrote prioritized action plan: {out}")


if __name__ == "__main__":
    main()
