#!/usr/bin/env python3
"""Download complete 114-surah recitation packs from the MP3Quran public API."""
import concurrent.futures
import json
import os
import re
import sys
import time
import urllib.request
import zipfile
from pathlib import Path

API = "https://www.mp3quran.net/api/v3/reciters?language=ar"
OUT = Path("audio-packs")
READERS = [
    ("minshawi", ("المنشاوي", "محمد صديق"), "Minshawi"),
    ("ajmi", ("العجمي", "أحمد بن علي", "احمد بن علي"), "Al-Ajmi"),
    ("islamsobhi", ("إسلام صبحي", "اسلام صبحي"), "Islam-Sobhi"),
]
SURAH_NAMES = [
"الفاتحة","البقرة","آل عمران","النساء","المائدة","الأنعام","الأعراف","الأنفال","التوبة","يونس","هود","يوسف","الرعد","إبراهيم","الحجر","النحل","الإسراء","الكهف","مريم","طه","الأنبياء","الحج","المؤمنون","النور","الفرقان","الشعراء","النمل","القصص","العنكبوت","الروم","لقمان","السجدة","الأحزاب","سبأ","فاطر","يس","الصافات","ص","الزمر","غافر","فصلت","الشورى","الزخرف","الدخان","الجاثية","الأحقاف","محمد","الفتح","الحجرات","ق","الذاريات","الطور","النجم","القمر","الرحمن","الواقعة","الحديد","المجادلة","الحشر","الممتحنة","الصف","الجمعة","المنافقون","التغابن","الطلاق","التحريم","الملك","القلم","الحاقة","المعارج","نوح","الجن","المزمل","المدثر","القيامة","الإنسان","المرسلات","النبأ","النازعات","عبس","التكوير","الانفطار","المطففين","الانشقاق","البروج","الطارق","الأعلى","الغاشية","الفجر","البلد","الشمس","الليل","الضحى","الشرح","التين","العلق","القدر","البينة","الزلزلة","العاديات","القارعة","التكاثر","العصر","الهمزة","الفيل","قريش","الماعون","الكوثر","الكافرون","النصر","المسد","الإخلاص","الفلق","الناس"
]

def norm(s):
    return re.sub(r"[\sـًٌٍَُِّْٰ]", "", s or "").replace("أ","ا").replace("إ","ا").replace("آ","ا").replace("ى","ي")

def fetch_json(url):
    req = urllib.request.Request(url, headers={"User-Agent": "QuranAudioPackBuilder/1.0"})
    with urllib.request.urlopen(req, timeout=40) as r:
        return json.loads(r.read().decode("utf-8"))

def choose_reciter(reciters, terms):
    wanted = [norm(x) for x in terms]
    for rec in reciters:
        name = norm(rec.get("name", ""))
        if any(term in name for term in wanted):
            for moshaf in rec.get("moshaf", []):
                server = (moshaf.get("server") or "").rstrip("/") + "/"
                ids = {int(x) for x in (moshaf.get("surah_list") or "").split(",") if x.strip().isdigit()}
                if server != "/" and len(ids) == 114 and all(i in ids for i in range(1,115)):
                    return rec.get("name", ""), server
    return None

def download_one(item):
    url, dest = item
    dest.parent.mkdir(parents=True, exist_ok=True)
    if dest.exists() and dest.stat().st_size > 12000:
        return dest.stat().st_size
    last = None
    for attempt in range(4):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": "QuranAudioPackBuilder/1.0"})
            with urllib.request.urlopen(req, timeout=90) as response, open(dest, "wb") as f:
                while True:
                    block = response.read(1024 * 256)
                    if not block:
                        break
                    f.write(block)
            if dest.stat().st_size <= 12000:
                raise RuntimeError("Downloaded file is unexpectedly small")
            return dest.stat().st_size
        except Exception as e:
            last = e
            try: dest.unlink(missing_ok=True)
            except Exception: pass
            time.sleep(2 * (attempt + 1))
    raise RuntimeError(f"Failed {url}: {last}")

def main():
    OUT.mkdir(exist_ok=True)
    data = fetch_json(API)
    reciters = data.get("reciters", [])
    successes = 0
    for key, terms, label in READERS:
        match = choose_reciter(reciters, terms)
        if not match:
            print(f"SKIP {label}: API did not provide a matching reciter with all 114 surahs.")
            continue
        reciter_name, server = match
        folder = OUT / key
        folder.mkdir(parents=True, exist_ok=True)
        print(f"Downloading {label} ({reciter_name}) from {server}")
        tasks = [(server + f"{i:03d}.mp3", folder / f"{i:03d}-{SURAH_NAMES[i-1]}.mp3") for i in range(1,115)]
        total = 0
        with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
            for size in pool.map(download_one, tasks):
                total += size
        zip_path = OUT / f"{key}-114-surahs.zip"
        with zipfile.ZipFile(zip_path, "w", compression=zipfile.ZIP_STORED) as z:
            for file in sorted(folder.glob("*.mp3")):
                z.write(file, arcname=f"{key}/{file.name}")
        print(f"READY {zip_path} | {total / (1024**2):.1f} MiB | 114 files")
        successes += 1
    if successes == 0:
        print("No complete audio packs were produced.", file=sys.stderr)
        sys.exit(2)
    print(f"Created {successes} complete reader pack(s).")

if __name__ == "__main__":
    main()
