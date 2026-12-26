#!/usr/bin/env python3
"""Packs NASA's 3D models of spacecraft: src/main/resources/data/crafts.bin.gz.

  uv venv v && uv pip install -p v/bin/python trimesh numpy pillow scipy networkx fast-simplification && v/bin/python scripts/crafts.py <folder for the downloads>
For each craft: name, meters for its longest side, which way its antenna or shield looks, then corners and triangles with a color.
"""
import gzip, struct, sys, urllib.parse, urllib.request
from pathlib import Path
import fast_simplification, numpy as np, trimesh
from PIL import Image

FROM = 'https://raw.githubusercontent.com/nasa/NASA-3D-Resources/master/'
MODELS = {  # file, meters for one unit, axis of the antenna (or the heat shield)
    'voyager': ('3D Models/Voyager Probe (A)/Voyager Probe (A).glb', 36.6, (0, 1, 0)),
    'cassini': ('3D Models/Cassini-Huygens (A)/Cassini-Huygens (A).glb', 1, (0, 1, 0)),
    'newhorizons': ('3D Printing/New Horizons/7399_05_rp_%s.stl', .508, (0, 1, 0)),
    'rosetta': ('3D Models/Rosetta/Rosetta.glb', 1, (0, 0, 1)),
    'juno': ('3D Models/Juno (B)/Juno (B).glb', .86, (0, 1, 0)),
    'lander': ('3D Models/Apollo Lunar Module/Apollo Lunar Module.glb', 1.42, (0, 1, 0)),  # up; its ladder looks along z
    'parker': ('3D Models/Parker Solar Probe/Parker Solar Probe.glb', 1, (0, 0, -1)),
}

def get(name):
    to = Path(sys.argv[1]) / name.split('/')[-1]
    if not to.exists(): urllib.request.urlretrieve(FROM + urllib.parse.quote(name), to)
    return to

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

def model(name, file):
    if name == 'newhorizons':  # three parts for a 3D printer, put together here; the colors are ours
        body, dish, power = (trimesh.load(get(file % p)) for p in ('body', 'antenna', 'rtg'))
        dish.apply_translation((0, 1.72, 0))
        power.apply_transform(trimesh.transformations.rotation_matrix(-np.pi / 2, (1, 0, 0))); power.apply_translation((-.06, 1.0, -1.8))
        return [(g.vertices, g.faces, np.tile(c, (len(g.faces), 1))) for g, c in ((body, (.80, .58, .26)), (dish, (.86, .86, .84)), (power, (.20, .20, .21)))]
    scene, parts = trimesh.load(get(file), force='scene'), []
    for node in scene.graph.nodes_geometry:
        move, which = scene.graph[node]; g = scene.geometry[which]
        if len(getattr(g, 'faces', ())): parts.append((trimesh.transform_points(g.vertices, move), g.faces, colors(g, g.faces)))
    if name == 'lander':  # its small nozzles have more triangles than all the rest
        parts = [(v, f, c) if len(f) < 400 or len(np.unique(c, axis=0)) > 1 else (*fast_simplification.simplify(np.asarray(v, np.float32), np.asarray(f), .72), c) for v, f, c in ((v, f, c) for v, f, c in parts)]
        parts = [(v, f, c[:1].repeat(len(f), 0) if len(c) != len(f) else c) for v, f, c in parts]
    return parts

out = bytearray(struct.pack('<i', len(MODELS)))
for name, (file, scale, dish) in MODELS.items():
    V, F, C, n = [], [], [], 0
    for v, f, c in model(name, file):
        V.append(v); F.append(f + n); C.append(c); n += len(v)
    V, F, C = np.concatenate(V) * scale, np.concatenate(F), (np.concatenate(C).clip(0, 1) * 255).astype(np.uint8)
    middle, half = (V.max(0) + V.min(0)) / 2, (V.max(0) - V.min(0)).max() / 2
    grid, back = np.unique(np.round((V - middle) / half * 32767).astype(np.int16), axis=0, return_inverse=True)
    F = back.reshape(-1)[F]
    real = (F[:, 0] != F[:, 1]) & (F[:, 1] != F[:, 2]) & (F[:, 0] != F[:, 2]); F, C = F[real], C[real]
    out += struct.pack('<16sf3fii', name.encode(), half, *dish, len(grid), len(F)) + grid.astype('<i2').tobytes() + F.astype('<i4').tobytes() + C.tobytes()
    print('%-12s %6d triangles, %5.1f m' % (name, len(F), 2 * half))
Path('src/main/resources/data/crafts.bin.gz').write_bytes(gzip.compress(bytes(out), 9, mtime=0))
