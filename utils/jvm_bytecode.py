"""Pure-Python JVM .class bytecode reader for jars and directories.

Extracts:
- Exact SourceFile name
- Per-method LineNumberTable (bytecode pc -> Kotlin/Java source line)
- Exact invokevirtual / invokespecial / invokestatic / invokeinterface calls
- Exact getfield / getstatic / putfield / putstatic field accesses
- @RequiresApi / @TargetApi annotations on classes and methods (int or VERSION_CODES)
"""

from __future__ import annotations

import struct
import zipfile
from dataclasses import dataclass, field
from pathlib import Path
from typing import Dict, Iterator, List, Optional, Tuple, Union


@dataclass
class BytecodeCall:
    owner: str          # e.g. "android/telephony/TelephonyManager"
    name: str           # e.g. "getServiceState"
    descriptor: str     # e.g. "()Landroid/telephony/ServiceState;"
    kind: str           # "method" or "field"
    opcode: str         # "invokevirtual", "invokestatic", "getstatic", etc.
    class_name: str     # caller JVM class name
    caller_method: str  # caller method name + desc
    source_file: str    # e.g. "TelephonyManagerHelper.kt"
    line: Optional[int] # exact line from LineNumberTable
    class_requires_api: Optional[int] = None
    method_requires_api: Optional[int] = None


# Opcode -> (mnemonic, fixed_length_after_opcode_or_None_for_variable, ref_kind)
_OPCODE_REF: Dict[int, Tuple[str, str]] = {
    0xB2: ("getstatic", "field"),
    0xB3: ("putstatic", "field"),
    0xB4: ("getfield", "field"),
    0xB5: ("putfield", "field"),
    0xB6: ("invokevirtual", "method"),
    0xB7: ("invokespecial", "method"),
    0xB8: ("invokestatic", "method"),
    0xB9: ("invokeinterface", "method"),
}

# Fixed instruction lengths (including opcode byte) for JVM opcodes 0x00..0xFF
_OP_LEN: List[int] = [1] * 256
for _op in (0x10, 0x12, 0x15, 0x16, 0x17, 0x18, 0x19, 0x36, 0x37, 0x38, 0x39, 0x3A, 0xA9, 0xBC):
    _OP_LEN[_op] = 2
for _op in (
    0x11, 0x13, 0x14, 0x84, 0x99, 0x9A, 0x9B, 0x9C, 0x9D, 0x9E, 0x9F,
    0xA0, 0xA1, 0xA2, 0xA3, 0xA4, 0xA5, 0xA6, 0xA7, 0xA8,
    0xB2, 0xB3, 0xB4, 0xB5, 0xB6, 0xB7, 0xB8,
    0xBB, 0xBD, 0xC0, 0xC1, 0xC6, 0xC7,
):
    _OP_LEN[_op] = 3
_OP_LEN[0xC5] = 4  # multianewarray
for _op in (0xB9, 0xBA, 0xC8, 0xC9):  # invokeinterface, invokedynamic, goto_w, jsr_w
    _OP_LEN[_op] = 5


class _Reader:
    __slots__ = ("data", "pos")

    def __init__(self, data: bytes, pos: int = 0) -> None:
        self.data = data
        self.pos = pos

    def u1(self) -> int:
        v = self.data[self.pos]
        self.pos += 1
        return v

    def u2(self) -> int:
        v = struct.unpack_from(">H", self.data, self.pos)[0]
        self.pos += 2
        return v

    def u4(self) -> int:
        v = struct.unpack_from(">I", self.data, self.pos)[0]
        self.pos += 4
        return v

    def i4(self) -> int:
        v = struct.unpack_from(">i", self.data, self.pos)[0]
        self.pos += 4
        return v

    def read(self, n: int) -> bytes:
        b = self.data[self.pos : self.pos + n]
        self.pos += n
        return b

    def skip(self, n: int) -> None:
        self.pos += n


def _parse_requires_api_from_annotations(
    data: bytes, cp: List[Optional[Tuple]]
) -> Optional[int]:
    """Parse RuntimeVisible/InvisibleAnnotations to extract @RequiresApi value."""
    r = _Reader(data)
    if len(data) < 2:
        return None
    count = r.u2()
    found: Optional[int] = None

    def read_elem_value() -> Optional[int]:
        nonlocal found
        tag = chr(r.u1())
        if tag in ("B", "C", "I", "S", "Z", "D", "F", "J", "s"):
            idx = r.u2()
            entry = cp[idx] if idx < len(cp) else None
            if tag == "I" and entry and entry[0] == "int":
                return int(entry[1])
            return None
        if tag == "e":
            r.skip(4)  # type_name_index + const_name_index
            return None
        if tag == "c":
            r.skip(2)
            return None
        if tag == "@":
            _read_annotation()
            return None
        if tag == "[":
            num = r.u2()
            for _ in range(num):
                read_elem_value()
            return None
        return None

    def _read_annotation() -> None:
        nonlocal found
        type_idx = r.u2()
        type_entry = cp[type_idx] if type_idx < len(cp) else None
        desc = type_entry[1] if type_entry and type_entry[0] == "utf8" else ""
        is_req = desc in (
            "Landroidx/annotation/RequiresApi;",
            "Landroid/annotation/TargetApi;",
        )
        num_pairs = r.u2()
        for _ in range(num_pairs):
            name_idx = r.u2()
            name_entry = cp[name_idx] if name_idx < len(cp) else None
            ename = name_entry[1] if name_entry and name_entry[0] == "utf8" else ""
            val = read_elem_value()
            if is_req and ename in ("value", "api") and isinstance(val, int) and val > 0:
                if found is None or val > found:
                    found = val

    try:
        for _ in range(count):
            _read_annotation()
    except (IndexError, struct.error):
        return found
    return found


def _cp_utf8(cp: List[Optional[Tuple]], idx: int) -> str:
    if 0 < idx < len(cp):
        e = cp[idx]
        if e and e[0] == "utf8":
            return e[1]
    return ""


def _cp_class(cp: List[Optional[Tuple]], idx: int) -> str:
    if 0 < idx < len(cp):
        e = cp[idx]
        if e and e[0] == "class":
            return _cp_utf8(cp, e[1])
    return ""


def _cp_member_ref(cp: List[Optional[Tuple]], idx: int) -> Optional[Tuple[str, str, str]]:
    if 0 < idx < len(cp):
        e = cp[idx]
        if e and e[0] in ("field", "method", "imethod"):
            owner = _cp_class(cp, e[1])
            nat = cp[e[2]] if 0 < e[2] < len(cp) else None
            if nat and nat[0] == "nat":
                name = _cp_utf8(cp, nat[1])
                desc = _cp_utf8(cp, nat[2])
                return owner, name, desc
    return None


def _parse_line_number_table(data: bytes) -> List[Tuple[int, int]]:
    r = _Reader(data)
    n = r.u2()
    entries: List[Tuple[int, int]] = []
    for _ in range(n):
        pc = r.u2()
        line = r.u2()
        entries.append((pc, line))
    entries.sort(key=lambda x: x[0])
    return entries


def _lookup_line(lnt: List[Tuple[int, int]], pc: int) -> Optional[int]:
    if not lnt:
        return None
    line: Optional[int] = None
    for start_pc, ln in lnt:
        if start_pc > pc:
            break
        line = ln
    return line


def _scan_code_instructions(code: bytes) -> Iterator[Tuple[int, int, int]]:
    """Yield (pc, opcode, cp_index) for field/method reference opcodes."""
    n = len(code)
    pc = 0
    while pc < n:
        op = code[pc]
        if op in _OPCODE_REF:
            if pc + 2 < n:
                idx = (code[pc + 1] << 8) | code[pc + 2]
                yield pc, op, idx
            pc += _OP_LEN[op]
        elif op == 0xAA:  # tableswitch
            pad = (4 - ((pc + 1) % 4)) % 4
            base = pc + 1 + pad
            if base + 12 > n:
                break
            low, high = struct.unpack_from(">ii", code, base + 4)
            count = max(0, high - low + 1)
            pc = base + 12 + 4 * count
        elif op == 0xAB:  # lookupswitch
            pad = (4 - ((pc + 1) % 4)) % 4
            base = pc + 1 + pad
            if base + 8 > n:
                break
            npairs = struct.unpack_from(">i", code, base + 4)[0]
            pc = base + 8 + 8 * max(0, npairs)
        elif op == 0xC4:  # wide
            if pc + 1 >= n:
                break
            sub = code[pc + 1]
            pc += 6 if sub == 0x84 else 4
        else:
            pc += _OP_LEN[op]


def _parse_constant_pool(r: _Reader) -> List[Optional[Tuple]]:
    """Parse a JVM classfile constant pool starting immediately after minor/major version."""
    cp_count = r.u2()
    cp: List[Optional[Tuple]] = [None] * cp_count
    i = 1
    while i < cp_count:
        tag = r.u1()
        if tag == 1:  # Utf8
            ln = r.u2()
            cp[i] = ("utf8", r.read(ln).decode("utf-8", errors="replace"))
        elif tag == 3:  # Integer
            cp[i] = ("int", struct.unpack(">i", r.read(4))[0])
        elif tag == 4:  # Float
            r.skip(4)
            cp[i] = ("float",)
        elif tag in (5, 6):  # Long, Double (take 2 slots)
            r.skip(8)
            cp[i] = ("longdouble",)
            i += 1
        elif tag == 7:  # Class
            cp[i] = ("class", r.u2())
        elif tag == 8:  # String
            r.skip(2)
            cp[i] = ("string",)
        elif tag == 9:  # Fieldref
            cp[i] = ("field", r.u2(), r.u2())
        elif tag == 10:  # Methodref
            cp[i] = ("method", r.u2(), r.u2())
        elif tag == 11:  # InterfaceMethodref
            cp[i] = ("imethod", r.u2(), r.u2())
        elif tag == 12:  # NameAndType
            cp[i] = ("nat", r.u2(), r.u2())
        elif tag == 15:  # MethodHandle
            r.skip(3)
        elif tag == 16:  # MethodType
            r.skip(2)
        elif tag in (17, 18):  # Dynamic, InvokeDynamic
            r.skip(4)
        elif tag in (19, 20):  # Module, Package
            r.skip(2)
        i += 1
    return cp


def parse_class_bytes(raw: bytes) -> List[BytecodeCall]:
    """Parse one JVM .class byte blob and return all member reference calls."""
    r = _Reader(raw)
    if r.u4() != 0xCAFEBABE:
        return []
    r.skip(4)  # minor, major
    cp = _parse_constant_pool(r)

    r.skip(2)  # access_flags
    this_cls = _cp_class(cp, r.u2())
    r.skip(2)  # super_class
    iface_count = r.u2()
    r.skip(2 * iface_count)

    # Skip fields
    fields_count = r.u2()
    for _ in range(fields_count):
        r.skip(6)  # access, name, desc
        ac = r.u2()
        for _ in range(ac):
            r.skip(2)
            r.skip(r.u4())

    # Methods (store raw code + lnt + requires_api first, attach SourceFile later)
    methods_data: List[Tuple[str, bytes, List[Tuple[int, int]], Optional[int]]] = []
    methods_count = r.u2()
    for _ in range(methods_count):
        r.skip(2)  # access
        mname = _cp_utf8(cp, r.u2())
        mdesc = _cp_utf8(cp, r.u2())
        ac = r.u2()
        code_bytes = b""
        lnt: List[Tuple[int, int]] = []
        m_req_api: Optional[int] = None
        for _ in range(ac):
            aname = _cp_utf8(cp, r.u2())
            alen = r.u4()
            adata = r.read(alen)
            if aname == "Code":
                cr = _Reader(adata)
                cr.skip(4)  # max_stack, max_locals
                clen = cr.u4()
                code_bytes = cr.read(clen)
                ex_len = cr.u2()
                cr.skip(ex_len * 8)
                sub_ac = cr.u2()
                for _ in range(sub_ac):
                    saname = _cp_utf8(cp, cr.u2())
                    salen = cr.u4()
                    sadata = cr.read(salen)
                    if saname == "LineNumberTable":
                        lnt.extend(_parse_line_number_table(sadata))
            elif aname in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
                v = _parse_requires_api_from_annotations(adata, cp)
                if v is not None and (m_req_api is None or v > m_req_api):
                    m_req_api = v
        if code_bytes:
            lnt.sort(key=lambda x: x[0])
            methods_data.append((f"{mname}{mdesc}", code_bytes, lnt, m_req_api))

    # Class attributes (SourceFile, @RequiresApi)
    source_file = ""
    cls_req_api: Optional[int] = None
    cls_ac = r.u2()
    for _ in range(cls_ac):
        aname = _cp_utf8(cp, r.u2())
        alen = r.u4()
        adata = r.read(alen)
        if aname == "SourceFile" and alen == 2:
            sf_idx = struct.unpack(">H", adata)[0]
            source_file = _cp_utf8(cp, sf_idx)
        elif aname in ("RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations"):
            v = _parse_requires_api_from_annotations(adata, cp)
            if v is not None and (cls_req_api is None or v > cls_req_api):
                cls_req_api = v

    calls: List[BytecodeCall] = []
    for caller_method, code_bytes, lnt, m_req_api in methods_data:
        for pc, op, cp_idx in _scan_code_instructions(code_bytes):
            ref = _cp_member_ref(cp, cp_idx)
            if ref is None:
                continue
            owner, name, desc = ref
            mnemonic, kind = _OPCODE_REF[op]
            calls.append(
                BytecodeCall(
                    owner=owner,
                    name=name,
                    descriptor=desc,
                    kind=kind,
                    opcode=mnemonic,
                    class_name=this_cls,
                    caller_method=caller_method,
                    source_file=source_file,
                    line=_lookup_line(lnt, pc),
                    class_requires_api=cls_req_api,
                    method_requires_api=m_req_api,
                )
            )
    return calls


def iter_calls_from_jar(
    jar_path: Union[str, Path], package_prefix: str = ""
) -> Iterator[BytecodeCall]:
    """Iterate over all BytecodeCalls in a .jar file."""
    with zipfile.ZipFile(jar_path, "r") as zf:
        for info in zf.infolist():
            if not info.filename.endswith(".class"):
                continue
            if package_prefix and not info.filename.startswith(package_prefix):
                continue
            yield from parse_class_bytes(zf.read(info.filename))


def _parse_class_hierarchy_and_methods(
    raw: bytes,
) -> Optional[Tuple[str, str, List[str], List[str]]]:
    """Parse (this_class, super_class, interfaces, declared_method_keys) from one .class blob."""
    r = _Reader(raw)
    if len(raw) < 10 or r.u4() != 0xCAFEBABE:
        return None
    r.skip(4)  # minor, major
    cp = _parse_constant_pool(r)

    r.skip(2)  # access_flags
    this_cls = _cp_class(cp, r.u2())
    super_cls = _cp_class(cp, r.u2())
    iface_count = r.u2()
    interfaces: List[str] = []
    for _ in range(iface_count):
        iname = _cp_class(cp, r.u2())
        if iname:
            interfaces.append(iname)

    # Skip fields
    fields_count = r.u2()
    for _ in range(fields_count):
        r.skip(6)  # access, name, desc
        ac = r.u2()
        for _ in range(ac):
            r.skip(2)
            r.skip(r.u4())

    # Declared methods (skip <clinit>)
    declared_method_keys: List[str] = []
    methods_count = r.u2()
    for _ in range(methods_count):
        r.skip(2)  # access
        mname = _cp_utf8(cp, r.u2())
        mdesc = _cp_utf8(cp, r.u2())
        ac = r.u2()
        for _ in range(ac):
            r.skip(2)
            r.skip(r.u4())
        if mname and mname != "<clinit>":
            declared_method_keys.append(f"{mname}{mdesc}")

    return this_cls, super_cls, interfaces, declared_method_keys


def iter_class_hierarchies_and_methods(
    jar_path: Union[str, Path], package_prefix: str = ""
) -> Iterator[Tuple[str, str, List[str], List[str]]]:
    """Yield (this_class, super_class, interfaces, declared_method_keys) for classes in a jar.

    Each entry in `declared_method_keys` is a JVM `"name(desc)ret"` string, excluding `<clinit>`.
    """
    with zipfile.ZipFile(jar_path, "r") as zf:
        for info in zf.infolist():
            if not info.filename.endswith(".class"):
                continue
            if package_prefix and not info.filename.startswith(package_prefix):
                continue
            parsed = _parse_class_hierarchy_and_methods(zf.read(info.filename))
            if parsed is not None:
                yield parsed
