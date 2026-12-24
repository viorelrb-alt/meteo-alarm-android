#!/usr/bin/env python3
"""Makes the region maps of the app from Overture Maps (ODbL, contains OpenStreetMap data).

For every region of a country (names as in assets/regions.txt) two files in the app's OffMap format:
  CC-slug.map    the region's outline, main roads and waters
  CC-slug-s.map  all the streets and the railway
and index.txt with "file|bytes|sha256". They live in harti/ on main (the app reads them raw from GitHub)
and have a copy on Google Drive.

Needs pyarrow, numpy, shapely. Run from the repository: python3 tools/harti.py OUT CC [CC ...]
"""
import gzip, hashlib, math, os, re, struct, sys, time, unicodedata
import numpy as np, shapely
import pyarrow.compute as pc, pyarrow.dataset as ds, pyarrow.fs as pf

RELEASE = 'overturemaps-us-west-2/release/2026-12-16.0/'
ONE = 1 << 30
LAND, WATER, RIVER, SMALL, MIDDLE, MAIN, BIG, RAIL = 0, 1, 2, 4, 5, 6, 7, 8  # core/OffMap
KIND = {'motorway': BIG, 'trunk': BIG, 'primary': MAIN, 'secondary': MIDDLE, 'tertiary': MIDDLE,
        'unclassified': SMALL, 'residential': SMALL, 'living_street': SMALL, 'pedestrian': SMALL}


def connect():
    proxy = os.environ.get('HTTPS_PROXY')
    if not proxy:
        return pf.S3FileSystem(anonymous=True, region='us-west-2')
    from urllib.parse import urlparse
    u = urlparse(proxy)
    ca = os.path.expanduser('~/.ccr/ca-bundle.crt')
    return pf.S3FileSystem(anonymous=True, region='us-west-2',
                           proxy_options={'scheme': u.scheme, 'host': u.hostname, 'port': u.port},
                           tls_ca_file_path=ca if os.path.exists(ca) else None)


FS = None


def table(theme, columns, flt):
    for attempt in range(4):
        try:
            return ds.dataset(RELEASE + theme, filesystem=FS, format='parquet').to_table(columns=columns, filter=flt)
        except OSError as e:
            if attempt == 3:
                raise
            print('again after', e, flush=True)
            time.sleep(15 * (attempt + 1))


def inbox(b):
    return ((pc.field('bbox', 'xmin') < b[2]) & (pc.field('bbox', 'xmax') > b[0])
            & (pc.field('bbox', 'ymin') < b[3]) & (pc.field('bbox', 'ymax') > b[1]))


def fold(s):
    return ''.join(c for c in unicodedata.normalize('NFD', s.lower()) if not unicodedata.combining(c))


def slug(s):
    return re.sub('[^a-z0-9]+', '_', fold(s)).strip('_')


def regions(cc):
    """The regions of assets/regions.txt: cc|name|south|west|north|east."""
    out = []
    for line in open('assets/regions.txt', encoding='utf-8'):
        p = line.rstrip('\n').split('|')
        if len(p) >= 6 and p[0] == cc:
            out.append((p[1], tuple(float(v) for v in p[2:6])))
    return out


def matches(name, box, areas):
    """The land area of Overture for a region of the app: by name, else by the largest overlap of boxes."""
    want = slug(name)
    for n, g in areas:
        if any(slug(part) == want for part in [n] + n.split('/')):
            return g
    s, w, n_, e = box
    mine = shapely.box(w, s, e, n_)
    best, score = None, 0.6
    for n, g in areas:
        other = shapely.box(*g.bounds)
        v = mine.intersection(other).area / mine.union(other).area
        if v > score:
            best, score = g, v
    return best


def mercator(c):
    f = np.radians(np.clip(c[:, 1], -85, 85))
    return np.stack([(c[:, 0] + 180) / 360 * ONE,
                     (1 - np.log(np.tan(f) + 1 / np.cos(f)) / math.pi) / 2 * ONE], 1)


def num(out, v):
    while v > 0x7F:
        out.append(v & 0x7F | 0x80)
        v >>= 7
    out.append(v)


def shapes(out, geoms, kinds, names, tol, lat):
    """Appends the geometries, thinned by TOL metres, as OffMap writes its shapes; returns how many."""
    if not len(geoms):
        return 0
    parts, idx = shapely.get_parts(np.asarray(geoms, dtype=object), return_index=True)
    unit = 40075016.686 * math.cos(math.radians(lat)) / ONE
    thinned = shapely.simplify(shapely.transform(parts, mercator), tol / unit, preserve_topology=False)
    count = 0
    for g, i in zip(thinned, idx):
        for q in shapely.get_parts(g):
            if q.geom_type == 'Polygon':
                q = q.exterior
            elif q.geom_type != 'LineString':
                continue
            c = np.asarray(q.coords).astype(np.int64)
            area = kinds[i] in (LAND, WATER)
            if len(c) < (4 if area else 2):
                continue
            nm = (names[i] or '')[:200]
            nm = ''.join(ch for ch in nm if 0 < ord(ch) < 0x10000 and not 0xD800 <= ord(ch) < 0xE000).encode('utf-8')
            out.append(kinds[i])
            out += struct.pack('>H', len(nm)) + nm
            num(out, len(c))
            for v in np.diff(c, axis=0, prepend=[[0, 0]]).ravel().tolist():
                num(out, ((v << 1) ^ (v >> 31)) & 0xFFFFFFFF)
            count += 1
    return count


def write(path, name, box, body, count):
    """box = south, west, north, east. Type 1 = REGION."""
    n = name.encode('utf-8')
    head = struct.pack('>IBH', 0x4D414F31, 1, len(n)) + n + struct.pack('>ddddI', *box, count)
    with open(path, 'wb') as f, gzip.GzipFile(fileobj=f, mode='wb', compresslevel=9, mtime=0) as z:
        z.write(head)
        z.write(bytes(body))
    return os.path.getsize(path)


def region(out, cc, name, poly):
    b = poly.bounds  # west, south, east, north
    box = (b[1], b[0], b[3], b[2])
    lat = (b[1] + b[3]) / 2
    ident = cc + '-' + slug(name)
    shapely.prepare(poly)
    seg = table('theme=transportation/type=segment/',
                {'c': pc.field('class'), 's': pc.field('subtype'), 'n': pc.field('names', 'primary'), 'g': pc.field('geometry')},
                inbox(b) & (pc.field('class').isin(list(KIND)) | (pc.field('subtype') == 'rail')))
    g = shapely.from_wkb(np.array(seg['g'].to_pylist(), dtype=object))
    ok = shapely.intersects(poly, g)
    g = g[ok]
    cls = np.array(seg['c'].to_pylist(), dtype=object)[ok]
    nms = np.array(seg['n'].to_pylist(), dtype=object)[ok]
    sub = np.array(seg['s'].to_pylist(), dtype=object)[ok]
    del seg
    road, rail = sub == 'road', sub == 'rail'
    kinds = np.array([KIND.get(c, SMALL) for c in cls], dtype=np.int64)
    if road.sum() < 5:
        raise SystemExit(ident + ': no roads')

    streets = bytearray()
    count = shapes(streets, g[road], kinds[road], nms[road], 3, lat)
    count += shapes(streets, g[rail], [RAIL] * int(rail.sum()), [None] * int(rail.sum()), 3, lat)
    s1 = write(os.path.join(out, ident + '-s.map'), name, box, streets, count)

    over = bytearray()
    count = shapes(over, [poly], [LAND], [name], 30, lat)
    km2 = poly.area * 111.2 * 111.2 * math.cos(math.radians(lat))
    wanted = [BIG, MAIN] + ([MIDDLE] if km2 < 12000 else [])
    main = road & np.isin(kinds, wanted)
    if km2 < 12000:
        main &= cls != 'tertiary'
    count += shapes(over, g[main], kinds[main], nms[main], 25, lat)
    water = table('theme=base/type=water/',
                  {'t': pc.field('subtype'), 'n': pc.field('names', 'primary'), 'g': pc.field('geometry')},
                  inbox(b) & pc.field('subtype').isin(['river', 'canal', 'lake', 'reservoir', 'water'])).to_pylist()
    if water:
        wg = shapely.from_wkb(np.array([w['g'] for w in water], dtype=object))
        types = shapely.get_type_id(wg)
        area = np.isin(types, [3, 6])
        named = np.array([w['n'] is not None for w in water])
        size = np.zeros(len(water))
        size[area] = shapely.area(wg[area])
        keep = shapely.intersects(poly, wg) & ((area & (size > 2e-6)) | (~area & named & np.isin(types, [1, 5])))
        count += shapes(over, wg[keep], [WATER if a else RIVER for a in area[keep]],
                        [w['n'] for w, k in zip(water, keep) if k], 40, lat)
    s2 = write(os.path.join(out, ident + '.map'), name, box, over, count)
    print(ident, 'streets', round(s1 / 1e6, 2), 'MB, overview', round(s2 / 1e6, 2), 'MB', flush=True)


def index(out):
    lines = []
    for f in sorted(os.listdir(out)):
        if f.endswith('.map'):
            data = open(os.path.join(out, f), 'rb').read()
            lines.append('%s|%d|%s\n' % (f, len(data), hashlib.sha256(data).hexdigest()))
    open(os.path.join(out, 'index.txt'), 'w').write(''.join(lines))


def main():
    global FS
    out, countries = sys.argv[1], sys.argv[2:]
    os.makedirs(out, exist_ok=True)
    FS = connect()
    for cc in countries:
        areas = [(a['n'], shapely.from_wkb(a['g'])) for a in table(
            'theme=divisions/type=division_area/', {'n': pc.field('names', 'primary'), 'g': pc.field('geometry')},
            (pc.field('country') == cc.upper()) & (pc.field('subtype') == 'region') & (pc.field('class') == 'land')).to_pylist()]
        mine = regions(cc)
        print(cc, len(mine), 'regions of the app,', len(areas), 'of Overture', flush=True)
        if not mine:  # Romania: the app has its counties elsewhere, so every region of Overture
            mine = [(n, (g.bounds[1], g.bounds[0], g.bounds[3], g.bounds[2])) for n, g in areas]
        for name, box in mine:
            poly = matches(name, box, areas)
            if poly is None:
                print('MISSING', cc, name, flush=True)
                continue
            region(out, cc, name, poly)
    index(out)


if __name__ == '__main__':
    main()
