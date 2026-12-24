#!/usr/bin/env python3
"""Makes the locality lists of the app from Overture Maps "divisions" (ODbL, contains OpenStreetMap data).

assets/towns/AREA.bin  cities, towns and villages (in the app)
dist/locuri/AREA.bin   the smaller localities (the app downloads them from GitHub)

AREA is a country code of Europe, or us-XX for a US state. Romania's full list is assets/villages.txt,
so for it only the localities missing there are written, with their county.
Needs pyarrow and access to the Overture bucket. Run from the repository: python3 tools/liste.py [RELEASE]
"""
import collections, difflib, gzip, os, sys, unicodedata
import pyarrow.compute as pc, pyarrow.dataset as ds, pyarrow.fs as pf

COUNTRIES = ('AD AL AT AX BA BE BG BY CH CY CZ DE DK EE ES FI FO FR GB GG GI GR HR HU IE IM IS IT JE LI LT LU LV '
             'MC MD ME MK MT NL NO PL PT RO RS RU SE SI SJ SK SM UA VA XK US').split()
LANGS = 'bg cs da de el en es et fi fr ga hr hu it lt lv mt nl pl pt ro ru sk sl sr sv tr uk'.split()
SIZES = {'city': 0, 'town': 1, 'village': 2}
HEAD = '# (c) OpenStreetMap contributors, Overture Maps Foundation (ODbL). name|lat|lon|size|names by language|zone\n'


def fold(s):
    return ''.join(c for c in unicodedata.normalize('NFD', s.lower()) if c.isalnum())


def clean(s):
    return s.replace('|', ' ').replace(';', ' ').replace('\n', ' ').strip()


def read(release):
    fs = pf.S3FileSystem(anonymous=True, region='us-west-2')
    root = 'overturemaps-us-west-2/release'
    if not release:
        release = sorted(x.path for x in fs.get_file_info(pf.FileSelector(root)))[-1].split('/')[-1]
    data = ds.dataset('%s/%s/theme=divisions/type=division' % (root, release), filesystem=fs, format='parquet')
    table = data.to_table(columns=['country', 'region', 'class', 'names', 'bbox'],
                          filter=pc.field('country').isin(COUNTRIES) & (pc.field('subtype') == 'locality'))
    print('Overture', release, table.num_rows, 'localities')
    return table.to_pylist()


def romania():
    have, near = collections.defaultdict(list), []
    with open('assets/villages.txt', encoding='utf-8') as f:
        for line in f:
            p = line.rstrip('\n').split('|')
            if len(p) >= 4 and not line.startswith('#'):
                have[fold(p[1])].append((float(p[2]), float(p[3])))
                near.append((float(p[2]), float(p[3]), p[0], fold(p[1])))
    return have, near


def main():
    rows = read(sys.argv[1] if len(sys.argv) > 1 else None)
    have, near = romania()
    base, small, seen = collections.defaultdict(list), collections.defaultdict(list), set()
    for r in rows:
        names = r['names'] or {}
        own = clean(names.get('primary') or '')
        country = r['country']
        if not own:
            continue
        if country == 'US':
            region = r['region'] or ''
            if not region.startswith('US-') or len(region) != 5:
                continue
            area = 'us-' + region[3:]
        else:
            area = country.lower()
        box = r['bbox']
        lat, lon = round((box['ymin'] + box['ymax']) / 2, 4), round((box['xmin'] + box['xmax']) / 2, 4)
        key = (area, own, round(lat, 2), round(lon, 2))
        if key in seen:
            continue
        seen.add(key)
        common = dict(names.get('common') or [])
        other = ';'.join('%s=%s' % (l, clean(common[l])) for l in LANGS if common.get(l) and common[l] != own)
        size = SIZES.get(r['class'], 3)
        row = (size, own, lat, lon, other, '')
        if area == 'ro':
            # The app's list has every town; skip what it holds under the same or a nearly same spelling.
            if size < 2 or any(abs(a - lat) < .05 and abs(o - lon) < .07 for a, o in have.get(fold(own), [])):
                continue
            if any(abs(v[0] - lat) < .05 and abs(v[1] - lon) < .07 and difflib.SequenceMatcher(None, fold(own), v[3]).ratio() >= .7 for v in near):
                continue
            county = min(near, key=lambda v: (v[0] - lat) ** 2 + ((v[1] - lon) * .7) ** 2)[2]
            small[area].append(row[:5] + (county,))
        else:
            (base if size < 3 else small)[area].append(row)
    for folder, lists in (('assets/towns', base), ('dist/locuri', small)):
        os.makedirs(folder, exist_ok=True)
        total = 0
        for area, v in sorted(lists.items()):
            v.sort()
            text = HEAD + ''.join('%s|%s|%s|%d|%s%s\n' % (n, a, o, s, x, '|' + z if z else '') for s, n, a, o, x, z in v)
            packed = gzip.compress(text.encode('utf-8'), 9, mtime=0)
            with open('%s/%s.bin' % (folder, area), 'wb') as f:
                f.write(packed)
            total += len(packed)
        print(folder, len(lists), 'files', sum(map(len, lists.values())), 'localities', round(total / 1e6, 2), 'MB')


if __name__ == '__main__':
    main()
