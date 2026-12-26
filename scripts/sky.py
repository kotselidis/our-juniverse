"""Makes towns.csv and figures.csv for My sky. Run it from the repository: python3 scripts/sky.py

The towns are those of the time zone database (public domain, https://www.iana.org/time-zones), as every Mac and Linux computer has it, and some more.
The figures are our own drawing: each point is the brightest star of stars.csv close to the place written here.
"""
import math, re
from pathlib import Path

DATA = Path(__file__).parent.parent / "src/main/resources/data"
ZONES = Path("/usr/share/zoneinfo")

MORE = """GR Thessaloniki 40.64 22.94|GR Patras 38.25 21.73|GR Heraklion 35.34 25.13|GR Larissa 39.64 22.42|GR Volos 39.36 22.94|GR Ioannina 39.66 20.85|GR Rhodes 36.44 28.22|GR Chania 35.51 24.02|GR Kalamata 37.04 22.11|GR Corfu 39.62 19.92
GB Manchester 53.48 -2.24|GB Birmingham 52.48 -1.90|GB Liverpool 53.41 -2.98|GB Leeds 53.80 -1.55|GB Glasgow 55.86 -4.25|GB Edinburgh 55.95 -3.19|GB Bristol 51.45 -2.59|GB Cardiff 51.48 -3.18|GB Belfast 54.60 -5.93|GB Cambridge 52.21 0.12|GB Oxford 51.75 -1.26|IE Cork 51.90 -8.47
DE Munich 48.14 11.58|DE Hamburg 53.55 9.99|DE Cologne 50.94 6.96|DE Frankfurt 50.11 8.68|DE Stuttgart 48.78 9.18|DE Leipzig 51.34 12.37|DE Dresden 51.05 13.74|DE Heidelberg 49.40 8.69|AT Graz 47.07 15.44|AT Salzburg 47.80 13.05|CH Geneva 46.20 6.14|CH Bern 46.95 7.45|CH Basel 47.56 7.59
FR Marseille 43.30 5.37|FR Lyon 45.76 4.84|FR Toulouse 43.60 1.44|FR Nice 43.70 7.27|FR Bordeaux 44.84 -0.58|FR Lille 50.63 3.06|FR Strasbourg 48.57 7.75|ES Barcelona 41.39 2.17|ES Valencia 39.47 -0.38|ES Seville 37.39 -5.98|ES Bilbao 43.26 -2.93|ES Malaga 36.72 -4.42|PT Porto 41.15 -8.61
IT Milan 45.46 9.19|IT Naples 40.85 14.27|IT Turin 45.07 7.69|IT Florence 43.77 11.26|IT Venice 45.44 12.32|IT Bologna 44.49 11.34|IT Palermo 38.12 13.36|NL Rotterdam 51.92 4.48|NL Utrecht 52.09 5.12|NL Eindhoven 51.44 5.48|BE Antwerp 51.22 4.40|BE Ghent 51.05 3.72
SE Gothenburg 57.71 11.97|SE Malmo 55.60 13.00|NO Bergen 60.39 5.32|NO Tromso 69.65 18.96|DK Aarhus 56.16 10.20|FI Tampere 61.50 23.79|PL Krakow 50.06 19.94|PL Gdansk 54.35 18.65|PL Wroclaw 51.11 17.04|CZ Brno 49.20 16.61|RO Cluj-Napoca 46.77 23.59|RO Timisoara 45.75 21.23|BG Plovdiv 42.14 24.75|BG Varna 43.21 27.91
TR Ankara 39.93 32.86|TR Izmir 38.42 27.14|TR Antalya 36.90 30.71|UA Odesa 46.48 30.73|UA Lviv 49.84 24.03|UA Kharkiv 49.99 36.23|CY Limassol 34.68 33.04|IL Tel_Aviv 32.09 34.78|IL Haifa 32.79 34.99|EG Alexandria 31.20 29.92|EG Luxor 25.69 32.64
IN Mumbai 19.08 72.88|IN Delhi 28.61 77.21|IN Bangalore 12.97 77.59|IN Hyderabad 17.39 78.49|IN Chennai 13.08 80.27|IN Pune 18.52 73.86|IN Ahmedabad 23.02 72.57|IN Jaipur 26.91 75.79|PK Lahore 31.55 74.34|PK Islamabad 33.68 73.05|JP Osaka 34.69 135.50|JP Kyoto 35.01 135.77|JP Sapporo 43.06 141.35|JP Fukuoka 33.59 130.40|KR Busan 35.18 129.08|VN Hanoi 21.03 105.85
CN Beijing 39.90 116.41|CN Shenzhen 22.54 114.06|CN Guangzhou 23.13 113.26|CN Chengdu 30.57 104.07|CN Wuhan 30.59 114.31|CN Hangzhou 30.27 120.16|SA Mecca 21.39 39.86|SA Jeddah 21.49 39.19|AE Abu_Dhabi 24.45 54.38|MA Marrakesh 31.63 -7.99|ZA Cape_Town -33.92 18.42|ZA Durban -29.86 31.02|ZA Pretoria -25.75 28.19|NG Abuja 9.06 7.49|TZ Arusha -3.37 36.68
BR Rio_de_Janeiro -22.91 -43.17 America/Sao_Paulo|BR Brasilia -15.79 -47.88 America/Sao_Paulo|BR Porto_Alegre -30.03 -51.23 America/Sao_Paulo|BR Curitiba -25.43 -49.27 America/Sao_Paulo|AR Rosario -32.95 -60.66 America/Argentina/Buenos_Aires|CO Medellin 6.24 -75.58|PE Cusco -13.53 -71.97|MX Guadalajara 20.67 -103.35 America/Mexico_City
US Boston 42.36 -71.06 America/New_York|US Washington 38.91 -77.04 America/New_York|US Philadelphia 39.95 -75.17 America/New_York|US Atlanta 33.75 -84.39 America/New_York|US Miami 25.76 -80.19 America/New_York|US Pittsburgh 40.44 -80.00 America/New_York|US Raleigh 35.78 -78.64 America/New_York|US Houston 29.76 -95.37 America/Chicago|US Dallas 32.78 -96.80 America/Chicago|US Austin 30.27 -97.74 America/Chicago|US San_Antonio 29.42 -98.49 America/Chicago|US Minneapolis 44.98 -93.27 America/Chicago|US New_Orleans 29.95 -90.07 America/Chicago|US Nashville 36.16 -86.78 America/Chicago
US San_Francisco 37.77 -122.42 America/Los_Angeles|US San_Jose 37.34 -121.89 America/Los_Angeles|US San_Diego 32.72 -117.16 America/Los_Angeles|US Seattle 47.61 -122.33 America/Los_Angeles|US Portland 45.52 -122.68 America/Los_Angeles|US Las_Vegas 36.17 -115.14 America/Los_Angeles|US Salt_Lake_City 40.76 -111.89 America/Denver|US Cape_Canaveral 28.39 -80.61 America/New_York
CA Montreal 45.50 -73.57 America/Toronto|CA Ottawa 45.42 -75.70 America/Toronto|CA Calgary 51.05 -114.07 America/Edmonton|AU Canberra -35.28 149.13 Australia/Sydney|AU Gold_Coast -28.02 153.40 Australia/Brisbane|NZ Wellington -41.29 174.78 Pacific/Auckland|NZ Christchurch -43.53 172.64 Pacific/Auckland"""

COUNTRY = dict(l.split("\t")[:2] for l in (ZONES / "iso3166.tab").read_text().splitlines() if l[0] != "#")
COUNTRY["GB"] = "United Kingdom"


def angle(text):  # +DDMM or +DDDMMSS
    sign, digits = (-1 if text[0] == "-" else 1), text[1:]
    d = len(digits) - (4 if len(digits) in (6, 7) else 2)
    return sign * (int(digits[:d]) + int(digits[d:d + 2]) / 60 + (int(digits[d + 2:]) / 3600 if len(digits) > d + 2 else 0))


towns, first = {}, {}
for line in (ZONES / "zone.tab").read_text().splitlines():
    if line[0] == "#":
        continue
    code, where, zone = line.split("\t")[:3]
    name = zone.split("/")[-1].replace("_", " ").replace("DumontDUrville", "Dumont d'Urville")
    lat, lon = re.match(r"([+-]\d+)([+-]\d+)", where).groups()
    towns[code, name] = (round(angle(lat), 2), round(angle(lon), 2), zone)
    first.setdefault(code, zone)
for entry in MORE.replace("\n", "|").split("|"):
    p = entry.split()
    towns.setdefault((p[0], p[1].replace("_", " ")), (float(p[2]), float(p[3]), p[4] if len(p) > 4 else first[p[0]]))
(DATA / "towns.csv").write_text("# town | country | latitude | longitude | time zone; from the time zone database, https://www.iana.org/time-zones, and more towns added by hand\n" + "".join(
    f"{name}|{COUNTRY[code]}|{lat}|{lon}|{zone}\n" for (code, name), (lat, lon, zone) in sorted(towns.items(), key=lambda t: t[0][1])))

STARS = [tuple(map(float, l.split(",")[:3])) for l in (DATA / "stars.csv").read_text().splitlines() if l[0] != "#"]


def star(hours, dec, mag, what):
    """The star of the catalog that is meant."""
    h, m = hours.split(":")
    ra, best = (int(h) + float(m) / 60) * 15, None
    for s in STARS:
        off = math.hypot((s[0] - ra + 180) % 360 - 180 if abs(dec) > 89 else ((s[0] - ra + 180) % 360 - 180) * math.cos(math.radians(dec)), s[1] - dec) if abs(dec) < 88 else math.hypot(s[1] - dec, 0)
        if off < 0.35 and (best is None or abs(s[2] - mag) + off < best[0]):
            best = abs(s[2] - mag) + off, s
    assert best and best[0] < 0.75, (what, hours, dec, mag, best)
    return best[1]


FIGURES = """Big Dipper|a 11:03.7 61.75 1.8 b 11:01.8 56.38 2.4 c 11:53.8 53.69 2.4 d 12:15.4 57.03 3.3 e 12:54.0 55.96 1.8 f 13:23.9 54.93 2.2 g 13:47.5 49.31 1.9|abcdefg da
Little Dipper|a 2:31.8 89.26 2.0 d 17:32.2 86.59 4.4 e 16:46.0 82.04 4.2 z 15:44.1 77.79 4.3 b 14:50.7 74.16 2.1 g 15:20.7 71.83 3.0 h 16:17.5 75.76 4.9|adezbghz
Cassiopeia|b 0:09.2 59.15 2.3 a 0:40.5 56.54 2.2 g 0:56.7 60.72 2.2 d 1:25.8 60.24 2.7 e 1:54.4 63.67 3.4|bagde
Cepheus|a 21:18.6 62.59 2.5 b 21:28.7 70.56 3.2 g 23:39.3 77.63 3.2 i 22:49.7 66.20 3.5 z 22:10.9 58.20 3.4|abgiza ib
Dragon|g 17:56.6 51.49 2.2 b 17:30.4 52.30 2.8 x 17:53.5 56.87 3.7 d 19:12.6 67.66 3.1 c 18:21.0 72.73 3.6 z 17:08.8 65.71 3.2 h 16:24.0 61.51 2.7 i 15:24.9 58.97 3.3 a 14:04.4 64.38 3.7 k 12:33.5 69.79 3.9 l 11:31.4 69.33 3.8|gbxgx xdczhiakl
Orion|a 5:55.2 7.41 0.5 g 5:25.1 6.35 1.6 d 5:32.0 -0.30 2.2 e 5:36.2 -1.20 1.7 z 5:40.8 -1.94 1.7 k 5:47.8 -9.67 2.1 b 5:14.5 -8.20 0.1|agdbkza dez
Taurus|a 4:35.9 16.51 0.9 b 5:26.3 28.61 1.7 z 5:37.6 21.14 3.0 e 4:28.6 19.18 3.5 g 4:19.8 15.63 3.6 l 4:00.7 12.49 3.5 p 3:47.5 24.11 2.9|zagl geb ep
Gemini|a 7:34.6 31.89 1.6 b 7:45.3 28.03 1.1 g 6:37.7 16.40 1.9 e 6:43.9 25.13 3.0 m 6:22.9 22.51 2.9 d 7:20.1 21.98 3.5 z 7:04.1 20.57 4.0 t 7:11.1 30.25 4.4|atem bdzg ab
Great Dog|a 6:45.1 -16.72 -1.4 b 6:22.7 -17.96 2.0 d 7:08.4 -26.39 1.8 e 6:58.6 -28.97 1.5 h 7:24.1 -29.30 2.5 o 7:03.0 -23.83 3.0|baodh de
Little Dog|a 7:39.3 5.22 0.4 b 7:27.2 8.29 2.9|ab
Leo|a 10:08.4 11.97 1.4 h 10:07.3 16.76 3.5 g 10:20.0 19.84 2.0 z 10:16.7 23.42 3.4 m 9:52.8 26.01 3.9 e 9:45.9 23.77 3.0 d 11:14.1 20.52 2.6 b 11:49.1 14.57 2.1 t 11:14.2 15.43 3.3|ahgzme gdbtdt tha
Virgo|a 13:25.2 -11.16 1.0 g 12:41.7 -1.45 2.7 d 12:55.6 3.40 3.4 e 13:02.2 10.96 2.8 h 12:19.9 -0.67 3.9 b 11:50.7 1.76 3.6 z 13:34.7 -0.60 3.4|bhga gde dza
Herdsman|a 14:15.7 19.18 0.0 e 14:45.0 27.07 2.4 d 15:15.5 33.31 3.5 b 15:01.9 40.39 3.5 g 14:32.1 38.31 3.0 r 14:31.8 30.37 3.6 h 13:54.7 18.40 2.7|aedbgra ah
Northern Crown|t 15:32.9 31.36 4.1 b 15:27.8 29.11 3.7 a 15:34.7 26.71 2.2 g 15:42.7 26.30 3.8 d 15:49.6 26.07 4.6 e 15:57.6 26.88 4.1|tbagde
Hercules|z 16:41.3 31.60 2.8 h 16:42.9 38.92 3.5 p 17:15.0 36.81 3.2 e 17:00.3 30.93 3.9 b 16:30.2 21.49 2.8 d 17:15.0 24.84 3.1|zhpez zb ed
Lyra|a 18:36.9 38.78 0.0 z 18:44.8 37.61 4.4 b 18:50.1 33.36 3.5 g 18:58.9 32.69 3.2 d 18:54.5 36.90 4.3|azbgdz
Swan|a 20:41.4 45.28 1.25 g 20:22.2 40.26 2.2 h 19:56.3 35.08 3.9 b 19:30.7 27.96 3.1 d 19:45.0 45.13 2.9 e 20:46.2 33.97 2.5 z 21:12.9 30.23 3.2|aghb dgez
Eagle|a 19:50.8 8.87 0.8 g 19:46.3 10.61 2.7 b 19:55.3 6.41 3.7 z 19:05.4 13.86 3.0 d 19:25.5 3.11 3.4 l 19:06.2 -4.88 3.4 t 20:11.3 -0.82 3.2|gabt gzdl ad
Scorpius|a 16:29.4 -26.43 1.0 b 16:05.4 -19.81 2.6 d 16:00.3 -22.62 2.3 p 15:58.9 -26.11 2.9 s 16:21.2 -25.59 2.9 t 16:35.9 -28.22 2.8 e 16:50.2 -34.29 2.3 m 16:51.9 -38.05 3.0 z 16:54.6 -42.36 3.6 h 17:12.2 -43.24 3.3 q 17:37.3 -43.00 1.9 i 17:47.6 -40.13 3.0 k 17:42.5 -39.03 2.4 l 17:33.6 -37.10 1.6|bdp dsatemzhqikl
Sagittarius|e 18:24.2 -34.38 1.8 d 18:21.0 -29.83 2.7 l 18:28.0 -25.42 2.8 f 18:45.7 -26.99 3.2 s 18:55.3 -26.30 2.1 t 19:06.9 -27.67 3.3 z 19:02.6 -29.88 2.6 g 18:05.8 -30.42 3.0|geztsfldg de dfz
Pegasus|a 23:04.8 15.21 2.5 b 23:03.8 28.08 2.4 g 0:13.2 15.18 2.8 c 0:08.4 29.09 2.1 z 22:41.5 10.83 3.4 t 22:10.2 6.20 3.5 e 21:44.2 9.88 2.4 h 22:43.0 30.22 2.9|abcga azte bh
Andromeda|c 0:08.4 29.09 2.1 d 0:39.3 30.86 3.3 b 1:09.7 35.62 2.1 g 2:03.9 42.33 2.2|cdbg
Perseus|a 3:24.3 49.86 1.8 b 3:08.2 40.96 2.1 g 3:04.8 53.51 2.9 d 3:42.9 47.79 3.0 e 3:57.9 40.01 2.9 z 3:54.1 31.88 2.9 r 3:05.2 38.84 3.4|gadez abr
Charioteer|a 5:16.7 46.00 0.1 b 5:59.5 44.95 1.9 t 5:59.7 37.21 2.6 n 5:26.3 28.61 1.7 i 4:57.0 33.17 2.7 e 5:02.0 43.82 3.0|abtniea
Aries|a 2:07.2 23.46 2.0 b 1:54.6 20.81 2.6 g 1:53.5 19.29 3.9 d 2:50.0 27.26 3.6|dabg
Cancer|a 8:58.5 11.86 4.3 d 8:44.7 18.15 3.9 g 8:43.3 21.47 4.7 i 8:46.7 28.76 4.0 b 8:16.5 9.19 3.5|igda db
Libra|a 14:50.9 -16.04 2.75 b 15:17.0 -9.38 2.6 g 15:35.5 -14.79 3.9 s 15:04.1 -25.28 3.3|sabga
Capricorn|a 20:18.1 -12.54 3.6 b 20:21.0 -14.78 3.1 p 20:46.1 -25.27 4.1 o 20:51.8 -26.92 4.1 z 21:26.7 -22.41 3.7 d 21:47.0 -16.13 2.9 g 21:40.1 -16.66 3.7 t 21:05.9 -17.23 4.1|abpozdgta
Aquarius|e 20:47.7 -9.50 3.8 b 21:31.6 -5.57 2.9 a 22:05.8 -0.32 2.9 g 22:21.7 -1.39 3.8 z 22:28.8 -0.02 3.7 h 22:35.4 -0.12 4.0 l 22:52.6 -7.58 3.7 d 22:54.6 -15.82 3.3|ebagzhld
Pisces|g 23:17.2 3.28 3.7 i 23:39.9 5.63 4.1 o 23:59.3 6.86 4.0 e 1:02.9 7.89 4.3 a 2:02.0 2.76 3.8 p 1:45.4 9.16 4.3 h 1:31.5 15.35 3.6|gioeaph
Southern Cross|a 12:26.6 -63.10 0.8 g 12:31.2 -57.11 1.6 b 12:47.7 -59.69 1.25 d 12:15.1 -58.75 2.8|ag bd
Centaur|a 14:39.6 -60.83 -0.1 b 14:03.8 -60.37 0.6 e 13:39.9 -53.47 2.3 z 13:55.5 -47.29 2.5 t 14:06.7 -36.37 2.1 h 14:35.5 -42.16 2.3 g 12:41.5 -48.96 2.2 d 12:08.4 -50.72 2.6|abezh zt egd
Crane|a 22:08.2 -46.96 1.7 b 22:42.7 -46.88 2.1 g 21:53.9 -37.36 3.0 e 22:48.6 -51.32 3.5|gabe
Southern Triangle|a 16:48.7 -69.03 1.9 b 15:55.1 -63.43 2.8 g 15:18.9 -68.68 2.9|abga
Raven|g 12:15.8 -17.54 2.6 d 12:29.9 -16.52 2.9 b 12:34.4 -23.40 2.7 e 12:10.1 -22.62 3.0|gdbeg
Dolphin|e 20:33.2 11.30 4.0 b 20:37.5 14.60 3.6 a 20:39.6 15.91 3.8 g 20:46.7 16.12 3.9 d 20:43.5 15.07 4.4|ebagdb"""

# name, place, brightness, and how many years its light needs, rounded (from the parallaxes of Hipparcos)
NAMED = """Sirius 6:45.1 -16.72 -1.4 8.6|Canopus 6:24.0 -52.70 -0.6 310|Alpha_Centauri 14:39.6 -60.83 -0.1 4.4|Arcturus 14:15.7 19.18 0.0 37|Vega 18:36.9 38.78 0.0 25|Capella 5:16.7 46.00 0.1 43|Rigel 5:14.5 -8.20 0.1 860|Procyon 7:39.3 5.22 0.4 11.5|Betelgeuse 5:55.2 7.41 0.5 0|Achernar 1:37.7 -57.24 0.5 139|Altair 19:50.8 8.87 0.8 16.7|Aldebaran 4:35.9 16.51 0.9 67|Antares 16:29.4 -26.43 1.0 0|Spica 13:25.2 -11.16 1.0 250|Pollux 7:45.3 28.03 1.1 34|Fomalhaut 22:57.6 -29.62 1.2 25|Deneb 20:41.4 45.28 1.25 0|Regulus 10:08.4 11.97 1.4 79|Castor 7:34.6 31.89 1.6 51|Polaris 2:31.8 89.26 2.0 430|Algol 3:08.2 40.96 2.1 90
Alderamin 21:18.6 62.59 2.5 49|Rasalhague 17:34.9 12.56 2.1 49|Denebola 11:49.1 14.57 2.1 36|Caph 0:09.2 59.15 2.3 55|Menkalinan 5:59.5 44.95 1.9 81|Mizar 13:23.9 54.93 2.2 83|Merak 11:01.8 56.38 2.4 80|Alkaid 13:47.5 49.31 1.9 104|Tau_Ceti 1:44.1 -15.94 3.5 11.9|Epsilon_Eridani 3:32.9 -9.46 3.7 10.5|Eta_Cassiopeiae 0:49.1 57.82 3.4 19.4|Delta_Pavonis 20:08.7 -66.18 3.55 19.9|Beta_Hydri 0:25.7 -77.25 2.8 24.3|Delta_Eridani 3:43.2 -9.76 3.5 29.5|Mu_Herculis 17:46.5 27.72 3.4 27.1|Ankaa 0:26.3 -42.31 2.4 85|Hamal 2:07.2 23.46 2.0 66|Alnair 22:08.2 -46.96 1.7 101|Unukalhai 15:44.3 6.43 2.6 74|Porrima 12:41.7 -1.45 2.7 38|Sheratan 1:54.6 20.81 2.6 59|Gacrux 12:31.2 -57.11 1.6 89|Eta_Cephei 20:45.3 61.84 3.4 46.5|Theta_Ursae_Majoris 9:32.9 51.68 3.2 44|Alphecca 15:34.7 26.71 2.2 75|Alhena 6:37.7 16.40 1.9 109|Pi_Three_Orionis 4:49.8 6.96 3.2 26.3"""

out = ["# What is drawn in My sky; made by scripts/sky.py. figure | name | lines of right ascension and declination    star | name | ra | dec | brightness | years that its light needs, or 0 if nobody knows them well"]
for line in FIGURES.splitlines():
    name, points, lines = line.split("|")
    p = points.split()
    at = {p[i]: star(p[i + 1], float(p[i + 2]), float(p[i + 3]), name) for i in range(0, len(p), 4)}
    paths = ";".join(" ".join(f"{at[c][0]},{at[c][1]}" for c in path) for path in lines.split())
    out.append(f"figure|{name}|{paths}")
for entry in NAMED.replace("\n", "|").split("|"):
    name, ra, dec, mag, far = entry.split()
    s = star(ra, float(dec), float(mag), name)
    out.append(f"star|{name.replace('_', ' ')}|{s[0]}|{s[1]}|{s[2]}|{far}")
(DATA / "figures.csv").write_text("\n".join(out) + "\n")
print(len(towns), "towns,", len(FIGURES.splitlines()), "figures")
