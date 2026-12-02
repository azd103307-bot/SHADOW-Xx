
import assert from "node:assert/strict";
import {readFile} from "node:fs/promises";
import {dirname,join} from "node:path";
import {fileURLToPath} from "node:url";
import test from "node:test";
const root=join(dirname(fileURLToPath(import.meta.url)),"../content"),read=async p=>JSON.parse(await readFile(p,"utf8")),pad=n=>String(n).padStart(3,"0");
test("exactly 114 ordered surahs exist",async()=>{const rows=await read(join(root,"surahs.json"));assert.equal(rows.length,114);assert.deepEqual(rows.map(x=>x.number),Array.from({length:114},(_,i)=>i+1))});
test("all ayahs are ordered and have one tafsir entry",async()=>{
 const index=await read(join(root,"surahs.json")),manifest=await read(join(root,"tanzil/manifest.json")),raw=await readFile(join(root,"tanzil/source.txt"),"utf8"),sourceRows=raw.split(/\r?\n/u).filter(x=>/^\d+\|\d+\|/u.test(x));
 assert.equal(sourceRows.length,manifest.source_rows);assert.equal(manifest.surah_count,114);
 let total=0;for(const s of index){const q=await read(join(root,"tanzil/surahs",pad(s.number)+".json")),t=await read(join(root,"quranenc/arabic-moyassar/surahs",pad(s.number)+".json"));assert.equal(q.ayahs.length,s.ayah_count);assert.equal(t.entries.length,q.ayahs.length,"tafsir coverage "+s.number);assert.deepEqual(q.ayahs.map(x=>x.number),Array.from({length:q.ayahs.length},(_,i)=>i+1));assert.deepEqual(t.entries.map(x=>x.ayah),Array.from({length:t.entries.length},(_,i)=>i+1));assert.ok(q.ayahs.every(x=>x.text_uthmani));assert.ok(t.entries.every(x=>x.translation));total+=q.ayahs.length}assert.equal(total,sourceRows.length);assert.equal(total,manifest.ayah_count)
});
test("source license and re-publication terms are recorded",async()=>{const n=await readFile(join(root,"tanzil/LICENSE-NOTICE.txt"),"utf8"),t=await readFile(join(root,"quranenc/arabic-moyassar/REPUBLICATION-TERMS.txt"),"utf8");assert.match(n,/Tanzil Quran Text \(Uthmani, Version 1\.1\)/u);assert.match(n,/Creative Commons Attribution 3\.0/u);assert.match(n,/CHANGING IT IS NOT ALLOWED/u);assert.match(t,/عدم التعديل أو الإضافة أو الحذف/u);assert.match(t,/QuranEnc\.com/u)});
