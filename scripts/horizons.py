#!/usr/bin/env python3
"""Asks JPL Horizons where worlds are, for the test."""
import re, urllib.parse, urllib.request, time
worlds = [l.split('|') for l in open('src/main/resources/data/worlds.txt') if l[0] != '#']
center = {w[0]: w[3] for w in worlds}
out = open('src/test/resources/horizons.csv', 'w'); out.write('# JPL Horizons: id, Julian day (TDB), x, y, z in AU, ecliptic of J2000, seen from what it goes around\n')
for w in worlds[1:]:
    big = w[2] != 'sun' or w[0] in ('mercury','venus','earth','mars','jupiter','saturn','uranus','neptune','pluto')
    command = w[3] if big else ('DES=%s;CAP;NOFRAG' if w[3][-1] == 'P' else '%s;') % w[3]
    q = dict(format='text', COMMAND="'%s'" % command, OBJ_DATA='NO', EPHEM_TYPE='VECTORS', CENTER="'500@%s'" % center[w[2]], TLIST="'2451545.0 2461401.0 2462502.5'", VEC_TABLE="'1'", OUT_UNITS="'AU-D'", CSV_FORMAT="'YES'")
    text = urllib.request.urlopen('https://ssd.jpl.nasa.gov/api/horizons.api?' + urllib.parse.urlencode(q), timeout=60).read().decode()
    if '$$SOE' not in text: print('nothing for', w[0], text[-300:]); continue
    for l in text.split('$$SOE')[1].split('$$EOE')[0].strip().split('\n'):
        c = [x.strip() for x in l.split(',')]; out.write(','.join([w[0], c[0], *c[2:5]]) + '\n')
    out.flush(); time.sleep(.2)
