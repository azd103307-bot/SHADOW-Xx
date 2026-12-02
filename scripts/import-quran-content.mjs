
import {createHash} from "node:crypto";
import {mkdir,writeFile} from "node:fs/promises";
import {dirname,join} from "node:path";
import {fileURLToPath} from "node:url";
const root=join(dirname(fileURLToPath(import.meta.url)),".."), out=join(root,"packages/quran-data/content");
const get=async(url,init)=>{const r=await fetch(url,init);if(!r.ok)throw Error("HTTP "+r.status+" "+url);return r};
const json=async u=>(await get(u)).json();
const hash=s=>createHash("sha256").update(s).digest("hex");
async function main(){
 const url="https://tanzil.net/pub/download/index.php?quranType=uthmani&outType=txt-2&marks=true&sajdah=true&rub=true&tatweel=true&agree=true";
 const raw=await(await get(url)).text(), groups=new Map();
 for(const line of raw.split(/\r?\n/u)){if(!line||line.startsWith("#"))continue;const m=/^(\d+)\|(\d+)\|(.+)$/u.exec(line);if(!m)throw Error("Unexpected Tanzil line: "+line.slice(0,60));const s=+m[1],a=+m[2],arr=groups.get(s)||[];if(s<1||s>114||a!==arr.length+1)throw Error("Tanzil sequence error "+s+":"+a);arr.push({number:a,text_uthmani:m[3]});groups.set(s,arr)}
 if(groups.size!==114)throw Error("Tanzil must provide all 114 surahs");
 const names=await json("https://quranenc.com/api/v1/translations/sowar_names?iso_code=ar");
 if(Object.keys(names).length!==114)throw Error("Arabic surah-name list incomplete");
 const listing=await json("https://quranenc.com/api/v1/translations/list/ar?localization=ar");
 const translations=Array.isArray(listing.translations)?listing.translations:[]; const meta=translations.find(x=>x.key==="arabic_moyassar");
 if(!meta||!String(meta.title).includes("التفسير الميسر")||meta.version!=="1.0.1")throw Error("Official QuranEnc Arabic Moyassar release metadata mismatch. Candidates: "+JSON.stringify(translations.filter(x=>String(x.title??"").includes("التفسير الميسر")||String(x.description??"").includes("مجمع الملك فهد"))));
 const date=new Date(meta.last_update*1000).toISOString().slice(0,10);
 if(date!=="2026-11-09"||!String(meta.description).includes("مجمع الملك فهد"))throw Error("QuranEnc publisher/release date verification failed");
 const tafsir=new Map();
 for(let s=1;s<=114;s++){const data=await json("https://quranenc.com/api/v1/translation/sura/arabic_moyassar/"+s);if(!Array.isArray(data.result)||!data.result.length)throw Error("Missing tafsir surah "+s);const rows=data.result.map((v,i)=>{if(+v.sura!==s||+v.aya!==i+1||typeof v.translation!=="string"||!v.translation)throw Error("Tafsir order/text error "+s+":"+(i+1));return {surah:+v.sura,ayah:+v.aya,translation:v.translation,footnotes:v.footnotes??""}});if(rows.length!==groups.get(s).length)throw Error("Tafsir coverage mismatch "+s+" Quran="+groups.get(s).length+" tafsir="+rows.length);tafsir.set(s,rows)}
 const troot=join(out,"tanzil"), qroot=join(out,"quranenc/arabic-moyassar");
 await mkdir(join(troot,"surahs"),{recursive:true});await mkdir(join(qroot,"surahs"),{recursive:true});
 await writeFile(join(troot,"source.txt"),raw);
 const notice=`# PLEASE DO NOT REMOVE OR CHANGE THIS COPYRIGHT BLOCK
#====================================================================
#
#  Tanzil Quran Text (Uthmani, Version 1.1)
#  Copyright (C) 2007-2021 Tanzil Project
#  License: Creative Commons Attribution 3.0
#
#  This copy of the Quran text is carefully produced, highly
#  verified and continuously monitored by a group of specialists
#  in Tanzil Project.
#
#  TERMS OF USE:
#  - Permission is granted to copy and distribute verbatim copies
#    of this text, but CHANGING IT IS NOT ALLOWED.
#  - This Quran text can be used in any website or application,
#    provided that its source (Tanzil Project) is clearly indicated,
#    and a link is made to tanzil.net to enable users to keep
#    track of changes.
#  - This copyright notice shall be included in all verbatim copies
#    of the text, and shall be reproduced appropriately in all files
#    derived from or containing substantial portion of this text.
#  Please check updates at: https://tanzil.net/updates/
#====================================================================
`;
 const terms=`QuranEnc.com — شروط إعادة النشر:
1. عدم التعديل أو الإضافة أو الحذف على المحتوى.
2. الإشارة بوضوح للناشر وللمصدر (QuranEnc.com).
3. ذكر رقم الإصدار عند إعادة نشر الترجمة.
4. إبقاء معلومات نسخة الترجمة الموجودة داخل المستند.
5. إفادة المصدر بأي ملاحظة على الترجمة.
6. تطوير الترجمات وفق النسخ الجديدة الصادرة من المصدر.
7. عدم تضمين إعلانات لا تليق بترجمات معاني القرآن الكريم عند العرض.
الشروط الرسمية: https://quranenc.com/ar/home/api/
صفحة الإصدار: https://quranenc.com/ar/browse/arabic_moyassar/
`;
 await writeFile(join(troot,"LICENSE-NOTICE.txt"),notice);await writeFile(join(qroot,"REPUBLICATION-TERMS.txt"),terms);
 const index=[];
 for(let s=1;s<=114;s++){const n=String(s).padStart(3,"0"),name=names[String(s)];if(typeof name!=="string"||!name)throw Error("Missing surah name "+s);const ayahs=groups.get(s),entries=tafsir.get(s);await writeFile(join(troot,"surahs",n+".json"),JSON.stringify({number:s,name_ar:name,ayahs},null,2)+"\n");await writeFile(join(qroot,"surahs",n+".json"),JSON.stringify({number:s,entries},null,2)+"\n");index.push({number:s,name_ar:name,ayah_count:ayahs.length})}
 await writeFile(join(out,"surahs.json"),JSON.stringify(index,null,2)+"\n");
 await writeFile(join(troot,"manifest.json"),JSON.stringify({source:"Tanzil Project",source_url:"https://tanzil.net/",download_url:url,text_type:"Uthmani",version:"1.1",release_date:"2021-02-12",copyright:"Copyright (C) 2007-2021 Tanzil Project",license:"Creative Commons Attribution 3.0 (CC BY 3.0)",redistribution:"Verbatim only; text must not be changed.",sha256_source_file:hash(raw),source_rows:[...groups.values()].reduce((n,a)=>n+a.length,0),surah_count:groups.size,ayah_count:[...groups.values()].reduce((n,a)=>n+a.length,0)},null,2)+"\n");
 await writeFile(join(qroot,"manifest.json"),JSON.stringify({source:"QuranEnc.com",source_url:"https://quranenc.com/ar/browse/arabic_moyassar/",api_url:"https://quranenc.com/ar/home/api/",translation_key:meta.key,title:meta.title,publisher:"مجمع الملك فهد لطباعة المصحف الشريف بالمدينة المنورة",publisher_description:meta.description,version:meta.version,release_date:date,language:"ar",terms_file:"REPUBLICATION-TERMS.txt",terms:"No modification, addition or deletion; publisher and source attribution; preserve version and edition metadata."},null,2)+"\n");
 console.log("Imported 114 surahs; Quran ayahs="+[...groups.values()].reduce((n,a)=>n+a.length,0)+"; tafsir entries="+[...tafsir.values()].reduce((n,a)=>n+a.length,0));
}
main().catch(e=>{console.error(e);process.exitCode=1});
