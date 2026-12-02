
"use client";
import {useState} from "react";
import type {QuranAyah,TafsirEntry} from "@shadow-x/quran-data";
export default function AyahReader({ayahs,tafsir}:{ayahs:readonly QuranAyah[];tafsir:readonly TafsirEntry[]}){
 const [selected,setSelected]=useState<number|null>(null),byAyah=new Map(tafsir.map(t=>[t.ayah,t]));
 return <section className="ayah-list" aria-label="آيات السورة">{ayahs.map(a=>{const t=byAyah.get(a.number),open=selected===a.number;return <article className="ayah-card" key={a.number}>
  <button className="ayah-button" type="button" aria-expanded={open} onClick={()=>setSelected(open?null:a.number)}>
   <span className="ayah-text">{a.text_uthmani}</span><span className="ayah-index">{a.number}</span><span className="tafsir-hint">{open?"إخفاء التفسير":"عرض التفسير"}</span>
  </button>
  {open&&t&&<div className="tafsir-panel"><h2>التفسير الميسر</h2><p>{t.translation}</p>{t.footnotes&&<p className="footnotes">{t.footnotes}</p>}<small>الناشر: مجمع الملك فهد لطباعة المصحف الشريف · المصدر: QuranEnc.com · الإصدار 1.0.1</small></div>}
 </article>})}</section>
}
