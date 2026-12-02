import { getSyntheticSurahs } from "@shadow-x/quran-data";

export default function HomePage() {
  const surahs = getSyntheticSurahs();

  return (
    <main className="page">
      <section className="intro" aria-labelledby="page-title">
        <h1 id="page-title">مرحباً بك في المنصة</h1>
        <p>هذه صفحة أولية للتعريف بالمنصة، وسيُضاف إليها المحتوى بعد مراجعته واعتماده.</p>
      </section>
      <section className="surah-list" aria-labelledby="surah-list-title">
        <h2 id="surah-list-title">قائمة السور التجريبية</h2>
        <ul>
          {surahs.map((surah) => (
            <li key={surah.number}>
              <span>{surah.name_ar}</span>
              <span>عدد العناصر التجريبية: {surah.ayah_count}</span>
            </li>
          ))}
        </ul>
        <p className="data-notice">بيانات اصطناعية لا تحتوي على نص قرآني أو تفسير.</p>
      </section>
    </main>
  );
}
