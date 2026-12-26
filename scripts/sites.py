"""Cuts the places where people landed out of the maps of the Moon: src/main/resources/data/sites/.

  uv venv v && uv pip install -p v/bin/python rasterio numpy pillow scipy && v/bin/python scripts/sites.py <folder for pieces>
Each place has four squares around the lander, 0.5, 4, 40 and 200 km wide (the last one reaches farther to the east), each with 1024 x 1024 points of light (sites/NN-k.jpg) and 512 x 512 heights (NN.bin.gz).
"""
import gzip, sys, time, urllib.error, urllib.request
from pathlib import Path
import numpy as np, rasterio
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates
from math import cos, degrees, radians

R = 1737400
LROC = 'https://pds.lroc.im-ldi.com/data/LRO-L-LROC-5-RDR-V1.0/LROLRC_2001/DATA/SDP/NAC_DTM/'
WAC = 'https://planetarymaps.usgs.gov/mosaic/Lunar_LRO_LROC-WAC_Mosaic_global_100m_June2013.tif'
LOLA = 'https://planetarymaps.usgs.gov/mosaic/Lunar_LRO_LOLA_Global_LDEM_118m_Mar2014.tif'
# where the lander stands (Wagner and others, 2017), its heights, and a picture of the ground from lunar orbit
SITES = {
    11: (0.67416, 23.47314, 'APOLLO11/NAC_DTM_APOLLO11', '_M150361817_50CM'), 12: (-3.01279, -23.42190, 'APOLLO12/NAC_DTM_APOLLO12', '_M120005333_50CM'),
    14: (-3.64589, -17.47194, 'APOLLO14/NAC_DTM_APOLLO14', '_M150633128_50CM'), 15: (26.13239, 3.63330, 'APOLLO15/NAC_DTM_APOLLO15', '_M111571816_50CM'),
    16: (-8.97344, 15.50101, 'APOLLO16/NAC_DTM_APOLLO16', '_MOSAIC_50CM'), 17: (20.19106, 30.77223, 'APOLLO17/NAC_DTM_APOLLO17', '_MOSAIC_120CM'),
}
KEEP, OUT = Path(sys.argv[1]), Path(__file__).parent.parent / 'src/main/resources/data/sites'
OUT.mkdir(parents=True, exist_ok=True)

def ask(url, headers={}, method='GET'):
    for again in range(8):
        time.sleep(3)
        try: return urllib.request.urlopen(urllib.request.Request(url, method=method, headers={'User-Agent': 'until-the-sun-goes-out/1.0', **headers}), timeout=300)
        except urllib.error.HTTPError as e:
            if e.code not in (429, 503): raise
            wait = e.headers.get('Retry-After', '')
            wait = int(wait) if wait.isdigit() else 60 * (again + 1)
            print('  asked to wait', wait, 's', flush=True); time.sleep(wait)
        except (ConnectionError, urllib.error.URLError) as e:
            print('  again after', e, flush=True); time.sleep(30)
    raise SystemExit('The archive is busy. Try again later; what is here stays.')

def piece(url, name, lat, lon, half):
    """The part of a huge map around a place, resampled to 2 half x 2 half meters, north up. Only its lines are downloaded."""
    file = KEEP / f'{name}.npy'
    if file.exists(): return np.load(file)
    ask(url, method='HEAD')  # waits if the archive wants that
    with rasterio.Env(GDAL_DISABLE_READDIR_ON_OPEN='EMPTY_DIR', GDAL_HTTP_MAX_RETRY=8, GDAL_HTTP_RETRY_DELAY=45, GDAL_HTTP_USERAGENT='until-the-sun-goes-out/1.0'), rasterio.open('/vsicurl/' + url) as d:
        assert d.compression is None and d.block_shapes[0] == (1, d.width), url
        row, t, crs = d.width * np.dtype(d.dtypes[0]).itemsize, d.transform, d.crs.to_dict()
        starts = None if url.endswith('.IMG') else np.array([int(d.get_tag_item(f'BLOCK_OFFSET_0_{k}', 'TIFF', 1)) for k in range(d.height)])  # not always in order
        scale, zero, none, kind, width, height = d.scales[0], d.offsets[0], d.nodata, np.dtype(d.dtypes[0]), d.width, d.height
    slim = cos(radians(crs.get('lat_ts', 0)))
    x = R * slim * radians((lon - crs.get('lon_0', 0) + 540) % 360 - 180)
    y = R * radians(lat)
    col, line, res = (x - t.c) / t.a, (y - t.f) / t.e, abs(t.a)
    wide, high = int(half / res * slim / cos(radians(lat))) + 3, int(half / res) + 3
    r0, r1, c0, c1 = max(0, int(line) - high), min(height, int(line) + high), max(0, int(col) - wide), min(width, int(col) + wide)
    print(name, 'reads', r1 - r0, 'lines of', c1 - c0, 'at', round(res, 1), 'm', flush=True)
    head = ask(url, method='HEAD')
    if starts is None: starts = int(head.headers['Content-Length']) - row * height + np.arange(height) * row  # after the label
    starts = starts[r0:r1]; begin = starts.min()
    data = np.frombuffer(ask(url, headers={'Range': f'bytes={begin}-{starts.max() + row - 1}'}).read(), np.uint8)  # one block, because the archives are for everybody
    a = np.stack([data[k - begin:k - begin + row] for k in starts]).copy().view(kind)[:, c0:c1].astype(np.float32)
    bad = (a == none) | (np.abs(a) > 1e30) if none is not None else np.abs(a) > 1e30
    a = a * (scale or 1) + zero
    a[bad] = np.nan
    n = min(2048, int(2 * half / res))
    s = (np.arange(n) + .5) / n * 2 - 1
    rows, cols = np.meshgrid(line - .5 + s * half / res, col - .5 + s * half / res * slim / cos(radians(lat)), indexing='ij')
    out = map_coordinates(np.nan_to_num(a, nan=-9e9), (rows - r0, cols - c0), order=1, cval=-9e9)
    out[out < -1e5] = np.nan
    np.save(file, out)
    return out

def to(a, n):
    if a.shape[0] > n: a = gaussian_filter(np.where(np.isnan(a), np.nanmean(a), a), a.shape[0] / n / 2.5)
    s = (np.arange(n) + .5) / n * a.shape[0] - .5
    return map_coordinates(a, np.meshgrid(s, s, indexing='ij'), order=1, mode='nearest')

def inner(a, part, n):  # the same place in a wider map
    s = ((np.arange(n) + .5) / n - .5) * part * a.shape[0] + a.shape[0] / 2 - .5
    return map_coordinates(a, np.meshgrid(s, s, indexing='ij'), order=1, mode='nearest')

def filled(fine, wide, n, light=False):
    """Where the fine map ends, the wide one goes on, moved to the same level."""
    a, b = to(np.where(np.isnan(fine), np.nanmean(fine), fine), n), inner(wide, FINE / WIDE, n)
    hole = to(np.isnan(fine).astype(np.float32), n)
    good = hole < .01
    a_, b_ = a[good], b[good]
    b = (b - b_.mean()) * (min(3, a_.std() / max(b_.std(), 1e-6)) if light else 1) + a_.mean()
    soft = np.clip(gaussian_filter((~good).astype(np.float32), n / 60) * 2, 0, 1)
    soft[~good] = 1
    return a * (1 - soft) + b * soft

def cleared(p):
    """The lander itself is in the picture, with its shadow. The ground from beside it covers that place, because the lander is not there yet when it lands."""
    n = len(p); c, y, x = n // 2, *np.mgrid[:n, :n]
    away = np.hypot((x - c) / 44, (y - c) / 17)  # half a meter for each point; the shadow falls to the west or east
    soft = gaussian_filter((away < 1).astype(np.float32), 4)
    other = np.roll(p, 60, axis=0)
    other = other - gaussian_filter(other, 40) + gaussian_filter(np.where(away < 1.3, np.median(p[c - 90:c + 90, c - 90:c + 90]), p), 40)
    return p * (1 - soft) + other * soft

def morning(p, h, wide):
    """All of them landed in the morning, with the Sun in the east. Where a picture was taken in the afternoon, slopes that look bright have to be dark, and the other way round."""
    soft = lambda a: a - gaussian_filter(a, len(a) / wide)
    small, slope = soft(to(p, 512)), soft(np.gradient(h, axis=1))
    west = np.corrcoef(np.clip(small, *np.percentile(small, (1, 99))).ravel(), slope.ravel())[0, 1]
    print('   light from the', 'west' if west > 0 else 'east', round(west, 2))
    if west < 0: return p
    low = gaussian_filter(p, len(p) / wide)
    return low - .7 * np.clip(p - low, *np.percentile(p - low, (.3, 99.3)))

FAR, WIDE, FINE, NEAR, EAST = 100000, 20000, 2000, 250, 60000
STEPS = (.01, .05, .2, .5)  # meters for each step of a height
for m, (lat, lon, dtm, photo) in SITES.items():
    east = lon + degrees(EAST / R / cos(radians(lat)))  # they come from there
    h3 = piece(LOLA, f'{m}-h3', lat, east, FAR); p3 = piece(WAC, f'{m}-p3', lat, east, FAR)
    h2 = piece(LOLA, f'{m}-h2', lat, lon, WIDE); p2 = piece(WAC, f'{m}-p2', lat, lon, WIDE)
    h1 = piece(LROC + dtm + '.TIF', f'{m}-h1', lat, lon, FINE)
    p1 = piece(LROC + dtm + photo.replace('120CM', '5M').replace('50CM', '2M') + '.IMG', f'{m}-p1', lat, lon, FINE); p0 = piece(LROC + dtm + photo + '.IMG', f'{m}-p0', lat, lon, NEAR)
    whole = filled(h1, h2, 2000)
    smooth = gaussian_filter(whole, 1.6)  # the heights have noise as high as a step of a stair
    H = [inner(smooth, NEAR / FINE, 512), to(smooth, 512), to(np.nan_to_num(h2, nan=np.nanmean(h2)), 512), to(np.nan_to_num(h3, nan=np.nanmean(h3)), 512)]
    zero = H[0][254:258, 254:258].mean()
    lower = H[1][240:272, 240:272].mean() - H[2][254:258, 254:258].mean()
    H[2] += lower; H[3] += lower
    packed = [np.round((h - zero) / step).astype(np.int32) for h, step in zip(H, STEPS)]
    assert all(abs(h).max() < 32700 for h in packed)
    (OUT / f'{m}.bin.gz').write_bytes(gzip.compress(b''.join(np.diff(h, axis=1, prepend=0).astype('<i2').tobytes() for h in packed), 9, mtime=0))
    P = [cleared(to(p0, 1024)), filled(p1, p2, 1024, True), to(p2, 1024), to(p3, 1024)]
    P = [morning(p, h, w) for p, h, w in zip(P, H, (12, 30, 30, 30))]
    for k, p in enumerate(P):
        p = np.nan_to_num(.42 + (p - np.nanmean(p)) / np.nanstd(p) * (.085, .09, .11, .13)[k])  # the same contrast everywhere
        Image.fromarray((np.clip(p, 0, 1) * 255).astype(np.uint8)).save(OUT / f'{m}-{k}.jpg', quality=80)
    if len(sys.argv) > 2: Image.fromarray((np.clip((to(p0, 1024) - np.nanpercentile(p0, .2)) / (np.nanpercentile(p0, 99.8) - np.nanpercentile(p0, .2)), 0, 1) * 255).astype(np.uint8)).save(KEEP / f'{m}-before.png')
    print(m, 'heights', [f'{h.min() - zero:.0f} to {h.max() - zero:.0f}' for h in H], flush=True)
