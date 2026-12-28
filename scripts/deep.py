"""Makes deep.bin.gz for Among the stars: where the stars are in space, and where they go. Run it from the repository: python3 scripts/deep.py folder

The folder keeps the two tables from ESA's Gaia Archive. Without an account it gives 50,000 rows for a question, so we ask for bright and for close stars only.
Gaia measures best, and Hipparcos knows the stars that are too bright for Gaia. Where both know a star, the smaller error wins.
The archive ends every question after a minute. When it is too busy for the table of Gaia, the stars are those of Hipparcos alone, and nobody knows how fast they come closer.
"""
import csv, gzip, math, struct, sys, time, urllib.error, urllib.parse, urllib.request
from pathlib import Path

DATA = Path(__file__).parent.parent / "src/main/resources/data"
TAP = "https://gea.esac.esa.int/tap-server/tap/async"
GAIA = "SELECT source_id, ra, dec, parallax, parallax_error, pmra, pmdec, radial_velocity, phot_g_mean_mag, bp_rp, ruwe, ref_epoch FROM gaiadr4.gaia_source WHERE phot_g_mean_mag < 7.8 AND parallax_over_error > 5"
HIPPARCOS = "SELECT hip, ra, dec, plx, e_plx, pm_ra, pm_de, hp_mag, b_v FROM public.hipparcos_newreduction WHERE hp_mag < 8.2 OR plx > 50"
LY = 3261.5638  # light-years for a parallax of one thousandth of a second of arc
KMS = 1 / 299.792458  # from km/s to light-years in a thousand years
TILT = math.radians(84381.448 / 3600)


def table(name, question, needed=True):
    file = Path(sys.argv[1]) / name
    if not file.exists():
        body = urllib.parse.urlencode(dict(PHASE="RUN", REQUEST="doQuery", LANG="ADQL", FORMAT="csv", QUERY=question)).encode()
        job = urllib.request.urlopen(TAP, body, timeout=60).geturl()
        while (phase := urllib.request.urlopen(job + "/phase", timeout=60).read().decode()) in ("PENDING", "QUEUED", "EXECUTING"):
            time.sleep(5)
        if phase != "COMPLETED":
            print(f"The archive has no time for {name} now ({phase}).")
            if needed:
                sys.exit("Try again later.")
            return []
        file.write_bytes(urllib.request.urlopen(job + "/results/result", timeout=600).read())
    rows = list(csv.DictReader(file.open()))
    assert len(rows) < 50000, "the archive has cut this table off"
    return rows


def number(row, key, other=None):
    return float(row[key]) if row[key] else other


def place(ra, dec):
    a, d = math.radians(ra), math.radians(dec)
    return (math.cos(d) * math.cos(a), math.cos(d) * math.sin(a), math.sin(d))


def ecliptic(v):
    return (v[0], v[1] * math.cos(TILT) + v[2] * math.sin(TILT), -v[1] * math.sin(TILT) + v[2] * math.cos(TILT))


stars = []
for r in table("hipparcos-distances.csv", HIPPARCOS):
    stars.append(dict(ra=number(r, "ra"), dec=number(r, "dec"), plx=number(r, "plx", 0), error=number(r, "e_plx", 99), pmra=number(r, "pm_ra", 0), pmdec=number(r, "pm_de", 0), rv=None, mag=number(r, "hp_mag"), color=number(r, "b_v", 0.6), gaia=False))
cells = {}
for s in stars:
    cells.setdefault((round(s["ra"] * 10), round(s["dec"] * 10)), []).append(s)
better = new = 0
for r in table("gaia-stars.csv", GAIA, needed=False):
    dec, back = number(r, "dec"), number(r, "ref_epoch") - 1991.25
    ra0 = number(r, "ra") - number(r, "pmra") * back / 3.6e6 / math.cos(math.radians(dec))
    dec0 = dec - number(r, "pmdec") * back / 3.6e6
    mag, best = number(r, "phot_g_mean_mag"), None
    wide = max(1, math.ceil(0.02 / max(0.002, math.cos(math.radians(dec0)))))
    a, d = round(ra0 * 10), round(dec0 * 10)
    for i in range(a - wide, a + wide + 1):
        for j in (d - 1, d, d + 1):
            for s in cells.get((i % 3600, j), []) + (cells.get((3600, j), []) if i % 3600 == 0 else []):
                turn = (s["ra"] - ra0 + 180) % 360 - 180
                off = 3600 * math.hypot(turn * math.cos(math.radians(dec0)), s["dec"] - dec0)
                if off < 3 and abs(s["mag"] - mag) < 1.5 and (best is None or off < best[0]):
                    best = off, s
    fresh = dict(plx=number(r, "parallax"), error=number(r, "parallax_error"), pmra=number(r, "pmra"), pmdec=number(r, "pmdec"), rv=number(r, "radial_velocity"), gaia=True)
    if best is None:
        blue = number(r, "bp_rp", 0.8)
        stars.append(dict(ra=ra0, dec=dec0, mag=mag + 0.1 * blue, color=0.85 * blue, **fresh))
        new += 1
    elif best[1]["gaia"] is False:
        s = best[1]
        if s["plx"] <= 0 or fresh["error"] / fresh["plx"] < s["error"] / s["plx"]:
            s.update(fresh)
            better += 1
        else:
            s["rv"] = fresh["rv"]

kept = []
for s in stars:
    sure = s["plx"] / s["error"]
    if sure < (1 if s["mag"] < 4 else 2 if s["mag"] < 6.5 else 5):  # a constellation must not lose a star because its distance is only roughly known
        continue
    far = LY / s["plx"]
    a, d = math.radians(s["ra"]), math.radians(s["dec"])
    out, east, north = place(s["ra"], s["dec"]), (-math.sin(a), math.cos(a), 0), (-math.sin(d) * math.cos(a), -math.sin(d) * math.sin(a), math.cos(d))
    e, n, r = s["pmra"] / 1000 / 3600 * math.pi / 180 * far * 1000, s["pmdec"] / 1000 / 3600 * math.pi / 180 * far * 1000, (s["rv"] or 0) * KMS
    flies = ecliptic([e * east[k] + n * north[k] + r * out[k] for k in range(3)])
    kept.append((*[far * c for c in ecliptic(out)], *flies, s["mag"], max(-0.3, min(1.8, s["color"])), 1 / sure, (1 if s["gaia"] else 0) + (2 if s["rv"] is not None else 0)))
kept.sort(key=lambda s: s[6])
with (DATA / "deep.bin.gz").open("wb") as out:
    out.write(gzip.compress(b"".join(struct.pack("<10f", *s) for s in kept), 9, mtime=0))
print(len(stars), "stars,", len(kept), "with a distance;", better, "improved by Gaia,", new, "only in Gaia;", sum(s[9] >= 2 for s in kept), "with a speed toward us;", round((DATA / "deep.bin.gz").stat().st_size / 1e6, 1), "MB")
