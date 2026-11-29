import concurrent.futures, json, re, urllib.request, zipfile
from pathlib import Path

def norm(s):
    return re.sub(r"[\sـًٌٍَُِّْٰ]", "", s or "").replace("أ","ا").replace("إ","ا").replace("آ","ا").replace("ى","ي")

def get_json(url):
    req=urllib.request.Request(url,headers={"User-Agent":"QuranAudioPackBuilder/1.0"})
    with urllib.request.urlopen(req,timeout=40) as r: return json.loads(r.read().decode())

data=get_json("https://www.mp3quran.net/api/v3/reciters?language=ar")
candidates=[]
for rec in data.get("reciters",[]):
    name=rec.get("name","")
    if "اسلام" not in norm(name) and "صبحي" not in norm(name): continue
    for m in rec.get("moshaf",[]) or []:
        server=(m.get("server") or "").rstrip("/")+"/"
        ids=sorted({int(x) for x in (m.get("surah_list") or "").split(",") if x.strip().isdigit() and 1<=int(x)<=114})
        if server!="/": candidates.append((len(ids),name,server,ids))
    print("CANDIDATE",name,[(len({x for x in (m.get("surah_list") or "").split(",") if x.strip().isdigit()}),m.get("server")) for m in rec.get("moshaf",[]) or []])
if not candidates:
    raise SystemExit("No Islam Sobhi reciter with a usable audio server was returned by the API.")
candidates.sort(reverse=True,key=lambda x:x[0])
count,name,server,ids=candidates[0]
print("SELECTED",name,"SURAH_COUNT",count,"SERVER",server)
if count<1: raise SystemExit("No listed surahs for Islam Sobhi.")
out=Path("audio-packs/islamsobhi"); out.mkdir(parents=True,exist_ok=True)
def one(i):
    dest=out/f"{i:03d}.mp3"
    req=urllib.request.Request(server+f"{i:03d}.mp3",headers={"User-Agent":"QuranAudioPackBuilder/1.0"})
    with urllib.request.urlopen(req,timeout=90) as r, open(dest,"wb") as f:
        while True:
            b=r.read(262144)
            if not b: break
            f.write(b)
    if dest.stat().st_size<12000: raise RuntimeError("Invalid audio file: "+str(i))
    return dest
with concurrent.futures.ThreadPoolExecutor(max_workers=4) as pool:
    files=list(pool.map(one,ids))
zip_path=Path("audio-packs/islamsobhi-available-surahs.zip")
with zipfile.ZipFile(zip_path,"w",compression=zipfile.ZIP_STORED) as z:
    for p in files: z.write(p,arcname="islamsobhi/"+p.name)
print("READY",zip_path,"FILES",len(files),"BYTES",sum(p.stat().st_size for p in files))
