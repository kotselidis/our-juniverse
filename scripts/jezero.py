"""Cuts the landing place of Perseverance out of the maps of Mars: src/main/resources/data/sites/jezero*. See sites.py for the Moon.

  uv venv v && uv pip install -p v/bin/python rasterio numpy pillow scipy && v/bin/python scripts/jezero.py <folder for pieces>
The same four squares as on the Moon: 0.5, 4, 40 and 200 km wide; the last one reaches farther to the west, because the rover came from there.
"""
import gzip, io, sys, urllib.request
from math import cos, radians
from pathlib import Path
import numpy as np, rasterio
from PIL import Image
from rasterio.windows import Window
from scipy.ndimage import gaussian_filter, map_coordinates

AGENT = 'until-the-sun-goes-out/1.0'
LAT, LON, R = 18.444627, 77.450886, 3396190  # where the rover stood after the landing, and the ball of the maps
MAPS = 'https://asc-pds-services.s3.us-west-2.amazonaws.com/mosaic/'  # where planetarymaps.usgs.gov sends us
TRN = MAPS + 'mars2020_trn/'
KEEP, OUT = Path(sys.argv[1]), Path(__file__).parent.parent / 'src/main/resources/data/sites'
FAR, WIDE, FINE, NEAR, WEST = 100000, 20000, 2000, 250, 60000
STEPS = (.01, .05, .2, .5)  # meters for each step of a height

def piece(url, name, half, west=0):
    """The part of a map around the place, resampled to 2 half x 2 half meters, north up."""
    file = KEEP / f'{name}.npy'
    if file.exists(): return np.load(file)
    with rasterio.Env(GDAL_DISABLE_READDIR_ON_OPEN='EMPTY_DIR', GDAL_HTTP_MAX_RETRY=5, GDAL_HTTP_RETRY_DELAY=30, GDAL_HTTP_USERAGENT=AGENT), rasterio.open('/vsicurl/' + url) as d:
        t, res, none = d.transform, abs(d.transform.a), d.nodata
        if d.crs.to_dict().get('proj') == 'ortho':
            slim, x, y = 1, R * cos(radians(LAT)) * radians(LON - d.crs.to_dict()['lon_0']), R * radians(LAT - d.crs.to_dict()['lat_0'])
        else:
            slim, x, y = 1 / cos(radians(LAT)), R * radians(LON - d.crs.to_dict().get('lon_0', 0)), R * radians(LAT)
        x -= west * slim
        col, row, wide, high = (x - t.c) / t.a, (y - t.f) / t.e, int(half * slim / res) + 3, int(half / res) + 3
        c0, r0 = int(col) - wide, int(row) - high
        a = d.read(1, window=Window(max(0, c0), max(0, r0), min(d.width, int(col) + wide) - max(0, c0), min(d.height, int(row) + high) - max(0, r0))).astype(np.float32)
        c0, r0 = max(0, c0), max(0, r0)
    print(name, a.shape, 'at', res, 'm', flush=True)
    bad = (a == none) | (np.abs(a) > 1e30) if none is not None else np.zeros(a.shape, bool)
    n = min(2048, int(2 * half / res))
    s = (np.arange(n) + .5) / n * 2 - 1
    at = np.meshgrid(row - .5 + s * half / res - r0, col - .5 + s * half / res * slim - c0, indexing='ij')
    out = map_coordinates(np.where(bad, 0, a), at, order=1, cval=0)
    out[map_coordinates(bad.astype(np.float32), at, order=1, cval=1) > .01] = np.nan
    np.save(file, out)
    return out

def viking(name, half, west=0):
    file = KEEP / f'{name}.npy'
    if file.exists(): return np.load(file)
    h, w = half / R * 57.29578, half / R * 57.29578 / cos(radians(LAT)); lon = LON - west / R * 57.29578 / cos(radians(LAT))
    url = f'https://planetarymaps.usgs.gov/cgi-bin/mapserv?map=/maps/mars/mars_simp_cyl.map&SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap&LAYERS=MDIM21&STYLES=&SRS=EPSG:4326&FORMAT=image/png&WIDTH=1024&HEIGHT=1024&BBOX={lon - w},{LAT - h},{lon + w},{LAT + h}'
    a = np.asarray(Image.open(io.BytesIO(urllib.request.urlopen(urllib.request.Request(url, headers={'User-Agent': AGENT}), timeout=120).read())).convert('L')).astype(np.float32)
    np.save(file, a); return a

def to(a, n):
    if a.shape[0] > n: a = gaussian_filter(np.where(np.isnan(a), np.nanmean(a), a), a.shape[0] / n / 2.5)
    s = (np.arange(n) + .5) / n * a.shape[0] - .5
    return map_coordinates(a, np.meshgrid(s, s, indexing='ij'), order=1, mode='nearest')

def inner(a, part, n, east=0):  # the same place in a wider map
    s = ((np.arange(n) + .5) / n - .5) * part * a.shape[0] + a.shape[0] / 2 - .5
    return map_coordinates(a, np.meshgrid(s, s + east * a.shape[0], indexing='ij'), order=1, mode='nearest')

def filled(fine, b, n, light=False):
    """Where the fine map ends, the wide one goes on, moved to the same level."""
    a, hole = to(np.where(np.isnan(fine), np.nanmean(fine), fine), n), to(np.isnan(fine).astype(np.float32), n)
    good = hole < .01
    b = (b - b[good].mean()) * (min(3, a[good].std() / max(b[good].std(), 1e-6)) if light else 1) + a[good].mean()
    soft = np.clip(gaussian_filter((~good).astype(np.float32), n / 60) * 2, 0, 1)
    soft[~good] = 1
    return a * (1 - soft) + b * soft

h3 = piece(MAPS + 'Mars_MGS_MOLA_DEM_mosaic_global_463m.tif', 'h3', FAR, WEST); h2 = piece(TRN + 'CTX/JEZ_ctx_B_soc_008_DTM_MOLAtopography_DeltaGeoid_20m_Eqc_latTs0_lon0.tif', 'h2', WIDE)
h1 = piece(TRN + 'HiRISE/JEZ_hirise_soc_006_DTM_MOLAtopography_DeltaGeoid_1m_Eqc_latTs0_lon0_blend40.tif', 'h1', FINE)
p3, q2 = viking('p3', FAR, WEST), viking('q2', WIDE); p2 = piece(TRN + 'CTX/JEZ_ctx_B_soc_008_orthoMosaic_6m_Eqc_latTs0_lon0.tif', 'p2', WIDE); p1 = piece(TRN + 'CTX/JEZ_ctx_B_soc_008_orthoMosaic_6m_Eqc_latTs0_lon0.tif', 'p1', FINE)
p0 = piece(TRN + 'HiRISE/JEZ_hirise_soc_007_orthoMosaic_25cm_Ortho_blend120.tif', 'p0', NEAR)
smooth = gaussian_filter(np.where(np.isnan(h1), np.nanmean(h1), h1), .8)
wide = filled(h2, inner(h3, WIDE / FAR, 512, WEST / FAR / 2), 512)
H = [inner(smooth, NEAR / FINE, 512), to(smooth, 512), wide, to(h3, 512)]
zero = H[0][254:258, 254:258].mean()
H[2] += H[1][240:272, 240:272].mean() - H[2][254:258, 254:258].mean()
packed = [np.round((h - zero) / step).astype(np.int32) for h, step in zip(H, STEPS)]
assert all(abs(h).max() < 32700 for h in packed)
(OUT / 'jezero.bin.gz').write_bytes(gzip.compress(b''.join(np.diff(h, axis=1, prepend=0).astype('<i2').tobytes() for h in packed), 9, mtime=0))
P = [to(p0, 1024), to(p1, 1024), filled(p2, to(q2, 1024), 1024, True), to(p3, 1024)]
for k, p in enumerate(P):
    p = np.nan_to_num(.42 + (p - np.nanmean(p)) / np.nanstd(p) * (.085, .09, .10, .09)[k])
    Image.fromarray((np.clip(p, 0, 1) * 255).astype(np.uint8)).save(OUT / f'jezero-{k}.jpg', quality=80)
print('heights', [f'{h.min() - zero:.0f} to {h.max() - zero:.0f}' for h in H], zero)
