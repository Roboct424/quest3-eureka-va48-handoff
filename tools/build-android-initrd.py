#!/usr/bin/env python3
"""Reference Quest 3 eureka initrd builder (public copy of the local tool).

Starts from our stock boot+vendor ramdisk merged with Quest 3 bootconfig.
Replaces all kernel modules with fresh v4 target modules + r73 helpers,
adds the r73 observer (dummy r70-payload only: bootconfig deliberately has
no androidboot.init_rc, so Android will load its normal init.rc set).

Inputs are NOT bundled in this repository. This file is the as-used builder
with local paths made configurable. See docs/REPRODUCING.md. Environment:
  Q3_WORKSPACE             working tree containing state/gate4 and upstream/
  Q3_STATE_DIR             defaults to <workspace>/state/gate4
  Q3_STAGE_MODULES_DIR     defaults to ~/quest3/android-initrd-stage/lib/modules
  OBS                      compiled observer binary
  Q3_PAYLOAD_HEADER        defaults to <workspace>/upstream/quest3s-el1-kexec/lab/r73/observer/payload_names.h
  OUT                      output cpio.gz, defaults to <state>/android-candidate.cpio.gz
"""
from pathlib import Path
from collections import OrderedDict
import gzip
import hashlib
import os
import re
import zlib

WS = Path(os.environ.get("Q3_WORKSPACE", str(Path(__file__).resolve().parents[1])))
G4 = Path(os.environ.get("Q3_STATE_DIR", str(WS / "state/gate4")))
STAGE = Path(os.environ.get("Q3_STAGE_MODULES_DIR",
                            str(Path.home() / "quest3/android-initrd-stage/lib/modules")))
VER = STAGE / "5.10.246-va48-H2O"
BASE = G4 / "base-stock-ramdisk-combined.cpio.gz"
OUT = Path(os.environ.get("OUT", str(G4 / "android-candidate.cpio.gz")))
OBS = Path(os.environ.get("OBS",
                          str(Path.home() / "quest3/r73-build/android-init-r73-acm")))
PAYLOAD_HEADER = Path(os.environ.get(
    "Q3_PAYLOAD_HEADER",
    str(WS / "upstream/quest3s-el1-kexec/lab/r73/observer/payload_names.h")))
RUN_ID = b"q3r73a"


def parse_cpio(cpio: bytes):
    off = 0
    entries = OrderedDict()
    trailer = None
    while off + 110 <= len(cpio):
        h = cpio[off:off + 110]
        if h[:6] != b"070701":
            # allow final zero padding after the trailer only
            if trailer is not None and not any(cpio[off:]):
                break
            raise SystemExit(f"bad magic at {off}: {h[:6]!r}")
        f = [int(h[6 + i * 8:14 + i * 8], 16) for i in range(13)]
        size, namesize = f[6], f[11]
        name = cpio[off + 110:off + 110 + namesize - 1].decode("utf-8", "replace")
        ds = (off + 110 + namesize + 3) & ~3
        end = (ds + size + 3) & ~3
        raw = cpio[off:end]
        if name == "TRAILER!!!":
            trailer = raw
            break
        entries[name] = {"raw": raw, "header": h, "fields": f, "data": cpio[ds:ds + size]}
        off = end
    if trailer is None:
        raise SystemExit("no cpio trailer")
    return entries, trailer


def entry_from_existing(ent, data=None):
    if data is None:
        return ent["raw"]
    h = bytearray(ent["header"])
    old_size = len(ent["data"])
    if len(data) != old_size:
        # newc filesize field is field 6, 8 hex chars starting at 6+6*8=54
        h[54:62] = f"{len(data):08x}".encode()
    ds_rel = (110 + ent["fields"][11] + 3) & ~3
    return bytes(h) + ent["raw"][110:ds_rel] + data + b"\0" * ((4 - len(data) % 4) % 4)


def make_entry(name, data, mode, ino):
    nb = name.encode() + b"\0"
    fields = [ino, 0o100000 | mode, 0, 0, 1, 0, len(data), 0, 0, 0, 0, len(nb), 0]
    h = b"070701" + b"".join(f"{x:08x}".encode() for x in fields)
    return h + nb + b"\0" * ((4 - (len(h) + len(nb)) % 4) % 4) + data + b"\0" * ((4 - len(data) % 4) % 4)


def main():
    blob = BASE.read_bytes()
    d = zlib.decompressobj(31)
    cpio = d.decompress(blob)
    tail = d.unused_data
    assert d.eof and tail, "expected gzip + bootconfig tail"
    entries, trailer = parse_cpio(cpio)
    print("base entries", len(entries), "cpio", len(cpio), "tail", len(tail))

    # Drop stock flat /lib/modules files; keep the lib/modules directory entry.
    for n in list(entries):
        if n.startswith("lib/modules/") or n == "lib/modules":
            if n == "lib/modules":
                continue
            del entries[n]
    next_ino = max(e["fields"][0] for e in entries.values()) + 1

    def add(name, data, mode=0o644):
        nonlocal next_ino
        if name in entries:
            entries[name] = {"raw": entry_from_existing(entries[name], data), "header": entries[name]["header"],
                             "fields": entries[name]["fields"], "data": data}
            # keep header consistent for later replacements
            entries[name]["header"] = entries[name]["raw"][:110]
        else:
            entries[name] = {"raw": make_entry(name, data, mode, next_ino), "header": None,
                             "fields": None, "data": data}
            next_ino += 1

    load = [x.strip() for x in (G4 / "modules.load.quest3-candidate.txt").read_text().splitlines() if x.strip()]
    for name in load:
        p = VER / name
        if not p.exists():
            raise SystemExit(f"missing target module {p}")
        add("lib/modules/" + name, p.read_bytes(), 0o644)
    for f in sorted(STAGE.glob("modules.*")):
        if f.is_file():
            add("lib/modules/" + f.name, f.read_bytes(), 0o644)
    # Observer tokenizes these with strtok_r(list, "\n", ...): CR would stay in
    # the module filename ("ufs_qcom.ko\r" -> ENOENT) and the whole sequence
    # silently fails. Force LF bytes regardless of the Windows source files.
    add("lib/modules/modules.load",
        (G4 / "modules.load.quest3-candidate.txt").read_bytes().replace(b"\r\n", b"\n").replace(b"\r", b"\n"), 0o644)
    add("lib/modules/modules.options",
        (G4 / "modules.options.quest3-candidate.txt").read_bytes().replace(b"\r\n", b"\n").replace(b"\r", b"\n"), 0o644)
    for name in ("r73_xnscan.ko", "r73_xnscan2.ko", "r73_nosuspend.ko", "r73_compat_config.ko"):
        add("lib/modules/" + name, (G4 / "helpers" / name).read_bytes(), 0o644)
    # Quest3: observer late-loads this after zygote (its probe needs TrustZone).
    add("lib/modules/sensorlock.ko", (VER / "sensorlock.ko").read_bytes(), 0o644)
    add("lib/modules/wlan.ko", (G4 / "helpers" / "wlan.ko").read_bytes(), 0o644)
    # H2Omeow r73_btf.ko: /sys/kernel/btf/vmlinux for orchestrator BPF.

    add("r49-init", OBS.read_bytes(), 0o755)
    add("r49-run-id", RUN_ID, 0o444)

    # observer_setup() does mount("tmpfs", "/r49-observer", ...) without
    # mkdir, so this mountpoint must exist in the initramfs root.
    if "r49-observer" not in entries:
        nb = b"r49-observer\0"
        fields = [next_ino, 0o040700, 0, 0, 2, 0, 0, 0, 0, 0, 0, len(nb), 0]
        next_ino += 1
        h = b"070701" + b"".join(f"{x:08x}".encode() for x in fields)
        entries["r49-observer"] = {"raw": h + nb + b"\0" * ((4 - (len(h) + len(nb)) % 4) % 4),
                                   "header": h, "fields": fields, "data": b""}

    text = PAYLOAD_HEADER.read_text()
    names = re.findall(r'"([^"]+)"', text)
    names = [n for n in names if n not in ("C", "C++")]
    print("payload names", len(names))
    # These are only staging-gate placeholders. androidboot.init_rc is NOT set.
    fstab = entries.get("first_stage_ramdisk/fstab.eureka", {}).get("data", b"dummy\n")
    persist = entries.get("first_stage_ramdisk/fstab.persist", {}).get("data", b"dummy\n")
    if "r70-payload" not in entries:
        # directory entry, generated directly (type 040000)
        nb = b"r70-payload\0"
        fields = [next_ino, 0o040755, 0, 0, 2, 0, 0, 0, 0, 0, 0, len(nb), 0]
        next_ino += 1
        h = b"070701" + b"".join(f"{x:08x}".encode() for x in fields)
        entries["r70-payload"] = {"raw": h + nb + b"\0" * ((4 - (len(h) + len(nb)) % 4) % 4),
                                   "header": h, "fields": fields, "data": b""}
    for i, n in enumerate(names):
        if n == "fstab.panther":
            data = fstab
        elif n == "fstab.persist":
            data = persist
        else:
            data = b"dummy\n"
        add("r70-payload/" + n, data, 0o444)
        if i < 3:
            print(" payload", n, len(data))

    body = b"".join(e["raw"] for e in entries.values()) + trailer
    gz = gzip.compress(body, compresslevel=9, mtime=0)
    OUT.write_bytes(gz + tail)
    print("entries", len(entries), "cpio", len(body), "gzip", len(gz) + len(tail))
    print("sha256", hashlib.sha256(gz + tail).hexdigest())
    # verify tail and reparse
    d2 = zlib.decompressobj(31)
    cpio2 = d2.decompress(gz + tail)
    assert d2.eof and d2.unused_data == tail and cpio2 == body
    e2, _ = parse_cpio(cpio2)
    print("reparsed entries", len(e2), "r49-init", len(e2["r49-init"]["data"]))
    print("r70 payload entries", sum(1 for n in e2 if n.startswith("r70-payload/")))


if __name__ == "__main__":
    main()
