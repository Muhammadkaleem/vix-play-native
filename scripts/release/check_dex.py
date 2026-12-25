#!/usr/bin/env python3
"""
Refuse a bundle or APK whose dex code D8 may have miscompiled: any method that takes arguments and
uses more than 256 registers. Also refuse one of our own methods that is too long for Android to
compile.

Why registers: Dalvik keeps a method's arguments in its last registers. Past 256 registers the last argument
sits above v255, which most instructions can't address, so D8 must copy it down first. In 3.4.7 (85)
D8 9.2.14 (release mode) copied the wrong argument there in PlayerScreen; ART's verifier then
rejected the class (java.lang.VerifyError) and every way into the player crashed. Debug builds were
fine, so only the release build showed it.

Why length: ART never compiles a method of more than 10,000 code units; it is interpreted, many times
slower, on every phone. PlayerScreen was at 10,415 in 3.6.2, so every update of the player ran that way.

    python3 scripts/release/check_dex.py app/build/outputs/bundle/playRelease/app-play-release.aab
    python3 scripts/release/check_dex.py --list app.apk     # also list the largest and longest methods

Exit status 1 when a method crosses the line (or one of ours comes within 32 registers of it).
Standard-library Python only; reads the dex format directly.
"""
import struct
import sys
import zipfile

LIMIT = 256          # registers; a method above this with arguments has one above v255
OUR_MARGIN = 32      # our own code must stay this far under it: it grows with every feature
OUR_PACKAGE = "Lcom/devbytes/"
CODE_LIMIT = 10_000  # code units; ART's huge-method threshold, above which it never compiles
OUR_CODE_LIMIT = 9_000
# R8 merges classes, so our code can end up in a library's class (PlayerScreen in ContextCompat in
# 3.6.2): these are recognised by name wherever they are.
OUR_METHODS = ("PlayerScreen", "PlayerHud", "DashboardScreen", "VixPlayNavGraph")


def uleb(data, pos):
    result = shift = 0
    while True:
        b = data[pos]
        pos += 1
        result |= (b & 0x7F) << shift
        if b < 0x80:
            return result, pos
        shift += 7


def mutf8(data, off):
    """A string_data_item: uleb128 length, then (modified) UTF-8 up to a NUL."""
    _, pos = uleb(data, off)
    end = data.index(b"\0", pos)
    return data[pos:end].decode("utf-8", "replace")


def methods(dex):
    """Yields (class descriptor, method name, registers, ins, code units) for every method with code."""
    (string_ids_size, string_ids_off, type_ids_size, type_ids_off) = struct.unpack_from("<4I", dex, 56)
    (method_ids_size, method_ids_off, class_defs_size, class_defs_off) = struct.unpack_from("<4I", dex, 88)

    def string(i):
        return mutf8(dex, struct.unpack_from("<I", dex, string_ids_off + 4 * i)[0])

    def type_name(i):
        return string(struct.unpack_from("<I", dex, type_ids_off + 4 * i)[0])

    for c in range(class_defs_size):
        base = class_defs_off + 32 * c
        class_idx = struct.unpack_from("<I", dex, base)[0]
        class_data_off = struct.unpack_from("<I", dex, base + 24)[0]
        if not class_data_off:
            continue
        pos = class_data_off
        static_fields, pos = uleb(dex, pos)
        instance_fields, pos = uleb(dex, pos)
        direct, pos = uleb(dex, pos)
        virtual, pos = uleb(dex, pos)
        for _ in range(static_fields + instance_fields):
            _, pos = uleb(dex, pos)
            _, pos = uleb(dex, pos)
        for count in (direct, virtual):
            method_idx = 0
            for _ in range(count):
                diff, pos = uleb(dex, pos)
                _, pos = uleb(dex, pos)        # access flags
                code_off, pos = uleb(dex, pos)
                method_idx += diff
                if not code_off:
                    continue
                registers, ins = struct.unpack_from("<HH", dex, code_off)
                length = struct.unpack_from("<I", dex, code_off + 12)[0]
                name_idx = struct.unpack_from("<I", dex, method_ids_off + 8 * method_idx + 4)[0]
                yield type_name(class_idx), string(name_idx), registers, ins, length


def dex_files(path):
    with zipfile.ZipFile(path) as z:
        for n in z.namelist():
            if n.endswith(".dex"):
                yield n, z.read(n)


def check(path, listing=False):
    problems = []
    largest = []
    longest = []
    for name, dex in dex_files(path):
        for cls, method, registers, ins, length in methods(dex):
            ours = cls.startswith(OUR_PACKAGE) or method in OUR_METHODS
            largest.append((registers, ins, cls, method))
            if ours:
                longest.append((length, cls, method))
                if length > OUR_CODE_LIMIT and method != "<clinit>":
                    problems.append(f"{cls}->{method}: {length} code units; over {CODE_LIMIT} Android never "
                                    f"compiles it — move part of it into its own function ({name})")
            if ins and registers > LIMIT:
                problems.append(f"{cls}->{method}: {registers} registers, {ins} arguments ({name})")
            elif ours and registers > LIMIT - OUR_MARGIN:
                problems.append(f"{cls}->{method}: {registers} registers, close to {LIMIT} — "
                                f"split it before it crosses ({name})")
    if listing:
        for registers, ins, cls, method in sorted(largest, reverse=True)[:15]:
            print(f"  {registers:5d} registers  {ins:3d} args  {cls}->{method}")
        for length, cls, method in sorted(longest, reverse=True)[:8]:
            print(f"  {length:5d} code units  {cls}->{method}")
    return problems


def main(argv):
    listing = "--list" in argv
    paths = [a for a in argv if a != "--list"]
    if not paths:
        print(__doc__.strip().split("\n\n")[2], file=sys.stderr)
        return 2
    failed = False
    for path in paths:
        problems = check(path, listing)
        if problems:
            failed = True
            print(f"{path}: methods D8 may miscompile or Android never compiles (see scripts/release/check_dex.py):")
            for p in problems:
                print(f"  {p}")
        else:
            print(f"{path}: OK — no method with arguments above {LIMIT} registers, none of ours above {OUR_CODE_LIMIT} code units")
    return 1 if failed else 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
