
import Link from "next/link";
import {getSurahList} from "@shadow-x/quran-data";
export default async function HomePage(){
 const surahs=await getSurahList();
 return <main className="reader-shell" dir="rtl">
  <header className="reader-header"><h1>القرآن الكريم</h1><p>النص العثماني من مشروع تنزيل، والتفسير الميسر من موسوعة القرآن الكريم.</p></header>
  <ol className="surah-grid">{surahs.map(s=><li key={s.number}><Link href={`/quran/${s.number}`}><span className="surah-number">{s.number}</span><span className="surah-name">{s.name_ar}</span><span className="surah-count">{s.ayah_count} آية</span></Link></li>)}</ol>
  <footer className="source-footer">النص القرآني: <a href="https://tanzil.net/" target="_blank" rel="noreferrer">Tanzil Project</a> · التفسير: <a href="https://quranenc.com/ar/browse/arabic_moyassar/" target="_blank" rel="noreferrer">QuranEnc.com</a></footer>
 </main>
}
