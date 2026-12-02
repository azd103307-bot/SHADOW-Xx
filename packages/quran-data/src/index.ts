
import {readFile} from "node:fs/promises";
import {dirname,join} from "node:path";
import {fileURLToPath} from "node:url";
export interface SurahSummary {readonly number:number;readonly name_ar:string;readonly ayah_count:number}
export interface QuranAyah {readonly number:number;readonly text_uthmani:string}
export interface TafsirEntry {readonly surah:number;readonly ayah:number;readonly translation:string;readonly footnotes:string}
export interface SurahContent {readonly number:number;readonly name_ar:string;readonly ayahs:readonly QuranAyah[];readonly tafsir:readonly TafsirEntry[]}
const root=join(dirname(fileURLToPath(import.meta.url)),"..");
async function read<T>(path:string):Promise<T>{return JSON.parse(await readFile(path,"utf8")) as T}
export async function getSurahList():Promise<readonly SurahSummary[]>{return read(join(root,"content/surahs.json"))}
export async function getSurah(number:number):Promise<SurahContent|null>{
 if(!Number.isInteger(number)||number<1||number>114)return null;
 const name=String(number).padStart(3,"0")+".json";
 const [q,t]=await Promise.all([read<{number:number;name_ar:string;ayahs:QuranAyah[]}>(join(root,"content/tanzil/surahs",name)),read<{number:number;entries:TafsirEntry[]}>(join(root,"content/quranenc/arabic-moyassar/surahs",name))]);
 if(q.number!==number||t.number!==number)return null;
 return {number,name_ar:q.name_ar,ayahs:q.ayahs,tafsir:t.entries}
}
