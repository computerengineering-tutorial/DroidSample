#!/usr/bin/env python3
"""Android NDK / Native C++ Capability Gap Analyzer for DroidSample.

Scans `app-core/src/main/cpp` and checks which major Android NDK native APIs
(headers & subsystems) are currently implemented vs missing.

Usage:
    python3 utils/ndk_gap_analyzer.py
    python3 utils/ndk_gap_analyzer.py --json utils/reports/ndk_gap.json --md utils/reports/ndk_gap.md
"""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path
from typing import Dict, List

SCRIPT_DIR = Path(__file__).resolve().parent
PROJECT_ROOT = SCRIPT_DIR.parent
DEFAULT_CPP_DIR = PROJECT_ROOT / "app-core/src/main/cpp"

# Major non-UI Android NDK native capability headers
NDK_SUBSYSTEMS: List[Dict[str, str]] = [
    {"name": "AAudio (Low-latency Audio)", "header": "aaudio/AAudio.h"},
    {"name": "OpenSL ES (Legacy Audio)", "header": "SLES/OpenSLES.h"},
    {"name": "Camera2 NDK", "header": "camera/NdkCameraManager.h"},
    {"name": "Media NDK (Codec/Extractor)", "header": "media/NdkMediaCodec.h"},
    {"name": "AMidi (Native MIDI)", "header": "amidi/AMidi.h"},
    {"name": "Sensor NDK", "header": "android/sensor.h"},
    {"name": "Thermal NDK", "header": "android/thermal.h"},
    {"name": "Performance Hint NDK", "header": "android/performance_hint.h"},
    {"name": "SharedMemory NDK", "header": "android/sharedmem.h"},
    {"name": "HardwareBuffer NDK", "header": "android/hardware_buffer.h"},
    {"name": "Sync Fence NDK", "header": "android/sync.h"},
    {"name": "Bitmap NDK", "header": "android/bitmap.h"},
    {"name": "ImageDecoder NDK", "header": "android/imagedecoder.h"},
    {"name": "AssetManager NDK", "header": "android/asset_manager.h"},
    {"name": "StorageManager NDK", "header": "android/storage_manager.h"},
    {"name": "Looper NDK", "header": "android/looper.h"},
    {"name": "Choreographer NDK", "header": "android/choreographer.h"},
    {"name": "Multinetwork NDK", "header": "android/multinetwork.h"},
    {"name": "Binder NDK", "header": "android/binder_ibinder.h"},
    {"name": "Font NDK", "header": "android/font.h"},
    {"name": "Trace NDK (ATrace)", "header": "android/trace.h"},
    {"name": "DataSpace NDK", "header": "android/data_space.h"},
    {"name": "Neural Networks (NNAPI)", "header": "android/NeuralNetworks.h"},
    {"name": "Vulkan", "header": "vulkan/vulkan.h"},
    {"name": "EGL", "header": "EGL/egl.h"},
    {"name": "GLES 3", "header": "GLES3/gl3.h"},
    {"name": "NativeActivity", "header": "android/native_activity.h"},
    {"name": "JNI Log", "header": "android/log.h"},
]

_RE_INCLUDE = re.compile(r'#\s*include\s*[<"]([^">]+)[">]')


def analyze_ndk(cpp_dir: Path) -> Dict:
    includes: set[str] = set()
    files: List[str] = []
    if cpp_dir.is_dir():
        for p in sorted(cpp_dir.rglob("*")):
            if p.suffix.lower() in (".c", ".cc", ".cpp", ".cxx", ".h", ".hpp"):
                files.append(str(p.relative_to(PROJECT_ROOT)))
                text = p.read_text(encoding="utf-8", errors="replace")
                for m in _RE_INCLUDE.finditer(text):
                    includes.add(m.group(1).replace("\\", "/"))

    used: List[Dict[str, str]] = []
    missing: List[Dict[str, str]] = []
    for sub in NDK_SUBSYSTEMS:
        if sub["header"] in includes:
            used.append(sub)
        else:
            missing.append(sub)

    pct = round(100.0 * len(used) / len(NDK_SUBSYSTEMS), 2) if NDK_SUBSYSTEMS else 0.0
    return {
        "summary": {
            "cpp_files_scanned": len(files),
            "unique_includes": len(includes),
            "ndk_subsystems_used": len(used),
            "ndk_subsystems_total": len(NDK_SUBSYSTEMS),
            "ndk_coverage_pct": pct,
        },
        "cpp_files": files,
        "used_subsystems": used,
        "missing_subsystems": missing,
    }


def write_markdown(path: Path, report: Dict) -> None:
    path.parent.mkdir(parents=True, exist_ok=True)
    s = report["summary"]
    lines = [
        "# DroidSample NDK / Native C++ Gap Report",
        "",
        f"- **C/C++ files scanned**: `{s['cpp_files_scanned']}`",
        f"- **NDK subsystems used**: `{s['ndk_subsystems_used']} / {s['ndk_subsystems_total']}` (**{s['ndk_coverage_pct']}%**)",
        "",
        "## Used NDK Subsystems",
        "",
    ]
    for item in report["used_subsystems"]:
        lines.append(f"- ✅ **{item['name']}** (`<{item['header']}>`)")

    lines.extend(["", "## Missing NDK Subsystems", ""])
    for item in report["missing_subsystems"]:
        lines.append(f"- ⬜ **{item['name']}** (`<{item['header']}>`)")

    path.write_text("\n".join(lines) + "\n", encoding="utf-8")


def main() -> None:
    parser = argparse.ArgumentParser(description="Analyze NDK C++ subsystem coverage.")
    parser.add_argument("--cpp-dir", type=Path, default=DEFAULT_CPP_DIR)
    parser.add_argument("--json", type=Path, default=None)
    parser.add_argument("--md", type=Path, default=None)
    args = parser.parse_args()

    report = analyze_ndk(args.cpp_dir)
    s = report["summary"]
    print("=== DroidSample NDK Coverage ===")
    print(f"C/C++ files scanned   : {s['cpp_files_scanned']}")
    print(f"NDK subsystems used   : {s['ndk_subsystems_used']} / {s['ndk_subsystems_total']} ({s['ndk_coverage_pct']}%)")

    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps(report, indent=2), encoding="utf-8")
        print(f"Wrote JSON report: {args.json}")
    if args.md:
        write_markdown(args.md, report)
        print(f"Wrote Markdown report: {args.md}")


if __name__ == "__main__":
    main()
