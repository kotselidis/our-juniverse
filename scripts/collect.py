#!/usr/bin/env python3
"""Collects what JPL and NASA say about moons and pictures, into src/main/resources/data. The results are in the repository; run it only to refresh them."""
import concurrent.futures, html, json, re, urllib.parse, urllib.request

import os
os.makedirs('target', exist_ok=True)
DATA = 'src/main/resources/data/'
def get(url): return urllib.request.urlopen(url, timeout=90).read().decode('utf-8', 'replace')
def rows(page): return [[html.unescape(re.sub('<[^>]*>', '', c)).strip().split('\n')[0].strip() for c in re.findall(r'<t[hd].*?</t[hd]>', r, re.S)] for r in re.findall(r'<tr.*?</tr>', page, re.S)]

# mean elements of the moons: where scripts/moons.py starts
size = {r[2]: (r[3], r[4]) for r in rows(get('https://ssd.jpl.nasa.gov/sats/phys_par/')) if len(r) == 6 and r[2].isdigit()}
moons = [r for r in rows(get('https://ssd.jpl.nasa.gov/sats/elem/')) if len(r) == 20 and r[0].isdigit()]
seen = {}
for r in moons:
    seen.setdefault(r[3], r)
with open('target/moons-table.csv', 'w') as out:
    out.write('# https://ssd.jpl.nasa.gov/sats/elem/ and /sats/phys_par/: planet,name,number,frame,epoch,a km,e,w,M,i,node,period d,apsis yr,node yr,pole ra,pole dec,GM,radius km\n')
    for r in seen.values():
        gm, radius = size.get(r[3], ('', ''))
        out.write(','.join([r[1], r[2], r[3], r[5], r[6]] + [('' if x.lower() in ('-', 'n/a') else x.rstrip('.')) for x in r[7:18]] + [gm, radius]) + '\n')

worlds = [l.rstrip('\n').split('|') for l in open(DATA + 'worlds.txt') if l[0] != '#']
def photo(id):
    item = json.loads(get('https://images-api.nasa.gov/search?nasa_id=' + urllib.parse.quote(id)))['collection']['items'][0]
    d = item['data'][0]
    files = [i['href'].replace('http:', 'https:').replace(' ', '%20') for i in json.loads(get('https://images-api.nasa.gov/asset/' + urllib.parse.quote(id)))['collection']['items']]
    file = next((f for s in ('~large.jpg', '~medium.jpg', '~orig.jpg', '~small.jpg') for f in files if f.endswith(s)), None)
    text = re.sub(r'\s+', ' ', re.sub('<[^>]*>', ' ', html.unescape(d.get('description', '')))).strip()
    return id, dict(title=d['title'].strip(), date=d['date_created'][:10], credit=(d.get('secondary_creator') or d.get('photographer') or 'NASA').replace('N/A', 'NASA'), text=text[:700], file=file)
ids = [p for w in worlds for p in w[10].split()]
ids += [p for l in open(DATA + 'missions.txt') if l[0] not in '#*' for p in l.split('|')[6].split()]
def tried(id):
    try: return photo(id)
    except Exception as e: return id, dict(file=None, why=str(e))
photos = dict(concurrent.futures.ThreadPoolExecutor(6).map(tried, dict.fromkeys(ids)))
print('left out:', {k: v.get('why') for k, v in photos.items() if not v['file']})
photos = {k: v for k, v in photos.items() if v['file']}
json.dump(photos, open(DATA + 'photos.json', 'w'), indent=1, ensure_ascii=False)
print(len(seen), 'moons,', len(photos), 'photos')

# the small bodies that have a name in worlds.txt: their ellipse of today. The program gets all the others by itself, from JPL's catalog
known = [w[3] for w in worlds if w[2] == 'sun' and (w[3] == '999' or not (len(w[3]) == 3 and w[3][1:] == '99'))]
with open(DATA + 'small.csv', 'w') as out:
    out.write('# JPL Horizons, seen from the Sun: number, e, perihelion distance AU, i, node, w, M, epoch\n')
    for number in known:
        command = number if number == '999' else f'DES={number};CAP;NOFRAG' if number[-1] == 'P' else number + ';'
        q = dict(format='text', COMMAND=f"'{command}'", OBJ_DATA='NO', EPHEM_TYPE='ELEMENTS', CENTER="'500@10'", TLIST="'2461401.0'", OUT_UNITS="'AU-D'", CSV_FORMAT="'YES'")
        c = [x.strip() for x in get('https://ssd.jpl.nasa.gov/api/horizons.api?' + urllib.parse.urlencode(q)).split('$$SOE')[1].split('$$EOE')[0].split(',')]
        out.write(','.join([number, c[2], c[3], c[4], c[5], c[6], c[9], c[0]]) + '\n')
print(len(known), 'small bodies')

# ESA's Hipparcos catalog: the brightest stars, as degrees, magnitude and color
query = urllib.parse.urlencode({'REQUEST': 'doQuery', 'LANG': 'ADQL', 'FORMAT': 'csv', 'QUERY': 'SELECT ra, dec, hp_mag, b_v FROM public.hipparcos_newreduction WHERE hp_mag < 8'})
stars = [l.split(',') for l in urllib.request.urlopen('https://gea.esac.esa.int/tap-server/tap/sync', query.encode(), timeout=200).read().decode().split()[1:]]
with open(DATA + 'stars.csv', 'w') as out:
    out.write('# ESA, Hipparcos, the new reduction (van Leeuwen 2007): ra, dec, magnitude, B-V\n')
    for ra, dec, mag, color in stars:
        out.write(f'{float(ra):.4f},{float(dec):.4f},{float(mag):.2f},{float(color or 0.6):.2f}\n')
print(len(stars), 'stars')

