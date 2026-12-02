"use client";
import {useEffect,useMemo,useState} from "react";
type Counts=Record<string,number>;
const items=[{id:"subhan",label:"سبحان الله",mark:"✦"},{id:"hamd",label:"الحمد لله",mark:"❋"},{id:"akbar",label:"الله أكبر",mark:"۞"},{id:"tawheed",label:"لا إله إلا الله",mark:"☾"}];
const KEY="tasbeeh-counts-v1";
export default function HomePage(){
 const [counts,setCounts]=useState<Counts>({subhan:0,hamd:0,akbar:0,tawheed:0}),[selected,setSelected]=useState("subhan"),[ready,setReady]=useState(false);
 useEffect(()=>{try{const v=localStorage.getItem(KEY);if(v){const p=JSON.parse(v) as Counts;setCounts(Object.fromEntries(items.map(x=>[x.id,Math.max(0,Number(p[x.id])||0)])));}}catch{}setReady(true);},[]);
 useEffect(()=>{if(ready){try{localStorage.setItem(KEY,JSON.stringify(counts));}catch{}}},[counts,ready]);
 const total=useMemo(()=>Object.values(counts).reduce((a,b)=>a+b,0),[counts]),active=items.find(x=>x.id===selected)??items[0];
 function increment(id:string){setCounts(old=>({...old,[id]:(old[id]??0)+1}));if(typeof navigator!=="undefined"&&"vibrate"in navigator){try{navigator.vibrate(12)}catch{}}}
 function reset(){setCounts({subhan:0,hamd:0,akbar:0,tawheed:0});}
 return <main className="tasbeeh-page" dir="rtl"><header className="tasbeeh-header"><div className="tasbeeh-emblem" aria-hidden="true">۞</div><p className="tasbeeh-kicker">ذِكْرٌ يطمئنّ به القلب</p><h1>المِسبَحَة</h1><p className="tasbeeh-subtitle">لحظات ذكر… وسكينة تتجدد</p></header>
 <section className="counter-panel" aria-label="عداد التسبيح"><div className="total-label">مجموع التسبيحات</div><div className="total-count" aria-live="polite">{total.toLocaleString("ar-EG")}</div><div className="active-label">الذكر المحدد</div><div className="active-dhikr">{active.label}</div><button className="main-count-button" onClick={()=>increment(selected)} aria-label={"سبّح "+active.label}><span className="button-orbit"><span className="button-core">سَبِّح</span></span></button><p className="tap-hint">اضغط للعدّ · يُحفظ العدد تلقائياً على جهازك</p></section>
 <section className="dhikr-section"><div className="dhikr-heading"><h2>اختر الذكر</h2><span>عداد مستقل لكل ذكر</span></div><div className="dhikr-list">{items.map(item=><button key={item.id} type="button" className={"dhikr-row"+(selected===item.id?" selected":"")} onClick={()=>{setSelected(item.id);increment(item.id);}}><span className="dhikr-mark" aria-hidden="true">{item.mark}</span><span className="dhikr-name">{item.label}</span><span className="dhikr-count">{(counts[item.id]??0).toLocaleString("ar-EG")}</span><span className="dhikr-plus" aria-hidden="true">＋</span></button>)}</div></section>
 <footer className="tasbeeh-footer"><span className="saved-indicator"><i/> محفوظ محلياً · يعمل بلا إنترنت</span><button type="button" className="reset-button" onClick={reset}>↺ تصفير العدادات</button></footer><p className="tasbeeh-note">﴿ أَلَا بِذِكْرِ اللَّهِ تَطْمَئِنُّ الْقُلُوبُ ﴾</p></main>;
}