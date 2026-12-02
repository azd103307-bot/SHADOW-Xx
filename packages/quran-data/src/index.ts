import {readFile} from "node:fs/promises";
import {dirname,join} from "node:path";
import {fileURLToPath} from "node:url";
export interface SurahSummary {readonly number:number;readonly name_ar:string;readonly ayah_count:number}
export interface QuranAyah {readonly number:number;readonly text_uthmani:string}
export interface SurahContent {readonly number:number;readonly name_ar:string;readonly ayahs:readonly QuranAyah[]}
const root=join(dirname(fileURLToPath(import.meta.url)),"..");
async function read<T>(path:string):Promise<T>{return JSON.parse(await readFile(path,"utf8")) as T}
export async function getSurahList():Promise<readonly SurahSummary[]>{return read(join(root,"content/surahs.json"))}
export async function getSurah(number:number):Promise<SurahContent|null>{
 if(!Number.isInteger(number)||number<1||number>114)return null;
 const name=String(number).padStart(3,"0")+".json";
 const q=await read<{number:number;name_ar:string;ayahs:QuranAyah[]}>(join(root,"content/tanzil/surahs",name));
 if(q.number!==number)return null;
 return {number,name_ar:q.name_ar,ayahs:q.ayahs};
}
