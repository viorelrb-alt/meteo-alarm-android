# -*- coding: utf-8 -*-
"""Fermier 3.0, faza 1: cele 5 parcele de exemplu (SIM 1-5, lângă Călărași), în formatul de Export al aplicației. Rulare: python3 gen_demo.py"""
import json, math, os, datetime as dt

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'assets', 'farm3')
COORD = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'parcele-coordonate.json')))


def centre(c):
    return (round(sum(p[0] for p in c) / len(c), 6), round(sum(p[1] for p in c) / len(c), 6))


def hectares(c, lat):
    cos, m, s = math.cos(math.radians(lat)), 111320, 0
    for k in range(len(c)):
        a, b = c[k], c[(k + 1) % len(c)]
        s += (a[1] * m * cos) * (b[0] * m) - (b[1] * m * cos) * (a[0] * m)
    return abs(s) / 2 / 10000


def num(v):
    return str(int(round(v))) if abs(v - round(v)) < 1e-9 else ('%.2f' % v).rstrip('0')


class Log:
    def __init__(self):
        self.lines, self.seq = [], 0

    def add(self, date, kind, where='', time='09:00', **f):
        self.seq += 1
        at = int(dt.datetime.fromisoformat(date + 'T' + time + ':00+02:00').timestamp() * 1000) + self.seq
        fields = '|'.join('%s=%s' % (k, v) for k, v in f.items() if v != '')
        self.lines.append('%d\t%s\t%s\t%s\t%s\t%s' % (at, date, time, kind, where, fields))

    def raw(self, line):
        self.lines.append(line)

    def text(self):
        return ''.join(l + '\n' for l in self.lines)


def sub(code, crop='', ctype=-1, variety='', sow='', harvest='', seen=-1, seen_on=''):
    return 'sub\t%s\t%s\t%d\t%s\t%s\t%s\t%d\t%s\t\t' % (code, crop, ctype, variety, sow, harvest, seen, seen_on)


def state(subs, cuts=()):
    t = 'v\t1\n'
    for c in cuts:
        t += 'cut\t%s\n' % ','.join(str(x) for x in (c[0][0], c[0][1], c[1][0], c[1][1]))
    return t + ''.join(s + '\n' for s in subs)


def line(pid, name, c, crop, ctype, sow, season=''):
    lat, lon = centre(c)
    corners = ';'.join('%s,%s' % (p[0], p[1]) for p in c)
    s = '%d\t%s\t%s\t%s\t0\t%s\t%s\t%d\t%s' % (pid, name, lat, lon, corners, crop, ctype, sow)
    return s + ('\t' + season if season else '')


def doc(lines, files):
    return {'app': 'meteo-alarm-android', 'format': 2, 'version': '2.365', 'time': 1798300000000, 'device': 'fermier-3.0',
            'parcels': ''.join(l + '\n' for l in lines), 'cropFiles': files}


def write(name, obj):
    with open(os.path.join(OUT, name), 'w', encoding='utf-8') as f:
        json.dump(obj, f, ensure_ascii=False, indent=1) if not isinstance(obj, str) else f.write(obj)


WINTER, SPRING = 0, 1   # tipul culturii, ca in Agro (verificat de proba)


def created(log, date, name, ha):
    log.add(date, 'created', name=name, ha=num(round(ha * 100) / 100))


def sown(log, date, crop, ctype, variety, where=''):
    log.add(date, 'sow', where, crop=crop, type=ctype, variety=variety)


def irrig(log, date, mm, ha, note='', where=''):
    log.add(date, 'irrig', where, mm=num(mm), m3=num(round(mm * ha * 10)), note=note)


def farm():
    lines, files = [], {}
    # ---- 1: grau la timp
    c = COORD['1']['corners']; ha = hectares(c, centre(c)[0]); n = 'SIM 1 Grâu la timp'; L = Log()
    created(L, '2026-10-01', n, ha)
    sown(L, '2026-10-05', 'wheat', WINTER, 'Soi Proba A')
    irrig(L, '2026-10-08', 25, ha, 'udare de răsărire')
    L.add('2026-10-17', 'phase', phase=0, name='Răsărire', crop='wheat')
    L.add('2026-11-10', 'treat', product='Erbicid Proba', subst='substanța A', type='herbicide', dose='1', unit='l/ha', phi=30)
    L.add('2026-11-20', 'meas', rain='12.5', soil='24')
    L.add('2026-12-10', 'treat', time='10:30', product='Insecticid Proba', type='insecticide', dose='0.2', unit='l/ha', phi=21)
    L.add('2026-12-15', 'note', text='Cultură uniformă, fără dăunători')
    lines.append(line(880001, n, c, 'wheat', WINTER, '2026-10-05', '2026-10-05'))
    files['880001'] = {'state': state([sub('A', 'wheat', WINTER, 'Soi Proba A', '2026-10-05', seen=0, seen_on='2026-10-17')]), 'log': L.text()}
    # ---- 2: grau tarziu
    c = COORD['2']['corners']; ha = hectares(c, centre(c)[0]); n = 'SIM 2 Grâu târziu'; L = Log()
    created(L, '2026-10-01', n, ha)
    sown(L, '2026-11-20', 'wheat', WINTER, 'Soi Proba B')
    L.add('2026-11-20', 'note', time='17:00', text='Semănat târziu din cauza ploilor')
    L.add('2026-12-05', 'meas', rain='8', min='-3', max='7', seen='frost')
    L.add('2026-12-20', 'treat', product='Produs Proba PHI', type='foliar', dose='2', unit='kg/ha', phi=60)
    lines.append(line(880002, n, c, 'wheat', WINTER, '2026-11-20', '2026-11-20'))
    files['880002'] = {'state': state([sub('A', 'wheat', WINTER, 'Soi Proba B', '2026-11-20')]), 'log': L.text()}
    # ---- 3: porumb recoltat, apoi impartita in 3
    c = COORD['3']['corners']; ha = hectares(c, centre(c)[0]); n = 'SIM 3 Porumb și trei culturi'; L = Log()
    created(L, '2026-04-01', n, ha)
    sown(L, '2026-04-15', 'maize', SPRING, 'Soi Proba C')
    L.add('2026-05-20', 'treat', product='Erbicid Proba', type='herbicide', dose='1.2', unit='l/ha', phi=60)
    irrig(L, '2026-06-30', 35, ha)
    L.add('2026-07-05', 'phase', phase=3, name='Înflorire', crop='maize')
    irrig(L, '2026-07-20', 35, ha, 'caniculă')
    L.add('2026-09-20', 'harvest', crop='maize', type=SPRING, variety='Soi Proba C', sow='2026-04-15', tha='7.8',
          t=num(round(7.8 * ha * 10) / 10), ha=num(round(ha * 100) / 100), note='umiditate 14%')
    cuts = COORD['cuts3']

    L.add('2026-09-25', 'split', n=3, lines=2, A='17.09', B='17.26', C='17.1')
    sown(L, '2026-10-01', 'barley', WINTER, 'Soi Proba D', 'A')
    sown(L, '2026-10-08', 'triticale', WINTER, 'Soi Proba E', 'B')
    sown(L, '2026-10-15', 'wheat', WINTER, 'Soi Proba F', 'C')
    L.add('2026-11-05', 'treat', 'B', product='Fungicid Proba', type='fungicide', dose='0.8', unit='l/ha', phi=14)
    L.add('2026-11-25', 'note', 'C', text='Răsărire rară pe capătul de sud')
    L.add('2026-12-02', 'meas', rain='15', soil='28')
    lines.append(line(880003, n, c, 'barley', WINTER, '2026-10-01', '2026-10-01'))
    files['880003'] = {'state': state([sub('A', 'barley', WINTER, 'Soi Proba D', '2026-10-01'),
                                       sub('B', 'triticale', WINTER, 'Soi Proba E', '2026-10-08'),
                                       sub('C', 'wheat', WINTER, 'Soi Proba F', '2026-10-15')], cuts), 'log': L.text()}
    # ---- 4: rapita, de declarat pierduta de mana
    c = COORD['4']['corners']; ha = hectares(c, centre(c)[0]); n = 'SIM 4 Replantată'; L = Log()
    created(L, '2026-08-20', n, ha)
    sown(L, '2026-08-28', 'rapeseed', WINTER, 'Soi Proba G')
    L.add('2026-09-05', 'treat', product='Insecticid Proba', type='insecticide', dose='0.1', unit='l/ha', phi=28)
    L.add('2026-09-20', 'note', text='Nu a răsărit uniform, secetă')
    L.add('2026-09-30', 'lost', cause='drought', pct='100', ha=num(round(ha * 100) / 100), crop='rapeseed', type=WINTER, variety='Soi Proba G', sow='2026-08-28')
    sown(L, '2026-10-12', 'wheat', WINTER, 'Soi Proba H')
    lines.append(line(880004, n, c, 'wheat', WINTER, '2026-10-12', '2026-08-28'))
    files['880004'] = {'state': state([sub('A', 'wheat', WINTER, 'Soi Proba H', '2026-10-12')]), 'log': L.text()}
    # ---- 5: porumb recoltat (fără o nouă cultură)
    c = [[44.2400, 27.3000], [44.2400, 27.3100], [44.2355, 27.3100], [44.2355, 27.3000]]
    ha = hectares(c, centre(c)[0]); n = 'SIM 5 Zero Ștefănești'; L = Log()
    created(L, '2026-04-01', n, ha)
    sown(L, '2026-04-15', 'maize', SPRING, 'Soi Proba M')
    L.add('2026-05-22', 'treat', product='Erbicid Proba', type='herbicide', dose='1.2', unit='l/ha', phi=60)
    irrig(L, '2026-07-02', 30, ha)
    L.add('2026-07-08', 'phase', phase=3, name='Înflorire', crop='maize')
    L.add('2026-09-18', 'harvest', crop='maize', type=SPRING, variety='Soi Proba M', sow='2026-04-15', tha='8.1',
          t=num(round(8.1 * ha * 10) / 10), ha=num(round(ha * 100) / 100), note='umiditate 15%')
    lines.append(line(880005, n, c, '', -1, ''))
    files['880005'] = {'state': state([sub('A')]), 'log': L.text()}
    return doc(lines, files)




if __name__ == '__main__':
    os.makedirs(OUT, exist_ok=True)
    with open(os.path.join(OUT, 'demo.json'), 'w', encoding='utf-8') as f:
        json.dump(farm(), f, ensure_ascii=False, separators=(',', ':'))
    print('assets/farm3/demo.json')
