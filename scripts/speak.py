"""Writes down how the narrator pronounces every story: src/main/resources/data/speech.txt.

Run it again after a change in stories.txt, life.txt or missions.txt:
  uv venv -p 3.12 v && uv pip install -p v/bin/python 'misaki[en]' 'torch<2.9' pip && v/bin/python -m spacy download en_core_web_sm
  v/bin/python scripts/speak.py
"""
import re, zlib
from pathlib import Path
from misaki import en

DATA = Path(__file__).parent.parent / "src/main/resources/data"
# names that are not in the dictionary
NAMES = {"Cassini": "kəsˈini", "Huygens": "hˈIɡənz", "Halley": "hˈæli", "Herschel": "hˈɜɹʃəl", "Bennu": "bˈɛnu", "Chasma": "kˈæzmə", "Haumea": "hWmˈAə", "Makemake": "mˌɑkAmˈɑkA", "Arrokoth": "ˈæɹəkˌɑθ", "Philae": "fˈIli",
         "Neil": "nˈil", "Armstrong": "ˈɑɹmstɹˌɔŋ", "Conrad": "kˈɑnɹæd", "Gordon": "ɡˈɔɹdᵊn", "Shepard": "ʃˈɛpəɹd", "Fra Mauro": "fɹˈɑ mˈWɹO", "Irwin": "ˈɜɹwɪn", "Hadley": "hˈædli", "Mattingly": "mˈæTɪŋli",
         "Cernan": "sˈɜɹnən", "Ronald": "ɹˈɑnᵊld", "Evans": "ˈɛvənz", "Schmitt": "ʃmˈɪt", "Jezero": "jˈɛzəɹO"}

g2p = en.G2P(trf=False, british=False, fallback=None)
out = ["# id | checksum of the text | how it sounds, one breath after the other"]
for file in ("stories.txt", "life.txt", "missions.txt"):
    for line in (DATA / file).read_text().splitlines():
        if not line or line[0] in "#*" or "|land " in line:  # there we hear the radio
            continue
        parts = line.split("|")
        text = parts[-1].strip()
        marked = text
        for name, sound in NAMES.items():
            marked = re.sub(rf"\b{name}('s)?\b", lambda m: f"[{m.group()}](/{sound}{'z' if m.group(1) else ''}/)", marked)
        said, breath = [], ""
        for sentence in re.split(r"(?<=[.!?]) ", marked):
            sound, tokens = g2p(sentence)
            missing = [t.text for t in tokens if not t.phonemes and t.text.strip()]
            assert not missing and "❓" not in sound, (parts[0], missing)
            sound = sound.strip()
            if breath and len(breath) + len(sound) > 190:
                said.append(breath)
                breath = ""
            breath = (breath + " " + sound).strip()
        said.append(breath)
        assert max(map(len, said)) < 500
        out.append(f"{parts[0]}|{zlib.crc32(text.encode()):08x}|{'¦'.join(said)}")
(DATA / "speech.txt").write_text("\n".join(out) + "\n")
print(len(out) - 1, "stories")
