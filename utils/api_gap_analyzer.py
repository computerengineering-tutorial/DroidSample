#!/usr/bin/env python3
"""Complete Android API Gap & Return-Object Analyzer for DroidSample.

Compares EVERY non-UI Android SDK package, class, method, and field from
api-versions.xml against the EXACT compiler-resolved bytecode calls inside
DroidSample's compiled classes.jar.

Produces ditto-to-ditto reports showing:
1. Package-level coverage (used vs missing classes/methods/fields, exact %)
2. Missing classes inside used packages (with `since` API level)
3. Missing methods & fields inside used classes (exact decoded signatures + `since` API)
4. Return-Object Gap Report: for EVERY Android object type T returned by a method
   your app calls, lists ALL unused methods/fields on T!

Usage:
    python3 utils/api_gap_analyzer.py
    python3 utils/api_gap_analyzer.py --include-ui
    python3 utils/api_gap_analyzer.py --package android.telephony
    python3 utils/api_gap_analyzer.py --json utils/reports/api_gap.json --md utils/reports/api_gap.md
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from collections import defaultdict
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from api_db import (
    ApiDatabase,
    ClassInfo,
    format_method_signature,
    is_ui_excluded,
    parse_return_type,
)
from jvm_bytecode import iter_calls_from_jar, iter_class_hierarchies_and_methods

PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_JAR = (
    PROJECT_ROOT
    / "app-core/build/intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)
DEFAULT_SOURCE_DIR = PROJECT_ROOT / "app-core/src/main/kotlin"

_CONST_IDENT_RE = re.compile(r"\b([A-Z][A-Z0-9_]{2,})\b")
_CLASS_TOKEN_RE = re.compile(r"\b([A-Z][A-Za-z0-9_]*)\b")
_BLOCK_COMMENT_RE = re.compile(r"/\*.*?\*/", re.DOTALL)
_LINE_COMMENT_RE = re.compile(r"(?<!:)//.*$", re.MULTILINE)


def _is_active_member(deprecated: Optional[int], removed: Optional[int], include_deprecated: bool) -> bool:
    if removed is not None:
        return False
    if not include_deprecated and deprecated is not None:
        return False
    return True


def _is_interesting_method(mkey: str) -> bool:
    if mkey.startswith("<clinit>"):
        return False
    if mkey in ("toString()Ljava/lang/String;", "hashCode()I", "equals(Ljava/lang/Object;)Z"):
        return False
    return True


def _scan_source_constants(
    source_dir: Path, used_classes: Set[str], db: ApiDatabase
) -> Dict[str, Set[str]]:
    """Scan Kotlin source files for inlined static final constants on used Android classes."""
    found: Dict[str, Set[str]] = defaultdict(set)
    if not source_dir.is_dir():
        return found

    # Map short/outer class tokens -> candidate used Android classes in db
    token_to_classes: Dict[str, List[str]] = defaultdict(list)
    for cname in used_classes:
        if not cname.startswith("android/"):
            continue
        ci = db.classes.get(cname)
        if not ci or not ci.fields:
            continue
        leaf = cname.rsplit("/", 1)[-1]
        short = leaf.rsplit("$", 1)[-1]
        outer = leaf.split("$", 1)[0]
        token_to_classes[short].append(cname)
        if outer != short:
            token_to_classes[outer].append(cname)

    if not token_to_classes:
        return found

    for kt_file in source_dir.rglob("*.kt"):
        try:
            raw = kt_file.read_text(encoding="utf-8", errors="ignore")
        except OSError:
            continue
        clean = _LINE_COMMENT_RE.sub("", _BLOCK_COMMENT_RE.sub("", raw))
        idents = set(_CONST_IDENT_RE.findall(clean))
        if not idents:
            continue
        class_tokens = set(_CLASS_TOKEN_RE.findall(clean))
        candidate_classes: Set[str] = set()
        for tok in class_tokens:
            if tok in token_to_classes:
                candidate_classes.update(token_to_classes[tok])
        for cname in candidate_classes:
            ci = db.classes.get(cname)
            if not ci:
                continue
            hits = idents & ci.fields.keys()
            if hits:
                found[cname].update(hits)

    return found


def analyze_gaps(
    jar_path: Path,
    api_xml: Optional[Path] = None,
    include_ui: bool = False,
    include_deprecated: bool = False,
    only_package: Optional[str] = None,
    max_api: int = 36,
    include_source_constants: bool = True,
    source_dir: Path = DEFAULT_SOURCE_DIR,
) -> Dict:
    db = ApiDatabase(api_xml)

    # Track exact calls made by DroidSample
    used_classes: Set[str] = set()
    invoked_methods: Dict[str, Set[str]] = defaultdict(set)    # class -> {"name(desc)ret"}
    overridden_methods: Dict[str, Set[str]] = defaultdict(set) # class -> {"name(desc)ret"}
    used_methods: Dict[str, Set[str]] = defaultdict(set)       # union of invoked & overridden
    bytecode_fields: Dict[str, Set[str]] = defaultdict(set)    # class -> {"FIELD"}
    used_fields: Dict[str, Set[str]] = defaultdict(set)        # class -> {"FIELD"}
    return_type_sources: Dict[str, Set[str]] = defaultdict(set)  # ret_class -> {"Owner.method"}

    # 0. Pre-load local class hierarchies so inherited SDK calls via `this` / subclasses resolve accurately
    local_parents: Dict[str, List[str]] = {}
    local_methods: Dict[str, List[str]] = {}
    for this_cls, super_cls, interfaces, declared_methods in iter_class_hierarchies_and_methods(
        jar_path, package_prefix="com/example/droidsample/"
    ):
        parents: List[str] = []
        if super_cls:
            parents.append(super_cls)
        parents.extend(interfaces)
        local_parents[this_cls] = parents
        local_methods[this_cls] = declared_methods

    def _resolve_android_owner(owner: str) -> Optional[str]:
        if owner.startswith("android/"):
            return owner
        cur = owner
        seen: Set[str] = set()
        while cur in local_parents and cur not in seen:
            seen.add(cur)
            next_parents = local_parents[cur]
            if not next_parents:
                break
            sup = next_parents[0]
            if sup.startswith("android/"):
                return sup
            cur = sup
        return None

    # 1. Bytecode invocations and field accesses
    for call in iter_calls_from_jar(jar_path, package_prefix="com/example/droidsample/"):
        android_owner = _resolve_android_owner(call.owner)
        if not android_owner:
            continue
        used_classes.add(android_owner)
        if call.kind == "method":
            res = db.lookup_method_since(android_owner, call.name, call.descriptor)
            target_owner = res[1] if res else android_owner
            mkey = f"{call.name}{call.descriptor}"
            used_classes.add(target_owner)
            invoked_methods[android_owner].add(mkey)
            invoked_methods[target_owner].add(mkey)
            used_methods[android_owner].add(mkey)
            used_methods[target_owner].add(mkey)

            # Track returned Android object type for Return-Object Gap Analysis
            ret_type = parse_return_type(call.descriptor)
            if ret_type and ret_type.startswith("android/"):
                if ret_type in db.classes:
                    src = f"{android_owner.rsplit('/', 1)[-1]}.{call.name}()"
                    return_type_sources[ret_type].add(src)
        else:
            res = db.lookup_field_since(android_owner, call.name)
            target_owner = res[1] if res else android_owner
            used_classes.add(target_owner)
            bytecode_fields[android_owner].add(call.name)
            bytecode_fields[target_owner].add(call.name)
            used_fields[android_owner].add(call.name)
            used_fields[target_owner].add(call.name)

    # 2. Class hierarchies (extends / implements) and overridden/implemented methods

    for this_cls, declared_methods in local_methods.items():
        parents = local_parents.get(this_cls, [])
        if not parents:
            continue
        # Walk up both local app hierarchy and Android SDK api-versions.xml hierarchy
        visited: Set[str] = set()
        queue: List[str] = list(parents)
        android_ancestors: List[str] = []
        while queue:
            cur = queue.pop(0)
            if cur in visited:
                continue
            visited.add(cur)
            if cur.startswith("android/"):
                used_classes.add(cur)
                if cur in db.classes:
                    android_ancestors.append(cur)
            if cur in local_parents:
                queue.extend(local_parents[cur])
            ci = db.classes.get(cur)
            if ci:
                if ci.extends:
                    queue.append(ci.extends)
                queue.extend(ci.implements)

        if not android_ancestors:
            continue

        for mkey in declared_methods:
            if mkey.startswith("<init>"):
                continue
            for anc in android_ancestors:
                anc_ci = db.classes.get(anc)
                if anc_ci and mkey in anc_ci.methods:
                    overridden_methods[anc].add(mkey)
                    used_methods[anc].add(mkey)

    # 3. Compile-time inlined static final constants from Kotlin sources
    source_const_fields: Dict[str, Set[str]] = (
        _scan_source_constants(source_dir, used_classes, db)
        if include_source_constants
        else {}
    )
    for cname, fnames in source_const_fields.items():
        used_fields[cname].update(fnames)

    # Group SDK classes by package
    pkg_stats: Dict[str, Dict] = {}
    used_class_gaps: List[Dict] = []
    return_object_gaps: List[Dict] = []
    total_invoked_methods = 0
    total_overridden_methods = 0
    total_source_constants_used = 0

    pkg_filter_prefix = only_package.replace(".", "/") + "/" if only_package else None

    for cname, ci in sorted(db.classes.items()):
        if not cname.startswith("android/"):
            continue
        if ci.since > max_api:
            continue
        if not _is_active_member(ci.deprecated, ci.removed, include_deprecated):
            continue
        if not include_ui and is_ui_excluded(cname):
            continue
        if pkg_filter_prefix and not cname.startswith(pkg_filter_prefix):
            continue

        pkg = ci.package
        if pkg not in pkg_stats:
            pkg_stats[pkg] = {
                "package": pkg,
                "total_classes": 0,
                "used_classes": 0,
                "missing_classes": [],
                "total_methods": 0,
                "used_methods": 0,
                "total_fields": 0,
                "used_fields": 0,
            }
        ps = pkg_stats[pkg]
        ps["total_classes"] += 1

        active_methods = [
            (k, m)
            for k, m in ci.methods.items()
            if _is_interesting_method(k)
            and m.since <= max_api
            and _is_active_member(m.deprecated, m.removed, include_deprecated)
        ]
        active_fields = [
            (k, f)
            for k, f in ci.fields.items()
            if f.since <= max_api
            and _is_active_member(f.deprecated, f.removed, include_deprecated)
        ]

        ps["total_methods"] += len(active_methods)
        ps["total_fields"] += len(active_fields)

        if cname in used_classes:
            ps["used_classes"] += 1
            um = used_methods.get(cname, set())
            im = invoked_methods.get(cname, set())
            om = overridden_methods.get(cname, set())
            uf = used_fields.get(cname, set())
            bcf = bytecode_fields.get(cname, set())
            scf = source_const_fields.get(cname, set())

            hit_m = [k for k, _ in active_methods if k in um]
            total_invoked_methods += sum(1 for k, _ in active_methods if k in im)
            total_overridden_methods += sum(1 for k, _ in active_methods if k in om)
            miss_m = [
                {
                    "signature": format_method_signature(k),
                    "jvm": k,
                    "since": m.since,
                    "returns": parse_return_type(k),
                }
                for k, m in sorted(active_methods, key=lambda kv: (kv[1].since, kv[0]))
                if k not in um
            ]
            hit_f = [k for k, _ in active_fields if k in uf]
            total_source_constants_used += sum(
                1 for k, _ in active_fields if k in scf and k not in bcf
            )
            miss_f = [
                {"name": k, "since": f.since}
                for k, f in sorted(active_fields, key=lambda kv: (kv[1].since, kv[0]))
                if k not in uf
            ]

            ps["used_methods"] += len(hit_m)
            ps["used_fields"] += len(hit_f)

            if miss_m or miss_f:
                used_class_gaps.append(
                    {
                        "class": ci.fqn,
                        "package": pkg,
                        "since": ci.since,
                        "used_methods": len(hit_m),
                        "total_methods": len(active_methods),
                        "missing_methods_count": len(miss_m),
                        "missing_fields_count": len(miss_f),
                        "missing_methods": miss_m,
                        "missing_fields": miss_f,
                    }
                )
        else:
            ps["missing_classes"].append(
                {
                    "class": ci.fqn,
                    "since": ci.since,
                    "methods_count": len(active_methods),
                    "fields_count": len(active_fields),
                }
            )

    # Return-Object Gap Report (every Android object returned by a method DroidSample calls)
    for ret_name, sources in sorted(return_type_sources.items()):
        if not include_ui and is_ui_excluded(ret_name):
            continue
        if pkg_filter_prefix and not ret_name.startswith(pkg_filter_prefix):
            continue
        ci = db.classes.get(ret_name)
        if not ci or ci.since > max_api:
            continue
        if not _is_active_member(ci.deprecated, ci.removed, include_deprecated):
            continue

        active_methods = [
            (k, m)
            for k, m in ci.methods.items()
            if not k.startswith("<init>")
            and _is_interesting_method(k)
            and m.since <= max_api
            and _is_active_member(m.deprecated, m.removed, include_deprecated)
        ]
        if not active_methods:
            continue
        um = used_methods.get(ret_name, set())
        miss_m = [
            {"signature": format_method_signature(k), "since": m.since}
            for k, m in sorted(active_methods, key=lambda kv: (kv[1].since, kv[0]))
            if k not in um
        ]
        if miss_m:
            hit_count = len(active_methods) - len(miss_m)
            return_object_gaps.append(
                {
                    "return_type": ci.fqn,
                    "since": ci.since,
                    "returned_by": sorted(sources)[:10],
                    "used_methods": hit_count,
                    "total_methods": len(active_methods),
                    "missing_methods_count": len(miss_m),
                    "missing_methods": miss_m,
                }
            )

    return_object_gaps.sort(key=lambda x: -x["missing_methods_count"])
    used_class_gaps.sort(key=lambda x: -x["missing_methods_count"])

    total_c = sum(p["total_classes"] for p in pkg_stats.values())
    used_c = sum(p["used_classes"] for p in pkg_stats.values())
    total_m = sum(p["total_methods"] for p in pkg_stats.values())
    used_m = sum(p["used_methods"] for p in pkg_stats.values())
    total_f = sum(p["total_fields"] for p in pkg_stats.values())
    used_f = sum(p["used_fields"] for p in pkg_stats.values())

    return {
        "summary": {
            "sdk_xml": str(db.xml_path),
            "include_ui": include_ui,
            "include_deprecated": include_deprecated,
            "max_api": max_api,
            "total_packages": len(pkg_stats),
            "touched_packages": sum(1 for p in pkg_stats.values() if p["used_classes"] > 0),
            "total_classes": total_c,
            "used_classes": used_c,
            "class_coverage_pct": round(100.0 * used_c / total_c, 2) if total_c else 0.0,
            "total_methods": total_m,
            "used_methods": used_m,
            "invoked_methods_count": total_invoked_methods,
            "overridden_methods_count": total_overridden_methods,
            "method_coverage_pct": round(100.0 * used_m / total_m, 2) if total_m else 0.0,
            "total_fields": total_f,
            "used_fields": used_f,
            "source_constants_used": total_source_constants_used,
            "include_source_constants": include_source_constants,
            "field_coverage_pct": round(100.0 * used_f / total_f, 2) if total_f else 0.0,
        },
        "packages": sorted(pkg_stats.values(), key=lambda p: (-p["used_classes"], -p["total_classes"])),
        "used_class_gaps": used_class_gaps,
        "return_object_gaps": return_object_gaps,
    }


def write_markdown_report(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample Android API Gap & Return-Object Report",
        "",
        f"- **SDK Database**: `{s['sdk_xml']}` (up to API `{s['max_api']}`)",
        f"- **UI packages included**: `{s['include_ui']}`",
        f"- **Deprecated APIs included**: `{s['include_deprecated']}`",
        f"- **Packages touched**: `{s['touched_packages']} / {s['total_packages']}`",
        f"- **Classes used**: `{s['used_classes']} / {s['total_classes']}` (**{s['class_coverage_pct']}%**)",
        f"- **Methods used**: `{s['used_methods']} / {s['total_methods']}` (**{s['method_coverage_pct']}%**) "
        f"(invoked: `{s.get('invoked_methods_count', s['used_methods'])}`, overridden/implemented: `{s.get('overridden_methods_count', 0)}`)",
        f"- **Fields/Constants used**: `{s['used_fields']} / {s['total_fields']}` (**{s['field_coverage_pct']}%**) "
        f"(inlined source constants: `{s.get('source_constants_used', 0)}`)",
        "",
        "## Top Package Coverage (Non-UI)",
        "",
        "| Package | Classes Used | Methods Used | Fields Used | Method % |",
        "|---------|--------------|--------------|-------------|----------|",
    ]
    for p in report["packages"][:50]:
        mpct = (
            f"{100.0 * p['used_methods'] / p['total_methods']:.1f}%"
            if p["total_methods"]
            else "-"
        )
        lines.append(
            f"| `{p['package']}` | {p['used_classes']}/{p['total_classes']} | "
            f"{p['used_methods']}/{p['total_methods']} | "
            f"{p['used_fields']}/{p['total_fields']} | {mpct} |"
        )

    untouched = [p for p in report["packages"] if p["used_classes"] == 0]
    untouched.sort(key=lambda p: -p["total_classes"])
    if untouched:
        lines.extend(["", "## Completely Untouched Packages (Top 30)", ""])
        lines.append("| Package | Classes | Methods | Fields |")
        lines.append("|---------|---------|---------|--------|")
        for p in untouched[:30]:
            lines.append(
                f"| `{p['package']}` | {p['total_classes']} | "
                f"{p['total_methods']} | {p['total_fields']} |"
            )

    lines.extend(
        [
            "",
            "## Return-Object Function Gaps (Top 30)",
            "",
            "Objects returned by methods your app already calls, with functions you have NOT called yet:",
            "",
        ]
    )
    for rg in report["return_object_gaps"][:30]:
        src_list = ", ".join(f"`{x}`" for x in rg["returned_by"][:4])
        lines.append(
            f"### `{rg['return_type']}` — {rg['used_methods']}/{rg['total_methods']} methods used "
            f"({rg['missing_methods_count']} missing)"
        )
        lines.append(f"- Returned by: {src_list}")
        sample = rg["missing_methods"][:20]
        for m in sample:
            lines.append(f"  - `API {m['since']}` — `{m['signature']}`")
        if len(rg["missing_methods"]) > 20:
            lines.append(
                f"  - _...and {len(rg['missing_methods']) - 20} more in JSON report_"
            )
        lines.append("")

    lines.extend(["## Used Classes with Most Missing Methods (Top 30)", ""])
    for cg in report["used_class_gaps"][:30]:
        lines.append(
            f"### `{cg['class']}` — {cg['used_methods']}/{cg['total_methods']} methods used "
            f"({cg['missing_methods_count']} missing methods, {cg['missing_fields_count']} missing fields)"
        )
        for m in cg["missing_methods"][:15]:
            lines.append(f"  - `API {m['since']}` — `{m['signature']}`")
        if len(cg["missing_methods"]) > 15:
            lines.append(
                f"  - _...and {len(cg['missing_methods']) - 15} more in JSON report_"
            )
        lines.append("")

    path.write_text("\n".join(lines), encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Analyze Android SDK API coverage and return-object function gaps."
    )
    parser.add_argument("--jar", type=Path, default=DEFAULT_JAR, help="Compiled classes.jar")
    parser.add_argument("--api-xml", type=Path, default=None, help="Path to api-versions.xml")
    parser.add_argument("--include-ui", action="store_true", help="Include UI/layout packages")
    parser.add_argument("--include-deprecated", action="store_true", help="Include deprecated APIs")
    parser.add_argument("--package", type=str, default=None, help="Filter to one package prefix")
    parser.add_argument("--max-api", type=int, default=36, help="Max API level to consider (default: 36)")
    parser.add_argument(
        "--include-source-constants",
        dest="include_source_constants",
        action="store_true",
        default=True,
        help="Scan Kotlin sources for inlined static final constants (default: enabled)",
    )
    parser.add_argument(
        "--no-source-constants",
        dest="include_source_constants",
        action="store_false",
        help="Disable Kotlin source constant scanning",
    )
    parser.add_argument(
        "--source-dir",
        type=Path,
        default=DEFAULT_SOURCE_DIR,
        help="Kotlin source directory to scan for inlined constants",
    )
    parser.add_argument("--json", type=Path, default=None, help="Write full JSON report")
    parser.add_argument("--md", type=Path, default=None, help="Write Markdown report")
    args = parser.parse_args()

    if not args.jar.is_file():
        sys.exit(f"ERROR: Compiled jar not found: {args.jar}")

    report = analyze_gaps(
        jar_path=args.jar,
        api_xml=args.api_xml,
        include_ui=args.include_ui,
        include_deprecated=args.include_deprecated,
        only_package=args.package,
        max_api=args.max_api,
        include_source_constants=args.include_source_constants,
        source_dir=args.source_dir,
    )
    s = report["summary"]
    print("=== DroidSample Android API Gap Summary ===")
    print(f"SDK DB                : {s['sdk_xml']}")
    print(f"Packages touched      : {s['touched_packages']} / {s['total_packages']}")
    print(f"Classes used          : {s['used_classes']} / {s['total_classes']} ({s['class_coverage_pct']}%)")
    print(
        f"Methods used          : {s['used_methods']} / {s['total_methods']} ({s['method_coverage_pct']}%) "
        f"[invoked: {s['invoked_methods_count']}, overridden/impl: {s['overridden_methods_count']}]"
    )
    print(
        f"Fields/Constants used : {s['used_fields']} / {s['total_fields']} ({s['field_coverage_pct']}%) "
        f"[source constants: {s['source_constants_used']}]"
    )
    print(f"Return-object gaps    : {len(report['return_object_gaps'])} Android return types with unused methods")
    print()

    print("Top 10 Return Objects with Missing Methods:")
    for rg in report["return_object_gaps"][:10]:
        print(
            f"  - {rg['return_type']}: {rg['used_methods']}/{rg['total_methods']} used "
            f"({rg['missing_methods_count']} missing) [from {', '.join(rg['returned_by'][:2])}]"
        )

    untouched = [p for p in report["packages"] if p["used_classes"] == 0]
    untouched.sort(key=lambda p: -p["total_classes"])
    print(f"\nTop 10 Completely Untouched Packages ({len(untouched)} total):")
    for p in untouched[:10]:
        print(f"  - {p['package']} ({p['total_classes']} classes, {p['total_methods']} methods)")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"\nWrote JSON report: {args.json}")

    if args.md:
        write_markdown_report(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
