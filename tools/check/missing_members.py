"""Fields and methods the app's code uses although their class (also in the app) does not have them, own or inherited.
Such a gap crashes with NoSuchFieldError or NoSuchMethodError when the code runs; it comes from an incomplete
incremental build. Usage: python3 missing_members.py app.apk|app.aab ...   Exit code 1 when something is missing."""
import struct
import sys
import zipfile


def uleb(b, o):
    r = s = 0
    while True:
        x = b[o]
        o += 1
        r |= (x & 127) << s
        s += 7
        if x < 128:
            return r, o


def read(path):
    classes, refs = {}, set()
    with zipfile.ZipFile(path) as z:
        dexes = [z.read(n) for n in z.namelist() if n.endswith('.dex')]
    for b in dexes:
        _, _, _, _, _, sn, so, tn, to, pn, po, fn, fo, mn, mo, cn, co = struct.unpack_from('<17I', b, 36)

        def text(i):
            _, o = uleb(b, struct.unpack_from('<I', b, so + 4 * i)[0])
            return b[o:b.index(b'\0', o)].decode('utf8', 'replace')

        def type_list(o):
            return [types[x] for x in struct.unpack_from('<%dH' % struct.unpack_from('<I', b, o)[0], b, o + 4)] if o else []

        types = [text(struct.unpack_from('<I', b, to + 4 * i)[0]) for i in range(tn)]
        protos = []
        for i in range(pn):
            _, ret, params = struct.unpack_from('<3I', b, po + 12 * i)
            protos.append('(' + ''.join(type_list(params)) + ')' + types[ret])
        fields, methods = [], []
        for count, start, out, kinds in ((fn, fo, fields, types), (mn, mo, methods, protos)):
            for i in range(count):
                c, t, name = struct.unpack_from('<HHI', b, start + 8 * i)
                out.append((types[c], text(name), kinds[t]))
        refs.update(fields)
        refs.update(methods)
        for i in range(cn):
            c, _, parent, interfaces, _, _, data, _ = struct.unpack_from('<8I', b, co + 32 * i)
            own = set()
            if data:
                counts, o = [], data
                for _ in range(4):
                    k, o = uleb(b, o)
                    counts.append(k)
                for group, count in enumerate(counts):
                    index = 0
                    for _ in range(count):
                        step, o = uleb(b, o)
                        index += step
                        _, o = uleb(b, o)
                        if group > 1:
                            _, o = uleb(b, o)
                        own.add((fields if group < 2 else methods)[index][1:])
            parents = ([types[parent]] if parent != 0xFFFFFFFF else []) + type_list(interfaces)
            classes[types[c]] = (parents, own)
    return classes, refs


OBJECT = {'<init>', 'equals', 'hashCode', 'toString', 'getClass', 'notify', 'notifyAll', 'wait', 'clone', 'finalize'}


def has(classes, cls, member):
    if cls == 'Ljava/lang/Object;':
        return member[0] in OBJECT
    if cls not in classes or cls.startswith(('Landroid/', 'Ljava/')):
        return True  # a class of Android itself: not in the file, or only an empty stand-in (debug builds)
    parents, own = classes[cls]
    return member in own or any(has(classes, p, member) for p in parents)


bad = 0
for path in sys.argv[1:]:
    classes, refs = read(path)
    missing = sorted(r for r in refs if r[0] in classes and not has(classes, r[0], r[1:]))
    for r in missing:
        print('  missing', *r)
    bad += len(missing)
print('missing_members=%d' % bad)
sys.exit(1 if bad else 0)
