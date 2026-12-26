#!/usr/bin/env python3
"""Asks JPL Horizons for the paths of spacecraft: src/main/resources/data/flights.csv.

Each path from the Sun is thinned out until a curve through the rest is still good. Close to a world, there is a second, finer path, seen from that world.
"""
import time, urllib.parse, urllib.request
import datetime as d

SUN = '500@10'
# id, number, first and last day, and close to which worlds: name, center, from, to, minutes between two points, whether it stays there
FLIGHTS = [
    ('voyager1', -31, '1977-09-06', '2030-01-01', [('jupiter', 599, '1979-02-20', '1979-03-18', 20, 0), ('saturn', 699, '1980-10-30', '1980-11-25', 20, 0)]),
    ('voyager2', -32, '1977-08-21', '2030-01-01', [('jupiter', 599, '1979-06-25', '1979-07-23', 20, 0), ('saturn', 699, '1981-08-12', '1981-09-08', 20, 0), ('uranus', 799, '1986-01-12', '1986-02-05', 20, 0), ('neptune', 899, '1989-08-13', '1989-09-06', 20, 0)]),
    ('cassini', -82, '1997-10-16', '2004-05-20', [('venus', 299, '1998-04-22', '1998-04-30', 15, 0), ('earth', 399, '1999-08-14', '1999-08-22', 15, 0), ('saturn', 699, '2004-05-25', '2005-08-20', 60, 1), ('saturn', 699, '2017-04-10', '2017-09-15 10:30', 15, 1)]),
    ('newhorizons', -98, '2006-01-20', '2030-01-01', [('jupiter', 599, '2007-02-15', '2007-03-14', 20, 0), ('pluto', 999, '2015-07-08', '2015-07-20', 10, 0)]),
    ('rosetta', -226, '2004-03-03', '2014-07-20', [('mars', 499, '2007-02-22', '2007-02-28', 10, 0), ('67p', '1000012', '2014-08-01', '2016-09-30 10:30', 120, 1)]),
    ('juno', -61, '2011-08-06', '2016-06-20', [('earth', 399, '2013-10-06', '2013-10-13', 10, 0), ('jupiter', 599, '2016-06-24', '2016-12-20', 20, 1), ('jupiter', 599, '2023-12-20', '2024-02-08', 10, 1)]),
    ('parker', -96, '2018-08-13', '2026-12-31', [('venus', 299, '2018-09-30', '2018-10-07', 10, 0), ('venus', 299, '2024-11-03', '2024-11-10', 10, 0)]),
]

def ask(command, center, start, stop, step):
    q = dict(format='text', COMMAND="'%s'" % command, OBJ_DATA='NO', EPHEM_TYPE='VECTORS', CENTER="'%s'" % center, START_TIME="'%s'" % start, STOP_TIME="'%s'" % stop,
             STEP_SIZE="'%s'" % step, VEC_TABLE="'2'", OUT_UNITS="'KM-S'", CSV_FORMAT="'YES'", TIME_TYPE='TDB')
    for again in range(4):
        try:
            text = urllib.request.urlopen('https://ssd.jpl.nasa.gov/api/horizons.api?' + urllib.parse.urlencode(q), timeout=120).read().decode()
            break
        except OSError:
            time.sleep(5)
    if '$$SOE' not in text:
        raise SystemExit('nothing for %s from %s: %s' % (command, center, text[-600:]))
    time.sleep(.3)
    rows = []
    for l in text.split('$$SOE')[1].split('$$EOE')[0].strip().split('\n'):
        c = [x.strip() for x in l.split(',')]
        rows.append((float(c[0]), *map(float, c[2:8])))
    return rows

def between(a, b, t):
    h = (b[0] - a[0]) * 86400; s = (t - a[0]) / (b[0] - a[0])
    return [(1 + 2*s) * (1-s)**2 * a[k] + s * (1-s)**2 * h * a[k+3] + s*s * (3 - 2*s) * b[k] + s*s * (s-1) * h * b[k+3] for k in (1, 2, 3)]

def thin(rows, wrong):
    """Leaves out points as long as the curve stays true. @param wrong how far off it may be, for a distance from the center"""
    kept, i = [rows[0]], 0
    while i < len(rows) - 1:
        step = 1
        def fits(j):
            return all(sum((p - q) ** 2 for p, q in zip(between(rows[i], rows[j], r[0]), r[1:4])) ** .5 < wrong(sum(x*x for x in r[1:4]) ** .5) for r in rows[i+1:j])
        while i + step * 2 < len(rows) and fits(i + step * 2): step *= 2
        low, high = step, min(step * 2, len(rows) - 1 - i)
        while low < high:
            mid = (low + high + 1) // 2
            low, high = (mid, high) if fits(i + mid) else (low, mid - 1)
        i += max(1, low); kept.append(rows[i])
    return kept

if __name__ == '__main__':
    out = open('src/main/resources/data/flights.csv', 'w')
    out.write('# JPL Horizons. A line with a name begins a path: spacecraft, seen from, 1 if it stays there. Then Julian day (TDB), x, y, z in km and km/s, ecliptic of J2000\n')
    for name, number, first, last, near in FLIGHTS:
        paths = [('sun', 0, ask(number, SUN, first, last, '6 h' if name == 'parker' else '1 d'), lambda r: max(3000, r * 2e-5))]
        for world, center, start, stop, minutes, stays in near:
            paths.append((world, stays, ask(number, '500@%s' % center, start, stop, '%d m' % minutes), lambda r: max(.02 if world == '67p' else 3, r * 2e-4)))
        for world, stays, rows, wrong in paths:
            kept = thin(rows, wrong)
            close = min(rows, key=lambda r: r[1]**2 + r[2]**2 + r[3]**2)
            day = d.datetime(2000, 1, 1, 12) + d.timedelta(days=close[0] - 2451545 - 69.2 / 86400)
            print('%-12s %-8s %6d -> %5d points, closest %14.0f km on %s, %.1f km/s' % (name, world, len(rows), len(kept), sum(x*x for x in close[1:4]) ** .5, day.strftime('%Y-%m-%d %H:%M UTC'), sum(x*x for x in close[4:7]) ** .5), flush=True)
            out.write('%s,%s,%d\n' % (name, world, stays))
            for r in kept:
                out.write('%.5f,' % r[0] + ','.join('%.*f' % (3 if world == '67p' else 1 if world != 'sun' else 0, x) for x in r[1:4]) + ',' + ','.join('%.*f' % (7 if world == '67p' else 5, x) for x in r[4:7]) + '\n')
    out.close()
