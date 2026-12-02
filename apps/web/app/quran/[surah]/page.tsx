
import {notFound} from "next/navigation";
import Link from "next/link";
import {getSurah,getSurahList} from "@shadow-x/quran-data";
import AyahReader from "./ayah-reader";
export const dynamicParams=false;
export async function generateStaticParams(){return (await getSurahList()).map(s=>({surah:String(s.number)}))}
export default async function SurahPage({params}:{params:Promise<{surah:string}>}){
 const {surah}=await params, content=await getSurah(Number(surah));if(!content)notFound();
 return <main className="reader-shell surah-page" dir="rtl">
  <Link className="back-link" href="/">→ فهرس السور</Link>
  <header className="surah-heading"><p>سورة رقم {content.number}</p><h1>{content.name_ar}</h1><span>{content.ayahs.length} آية</span></header>
  <AyahReader ayahs={content.ayahs} tafsir={content.tafsir}/>
  <footer className="source-footer">النص: <a href="https://tanzil.net/" target="_blank" rel="noreferrer">Tanzil Project</a> · التفسير الميسر: <a href="https://quranenc.com/ar/browse/arabic_moyassar/" target="_blank" rel="noreferrer">QuranEnc.com</a></footer>
 </main>
}
