"""How Perseverance came down on Mars: src/main/resources/data/descent.txt and mars.bin.gz.

  uv venv v && uv pip install -p v/bin/python spiceypy trimesh numpy pillow scipy networkx fast-simplification && v/bin/python scripts/descent.py <folder with the files>
The folder needs, from https://naif.jpl.nasa.gov/pub/naif/ : naif0012.tls, pck00010.tpc, m2020_v04.tf, m2020_edl_v01.bsp, m2020_edl_v01.bc, m2020_struct_v01.bsp,
m2020_ls_ops210303_iau2000_v1.bsp, and m2020_168_sclkscet_refit_v20.tsc as sclk.tsc; and NASA's 3D model of the rover as rover.glb.
The path and how it leans are the reconstruction by the landing team (F. Serricchio and others, JPL). The rover is NASA's model. The capsule, the parachute,
the descent stage and the ropes are put together here from their published sizes; the pattern of the parachute is the real one.
"""
import gzip, struct, sys
from pathlib import Path
import fast_simplification, numpy as np, spiceypy as s, trimesh
from PIL import Image

FROM, OUT = Path(sys.argv[1]), Path(__file__).parent.parent / 'src/main/resources/data'
DOWN = 666953098.003  # touchdown, seconds from J2000

def path():
    for f in ('naif0012.tls', 'pck00010.tpc', 'm2020_v04.tf', 'sclk.tsc', 'm2020_edl_v01.bsp', 'm2020_ls_ops210303_iau2000_v1.bsp', 'm2020_struct_v01.bsp', 'm2020_edl_v01.bc'): s.furnsh(str(FROM / f))
    site = s.spkezr('-168900', DOWN, 'IAU_MARS', 'NONE', '499')[0][:3]
    r, lon, lat = s.reclat(site)
    up = site / r; east = np.cross((0, 0, 1), up); east /= np.linalg.norm(east)
    local = np.array([east, np.cross(up, east), up])
    end = local @ (s.spkezr('-168', DOWN - .001, 'IAU_MARS', 'NONE', '499')[0][:3] - site)
    out, last = [], None
    for t in np.arange(-260, .01, .5):
        at = DOWN + t - (.001 if t == 0 else 0)
        p = (local @ (s.spkezr('-168', at, 'IAU_MARS', 'NONE', '499')[0][:3] - site) - end) * 1000  # it ends where the rover stood
        turn = local @ s.pxform('M2020_ROVER', 'IAU_MARS', at) @ np.array([[0, 0, 1], [-1, 0, 0], [0, -1, 0]])  # from x left, y up, z ahead
        q = s.m2q(turn)
        if last is not None and q @ last < 0: q = -q
        last = q
        out.append('%.1f %.2f %.2f %.2f %.4f %.4f %.4f %.4f' % (t, *p, *q))
    (OUT / 'descent.txt').write_text('# Perseverance: seconds from the touchdown at %s UTC | meters to the east, to the north and up from the landing place | how it is turned, a quaternion\n# M2020 Reconstructed EDL Trajectory, JPL and NAIF\n' % s.et2utc(DOWN, 'ISOC', 3) + '\n'.join(out) + '\n')
    print('landing place', np.degrees(lat), np.degrees(lon), len(out), 'lines')

V, F, C = [], [], []
def add(v, f, c):
    V.append(np.asarray(v, float)); F.append(np.asarray(f) + sum(map(len, V[:-1]))); C.append(np.tile(np.asarray(c, float), (len(f), 1)) if np.ndim(c) == 1 else np.asarray(c, float))

def ring(profile, colors, n=48, square=False):
    """Turns a line of (radius, height) around the y axis."""
    a = np.arange(n) / n * 2 * np.pi + (np.pi / n if square else 0)
    v = np.array([(r * np.sin(x), y, r * np.cos(x)) for r, y in profile for x in a]); f, c = [], []
    for k in range(len(profile) - 1):
        for i in range(n):
            j = (i + 1) % n
            f += [(k * n + i, k * n + j, k * n + n + j), (k * n + i, k * n + n + j, k * n + n + i)]; c += [colors[k] if np.ndim(colors[0]) else colors] * 2
    add(v, f, np.array(c, float))

def mesh(m, color): add(m.vertices, m.faces, color)
def rod(a, b, r, color, sides=6): mesh(trimesh.creation.cylinder(r, segment=(a, b), sections=sides), color)
def ball(at, r, color): m = trimesh.creation.icosphere(2, r); m.apply_translation(at); mesh(m, color)
def box(at, size, color, turn=0): m = trimesh.creation.box(size); m.apply_transform(trimesh.transformations.rotation_matrix(turn, (0, 1, 0))); m.apply_translation(at); mesh(m, color)

WHITE, SILVER, DARK, GOLD, TAN = (.86, .85, .82), (.62, .63, .66), (.16, .16, .18), (.72, .50, .22), (.60, .42, .27)

def colors(g, faces):
    vis, n = g.visual, len(faces)
    if type(vis).__name__ != 'TextureVisuals': return vis.face_colors[:, :3] / 255
    m = vis.material
    base = getattr(m, 'baseColorFactor', None)
    base = np.ones(3) if base is None else np.array(base[:3], float)
    if base.max() > 1: base = base / 255
    picture = getattr(m, 'baseColorTexture', None) or getattr(m, 'image', None)
    if picture is None or vis.uv is None: return np.tile(base, (n, 1))
    a = np.asarray(picture.convert('RGB').resize((min(512, picture.width), min(512, picture.height)), Image.BOX)) / 255
    uv = vis.uv[faces].mean(1) % 1
    return a[((1 - uv[:, 1]) * (a.shape[0] - 1)).astype(int), (uv[:, 0] * (a.shape[1] - 1)).astype(int)] * base

def rover():
    scene = trimesh.load(FROM / 'rover.glb', force='scene')
    for node in scene.graph.nodes_geometry:
        move, which = scene.graph[node]; g = scene.geometry[which]
        v, f, c = trimesh.transform_points(g.vertices, move), np.asarray(g.faces), np.asarray(colors(g, g.faces), float)
        if len(f) > 3000:  # the wheels have more triangles than all the rest
            v, f = fast_simplification.simplify(np.asarray(v, np.float32), f, .7); c = np.median(c, axis=0)
        add(v, f, c)

def shield():  # a cone of 70 degrees with a round nose, 4.5 m wide
    nose = [(1.125 * np.sin(x), -.80 + 1.125 * (1 - np.cos(x))) for x in np.radians(np.linspace(0, 20, 6))]
    r, y = nose[-1]; edge = [(2.17, y + (2.17 - r) / np.tan(np.radians(70))), (2.25, -.12), (2.2, -.05)]
    ring([(max(r, .001), y) for r, y in nose] + edge, TAN)
    ring([(2.2, -.05), (2.1, -.02), (.9, -.44), (.001, -.62)], (.20, .20, .22))
    for x in np.arange(9) / 9 * 2 * np.pi: box((1.5 * np.sin(x), -.16, 1.5 * np.cos(x)), (.16, .10, .16), GOLD)

def shell():
    line = [(2.25, -.05), (2.22, .10), (1.95, .95), (1.55, 1.95), (.82, 2.60), (.80, 2.90)]
    ring(line, (.80, .74, .64)); ring([(r - .05, y) for r, y in line[:-1]], (.30, .29, .27))
    ring([(.80, 2.90), (.74, 2.90), (.70, 2.45), (.001, 2.45)], SILVER)
    for x in np.radians((45, 135, 225, 315)): box((1.86 * np.sin(x), 1.25, 1.86 * np.cos(x)), (.34, .30, .20), WHITE, x)  # small rockets

def stage():
    for x in np.radians(np.arange(0, 360, 60)): rod((.95 * np.sin(x), .30, .95 * np.cos(x)), (.95 * np.sin(x + np.pi / 3), .30, .95 * np.cos(x + np.pi / 3)), .05, SILVER)
    ring([(.45, .05), (.95, .20), (.95, .34), (.45, .34)], WHITE, 6); ring([(.45, .05), (.001, .05)], DARK, 12)
    for x in np.radians((30, 150, 270)): ball((.62 * np.sin(x), .56, .62 * np.cos(x)), .33, (.70, .70, .72))
    for x in np.radians((90, 210)): ball((.45 * np.sin(x), .58, .45 * np.cos(x)), .20, GOLD)
    box((0, .60, 0), (.42, .30, .42), GOLD); box((.0, .42, .78), (.55, .28, .24), WHITE); box((0, .42, -.80), (.60, .24, .22), WHITE)
    for x in np.radians((45, 135, 225, 315)):  # two engines at each of four corners
        out, side = np.array((np.sin(x), 0, np.cos(x))), np.array((np.cos(x), 0, -np.sin(x)))
        for w in (-.20, .20):
            top = out * 1.32 + side * w + (0, .30, 0); rod(out * .85 + side * w * .6 + (0, .32, 0), top, .035, SILVER)
            low = top + out * .10 + (0, -.34, 0); n = 12; a = np.arange(n) / n * 2 * np.pi
            v = np.concatenate([p + r * (np.outer(np.cos(a), out) + np.outer(np.sin(a), side)) for p, r in ((top, .06), (low, .14))])
            add(v, [t for i in range(n) for t in ((i, (i + 1) % n, n + (i + 1) % n), (i, n + (i + 1) % n, n + i))], DARK)
        rod(out * .95 + (0, .15, 0), out * 1.35 + (0, .34, 0), .03, SILVER)
    for x in np.radians((20, 0, -20)): m = trimesh.creation.cylinder(.13, .05, sections=14); m.apply_transform(trimesh.transformations.rotation_matrix(np.pi / 2 - .5, (1, 0, 0))); m.apply_translation((1.15 * np.sin(x), .16, 1.15 * np.cos(x))); mesh(m, WHITE)  # its radar

def ropes():  # 1 m long, stretched while they unroll
    for x in np.radians((0, 120, 240)): rod((.55 * np.sin(x), 0, .55 * np.cos(x) - .2), (.16 * np.sin(x), 1, .16 * np.cos(x)), .013, (.92, .90, .84), 4)
    p = [(.30 * np.sin(u * 3.1) + .06 * np.sin(u * 40), u, -.25 + .10 * np.cos(u * 37)) for u in np.linspace(0, 1, 36)]  # the cable for data and power
    for a, b in zip(p, p[1:]): rod(a, b, .016, (.86, .60, .42), 4)

def bits(row): return [int(b) for n in row for b in f'{n:010b}']
def words(text): return [ord(c) - 64 for c in text]
def chute():
    """Each ring has 80 strips, ten for each number: DARE, MIGHTY, THINGS, and where the Jet Propulsion Laboratory is."""
    rows = [bits(words(w) + [127] * (8 - len(w))) for w in ('DARE', 'MIGHTY', 'THINGS')] + [bits([34, 11, 58, 14, 118, 10, 31, 23])]
    RED, PALE, n, up = (.78, .10, .07), (.95, .94, .92), 80, 2.9
    high = lambda r: 46.5 + 3.4 * np.sqrt(max(0, 1 - (r / 8.6) ** 2))
    def strip(r0, y0, r1, y1, row, puff):
        a = np.arange(n * 2 + 1) / n * np.pi; bulge = 1 + puff * (np.arange(n * 2 + 1) % 2)
        v = [(r * b * np.sin(x), y, r * b * np.cos(x)) for r, y in ((r0, y0), (r1, y1)) for x, b in zip(a, bulge)]; m = n * 2 + 1
        add(v, [t for i in range(n * 2) for t in ((i, i + 1, m + i + 1), (i, m + i + 1, m + i))], np.array([RED if row[i // 2] else PALE for i in range(n * 2) for _ in (0, 1)]))
    for row, r0, r1 in zip(rows, (.65, 3.3, 5.4), (3.3, 5.4, 7.6)):
        for k in range(3): a, b = r0 + (r1 - r0) * k / 3, r0 + (r1 - r0) * (k + 1) / 3; strip(a, high(a), b, high(b), row, .008)
    strip(7.85, high(7.6) - .9, 7.95, high(7.6) - 3.3, rows[3], .012)
    for x in np.arange(40) / 40 * 2 * np.pi: rod((.05 * np.sin(x), up + 7, .05 * np.cos(x)), (7.9 * np.sin(x), high(7.6) - 3.3, 7.9 * np.cos(x)), .02, (.80, .78, .72), 3); rod((7.9 * np.sin(x), high(7.6) - .9, 7.9 * np.cos(x)), (7.6 * np.sin(x), high(7.6), 7.6 * np.cos(x)), .02, (.80, .78, .72), 3)
    rod((0, up, 0), (0, up + 7, 0), .07, (.55, .50, .42))
    V[:] = [v - (0, up, 0) for v in V]

def pack():
    out = bytearray(struct.pack('<i', 6))
    for part in (rover, stage, ropes, shell, shield, chute):
        V.clear(); F.clear(); C.clear(); part()
        v, f, c = np.concatenate(V), np.concatenate(F), (np.concatenate(C)[:, :3].clip(0, 1) * 255).astype(np.uint8)
        half = np.abs(v).max()  # not moved, so that all parts fit together
        grid, back = np.unique(np.round(v / half * 32767).astype(np.int16), axis=0, return_inverse=True); f = back.reshape(-1)[f]
        real = (f[:, 0] != f[:, 1]) & (f[:, 1] != f[:, 2]) & (f[:, 0] != f[:, 2]); f, c = f[real], c[real]
        out += struct.pack('<16sf3fii', part.__name__.encode(), half, 0, 1, 0, len(grid), len(f)) + grid.astype('<i2').tobytes() + f.astype('<i4').tobytes() + c.tobytes()
        print('%-8s %6d triangles, up to %.1f m from its middle' % (part.__name__, len(f), half))
    (OUT / 'mars.bin.gz').write_bytes(gzip.compress(bytes(out), 9, mtime=0))

if __name__ == '__main__': path(); pack()
