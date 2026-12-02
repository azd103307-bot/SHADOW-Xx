import assert from "node:assert/strict";
import {readFile} from "node:fs/promises";
import {dirname,join} from "node:path";
import {fileURLToPath} from "node:url";
import test from "node:test";
const root=join(dirname(fileURLToPath(import.meta.url)),"../content"),read=async p=>JSON.parse(await readFile(p,"utf8")),pad=n=>String(n).padStart(3,"0");
test("exactly 114 ordered surahs exist",async()=>{const rows=await read(join(root,"surahs.json"));assert.equal(rows.length,114);assert.deepEqual(rows.map(x=>x.number),Array.from({length:114},(_,i)=>i+1))});
test("every imported ayah matches the corresponding Tanzil source row verbatim",async()=>{
 const index=await read(join(root,"surahs.json")),manifest=await read(join(root,"tanzil/manifest.json")),raw=await readFile(join(root,"tanzil/source.txt"),"utf8");
 const sourceRows=raw.split(/\r?\n/u).filter(x=>/^\d+\|\d+\|/u.test(x));assert.equal(sourceRows.length,manifest.source_rows);assert.equal(manifest.surah_count,114);
 const source=new Map(sourceRows.map(line=>{const [s,a,...text]=line.split("|");return [s+":"+a,text.join("|")]}));
 let total=0;
 for(const s of index){const q=await read(join(root,"tanzil/surahs",pad(s.number)+".json"));assert.equal(q.ayahs.length,s.ayah_count);assert.deepEqual(q.ayahs.map(x=>x.number),Array.from({length:q.ayahs.length},(_,i)=>i+1));for(const a of q.ayahs){assert.equal(a.text_uthmani,source.get(s.number+":"+a.number),"Tanzil mismatch at "+s.number+":"+a.number)}total+=q.ayahs.length}
 assert.equal(total,sourceRows.length);assert.equal(total,manifest.ayah_count);
});
test("Tanzil license, URL and edition metadata are recorded",async()=>{const n=await readFile(join(root,"tanzil/LICENSE-NOTICE.txt"),"utf8"),m=await read(join(root,"tanzil/manifest.json"));assert.match(n,/Creative Commons Attribution 3\.0/u);assert.match(n,/https:\/\/tanzil\.net/u);assert.equal(m.version,"1.1");assert.equal(m.release_date,"2021-02-12");assert.match(n,/CHANGING IT IS NOT ALLOWED/u)});
