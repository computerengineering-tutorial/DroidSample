"""Shared loader for Android SDK api-versions.xml.

Auto-discovers the highest installed Android platform under ANDROID_HOME /
ANDROID_SDK_ROOT / ~/Android/Sdk and indexes every class, method, field,
inheritance edge, and SDK version code mapping.
"""

from __future__ import annotations

import os
import re
import xml.etree.ElementTree as ET
from dataclasses import dataclass, field
from pathlib import Path
from typing import Dict, List, Optional, Set, Tuple

# Official Build.VERSION_CODES names (API 1..36)
VERSION_CODE_NAMES: Dict[int, str] = {
    1: "BASE",
    2: "BASE_1_1",
    3: "CUPCAKE",
    4: "DONUT",
    5: "ECLAIR",
    6: "ECLAIR_0_1",
    7: "ECLAIR_MR1",
    8: "FROYO",
    9: "GINGERBREAD",
    10: "GINGERBREAD_MR1",
    11: "HONEYCOMB",
    12: "HONEYCOMB_MR1",
    13: "HONEYCOMB_MR2",
    14: "ICE_CREAM_SANDWICH",
    15: "ICE_CREAM_SANDWICH_MR1",
    16: "JELLY_BEAN",
    17: "JELLY_BEAN_MR1",
    18: "JELLY_BEAN_MR2",
    19: "KITKAT",
    20: "KITKAT_WATCH",
    21: "LOLLIPOP",
    22: "LOLLIPOP_MR1",
    23: "M",
    24: "N",
    25: "N_MR1",
    26: "O",
    27: "O_MR1",
    28: "P",
    29: "Q",
    30: "R",
    31: "S",
    32: "S_V2",
    33: "TIRAMISU",
    34: "UPSIDE_DOWN_CAKE",
    35: "VANILLA_ICE_CREAM",
    36: "BAKLAVA",
}

VERSION_NAME_TO_INT: Dict[str, int] = {v: k for k, v in VERSION_CODE_NAMES.items()}

# Default UI / Layout / Graphics-UI packages excluded when focusing on non-UI capabilities
DEFAULT_UI_EXCLUDED_PREFIXES: Tuple[str, ...] = (
    "android/view/",
    "android/widget/",
    "android/inputmethodservice/",
    "android/transition/",
    "android/graphics/drawable/",
    "android/graphics/text/",
    "android/graphics/fonts/",
    "android/graphics/pdf/",
    "android/text/style/",
    "android/text/method/",
    "android/text/format/",
    "android/animation/",
    "android/R",
    "android/window/",
    "android/app/Dialog",
    "android/app/AlertDialog",
    "android/app/DatePickerDialog",
    "android/app/TimePickerDialog",
    "android/app/ProgressDialog",
    "android/app/Presentation",
    "android/app/ActionBar",
    "android/app/Fragment",
    "android/app/ListActivity",
    "android/app/ListFragment",
    "android/app/DialogFragment",
    "android/app/TabActivity",
    "android/app/ActivityGroup",
    "android/app/ExpandableListActivity",
    "android/app/LauncherActivity",
    "android/app/Preference",
    "android/preference/",
    "android/opengl/",
    "android/webkit/",
)


@dataclass
class MemberInfo:
    name: str
    since: int
    deprecated: Optional[int] = None
    removed: Optional[int] = None
    sdks: Optional[str] = None


@dataclass
class ClassInfo:
    name: str  # internal JVM name, e.g. "android/telephony/TelephonyManager"
    since: int = 1
    deprecated: Optional[int] = None
    removed: Optional[int] = None
    extends: Optional[str] = None
    implements: List[str] = field(default_factory=list)
    methods: Dict[str, MemberInfo] = field(default_factory=dict)  # key: "name(desc)ret"
    fields: Dict[str, MemberInfo] = field(default_factory=dict)   # key: "FIELD_NAME"

    @property
    def package(self) -> str:
        idx = self.name.rfind("/")
        return self.name[:idx].replace("/", ".") if idx != -1 else ""

    @property
    def fqn(self) -> str:
        return self.name.replace("/", ".").replace("$", ".")


def find_default_api_versions_xml() -> Path:
    candidates: List[Path] = []
    for env in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(env)
        if val:
            candidates.append(Path(val))
    candidates.append(Path.home() / "Android" / "Sdk")

    found: List[Tuple[int, Path]] = []
    for sdk_root in candidates:
        platforms = sdk_root / "platforms"
        if not platforms.is_dir():
            continue
        for child in platforms.iterdir():
            m = re.fullmatch(r"android-(\d+)", child.name)
            if not m:
                continue
            api_xml = child / "data" / "api-versions.xml"
            if api_xml.is_file():
                found.append((int(m.group(1)), api_xml))

    if not found:
        raise FileNotFoundError(
            "Could not find data/api-versions.xml in ANDROID_HOME, ANDROID_SDK_ROOT, "
            "or ~/Android/Sdk/platforms/android-*"
        )
    found.sort(key=lambda item: item[0], reverse=True)
    return found[0][1]


def _parse_int_attr(raw: Optional[str]) -> Optional[int]:
    if not raw:
        return None
    # Handle extension notation like "36" or "33.0"
    try:
        return int(raw.split(".")[0])
    except ValueError:
        return None


def _parse_since(raw: Optional[str], default: int) -> int:
    val = _parse_int_attr(raw)
    return val if val is not None else default


class ApiDatabase:
    """In-memory index of Android SDK api-versions.xml."""

    def __init__(self, xml_path: Optional[Path] = None) -> None:
        self.xml_path = Path(xml_path) if xml_path else find_default_api_versions_xml()
        self.classes: Dict[str, ClassInfo] = {}
        self._load()

    def _load(self) -> None:
        tree = ET.parse(self.xml_path)
        root = tree.getroot()
        for cls_el in root.findall("class"):
            cname = cls_el.attrib.get("name", "")
            if not cname:
                continue
            cls_since = _parse_since(cls_el.attrib.get("since"), 1)
            ci = ClassInfo(
                name=cname,
                since=cls_since,
                deprecated=_parse_int_attr(cls_el.attrib.get("deprecated")),
                removed=_parse_int_attr(cls_el.attrib.get("removed")),
            )
            for child in cls_el:
                tag = child.tag
                if tag == "extends":
                    ci.extends = child.attrib.get("name")
                elif tag == "implements":
                    iname = child.attrib.get("name")
                    if iname:
                        ci.implements.append(iname)
                elif tag == "method":
                    mname = child.attrib.get("name", "")
                    if mname:
                        ci.methods[mname] = MemberInfo(
                            name=mname,
                            since=_parse_since(child.attrib.get("since"), cls_since),
                            deprecated=_parse_int_attr(child.attrib.get("deprecated")),
                            removed=_parse_int_attr(child.attrib.get("removed")),
                            sdks=child.attrib.get("sdks"),
                        )
                elif tag == "field":
                    fname = child.attrib.get("name", "")
                    if fname:
                        ci.fields[fname] = MemberInfo(
                            name=fname,
                            since=_parse_since(child.attrib.get("since"), cls_since),
                            deprecated=_parse_int_attr(child.attrib.get("deprecated")),
                            removed=_parse_int_attr(child.attrib.get("removed")),
                            sdks=child.attrib.get("sdks"),
                        )
            self.classes[cname] = ci

    def lookup_class_since(self, internal_name: str) -> Optional[Tuple[int, ClassInfo]]:
        ci = self.classes.get(internal_name)
        if not ci:
            return None
        return ci.since, ci

    def lookup_method_since(
        self, owner: str, method_name: str, descriptor: str
    ) -> Optional[Tuple[int, str, MemberInfo]]:
        """Look up method API level, walking superclass & interface hierarchy."""
        key = f"{method_name}{descriptor}"
        visited: Set[str] = set()
        queue: List[str] = [owner]
        while queue:
            cur = queue.pop(0)
            if cur in visited:
                continue
            visited.add(cur)
            ci = self.classes.get(cur)
            if not ci:
                continue
            mi = ci.methods.get(key)
            if mi is not None:
                return max(mi.since, ci.since), cur, mi
            if ci.extends:
                queue.append(ci.extends)
            for iface in ci.implements:
                queue.append(iface)
        return None

    def lookup_field_since(
        self, owner: str, field_name: str
    ) -> Optional[Tuple[int, str, MemberInfo]]:
        """Look up field API level, walking superclass & interface hierarchy."""
        visited: Set[str] = set()
        queue: List[str] = [owner]
        while queue:
            cur = queue.pop(0)
            if cur in visited:
                continue
            visited.add(cur)
            ci = self.classes.get(cur)
            if not ci:
                continue
            fi = ci.fields.get(field_name)
            if fi is not None:
                return max(fi.since, ci.since), cur, fi
            if ci.extends:
                queue.append(ci.extends)
            for iface in ci.implements:
                queue.append(iface)
        return None

    # Known Android SDK classes where api-versions.xml retains a pre-insertion <extends>
    # even though a superclass was inserted in a later API level.
    KNOWN_SUPERCLASS_FALLBACKS: Dict[str, Tuple[str, ...]] = {
        "android/os/Bundle": ("android/os/BaseBundle",),
        "android/view/accessibility/AccessibilityEvent": ("android/view/accessibility/AccessibilityRecord",),
        "android/database/CursorWindow": ("android/database/sqlite/SQLiteClosable",),
    }

    def find_active_member_on_super(
        self, owner: str, kind: str, member_key: str
    ) -> Optional[str]:
        """Return superclass/interface internal name if a non-removed member exists there.

        Handles Android SDK APIs marked `removed="N"` on a subclass solely because
        they were hoisted to a superclass (e.g. `Bundle.getString` -> `BaseBundle`,
        `AccessibilityEvent.getText` -> `AccessibilityRecord`,
        `CursorWindow.close` -> `SQLiteClosable`).
        """
        start_ci = self.classes.get(owner)
        if not start_ci:
            return None
        queue: List[str] = list(self.KNOWN_SUPERCLASS_FALLBACKS.get(owner, ()))
        if start_ci.extends:
            queue.append(start_ci.extends)
        queue.extend(start_ci.implements)
        visited: Set[str] = {owner}
        while queue:
            cur = queue.pop(0)
            if cur in visited:
                continue
            visited.add(cur)
            ci = self.classes.get(cur)
            if not ci:
                continue
            members = ci.methods if kind == "method" else ci.fields
            mi = members.get(member_key)
            if mi is not None and mi.removed is None and ci.removed is None:
                return cur
            queue.extend(self.KNOWN_SUPERCLASS_FALLBACKS.get(cur, ()))
            if ci.extends:
                queue.append(ci.extends)
            for iface in ci.implements:
                queue.append(iface)
        return None


def parse_return_type(descriptor: str) -> Optional[str]:
    """Extract internal JVM class name of a method descriptor's return type.

    Example: '(Ljava/lang/String;)Landroid/net/NetworkCapabilities;'
             -> 'android/net/NetworkCapabilities'
    Returns None for primitives, void, or arrays of primitives.
    """
    idx = descriptor.rfind(")")
    if idx == -1:
        return None
    ret = descriptor[idx + 1 :]
    while ret.startswith("["):
        ret = ret[1:]
    if ret.startswith("L") and ret.endswith(";"):
        return ret[1:-1]
    return None


def _decode_single_type(desc: str, pos: int) -> Tuple[str, int]:
    ch = desc[pos]
    prim = {
        "V": "Unit",
        "Z": "Boolean",
        "B": "Byte",
        "C": "Char",
        "S": "Short",
        "I": "Int",
        "J": "Long",
        "F": "Float",
        "D": "Double",
    }
    if ch in prim:
        return prim[ch], pos + 1
    if ch == "[":
        inner, nxt = _decode_single_type(desc, pos + 1)
        return f"Array<{inner}>", nxt
    if ch == "L":
        end = desc.index(";", pos)
        full = desc[pos + 1 : end]
        short = full.rsplit("/", 1)[-1].replace("$", ".")
        return short, end + 1
    return ch, pos + 1


def format_method_signature(jvm_method_key: str) -> str:
    """Convert 'foo(Ljava/lang/String;I)Landroid/os/Bundle;' -> 'foo(String, Int): Bundle'."""
    paren = jvm_method_key.find("(")
    close = jvm_method_key.find(")")
    if paren == -1 or close == -1:
        return jvm_method_key
    name = jvm_method_key[:paren]
    params_raw = jvm_method_key[paren + 1 : close]
    ret_raw = jvm_method_key[close + 1 :]
    params: List[str] = []
    pos = 0
    while pos < len(params_raw):
        t, pos = _decode_single_type(params_raw, pos)
        params.append(t)
    ret, _ = _decode_single_type(ret_raw, 0) if ret_raw else ("Unit", 0)
    return f"{name}({', '.join(params)}): {ret}"


def version_label(api_level: int) -> str:
    name = VERSION_CODE_NAMES.get(api_level)
    if name:
        return f"API {api_level} (Build.VERSION_CODES.{name})"
    return f"API {api_level}"


def is_ui_excluded(internal_name: str, extra_excludes: Tuple[str, ...] = ()) -> bool:
    for prefix in DEFAULT_UI_EXCLUDED_PREFIXES:
        if internal_name.startswith(prefix):
            return True
    for prefix in extra_excludes:
        if internal_name.startswith(prefix):
            return True
    return False
