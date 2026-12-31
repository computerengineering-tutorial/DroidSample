#!/usr/bin/env python3
"""Android Callback, Listener & System Service Hook Auditor for DroidSample.

Inspects the exact `super_class` and `implements` headers of every compiled
`.class` inside `DroidSample`'s `classes.jar` to find which Android OS
extension points (`*Service`, `*Callback`, `*Listener`, `*Provider`,
`*Receiver`) your app actually subclasses/implements vs which ones are still
unused.

Usage:
    python3 utils/callback_listener_auditor.py
    python3 utils/callback_listener_auditor.py --json utils/reports/hooks_audit.json --md utils/reports/hooks_audit.md
"""

from __future__ import annotations

import argparse
import json
import struct
import sys
import zipfile
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from api_db import ApiDatabase, is_ui_excluded

PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_JAR = (
    PROJECT_ROOT
    / "app-core/build/intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)

HOOK_SUFFIXES = ("Service", "Callback", "Listener", "Provider", "Receiver")


def _extract_super_and_ifaces(raw: bytes) -> Tuple[str, List[str]]:
    """Minimal JVM class header parser returning (super_internal, [iface_internal...])."""
    if len(raw) < 10 or struct.unpack_from(">I", raw, 0)[0] != 0xCAFEBABE:
        return "", []
    pos = 8
    cp_count = struct.unpack_from(">H", raw, pos)[0]
    pos += 2
    cp: List[Optional[Tuple]] = [None] * cp_count
    i = 1
    while i < cp_count:
        tag = raw[pos]
        pos += 1
        if tag == 1:
            ln = struct.unpack_from(">H", raw, pos)[0]
            pos += 2
            cp[i] = ("utf8", raw[pos : pos + ln].decode("utf-8", errors="replace"))
            pos += ln
        elif tag in (3, 4, 9, 10, 11, 12, 17, 18):
            pos += 4
        elif tag in (5, 6):
            pos += 8
            i += 1
        elif tag == 7:
            cp[i] = ("class", struct.unpack_from(">H", raw, pos)[0])
            pos += 2
        elif tag in (8, 16, 19, 20):
            pos += 2
        elif tag == 15:
            pos += 3
        i += 1

    def cls_name(idx: int) -> str:
        if 0 < idx < len(cp) and cp[idx] and cp[idx][0] == "class":
            u = cp[idx][1]
            if 0 < u < len(cp) and cp[u] and cp[u][0] == "utf8":
                return cp[u][1]
        return ""

    pos += 4  # access_flags, this_class
    super_idx = struct.unpack_from(">H", raw, pos)[0]
    pos += 2
    super_cls = cls_name(super_idx)
    iface_count = struct.unpack_from(">H", raw, pos)[0]
    pos += 2
    ifaces: List[str] = []
    for _ in range(iface_count):
        if_idx = struct.unpack_from(">H", raw, pos)[0]
        pos += 2
        n = cls_name(if_idx)
        if n:
            ifaces.append(n)
    return super_cls, ifaces


def run_audit(jar_path: Path, target_sdk: int = 34) -> Dict:
    db = ApiDatabase()
    implemented: Set[str] = set()
    with zipfile.ZipFile(jar_path, "r") as zf:
        for info in zf.infolist():
            if not info.filename.startswith("com/example/droidsample/") or not info.filename.endswith(".class"):
                continue
            sup, ifaces = _extract_super_and_ifaces(zf.read(info.filename))
            if sup.startswith("android/"):
                implemented.add(sup)
            for iface in ifaces:
                if iface.startswith("android/"):
                    implemented.add(iface)

    # Also expand parent Android classes/interfaces of anything implemented
    expanded = set(implemented)
    queue = list(implemented)
    while queue:
        cur = queue.pop(0)
        ci = db.classes.get(cur)
        if not ci:
            continue
        for parent in ([ci.extends] if ci.extends else []) + list(ci.implements):
            if parent.startswith("android/") and parent not in expanded:
                expanded.add(parent)
                queue.append(parent)

    by_category: Dict[str, Dict] = {
        s: {"used": [], "missing": []} for s in HOOK_SUFFIXES
    }
    for cname, ci in sorted(db.classes.items()):
        if not cname.startswith("android/") or is_ui_excluded(cname):
            continue
        if ci.deprecated is not None or ci.removed is not None:
            continue
        short = cname.rsplit("/", 1)[-1].rsplit("$", 1)[-1]
        matched_suffix = next((s for s in HOOK_SUFFIXES if short.endswith(s)), None)
        if not matched_suffix:
            continue
        entry = {"class": ci.fqn, "since": ci.since, "at_or_before_target_sdk": ci.since <= target_sdk}
        if cname in expanded:
            by_category[matched_suffix]["used"].append(entry)
        else:
            by_category[matched_suffix]["missing"].append(entry)

    summary_cats = {}
    tot_u = tot_a = 0
    for s in HOOK_SUFFIXES:
        u = len(by_category[s]["used"])
        m = len(by_category[s]["missing"])
        t = u + m
        tot_u += u
        tot_a += t
        summary_cats[s] = {"used": u, "total": t, "pct": round(100.0 * u / t, 2) if t else 0.0}

    return {
        "summary": {
            "target_sdk": target_sdk,
            "total_hooks": tot_a,
            "used_hooks": tot_u,
            "coverage_pct": round(100.0 * tot_u / tot_a, 2) if tot_a else 0.0,
            "categories": summary_cats,
        },
        "categories": by_category,
    }


def write_markdown(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample Callbacks, Listeners & System Services Hook Audit",
        "",
        f"- **targetSdk**: `{s['target_sdk']}`",
        f"- **Total OS Hooks Implemented/Extended**: `{s['used_hooks']} / {s['total_hooks']}` (**{s['coverage_pct']}%**)",
        "",
        "| Category | Used / Total | % |",
        "|----------|--------------|---|",
    ]
    for cat, stats in s["categories"].items():
        lines.append(f"| `*{cat}` | {stats['used']} / {stats['total']} | {stats['pct']}% |")

    for cat in HOOK_SUFFIXES:
        missing = report["categories"][cat]["missing"]
        lines.extend(["", f"## Missing `*{cat}` Hooks (Top 30 of {len(missing)})", ""])
        for item in missing[:30]:
            tag = "" if item["at_or_before_target_sdk"] else " *(API > targetSdk)*"
            lines.append(f"- `API {item['since']}` — `{item['class']}`{tag}")

    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Audit implemented Android callbacks/listeners/services.")
    parser.add_argument("--jar", type=Path, default=DEFAULT_JAR)
    parser.add_argument("--target-sdk", type=int, default=34)
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--md", type=Path, default=None)
    args = parser.parse_args()

    if not args.jar.is_file():
        sys.exit(f"ERROR: Compiled jar not found: {args.jar}")

    report = run_audit(args.jar, args.target_sdk)
    s = report["summary"]
    print("=== DroidSample Callback / Listener / Service Hook Audit ===")
    print(f"Total OS hooks used : {s['used_hooks']} / {s['total_hooks']} ({s['coverage_pct']}%)")
    for cat, stats in s["categories"].items():
        print(f"  *{cat:<10} : {stats['used']:3d} / {stats['total']:3d} ({stats['pct']}%)")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"Wrote JSON report: {args.json}")
    if args.md:
        write_markdown(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
