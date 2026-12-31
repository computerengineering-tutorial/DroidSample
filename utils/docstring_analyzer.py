#!/usr/bin/env python3
"""Kotlin KDoc / Docstring Coverage & Quality Analyzer for DroidSample.

Scans Kotlin source files under `app-core/src/main/kotlin` and reports:
1. KDoc (`/** ... */`) coverage for public classes, objects, interfaces, and functions
2. Quality issues inside existing KDoc:
   - Missing `@param <name>` tags
   - Stale `@param <name>` tags (parameter not in signature)
   - Missing `@return` tag on non-Unit functions
   - Empty or trivial docstrings (< 10 characters)
3. Per-package & per-file coverage tables (UI packages included or excluded via `--exclude-ui`)

Usage:
    python3 utils/docstring_analyzer.py
    python3 utils/docstring_analyzer.py --exclude-ui --package telephony
    python3 utils/docstring_analyzer.py --json utils/reports/docstring_audit.json --md utils/reports/docstring_audit.md
"""

from __future__ import annotations

import argparse
import json
import re
from collections import defaultdict
from dataclasses import asdict, dataclass, field
from pathlib import Path
from typing import Dict, List, Optional, Tuple

SCRIPT_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_SRC_DIR = PROJECT_ROOT / "app-core/src/main/kotlin"

_RE_DECL = re.compile(
    r"^\s*(?:@[A-Za-z0-9_]+(?:\([^)]*\))?\s+)*"
    r"(?:(?P<mods>(?:(?:public|private|internal|protected|open|abstract|final|override|suspend|inline|operator|infix|tailrec|external|data|sealed|enum|value|annotation|companion)\s+)*))"
    r"(?P<kind>class|object|interface|fun)\s+"
    r"(?:<[^>]+>\s+)?"
    r"(?:[A-Za-z0-9_.<>?]+\.)?"
    r"(?P<name>[A-Za-z_][A-Za-z0-9_]*)"
)
_RE_PARAM_TAG = re.compile(r"@param\s+([A-Za-z_][A-Za-z0-9_]*)")
_RE_RETURN_TAG = re.compile(r"@return\b")
_RE_TRIVIAL = re.compile(r"^\s*(?:TODO|FIXME|TBD|WIP|\.\.\.)\b", re.IGNORECASE)


@dataclass
class DocItem:
    file: str
    line: int
    kind: str  # "class", "object", "interface", "fun"
    name: str
    has_doc: bool
    issues: List[str] = field(default_factory=list)


def _extract_kdoc_body(lines: List[str], decl_idx: int) -> Optional[str]:
    """Look backwards above decl_idx (skipping blanks and annotations) for a `/** ... */` block."""
    i = decl_idx - 1
    while i >= 0:
        s = lines[i].strip()
        if not s or s.startswith("@"):
            i -= 1
            continue
        break
    if i < 0 or not lines[i].strip().endswith("*/"):
        return None

    end = i
    while i >= 0 and "/**" not in lines[i]:
        # Abort if we hit a regular `/*` block comment (not KDoc)
        if "/*" in lines[i] and "/**" not in lines[i]:
            return None
        i -= 1
    if i < 0 or "/**" not in lines[i]:
        return None

    raw = "\n".join(lines[i : end + 1])
    raw = raw[raw.index("/**") + 3 :]
    raw = raw[: raw.rindex("*/")]
    cleaned_lines = [re.sub(r"^\s*\*\s?", "", ln).strip() for ln in raw.splitlines()]
    return "\n".join(cleaned_lines).strip()


def _extract_fun_params_and_return(lines: List[str], decl_idx: int) -> Tuple[List[str], bool]:
    """Extract parameter names and whether a Kotlin function has a non-Unit explicit return type."""
    buf = ""
    for j in range(decl_idx, min(len(lines), decl_idx + 15)):
        buf += " " + lines[j].split("//", 1)[0].strip()
        if "{" in buf or "=" in buf:
            break
    open_p = buf.find("(")
    if open_p == -1:
        return [], False

    depth = 0
    close_p = -1
    for idx in range(open_p, len(buf)):
        if buf[idx] == "(":
            depth += 1
        elif buf[idx] == ")":
            depth -= 1
            if depth == 0:
                close_p = idx
                break
    if close_p == -1:
        return [], False

    params_str = buf[open_p + 1 : close_p].strip()
    params: List[str] = []
    if params_str:
        cur = ""
        angle = paren = 0
        for ch in params_str + ",":
            if ch == "<":
                angle += 1
            elif ch == ">":
                angle -= 1
            elif ch == "(":
                paren += 1
            elif ch == ")":
                paren -= 1
            if ch == "," and angle == 0 and paren == 0:
                chunk = cur.strip()
                cur = ""
                if not chunk:
                    continue
                # Extract param name before ':'
                m = re.search(r"\b([A-Za-z_][A-Za-z0-9_]*)\s*:", chunk)
                if m:
                    params.append(m.group(1))
            else:
                cur += ch

    after = buf[close_p + 1 :].strip()
    has_non_unit_return = False
    if after.startswith(":"):
        ret_part = after[1:].split("{", 1)[0].split("=", 1)[0].strip()
        if ret_part and ret_part != "Unit":
            has_non_unit_return = True
    return params, has_non_unit_return


def analyze_docstrings(
    src_dir: Path,
    exclude_ui: bool = False,
    only_package: Optional[str] = None,
    include_private: bool = False,
    include_override: bool = False,
) -> Dict:
    items: List[DocItem] = []
    file_stats: Dict[str, Dict] = {}
    pkg_stats: Dict[str, Dict] = defaultdict(lambda: {"total": 0, "documented": 0, "with_issues": 0})

    for kt in sorted(src_dir.rglob("*.kt")):
        rel = str(kt.relative_to(PROJECT_ROOT)).replace("\\", "/")
        if exclude_ui and "/ui/" in rel:
            continue
        # Derive package bucket relative to com/example/droidsample/
        marker = "com/example/droidsample/"
        pkg = rel.split(marker, 1)[1].split("/", 1)[0] if marker in rel else "root"
        if only_package and only_package.lower() not in rel.lower():
            continue

        lines = kt.read_text(encoding="utf-8", errors="replace").splitlines()
        f_total = f_doc = f_issues = 0

        for idx, line in enumerate(lines):
            # Ignore lines inside comments or indented deeply inside functions only if not declarations
            stripped = line.strip()
            if stripped.startswith(("//", "*", "/*")):
                continue
            m = _RE_DECL.match(line)
            if not m:
                continue

            mods = set((m.group("mods") or "").split())
            kind = m.group("kind")
            name = m.group("name")

            if not include_private and ("private" in mods or "internal" in mods):
                continue
            if not include_override and "override" in mods:
                continue

            doc = _extract_kdoc_body(lines, idx)
            has_doc = doc is not None
            issues: List[str] = []

            if has_doc and doc is not None:
                if len(doc) < 10 or _RE_TRIVIAL.match(doc):
                    issues.append("trivial_or_empty_doc")
                if kind == "fun":
                    params, has_ret = _extract_fun_params_and_return(lines, idx)
                    doc_params = set(_RE_PARAM_TAG.findall(doc))
                    if doc_params:
                        missing_p = [p for p in params if p not in doc_params]
                        stale_p = [p for p in sorted(doc_params) if p not in params]
                        if missing_p:
                            issues.append(f"missing_param:{','.join(missing_p)}")
                        if stale_p:
                            issues.append(f"stale_param:{','.join(stale_p)}")
                    if has_ret and len(params) >= 2 and not _RE_RETURN_TAG.search(doc):
                        # Only flag missing @return when function is substantial (multi-param)
                        if "@param" in doc:
                            issues.append("missing_return")
                f_doc += 1
            f_total += 1
            if issues:
                f_issues += 1

            pkg_stats[pkg]["total"] += 1
            if has_doc:
                pkg_stats[pkg]["documented"] += 1
            if issues:
                pkg_stats[pkg]["with_issues"] += 1

            items.append(
                DocItem(
                    file=rel,
                    line=idx + 1,
                    kind=kind,
                    name=name,
                    has_doc=has_doc,
                    issues=issues,
                )
            )

        if f_total > 0:
            file_stats[rel] = {
                "file": rel,
                "package": pkg,
                "total": f_total,
                "documented": f_doc,
                "missing": f_total - f_doc,
                "pct": round(100.0 * f_doc / f_total, 1),
                "issues": f_issues,
            }

    total = len(items)
    documented = sum(1 for i in items if i.has_doc)
    with_issues = sum(1 for i in items if i.issues)

    pkgs_ranked = [
        {
            "package": pkg,
            "total": st["total"],
            "documented": st["documented"],
            "missing": st["total"] - st["documented"],
            "pct": round(100.0 * st["documented"] / st["total"], 1) if st["total"] else 0.0,
            "issues": st["with_issues"],
        }
        for pkg, st in pkg_stats.items()
    ]
    pkgs_ranked.sort(key=lambda x: (-x["missing"], x["pct"]))

    worst_files = sorted(file_stats.values(), key=lambda x: (-x["missing"], x["pct"]))

    return {
        "summary": {
            "files_analyzed": len(file_stats),
            "total_declarations": total,
            "documented": documented,
            "missing": total - documented,
            "coverage_pct": round(100.0 * documented / total, 2) if total else 0.0,
            "quality_issues": with_issues,
            "exclude_ui": exclude_ui,
            "only_package": only_package,
        },
        "packages": pkgs_ranked,
        "worst_files": worst_files[:50],
        "missing_items_sample": [asdict(i) for i in items if not i.has_doc][:200],
        "quality_issues_list": [asdict(i) for i in items if i.issues][:200],
    }


def write_markdown(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample KDoc / Docstring Audit Report",
        "",
        f"- **Files analyzed**: `{s['files_analyzed']}`",
        f"- **Public declarations checked**: `{s['total_declarations']}`",
        f"- **Documented (`/** ... */`)**: `{s['documented']}` (**{s['coverage_pct']}%**)",
        f"- **Missing KDoc**: `{s['missing']}`",
        f"- **Quality issues (missing/stale `@param`, `@return`, trivial)**: `{s['quality_issues']}`",
        "",
        "## Coverage by Package (Sorted by Missing Count)",
        "",
        "| Package | Documented / Total | Missing | % | Quality Issues |",
        "|---------|--------------------|---------|---|----------------|",
    ]
    for p in report["packages"][:35]:
        lines.append(
            f"| `{p['package']}` | {p['documented']}/{p['total']} | {p['missing']} | {p['pct']}% | {p['issues']} |"
        )

    lines.extend(["", "## Top 30 Files Missing Most KDocs", ""])
    lines.append("| File | Documented / Total | Missing | % |")
    lines.append("|------|--------------------|---------|---|")
    for f in report["worst_files"][:30]:
        lines.append(f"| `{f['file']}` | {f['documented']}/{f['total']} | {f['missing']} | {f['pct']}% |")

    if report["quality_issues_list"]:
        lines.extend(["", "## Sample KDoc Quality Issues", ""])
        for item in report["quality_issues_list"][:40]:
            lines.append(
                f"- `{item['file']}:{item['line']}` (`{item['kind']} {item['name']}`) — {', '.join(item['issues'])}"
            )

    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Analyze Kotlin KDoc coverage and quality.")
    parser.add_argument("--src", type=Path, default=DEFAULT_SRC_DIR)
    parser.add_argument("--exclude-ui", action="store_true", help="Exclude /ui/ packages")
    parser.add_argument("--package", type=str, default=None, help="Filter path substring")
    parser.add_argument("--include-private", action="store_true")
    parser.add_argument("--include-override", action="store_true")
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--md", type=Path, default=None)
    args = parser.parse_args()

    report = analyze_docstrings(
        src_dir=args.src,
        exclude_ui=args.exclude_ui,
        only_package=args.package,
        include_private=args.include_private,
        include_override=args.include_override,
    )
    s = report["summary"]
    print("=== DroidSample KDoc / Docstring Audit ===")
    print(f"Files analyzed        : {s['files_analyzed']}")
    print(f"Public declarations   : {s['total_declarations']}")
    print(f"Documented            : {s['documented']} ({s['coverage_pct']}%)")
    print(f"Missing KDoc          : {s['missing']}")
    print(f"Quality issues        : {s['quality_issues']}")
    print("\nTop 10 Packages Missing KDoc:")
    for p in report["packages"][:10]:
        print(f"  - {p['package']:22s} {p['documented']:3d}/{p['total']:3d} ({p['pct']:5.1f}%) | missing {p['missing']:3d}")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"\nWrote JSON report: {args.json}")
    if args.md:
        write_markdown(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
