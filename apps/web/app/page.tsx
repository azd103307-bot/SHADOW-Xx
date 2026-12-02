import Link from "next/link";
import {getSurahList} from "@shadow-x/quran-data";
export default async function HomePage(){const surahs=await getSurahList();return <main className="reader-shell home-page" dir="rtl">
 <section className="hero"><div className="hero-mark">۞</div><p className="eyebrow">مصحفك أينما كنت</p><h1>القرآن الكريم</h1><p className="hero-copy">قراءة هادئة للنص العثماني، بتجربة عربية واضحة ومهيأة للعمل دون اتصال بعد التحميل الأول.</p><div className="hero-actions"><a className="primary-link" href="#surahs">ابدأ القراءة</a><span className="offline-note">◉ يعمل دون اتصال بعد التحميل</span></div></section>
 <section className="modules" aria-label="وحدات المنصة"><article className="module-card active"><span>01</span><h2>القرآن الكريم</h2><p>114 سورة بالنص العثماني</p><b>متاح الآن</b></article><article className="module-card"><span>02</span><h2>مواقيت الصلاة والقبلة</h2><p>تطوير لاحق — حساب محلي</p><small>قريباً</small></article><article className="module-card"><span>03</span><h2>الأذكار</h2><p>حزم محتوى موثقة محلياً</p><small>قريباً</small></article></section>
 <header className="section-heading" id="surahs"><div><p className="eyebrow">فهرس المصحف</p><h2>السور الكريمة</h2></div><span>114 سورة</span></header>
 <ol className="surah-grid">{surahs.map(s=><li key={s.number}><Link href={"/quran/"+s.number+"/"}><span className="surah-number">{s.number}</span><span className="surah-name">{s.name_ar}</span><span className="surah-count">{s.ayah_count} آية</span></Link></li>)}</ol>
 <footer className="source-footer">مصدر النص: <a href="https://tanzil.net/" target="_blank" rel="noreferrer">Tanzil Project</a> · Uthmani 1.1 · CC BY 3.0</footer>
 </main>}
