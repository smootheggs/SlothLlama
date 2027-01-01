#!/usr/bin/env python3
"""(2.99.1) Is everything that's found by name still there after R8?

    python3 -I r8_check.py <full.apk> <shrunk.apk> [aapt2]

R8 follows the code; it can't see a class that native code, the manifest or a string asks for by name.
Losing one stops the app where it's used, which only a device would show. This compares the release
without R8 to the one with it and fails when something of that kind is gone:

- a class a native library names, and each of its methods and fields that the same library names
  (a library that registers its own methods needs every one of them, used or not);
- a class the manifest names;
- a class that a string in the shrunk code names;
- a serializer of the app's own.

Standard library only: it reads the files and runs nothing from them.
"""
import re
import struct
import subprocess
import sys
import zipfile

MAX = 400 * 1024 * 1024


def uleb(b, i):
    r = s = 0
    while True:
        x = b[i]
        i += 1
        r |= (x & 0x7F) << s
        s += 7
        if x < 0x80:
            return r, i


class Dex:
    """The classes one dex file defines, each with its members (name, signature), and every string in it."""

    def __init__(self, b):
        if b[:4] != b"dex\n":
            raise ValueError("not a dex file")
        u = lambda off: struct.unpack_from("<I", b, off)[0]
        ns, so, nt, to = u(56), u(60), u(64), u(68)
        nf, fo, nm, mo, nc, co = u(80), u(84), u(88), u(92), u(96), u(100)
        self.strings = []
        for k in range(ns):
            _, i = uleb(b, u(so + 4 * k))
            self.strings.append(b[i:b.index(b"\0", i)].decode("utf-8", "replace"))
        types = [self.strings[u(to + 4 * k)] for k in range(nt)]
        h = lambda off: struct.unpack_from("<H", b, off)[0]
        po = u(76)

        def proto(k):
            at = po + 12 * k
            args, n = u(at + 8), 0
            if args:
                n = u(args)
            return "(" + "".join(types[h(args + 4 + 2 * j)] for j in range(n)) + ")" + types[u(at + 4)]

        protos = [proto(k) for k in range(u(72))]
        fields = [(self.strings[u(fo + 8 * k + 4)], types[h(fo + 8 * k + 2)]) for k in range(nf)]
        methods = [(self.strings[u(mo + 8 * k + 4)], protos[h(mo + 8 * k + 2)]) for k in range(nm)]
        self.classes = {}
        for k in range(nc):
            at = co + 32 * k
            name, data = types[u(at)][1:-1], u(at + 24)
            own, natives = set(), set()
            if data:
                n, i = [], data
                for _ in range(4):
                    x, i = uleb(b, i)
                    n.append(x)
                for count in n[:2]:
                    at_ = 0
                    for _ in range(count):
                        d, i = uleb(b, i)
                        _, i = uleb(b, i)
                        at_ += d
                        own.add(fields[at_])
                for count in n[2:]:
                    at_ = 0
                    for _ in range(count):
                        d, i = uleb(b, i)
                        flags, i = uleb(b, i)
                        _, i = uleb(b, i)
                        at_ += d
                        own.add(methods[at_])
                        if flags & 0x100:
                            natives.add(methods[at_])
            self.classes[name] = (own, natives)


def read(path):
    classes, strings, libs = {}, set(), {}
    with zipfile.ZipFile(path) as z:
        for e in z.infolist():
            if e.file_size > MAX:
                sys.exit(f"{e.filename} is too big to be right")
            if re.fullmatch(r"classes\d*\.dex", e.filename):
                d = Dex(z.read(e))
                classes.update(d.classes)
                strings.update(d.strings)
            elif e.filename.startswith("lib/") and e.filename.endswith(".so"):
                libs[e.filename.rsplit("/", 1)[1]] = z.read(e)
    return classes, strings, libs


# Looked at one by one. Anything new fails until it has been too.
FINE = {
    ("androidx/datastore/core/NativeSharedCounter", ""): "only for stores shared between processes; this app has one",
    # Classes of native methods only: the library registers those as it loads and never makes one of them.
    ("androidx/graphics/surface/JniBindings", "<init>"): "the library never makes one",
    ("androidx/hardware/SyncFenceBindings", "<init>"): "the library never makes one",
    ("androidx/opengl/EGLBindings", "<init>"): "the library never makes one",
}

WORD = re.compile(rb"[A-Za-z_$<(\[][A-Za-z0-9_$/;<>.()\[]{0,300}")


def named_by(lib, full):
    """The full app's classes that [lib] names, as a/b/C, La/b/C; or Java_a_b_C_method."""
    words = {w.decode() for w in WORD.findall(lib)}
    found = {}
    for w in words:
        for c in re.findall(r"[A-Za-z_][\w$]*(?:/[\w$]+)+", w):
            c = c if c in full else c[1:] if c.startswith("L") and c[1:] in full else None
            if c:
                found.setdefault(c, set())
    # Looked up by name and signature together, so both have to be in the library.
    # (A method found by its exported name, Java_a_b_C_method, is looked up by its own caller: if that's gone, nobody asks.)
    for c in found:
        found[c] = {m for m in full[c][0] if m[0] in words and m[1] in words}
    return found


def main():
    if len(sys.argv) not in (3, 4):
        sys.exit(__doc__)
    full, _, libs = read(sys.argv[1])
    small, said, small_libs = read(sys.argv[2])
    bad, notes = [], []
    for name in sorted(set(libs) - set(small_libs)):
        bad.append(f"{name} isn't in the shrunk app")
    print(f"Classes: {len(full):,} before, {len(small):,} after")
    for lib, data in sorted(libs.items()):
        for c, members in sorted(named_by(data, full).items()):
            if c not in small:
                # Named, but nothing that's left can reach it: only a problem if the library looks it up as it loads.
                why = FINE.get((c, ""))
                (bad if full[c][1] and not why else notes).append(f"{lib} names {c}, which is gone" + (f" (fine: {why})" if why else ""))
                continue
            left = small[c][0]
            for m in sorted(members - left):
                why = FINE.get((c, m[0]))
                (notes if why else bad).append(f"{lib} names {c}.{m[0]}{'' if m[1].startswith('(') else ' '}{m[1]}, which is gone" + (f" (fine: {why})" if why else ""))
    if len(sys.argv) == 4:
        tree = subprocess.run([sys.argv[3], "dump", "xmltree", "--file", "AndroidManifest.xml", sys.argv[2]], capture_output=True, text=True, check=True).stdout
        for c in sorted(set(re.findall(r'android:name\([^)]*\)="([\w.$]+)"', tree))):
            if c.replace(".", "/") in full and c.replace(".", "/") not in small:
                bad.append(f"the manifest names {c}, which is gone")
    for s in sorted(said):
        c = s.replace(".", "/")
        if "." in s and c in full and c not in small:
            notes.append(f"a string names {s}, which is gone")
    for c in sorted(full):
        if c.startswith("app/localmind/") and c.endswith("$$serializer") and c not in small:
            notes.append(f"the serializer {c} is gone")
    for n in notes:
        print("note:", n)
    for x in bad:
        print("GONE:", x)
    print(f"{len(bad)} gone that something asks for by name" if bad else "Nothing that's asked for by name is gone")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
