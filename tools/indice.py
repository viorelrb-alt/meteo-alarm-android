#!/usr/bin/env python3
"""Makes dist/locuri/index.txt: one line "file|bytes|sha256|date" per list file of dist/locuri.

The app (Places.java) takes a list again when its sha256 changed, and shows the date in Settings > Town lists.
A file whose sha256 did not change keeps the date it had; a changed or new file gets today's date. A line made
before the date existed takes the date of the last commit that touched the file. Run after every change of a list:
python3 tools/indice.py
"""
import datetime, hashlib, os, subprocess

FOLDER = 'dist/locuri'
INDEX = FOLDER + '/index.txt'


def old():
    known = {}
    if os.path.exists(INDEX):
        for line in open(INDEX, encoding='utf-8'):
            p = line.rstrip('\n').split('|')
            if len(p) >= 3:
                known[p[0]] = p[1:]
    return known


def committed(name):
    out = subprocess.run(['git', 'log', '-1', '--format=%cs', '--', '%s/%s' % (FOLDER, name)], capture_output=True, text=True).stdout.strip()
    return out or datetime.date.today().isoformat()


def main():
    known = old()
    lines = []
    for name in sorted(os.listdir(FOLDER)):
        if name == 'index.txt' or name.startswith('.'):
            continue
        data = open('%s/%s' % (FOLDER, name), 'rb').read()
        sha = hashlib.sha256(data).hexdigest()
        was = known.get(name)
        if was and was[1] == sha:
            date = was[2] if len(was) >= 3 else committed(name)
        else:
            date = datetime.date.today().isoformat()
        lines.append('%s|%d|%s|%s\n' % (name, len(data), sha, date))
    with open(INDEX, 'w', encoding='utf-8') as f:
        f.writelines(lines)
    print(len(lines), 'files in', INDEX)


if __name__ == '__main__':
    main()
