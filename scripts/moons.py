#!/usr/bin/env python3
"""Fits an ellipse that slowly turns to 60 years of positions of each moon from JPL Horizons, and writes data/moons.csv. Needs numpy.
usage: moons.py <table with JPL's mean elements> <folder that keeps Horizons' answers>"""
import os, sys, time, urllib.parse, urllib.request
import numpy as np

GM = dict(Earth=403503.24, Mars=42828.37, Jupiter=126686534, Saturn=37931207, Uranus=5793951, Neptune=6835100, Pluto=975.5)
CENTER = dict(Earth=399, Mars=499, Jupiter=599, Saturn=699, Uranus=799, Neptune=899, Pluto=999)
POLE = dict(Mars=(317.68143, 52.8865), Jupiter=(268.056595, 64.495303), Saturn=(40.589, 83.537), Uranus=(257.311 - 180, 15.175), Neptune=(299.36, 43.46), Pluto=(132.993, -6.163))
D, EPS, J2000, AU = np.pi / 180, 23.43929111 * np.pi / 180, 2451545.0, 149597870.7

def ask(number, planet):
    file = f'{sys.argv[2]}/{number}.csv'
    if not os.path.exists(file):
        text = ''
        for start, stop in (('1990-01-01', '2049-12-01'), ('2000-01-01', '2030-01-01'), ('2005-01-01', '2018-01-01')):
            q = dict(format='text', COMMAND=f"'{number}'", OBJ_DATA='NO', EPHEM_TYPE='VECTORS', CENTER=f"'500@{CENTER[planet]}'", START_TIME=f"'{start}'", STOP_TIME=f"'{stop}'", STEP_SIZE="'800'", VEC_TABLE="'2'", OUT_UNITS="'KM-S'", CSV_FORMAT="'YES'")
            text = urllib.request.urlopen('https://ssd.jpl.nasa.gov/api/horizons.api?' + urllib.parse.urlencode(q), timeout=90).read().decode()
            if '$$SOE' in text: break
        if '$$SOE' not in text:
            print(number, 'has no answer:', ' '.join(text.split())[-160:], flush=True); return None
        open(file, 'w').write('\n'.join(','.join(c.strip() for k, c in enumerate(l.split(',')[:8]) if k != 1) for l in text.split('$$SOE')[1].split('$$EOE')[0].strip().split('\n')))
        time.sleep(0.1)
    return np.loadtxt(file, delimiter=',')

def plane(ra, dec):
    r, d = ra * D, dec * D
    turn = lambda v: np.array([v[0], v[1] * np.cos(EPS) + v[2] * np.sin(EPS), -v[1] * np.sin(EPS) + v[2] * np.cos(EPS)])
    z = turn([np.cos(d) * np.cos(r), np.cos(d) * np.sin(r), np.sin(d)]); x = turn([-np.sin(r), np.cos(r), 0])
    return np.array([x, np.cross(z, x), z])

def beat(t, signal, near, width, steps):
    """The rate at which the signal turns around, and where it was at t = 0."""
    for _ in range(7):
        rates = near + np.linspace(-width, width, steps); power = np.abs(np.exp(-1j * np.outer(rates, t)) @ signal)
        near = rates[power.argmax()]; width *= 6 / steps
    mean = (np.exp(-1j * near * t) @ signal) / len(t)
    return near, np.abs(mean), np.angle(mean)

def place(t, o, frame):
    a, e, i, node, w, M, n, dn, dw, size, pace, start = o
    M, node, w = M + n * t + size * np.sin(pace * t + start), node + dn * t, w + dw * t; E = M + e * np.sin(M)
    for _ in range(40): E = E - (E - e * np.sin(E) - M) / (1 - e * np.cos(E))
    x, y = a * (np.cos(E) - e), a * np.sqrt(1 - e * e) * np.sin(E)
    X, Y = x * np.cos(w) - y * np.sin(w), x * np.sin(w) + y * np.cos(w)
    return np.stack([X * np.cos(node) - Y * np.cos(i) * np.sin(node), X * np.sin(node) + Y * np.cos(i) * np.cos(node), Y * np.sin(i)], 1) @ frame

def p2(o, t, days, frame):
    """Where it is a moment later."""
    o = o.copy(); o[5] += 0.05; return place(t, o, frame)

def improve(best, t, frame, real, cost, many):
    span = np.ptp(t); scale = np.array([best[0], 1, 1, 1, 1, 1, 1 / span, 1 / span, 1 / span, 1, 1 / span, 1])[:many]; damp, now = 1e-3, cost(best)
    for _ in range(60):
        nudge = lambda k: np.concatenate([scale * 1e-6 * (np.arange(many) == k), np.zeros(12 - many)])
        base = place(t, best, frame); J = np.stack([(place(t, best + nudge(k), frame) - base).ravel() / 1e-6 for k in range(many)], 1)
        A = J.T @ J; new = best.copy(); new[:many] += scale * np.linalg.solve(A + damp * np.diag(np.diag(A) + 1e-9 * A[0, 0]), J.T @ (real - base).ravel()); c = cost(new)
        if c < now: gain = 1 - c / now; best, now, damp = new, c, damp / 5
        else: damp *= 8; gain = 1
        if gain < 1e-9 or damp > 1e12: break
    return best

def fit(v, planet, frame, days):
    t = v[:, 0] - J2000; r = v[:, 1:4] @ frame.T; u = v[:, 4:7] @ frame.T; mu = GM[planet]
    R = np.linalg.norm(r, axis=1); h = np.cross(r, u); H = np.linalg.norm(h, axis=1)
    i = np.arccos(h[:, 2] / H); node = np.arctan2(h[:, 0], -h[:, 1]); back = -1 if np.median(i) > np.pi / 2 else 1
    ev = np.cross(u, h) / mu - r / R[:, None]; e = np.linalg.norm(ev, axis=1)
    N = np.stack([np.cos(node), np.sin(node), 0 * node], 1); W = np.cross(h / H[:, None], N)
    w = np.arctan2((ev * W).sum(1), (ev * N).sum(1)); f = np.arctan2((r * W).sum(1), (r * N).sum(1)) - w
    E = 2 * np.arctan2(np.sqrt(np.clip(1 - e, 1e-9, 2)) * np.sin(f / 2), np.sqrt(1 + e) * np.cos(f / 2)); M = E - e * np.sin(E)
    n0 = 2 * np.pi / days
    n, _, long = beat(t, np.exp(1j * (M + w + back * node)), n0, min(n0 * 0.02, 5 * D), 12001)
    slow = min(np.pi / (t[1] - t[0]), n0 / 8)
    dp, em, peri = beat(t, e * np.exp(1j * (w + back * node)), 0, slow, 6001)
    dn, im, asc = beat(t, 2 * np.sin((i if back > 0 else np.pi - i) / 2) * np.exp(1j * node), 0, slow, 6001)
    tilt = 2 * np.arcsin(min(1, im / 2)); tilt = tilt if back > 0 else np.pi - tilt
    o = [R.mean() / (1 + em * em / 2), em, tilt, asc, peri - back * asc, long - peri, n - dp, dn, dp - back * dn, 0, 0, 0]
    real = v[:, 1:4]; cost = lambda x: np.sum((place(t, x, frame) - real) ** 2) if 0 <= x[1] < 0.95 else np.inf
    best = improve(np.array(o), t, frame, real, cost, 9)
    # some moons swing back and forth, because another moon or the Sun pulls: what is left along the way?
    for _ in range(2):
        p = place(t, best, frame); up = np.cross(p, p2(best, t, days, frame)); up /= np.linalg.norm(up, axis=1)[:, None]
        left = np.arctan2((np.cross(p, real) * up).sum(1), (p * real).sum(1)); old = best[9] * np.sin(best[10] * t + best[11]); left = left + old - (left + old).mean()
        found = None
        for pace in np.concatenate([np.linspace(2 * np.pi / 44000, 2 * np.pi / 4000, 120), np.linspace(2 * np.pi / 4000, 2 * np.pi / 120, 3000)]):
            X = np.stack([np.sin(pace * t), np.cos(pace * t), np.ones_like(t), t / 1e4], 1); c, *_ = np.linalg.lstsq(X, left, rcond=None); rest = ((X @ c - left) ** 2).sum()
            if found is None or rest < found[0]: found = rest, pace, c
        _, pace, c = found
        trial = best.copy(); trial[5] += c[2]; trial[6] += c[3] / 1e4; trial[9:] = np.hypot(c[0], c[1]), pace, np.arctan2(c[1], c[0])
        trial = improve(trial, t, frame, real, cost, 12)
        if cost(trial) < 0.7 * cost(best) and trial[9] < 1: best = trial
        else: break
    p = place(t, best, frame); off = np.degrees(np.arctan2(np.linalg.norm(np.cross(p, real), axis=1), (p * real).sum(1)))
    return best, np.sqrt((off ** 2).mean()), t

lines = [l.rstrip('\n').split(',') for l in open(sys.argv[1]) if l[0] != '#']; errors = []
with open('src/main/resources/data/moons.csv', 'w') as out:
    out.write('# fitted to JPL Horizons, 1990 to 2049: planet, name, number, pole of the plane ra, dec (empty: ecliptic), a km, e, and at J2000 in degrees i, node, w, M, then degrees in a day of M, node, w; a swing of M: size in degrees, degrees in a day, start; GM, radius km, typical error in degrees\n')
    for m in lines:
        v = ask(m[2], m[0])
        if v is None: continue
        ra, dec = (m[14], m[15]) if m[3] == 'Laplace' else ('', '') if m[3] == 'ecliptic' else POLE[m[0]]
        frame = np.eye(3) if ra == '' else plane(float(ra), float(dec))
        o, off, t = fit(v, m[0], frame, float(m[11])); errors.append((off, m[1]))
        deg = np.degrees(o[2:]); deg[1:4] %= 360; deg[9] %= 360
        out.write(','.join([m[0], m[1], m[2], f'{float(ra):.4f}' if ra != '' else '', f'{float(dec):.4f}' if ra != '' else '', f'{o[0]:.1f}', f'{o[1]:.6f}', *(f'{x:.4f}' for x in deg[:4]), *(f'{x:.9f}' for x in deg[4:7]), f'{deg[7]:.4f}', f'{deg[8]:.7f}', f'{deg[9]:.3f}', m[16], m[17], f'{off:.2f}']) + '\n'); out.flush()
errors.sort(); print(len(errors), 'moons; typical error: median %.2f degrees; under 5 degrees: %d; worst:' % (errors[len(errors) // 2][0], sum(e[0] < 5 for e in errors)), [(n, round(e, 1)) for e, n in errors[-15:]])
