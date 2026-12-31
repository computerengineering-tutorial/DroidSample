#!/usr/bin/env python3
"""Android Studio-style NewApi mismatch warning generator for DroidSample.

Combines:
1. Compiler-resolved JVM bytecode calls + exact Kotlin LineNumberTable from classes.jar
2. Official Android SDK api-versions.xml (exact same database Android Studio uses)
3. Source-level Kotlin control-flow SDK guard analyzer:
   - @RequiresApi / @TargetApi annotations
   - if (Build.VERSION.SDK_INT >= X) { ... } / > X
   - Early return guards: if (Build.VERSION.SDK_INT < X) return ...
   - when branches: Build.VERSION.SDK_INT >= X -> ...
   - Same-line && guards: Build.VERSION.SDK_INT >= X && call()

Usage:
    python3 utils/api_mismatch_checker.py
    python3 utils/api_mismatch_checker.py --min-sdk 24 --limit 50
    python3 utils/api_mismatch_checker.py --json utils/reports/api_mismatch.json --md utils/reports/api_mismatch.md
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from collections import Counter, defaultdict
from dataclasses import asdict, dataclass
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

# Ensure sibling imports work when invoked from project root
SCRIPT_DIR = Path(__file__).resolve().parent
if str(SCRIPT_DIR) not in sys.path:
    sys.path.insert(0, str(SCRIPT_DIR))

from api_db import (
    ApiDatabase,
    VERSION_NAME_TO_INT,
    format_method_signature,
    version_label,
)
from jvm_bytecode import iter_calls_from_jar

PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_JAR = (
    PROJECT_ROOT
    / "app-core/build/intermediates/compile_library_classes_jar/debug/bundleLibCompileToJarDebug/classes.jar"
)
DEFAULT_SRC_DIR = PROJECT_ROOT / "app-core/src/main/kotlin"

# Regexes for Kotlin SDK version guard expressions
_SDK_EXPR = r"(?:android\.os\.)?Build\.VERSION\.SDK_INT"
_VER_VALUE = r"(?:(?:android\.os\.)?Build\.VERSION_CODES\.([A-Z0-9_]+)|(\d+))"

_RE_SDK_GE = re.compile(rf"{_SDK_EXPR}\s*(>=|>)\s*{_VER_VALUE}")
_RE_SDK_LE = re.compile(rf"{_SDK_EXPR}\s*(<=|<)\s*{_VER_VALUE}")
_RE_SDK_REV_LE = re.compile(rf"{_VER_VALUE}\s*(<=|<)\s*{_SDK_EXPR}")
_RE_SDK_RANGE = re.compile(rf"{_SDK_EXPR}\s+in\s+{_VER_VALUE}\s*\.\.\s*{_VER_VALUE}")
_RE_REQUIRES_API = re.compile(
    r"@(?:androidx\.annotation\.)?(?:RequiresApi|TargetApi)\s*\(\s*(?:(?:value|api)\s*=\s*)?"
    + _VER_VALUE
)
_RE_EARLY_EXIT = re.compile(r"\b(?:return|throw|continue|break)\b")


def _resolve_ver(name: Optional[str], digits: Optional[str]) -> Optional[int]:
    if digits:
        return int(digits)
    if name:
        return VERSION_NAME_TO_INT.get(name)
    return None


def _strip_line_comment_and_strings(line: str) -> str:
    """Quickly strip // comments and string literals for guard scanning."""
    out: List[str] = []
    i = 0
    n = len(line)
    in_str = False
    while i < n:
        ch = line[i]
        if in_str:
            if ch == "\\" and i + 1 < n:
                i += 2
                continue
            if ch == '"':
                in_str = False
            i += 1
            continue
        if ch == "/" and i + 1 < n and line[i + 1] == "/":
            break
        if ch == '"':
            in_str = True
            i += 1
            continue
        out.append(ch)
        i += 1
    return "".join(out)


def _extract_ge_guard(text: str) -> Optional[int]:
    """Extract the highest lower-bound SDK_INT >= N implied by a condition."""
    best: Optional[int] = None
    for m in _RE_SDK_GE.finditer(text):
        op, name, digits = m.group(1), m.group(2), m.group(3)
        val = _resolve_ver(name, digits)
        if val is not None:
            eff = val if op == ">=" else val + 1
            if best is None or eff > best:
                best = eff
    for m in _RE_SDK_REV_LE.finditer(text):
        name, digits, op = m.group(1), m.group(2), m.group(3)
        val = _resolve_ver(name, digits)
        if val is not None:
            eff = val if op == "<=" else val + 1
            if best is None or eff > best:
                best = eff
    for m in _RE_SDK_RANGE.finditer(text):
        val = _resolve_ver(m.group(1), m.group(2))
        if val is not None:
            if best is None or val > best:
                best = val
    return best


def _extract_lt_guard(text: str) -> Optional[int]:
    """Extract lower-bound N implied by an early exit `if (SDK_INT < N) return`."""
    best: Optional[int] = None
    for m in _RE_SDK_LE.finditer(text):
        op, name, digits = m.group(1), m.group(2), m.group(3)
        val = _resolve_ver(name, digits)
        if val is not None:
            eff = val if op == "<" else val + 1
            if best is None or eff > best:
                best = eff
    return best


def compute_line_guards(kt_path: Path, min_sdk: int) -> Dict[int, int]:
    """Compute effective guarded SDK_INT level for every 1-indexed line of a Kotlin file."""
    lines = kt_path.read_text(encoding="utf-8", errors="replace").splitlines()
    guards: Dict[int, int] = {}

    # Brace stack holds effective min_sdk for each '{' block
    # Each element: (effective_sdk, is_early_exit_elevated)
    brace_stack: List[int] = [min_sdk]
    pending_annotation_sdk: Optional[int] = None
    pending_if_sdk: Optional[int] = None
    pending_if_ttl = 0
    pending_early_exit_sdk: Optional[int] = None
    pending_early_exit_ttl = 0
    in_block_comment = False

    for idx, raw_line in enumerate(lines, start=1):
        line = raw_line
        # Simple /* ... */ block comment handling
        if in_block_comment:
            end_idx = line.find("*/")
            if end_idx == -1:
                guards[idx] = max(brace_stack)
                continue
            line = line[end_idx + 2 :]
            in_block_comment = False
        while "/*" in line:
            s = line.index("/*")
            e = line.find("*/", s + 2)
            if e == -1:
                line = line[:s]
                in_block_comment = True
                break
            line = line[:s] + line[e + 2 :]

        clean = _strip_line_comment_and_strings(line)
        stripped = clean.strip()

        # Check @RequiresApi / @TargetApi annotations
        for am in _RE_REQUIRES_API.finditer(clean):
            av = _resolve_ver(am.group(1), am.group(2))
            if av is not None:
                if pending_annotation_sdk is None or av > pending_annotation_sdk:
                    pending_annotation_sdk = av

        cur_sdk = max(brace_stack)

        # Same-line `if (SDK_INT >= X)` or `when` branch `SDK_INT >= X ->`
        ge_sdk = _extract_ge_guard(clean)
        lt_sdk = _extract_lt_guard(clean)

        # Track early-return guards: `if (SDK_INT < X) return`
        if lt_sdk is not None and _RE_EARLY_EXIT.search(clean) and "{" not in clean:
            # Elevates the rest of the current enclosing block
            brace_stack[-1] = max(brace_stack[-1], lt_sdk)
            guards[idx] = max(cur_sdk, lt_sdk)
            continue
        elif lt_sdk is not None and "{" in clean:
            pending_early_exit_sdk = lt_sdk
            pending_early_exit_ttl = 15
        elif pending_early_exit_sdk is not None:
            if _RE_EARLY_EXIT.search(clean):
                if len(brace_stack) >= 2:
                    brace_stack[-2] = max(brace_stack[-2], pending_early_exit_sdk)
                pending_early_exit_sdk = None
                pending_early_exit_ttl = 0
            else:
                pending_early_exit_ttl -= 1
                if pending_early_exit_ttl <= 0:
                    pending_early_exit_sdk = None

        # Effective SDK for THIS line (includes same-line && or -> guards)
        line_eff = cur_sdk
        if ge_sdk is not None:
            if "&&" in clean or "->" in clean or (
                "{" not in clean and ")" in clean and not stripped.startswith(("if ", "if(", "else if"))
            ):
                line_eff = max(line_eff, ge_sdk)
            elif "if" in clean and "{" not in clean and clean.rstrip().endswith(")"):
                pending_if_sdk = ge_sdk
                pending_if_ttl = 3
            elif "{" in clean:
                # Opening brace on same line as `if (SDK_INT >= X) {`
                line_eff = max(line_eff, ge_sdk)
            elif stripped.startswith(("if ", "if(", "else if")):
                pending_if_sdk = ge_sdk
                pending_if_ttl = 2

        if pending_if_sdk is not None and "{" not in clean and idx > 1 and ge_sdk is None:
            # Single-statement body after `if (SDK_INT >= X)`
            line_eff = max(line_eff, pending_if_sdk)
            pending_if_ttl -= 1
            if pending_if_ttl <= 0 or stripped.endswith(";") or (
                stripped and not stripped.endswith(("&&", "||", "(", ","))
            ):
                if stripped and not stripped.startswith("{"):
                    pending_if_sdk = None

        if pending_annotation_sdk is not None:
            line_eff = max(line_eff, pending_annotation_sdk)

        guards[idx] = line_eff

        # Process braces on this line
        opens = clean.count("{")
        closes = clean.count("}")

        # Handle `} else {` resetting the previous if-guard on the same line
        if closes > 0 and opens > 0 and stripped.startswith("}"):
            for _ in range(closes):
                if len(brace_stack) > 1:
                    brace_stack.pop()
            next_sdk = max(brace_stack)
            if ge_sdk is not None:
                next_sdk = max(next_sdk, ge_sdk)
            elif pending_if_sdk is not None:
                next_sdk = max(next_sdk, pending_if_sdk)
                pending_if_sdk = None
            elif pending_annotation_sdk is not None:
                next_sdk = max(next_sdk, pending_annotation_sdk)
                pending_annotation_sdk = None
            for _ in range(opens):
                brace_stack.append(next_sdk)
        else:
            if opens > 0:
                next_sdk = cur_sdk
                if ge_sdk is not None:
                    next_sdk = max(next_sdk, ge_sdk)
                    pending_if_sdk = None
                elif pending_if_sdk is not None:
                    next_sdk = max(next_sdk, pending_if_sdk)
                    pending_if_sdk = None
                if pending_annotation_sdk is not None:
                    next_sdk = max(next_sdk, pending_annotation_sdk)
                    pending_annotation_sdk = None
                for _ in range(opens):
                    brace_stack.append(next_sdk)
            if closes > 0:
                for _ in range(closes):
                    if len(brace_stack) > 1:
                        brace_stack.pop()

        # Clear dangling annotation if a single-line declaration ended without '{'
        if (
            pending_annotation_sdk is not None
            and opens == 0
            and not stripped.startswith("@")
            and stripped != ""
            and not stripped.endswith((",", "("))
            and not any(kw in stripped for kw in ("fun ", "class ", "object ", "interface ", "val ", "var "))
        ):
            pending_annotation_sdk = None

    return guards


@dataclass
class MismatchIssue:
    severity: str       # "ERROR", "UNDER_GUARD", or "INLINED"
    file: str           # relative path from project root
    line: int
    api_required: int
    active_guard: int
    min_sdk: int
    owner: str          # JVM owner class
    member: str         # readable method/field signature
    kind: str           # "method" or "field"
    caller: str         # Kotlin caller class
    code_snippet: str
    suggestion: str
    sdks: Optional[str] = None
    sdk_extension_hint: Optional[str] = None


_SDK_EXT_NAMES: Dict[str, str] = {
    "30": "Build.VERSION_CODES.R (R-ext)",
    "31": "Build.VERSION_CODES.S (S-ext)",
    "33": "Build.VERSION_CODES.TIRAMISU (T-ext)",
    "34": "Build.VERSION_CODES.UPSIDE_DOWN_CAKE (U-ext)",
    "35": "Build.VERSION_CODES.VANILLA_ICE_CREAM (V-ext)",
    "36": "Build.VERSION_CODES.BAKLAVA (B-ext)",
    "1000000": "SdkExtensions.AD_SERVICES",
}


def _format_sdk_extension_hint(sdks: Optional[str]) -> Optional[str]:
    """Parse api-versions.xml sdks='33:17,34:17,0:36' into an SdkExtensions hint."""
    if not sdks:
        return None
    parts: List[str] = []
    for token in sdks.split(","):
        token = token.strip()
        if ":" not in token:
            continue
        sdk_id, ext_ver = token.split(":", 1)
        if sdk_id == "0":
            continue
        label = _SDK_EXT_NAMES.get(sdk_id, f"SDK {sdk_id}")
        parts.append(f"{label} >= {ext_ver}")
    if not parts:
        return None
    return "Backported via SdkExtensions: " + ", ".join(parts[:3])


def _build_source_index(src_dir: Path) -> Dict[str, List[Path]]:
    """Map filename (e.g. 'TelephonyManagerHelper.kt') -> list of full Paths."""
    index: Dict[str, List[Path]] = defaultdict(list)
    for p in src_dir.rglob("*.kt"):
        index[p.name].append(p)
    return index


def _resolve_source_path(
    index: Dict[str, List[Path]], class_name: str, source_file: str
) -> Optional[Path]:
    candidates = index.get(source_file)
    if not candidates:
        return None
    if len(candidates) == 1:
        return candidates[0]
    pkg = class_name.rsplit("/", 1)[0] if "/" in class_name else ""
    for p in candidates:
        if pkg and pkg in str(p).replace("\\", "/"):
            return p
    return candidates[0]


def run_check(
    jar_path: Path,
    src_dir: Path,
    min_sdk: int,
    api_xml: Optional[Path] = None,
) -> Tuple[List[MismatchIssue], Dict[str, int]]:
    db = ApiDatabase(api_xml)
    src_index = _build_source_index(src_dir)
    guard_cache: Dict[Path, Dict[int, int]] = {}
    lines_cache: Dict[Path, List[str]] = {}

    stats = Counter()
    seen: Set[Tuple[str, int, str, str]] = set()
    issues: List[MismatchIssue] = []

    for call in iter_calls_from_jar(jar_path, package_prefix="com/example/droidsample/"):
        if not call.owner.startswith("android/"):
            continue
        # Ignore synthetic constructors or Object methods
        if call.name in ("<clinit>", "getClass", "toString", "hashCode", "equals"):
            continue

        stats["total_android_calls"] += 1

        if call.kind == "method":
            res = db.lookup_method_since(call.owner, call.name, call.descriptor)
            if not res:
                continue
            req_api, _resolved_owner, mi = res
            member_sdks = mi.sdks
            member_display = format_method_signature(f"{call.name}{call.descriptor}")
        else:
            res = db.lookup_field_since(call.owner, call.name)
            if not res:
                continue
            req_api, _resolved_owner, fi = res
            member_sdks = fi.sdks
            member_display = call.name

        if req_api <= min_sdk:
            stats["within_min_sdk"] += 1
            continue

        stats["above_min_sdk"] += 1

        src_path = _resolve_source_path(src_index, call.class_name, call.source_file)
        active_guard = min_sdk
        if call.class_requires_api and call.class_requires_api > active_guard:
            active_guard = call.class_requires_api
        if call.method_requires_api and call.method_requires_api > active_guard:
            active_guard = call.method_requires_api

        rel_file = call.source_file
        snippet = ""
        line_no = call.line or 0

        if src_path is not None:
            rel_file = str(src_path.relative_to(PROJECT_ROOT))
            if src_path not in guard_cache:
                guard_cache[src_path] = compute_line_guards(src_path, min_sdk)
                lines_cache[src_path] = src_path.read_text(
                    encoding="utf-8", errors="replace"
                ).splitlines()
            if line_no in guard_cache[src_path]:
                active_guard = max(active_guard, guard_cache[src_path][line_no])
            if 1 <= line_no <= len(lines_cache[src_path]):
                snippet = lines_cache[src_path][line_no - 1].strip()

        if active_guard >= req_api:
            stats["guarded_ok"] += 1
            continue

        dedup_key = (rel_file, line_no, call.owner, member_display)
        if dedup_key in seen:
            continue
        seen.add(dedup_key)

        if src_path is None:
            severity = "INLINED"
        else:
            severity = "UNDER_GUARD" if active_guard > min_sdk else "ERROR"
        stats[f"issue_{severity.lower()}"] += 1

        ext_hint = _format_sdk_extension_hint(member_sdks)
        vlabel = version_label(req_api)
        suggestion = f"Guard with `if (Build.VERSION.SDK_INT >= {vlabel.split('(', 1)[1].rstrip(')') if '(' in vlabel else req_api})` or `@RequiresApi({req_api})`."
        if ext_hint:
            suggestion += f" ({ext_hint})"

        issues.append(
            MismatchIssue(
                severity=severity,
                file=rel_file,
                line=line_no,
                api_required=req_api,
                active_guard=active_guard,
                min_sdk=min_sdk,
                owner=call.owner.replace("/", ".").replace("$", "."),
                member=member_display,
                kind=call.kind,
                caller=call.class_name.replace("/", "."),
                code_snippet=snippet,
                suggestion=suggestion,
                sdks=member_sdks,
                sdk_extension_hint=ext_hint,
            )
        )

    issues.sort(key=lambda x: (x.file, x.line, -x.api_required))
    return issues, dict(stats)


def write_markdown_report(
    path: Path, issues: List[MismatchIssue], stats: Dict[str, int], min_sdk: int
) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    by_file: Dict[str, List[MismatchIssue]] = defaultdict(list)
    for iss in issues:
        by_file[iss.file].append(iss)

    lines = [
        "# DroidSample API Mismatch Report (`NewApi` Style)",
        "",
        f"- **minSdk**: `{min_sdk}`",
        f"- **Total Android bytecode calls checked**: `{stats.get('total_android_calls', 0)}`",
        f"- **Calls requiring API > {min_sdk}**: `{stats.get('above_min_sdk', 0)}`",
        f"- **Safely guarded (`SDK_INT` / `@RequiresApi`)**: `{stats.get('guarded_ok', 0)}`",
        f"- **Unguarded `ERROR`**: `{stats.get('issue_error', 0)}`",
        f"- **Under-guarded `UNDER_GUARD`**: `{stats.get('issue_under_guard', 0)}`",
        f"- **External/Inlined `INLINED`**: `{stats.get('issue_inlined', 0)}`",
        "",
        "## Files with Most Mismatches",
        "",
        "| File | Issues | Highest API Needed |",
        "|------|--------|--------------------|",
    ]
    for f, items in sorted(by_file.items(), key=lambda kv: -len(kv[1]))[:30]:
        hi = max(i.api_required for i in items)
        lines.append(f"| `{f}` | {len(items)} | API {hi} |")

    lines.extend(["", "## Detailed Findings", ""])
    for f, items in sorted(by_file.items()):
        lines.append(f"### `{f}` ({len(items)})")
        lines.append("")
        for i in items:
            guard_txt = (
                f"active guard API {i.active_guard}"
                if i.active_guard > min_sdk
                else "unguarded"
            )
            lines.append(
                f"- **[{i.severity}]** Line `{i.line}`: `{i.owner}.{i.member}` "
                f"— requires **API {i.api_required}** ({guard_txt})"
            )
            if i.code_snippet:
                lines.append(f"  - Code: `{i.code_snippet}`")
            lines.append(f"  - Fix: {i.suggestion}")
        lines.append("")

    path.write_text("\n".join(lines), encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(
        description="Android Studio-style NewApi mismatch checker (bytecode + Kotlin guard tracker)."
    )
    parser.add_argument("--jar", type=Path, default=DEFAULT_JAR, help="Path to compiled classes.jar")
    parser.add_argument("--src", type=Path, default=DEFAULT_SRC_DIR, help="Path to Kotlin source root")
    parser.add_argument("--api-xml", type=Path, default=None, help="Path to api-versions.xml")
    parser.add_argument("--min-sdk", type=int, default=24, help="App minSdkVersion (default: 24)")
    parser.add_argument("--limit", type=int, default=30, help="Max issues to print to console")
    parser.add_argument("--json", type=Path, default=None, help="Write JSON report path")
    parser.add_argument("--md", type=Path, default=None, help="Write Markdown report path")
    args = parser.parse_args()

    if not args.jar.is_file():
        sys.exit(f"ERROR: Compiled jar not found: {args.jar}")

    issues, stats = run_check(args.jar, args.src, args.min_sdk, args.api_xml)

    print("=== DroidSample API Mismatch Check ===")
    print(f"minSdk                : {args.min_sdk}")
    print(f"Android calls scanned : {stats.get('total_android_calls', 0)}")
    print(f"Calls > minSdk        : {stats.get('above_min_sdk', 0)}")
    print(f"Safely guarded        : {stats.get('guarded_ok', 0)}")
    print(f"ERROR (unguarded)     : {stats.get('issue_error', 0)}")
    print(f"UNDER_GUARD           : {stats.get('issue_under_guard', 0)}")
    print(f"INLINED (stdlib/ext)  : {stats.get('issue_inlined', 0)}")
    print(f"Unique warnings       : {len(issues)}")
    print()

    for iss in issues[: args.limit]:
        print(
            f"[{iss.severity}] {iss.file}:{iss.line} — "
            f"{iss.owner}.{iss.member} requires {version_label(iss.api_required)} "
            f"(active guard: API {iss.active_guard})"
        )
        if iss.code_snippet:
            print(f"    > {iss.code_snippet}")

    if len(issues) > args.limit:
        print(f"\n... and {len(issues) - args.limit} more (use --limit or --md / --json).")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(
            json.dumps(
                {
                    "min_sdk": args.min_sdk,
                    "stats": stats,
                    "issues": [asdict(i) for i in issues],
                },
                indent=2,
            ),
            encoding="utf-8",
        )
        print(f"\nWrote JSON report: {args.json}")

    if args.md:
        write_markdown_report(args.md, issues, stats, args.min_sdk)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
