import {notFound} from "next/navigation";
import Link from "next/link";
import {getSurah,getSurahList} from "@shadow-x/quran-data";
export const dynamicParams=false;
export async function generateStaticParams(){return (await getSurahList()).map(s=>({surah:String(s.number)}))}
export async function generateMetadata({params}:{params:Promise<{surah:string}>}){const {surah}=await params;const content=await getSurah(Number(surah));return {title:content?("سورة "+content.name_ar+" | المصحف"): "السورة غير موجودة",description:content?("اقرأ سورة "+content.name_ar+" كاملة بالنص العثماني."): "صفحة القرآن الكريم"}}
export default async function SurahPage({params}:{params:Promise<{surah:string}>}){
 const {surah}=await params,content=await getSurah(Number(surah));if(!content)notFound();
 return <main className="reader-shell surah-page" dir="rtl">
  <Link className="back-link" href="/">← فهرس السور</Link>
  <header className="surah-heading"><p>المصحف الشريف · السورة {content.number}</p><h1>{content.name_ar}</h1><span>{content.ayahs.length} آية</span></header>
  <section className="ayah-list" aria-label="آيات السورة">{content.ayahs.map(a=><article className="ayah-card" key={a.number}><div className="ayah-button"><span className="ayah-text">{a.text_uthmani}</span><span className="ayah-index">{a.number}</span></div></article>)}</section>
  <footer className="source-footer">النص العثماني: <a href="https://tanzil.net/" target="_blank" rel="noreferrer">Tanzil Project</a> · الإصدار 1.1 · CC BY 3.0</footer>
 </main>
}
