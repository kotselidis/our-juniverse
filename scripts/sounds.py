"""Packs the pronunciation dictionary of Misaki (Apache 2.0) for the narrator's answers: src/main/resources/data/sounds.txt.gz.

  v/bin/python scripts/sounds.py   (the environment of speak.py)
"""
import gzip, json
from importlib.resources import files
from pathlib import Path

DATA = Path(__file__).parent.parent / "src/main/resources/data"
words = {}
for name in ("us_silver", "us_gold"):  # the second one was checked by people
    for word, sound in json.loads((files("misaki") / "data" / f"{name}.json").read_text()).items():
        end = None
        if isinstance(sound, dict):  # another one before a pause
            end, sound = sound.get("None"), sound["DEFAULT"]
        if sound and "\t" not in word:
            words[word] = (sound, end or "")
lines = [f"{w}\t{s}\t{e}".rstrip("\t").replace("ɾ", "T").replace("ʔ", "t") for w, (s, e) in sorted(words.items())]
(DATA / "sounds.txt.gz").write_bytes(gzip.compress("\n".join(lines).encode(), 9, mtime=0))
print(len(lines), "words")
