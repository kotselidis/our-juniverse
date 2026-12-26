"""Takes the lives of two stars out of the MIST grid: src/main/resources/data/lives.csv.

Input: MIST_v1.2_feh_p0.00_afe_p0.0_vvcrit0.0_EEPS.txz from https://mist.science/model_grids.html, unpacked. Needs numpy.
  python3 scripts/lives.py <folder with 00100M.track.eep and 02000M.track.eep>
"""
import sys
from pathlib import Path
import numpy as np

out = ["# MIST v1.2, [Fe/H] = 0, no rotation | star, step, age in years, mass, log10 of light, of temperature in K, of radius (Sun = 1), 1 if hydrogen burns in the core"]
for star, file in ((1, "00100M"), (20, "02000M")):
    path = Path(sys.argv[1]) / f"{file}.track.eep"
    names = [l for l in path.read_text().splitlines() if l.startswith("#")][-1][1:].split()
    t = np.loadtxt(path)
    c = lambda n: t[:, names.index(n)]
    for i in range(len(t)):
        burns = int(c("center_h1")[i] > 1e-3 and c("phase")[i] >= 0)
        out.append(f"{star},{i},{c('star_age')[i]:.9e},{c('star_mass')[i]:.4f},{c('log_L')[i]:.4f},{c('log_Teff')[i]:.4f},{c('log_R')[i]:.4f},{burns}")
(Path(__file__).parent.parent / "src/main/resources/data/lives.csv").write_text("\n".join(out) + "\n")
print(len(out) - 1, "steps")
