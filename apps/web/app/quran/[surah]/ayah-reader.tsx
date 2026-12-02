"use client";
import type {QuranAyah} from "@shadow-x/quran-data";
export default function AyahReader({ayahs}:{ayahs:readonly QuranAyah[]}){return <section className="ayah-list" aria-label="آيات السورة">{ayahs.map(a=><article className="ayah-card" key={a.number}><div className="ayah-button"><span className="ayah-text">{a.text_uthmani}</span><span className="ayah-index">{a.number}</span></div></article>)}</section>}
