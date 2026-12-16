package com.shadowx.quranheart

import android.app.Activity
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.view.Gravity
import android.view.View
import android.widget.*
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private val green=0xff184b3d.toInt()
    private val gold=0xffb58b45.toInt()
    private val ink=0xff22382f.toInt()
    private val io=Executors.newSingleThreadExecutor()
    private val prefs by lazy { getSharedPreferences("mushaf-heart",MODE_PRIVATE) }
    private lateinit var content:LinearLayout
    private lateinit var status:TextView
    private var quran:JSONArray?=null
    private val surahs=mutableListOf<String>()
    private var surah=1
    private var ayah=1
    private var shown=false
    private var daily=5
    private var reviewQueue=mutableListOf<Pair<Int,Int>>()
    private var reviewIndex=0
    private var reviewing=false
    private var reciters=JSONArray()
    private var chosenReciter:JSONObject?=null
    private var player:MediaPlayer?=null

    override fun onCreate(savedInstanceState:Bundle?){
        super.onCreate(savedInstanceState)
        window.statusBarColor=green
        window.navigationBarColor=green
        surah=prefs.getInt("surah",1).coerceIn(1,114)
        ayah=prefs.getInt("ayah",1).coerceAtLeast(1)
        daily=prefs.getInt("daily",5).coerceIn(1,30)
        val root=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding(12,8,12,8);setBackgroundColor(0xfff1f3ec.toInt())}
        root.addView(label("مصحف مع القلب",22f,green,true))
        status=label("الحفظ والتلاوة · بياناتك محلية",11f,0xff718075.toInt())
        root.addView(status)
        val nav=LinearLayout(this)
        listOf("الرئيسية" to ::home,"القراءة" to ::reader,"الحفظ" to ::hifz,"القراء" to ::reciterPage,"محفوظاتي" to ::library).forEach{(t,f)->nav.addView(btn(t,f),LinearLayout.LayoutParams(0,48,1f))}
        root.addView(nav)
        val scroll=ScrollView(this)
        content=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        scroll.addView(content)
        root.addView(scroll,LinearLayout.LayoutParams(-1,0,1f))
        setContentView(root)
        loadCached()
        home()
        if(quran==null) downloadQuran()
    }

    private fun label(s:String,size:Float=14f,color:Int=0xff24382d.toInt(),bold:Boolean=false)=TextView(this).apply{
        text=s;textSize=size;setTextColor(color);if(bold)setTypeface(typeface,android.graphics.Typeface.BOLD);setPadding(4,7,4,7)
    }
    private fun btn(s:String,action:()->Unit)=Button(this).apply{
        text=s;isAllCaps=false;setTextColor(Color.WHITE);setBackgroundTintList(android.content.res.ColorStateList.valueOf(green));setOnClickListener{action()}
    }
    private fun panel()=LinearLayout(this).apply{
        orientation=LinearLayout.VERTICAL;setPadding(14,12,14,12)
        background=android.graphics.drawable.GradientDrawable().apply{setColor(0xfffbfaf4.toInt());cornerRadius=18f;setStroke(1,0xffe2e4d9.toInt())}
    }
    private fun gap(){content.addView(View(this),LinearLayout.LayoutParams(1,10))}
    private fun show(v:View){content.removeAllViews();content.addView(v,LinearLayout.LayoutParams(-1,-2));status.text="مصحف مع القلب · الحفظ على هذا الجهاز"}
    private fun home(){
        val p=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        val intro=panel();intro.addView(label("﴿ وَرَتِّلِ الْقُرْآنَ تَرْتِيلًا ﴾",23f,green,true).apply{gravity=Gravity.CENTER});intro.addView(label("مساحة للقراءة والحفظ والتسميع ومراجعة المحفوظات.",14f).apply{gravity=Gravity.CENTER})
        p.addView(intro);p.addView(View(this),LinearLayout.LayoutParams(1,10))
        val count=progress().length()
        val stats=panel();stats.addView(label("متابعة الحفظ",18f,green,true));stats.addView(label("آيات لها سجل حفظ: $count · هدف اليوم: $daily آيات"));stats.addView(btn("متابعة الحفظ",::hifz));p.addView(stats);p.addView(View(this),LinearLayout.LayoutParams(1,10))
        val rec=panel();rec.addView(label("القراء والتلاوات",18f,green,true));rec.addView(label("قراء السعودية أولاً، ثم القراء من مختلف دول العالم."));rec.addView(btn("استعراض القراء",::reciterPage));p.addView(rec);p.addView(View(this),LinearLayout.LayoutParams(1,10))
        val offline=panel();offline.addView(label("المحفوظات دون إنترنت",18f,green,true));offline.addView(label("نص المصحف بعد تحميله، والتلاوات التي تحفظها على جهازك."));offline.addView(btn("فتح مكتبتي",::library));p.addView(offline);p.addView(View(this),LinearLayout.LayoutParams(1,10))
        val backup=panel();backup.addView(label("أدوات الحفظ",18f,green,true));backup.addView(label("خطة يومية، تسميع بإخفاء الآية، تقييم الإتقان، وجدولة المراجعات."));backup.addView(btn("نسخ احتياطي للحفظ",::exportBackup));p.addView(backup)
        show(p)
    }

    private fun loadCached(){
        val f=File(filesDir,"quran-uthmani.json");if(!f.exists())return
        runCatching{installQuran(JSONObject(f.readText()).getJSONArray("surahs"))}
    }
    private fun installQuran(data:JSONArray){
        quran=data;surahs.clear()
        for(i in 0 until data.length())surahs.add(data.getJSONObject(i).optString("name","سورة ${i+1}"))
        ayah=ayah.coerceIn(1,ayahCount(surah))
    }
    private fun downloadQuran(){
        status.text="جارٍ تجهيز المصحف لأول مرة…"
        io.execute{try{
            val data=api("https://api.alquran.cloud/v1/quran/quran-uthmani").getJSONObject("data").getJSONArray("surahs")
            val total=(0 until data.length()).sumOf{data.getJSONObject(it).getJSONArray("ayahs").length()}
            if(data.length()!=114||total!=6236)throw Exception("نص غير مكتمل")
            File(filesDir,"quran-uthmani.json").writeText(JSONObject().put("surahs",data).toString())
            runOnUiThread{installQuran(data);status.text="المصحف محفوظ على جهازك دون إنترنت";home()}
        }catch(_:Exception){runOnUiThread{status.text="اتصل بالإنترنت لتحميل نص المصحف لأول مرة."}}}
    }
    private fun ayahCount(s:Int)=quran?.optJSONObject(s-1)?.optJSONArray("ayahs")?.length()?:0
    private fun verse(s:Int,a:Int)=runCatching{quran?.getJSONObject(s-1)?.getJSONArray("ayahs")?.getJSONObject(a-1)?.optString("text")}.getOrNull()

    private fun reader(){
        val p=panel();p.addView(label("القراءة في المصحف",18f,green,true))
        if(quran==null){p.addView(label("يتطلب تحميل نص القرآن مرة واحدة، وبعدها يتاح دون إنترنت."));p.addView(btn("تحميل المصحف",::downloadQuran));show(p);return}
        val pick=Spinner(this);pick.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,surahs);pick.setSelection(surah-1)
        val verse=label("",26f,0xff22362c.toInt(),true).apply{gravity=Gravity.CENTER}
        val number=EditText(this).apply{hint="رقم الآية";inputType=2;setText(ayah.toString())}
        pick.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onNothingSelected(parent:AdapterView<*>?){}
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,pos:Int,id:Long){surah=pos+1;ayah=ayah.coerceIn(1,ayahCount(surah));number.setText(ayah.toString());verse.text=verse(surah,ayah).orEmpty()}
        }
        p.addView(label("السورة"));p.addView(pick);p.addView(label("رقم الآية"));p.addView(number)
        p.addView(btn("فتح الآية"){ayah=(number.text.toString().toIntOrNull()?:1).coerceIn(1,ayahCount(surah));verse.text=verse(surah,ayah).orEmpty();savePosition()})
        p.addView(verse)
        val nav=LinearLayout(this)
        nav.addView(btn("السابق"){ayah=maxOf(1,ayah-1);number.setText(ayah.toString());verse.text=verse(surah,ayah).orEmpty();savePosition()},LinearLayout.LayoutParams(0,48,1f))
        nav.addView(btn("التالي"){ayah=minOf(ayahCount(surah),ayah+1);number.setText(ayah.toString());verse.text=verse(surah,ayah).orEmpty();savePosition()},LinearLayout.LayoutParams(0,48,1f))
        p.addView(nav);p.addView(btn("اجعلها بداية الحفظ"){prefs.edit().putInt("surah",surah).putInt("ayah",ayah).apply();toast("تم تحديد موضع الحفظ")})
        show(p);verse.text=verse(surah,ayah).orEmpty()
    }
    private fun savePosition(){prefs.edit().putInt("surah",surah).putInt("ayah",ayah).apply()}

    private fun progress()=JSONObject(prefs.getString("progress","{}")?:"{}")
    private fun saveProgress(j:JSONObject){prefs.edit().putString("progress",j.toString()).apply()}
    private fun id(s:Int,a:Int)="$s:$a"
    private fun hifz(){
        val p=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
        val plan=panel();plan.addView(label("خطة الحفظ",18f,green,true))
        val pick=Spinner(this);pick.adapter=ArrayAdapter(this,android.R.layout.simple_spinner_dropdown_item,if(surahs.isEmpty())(1..114).map{"سورة $it"}else surahs);pick.setSelection(surah-1)
        val start=EditText(this).apply{hint="آية البداية";inputType=2;setText(ayah.toString())}
        val target=EditText(this).apply{hint="آيات جديدة يومياً";inputType=2;setText(daily.toString())}
        plan.addView(label("اختر السورة"));plan.addView(pick);plan.addView(start);plan.addView(target)
        pick.onItemSelectedListener=object:AdapterView.OnItemSelectedListener{
            override fun onNothingSelected(parent:AdapterView<*>?){}
            override fun onItemSelected(parent:AdapterView<*>?,view:View?,pos:Int,id:Long){surah=pos+1;start.setText(ayah.coerceIn(1,maxOf(1,ayahCount(surah))).toString())}
        }
        plan.addView(btn("حفظ الخطة"){surah=pick.selectedItemPosition+1;ayah=(start.text.toString().toIntOrNull()?:1).coerceIn(1,maxOf(1,ayahCount(surah)));daily=(target.text.toString().toIntOrNull()?:5).coerceIn(1,30);prefs.edit().putInt("surah",surah).putInt("ayah",ayah).putInt("daily",daily).apply();toast("تم حفظ الخطة")})
        p.addView(plan);p.addView(View(this),LinearLayout.LayoutParams(1,10))
        val test=panel();test.addView(label("التسميع",18f,green,true))
        val verse=label("",25f,0xff23372c.toInt(),true).apply{gravity=Gravity.CENTER;setPadding(8,20,8,20)}
        val info=label("",12f,0xff718075.toInt())
        test.addView(verse);test.addView(info)
        test.addView(btn("إظهار / إخفاء الآية"){shown=!shown;renderTest(verse,info)})
        val marks=LinearLayout(this)
        marks.addView(btn("أتقنتها"){mark(true,verse,info)},LinearLayout.LayoutParams(0,48,1f))
        marks.addView(btn("أحتاج تكراراً"){mark(false,verse,info)},LinearLayout.LayoutParams(0,48,1f))
        test.addView(marks)
        test.addView(btn("الآية التالية"){advance();shown=false;renderTest(verse,info)})
        p.addView(test);p.addView(View(this),LinearLayout.LayoutParams(1,10))
        val review=panel();val due=dueVerses();review.addView(label("مراجعات مستحقة: ${due.size}",17f,green,true))
        review.addView(btn("ابدأ المراجعة"){if(due.isEmpty())toast("لا توجد مراجعات مستحقة")else{reviewQueue=due.toMutableList();reviewIndex=0;reviewing=true;surah=due[0].first;ayah=due[0].second;shown=false;renderTest(verse,info)}})
        p.addView(review);show(p);renderTest(verse,info)
    }
    private fun renderTest(v:TextView,i:TextView){
        v.text=if(shown)verse(surah,ayah)?: "حمّل نص المصحف أولاً" else "أخفِ الآية وسمّع من الذاكرة، ثم أظهرها للمراجعة."
        i.text="${surahs.getOrNull(surah-1)?:"سورة $surah"} · الآية $ayah · هدف اليوم $daily"
    }
    private fun advance(){if(ayah<ayahCount(surah))ayah++ else if(surah<114){surah++;ayah=1};prefs.edit().putInt("surah",surah).putInt("ayah",ayah).apply()}
    private fun mark(mastered:Boolean,v:TextView,i:TextView){
        if(verse(surah,ayah)==null){toast("يلزم اتصال أول مرة لتحميل نص المصحف");return}
        val all=progress();val old=JSONObject(all.optString(id(surah,ayah),"{}"))
        val level=if(mastered)(old.optInt("level",0)+1).coerceAtMost(4)else 0
        val wait=if(mastered)listOf(1,3,7,14,30)[level] else 0
        all.put(id(surah,ayah),JSONObject().put("level",level).put("due",System.currentTimeMillis()+wait*86400000L).put("mastered",mastered))
        saveProgress(all)
        if(mastered){val today=SimpleDateFormat("yyyyMMdd",Locale.US).format(Date());val count=if(prefs.getString("day","")==today)prefs.getInt("count",0)+1 else 1;prefs.edit().putString("day",today).putInt("count",count).apply()}
        if(reviewing){reviewIndex++;if(reviewIndex<reviewQueue.size){surah=reviewQueue[reviewIndex].first;ayah=reviewQueue[reviewIndex].second}else{reviewing=false;toast("اكتملت المراجعة");home();return}}
        else advance()
        shown=false;renderTest(v,i);toast(if(mastered)"تم حفظ الإتقان وجدولة المراجعة" else "أضيفت إلى مراجعة اليوم")
    }
    private fun dueVerses():List<Pair<Int,Int>>{
        val j=progress();val out=mutableListOf<Pair<Int,Int>>();val keys=j.keys();val now=System.currentTimeMillis()
        while(keys.hasNext()){val k=keys.next();val bits=k.split(":");if(bits.size==2){val s=bits[0].toIntOrNull()?:continue;val a=bits[1].toIntOrNull()?:continue;if((j.optJSONObject(k)?.optLong("due",Long.MAX_VALUE)?:Long.MAX_VALUE)<=now)out.add(s to a)}}
        return out
    }

    private fun reciterPage(){
        val p=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL};val head=panel()
        head.addView(label("قراء القرآن الكريم",18f,green,true));head.addView(label("قائمة القراء من MP3Quran، مع إعطاء الأولوية لقراء السعودية."));head.addView(btn("تحديث القائمة"){loadReciters(p)});p.addView(head)
        val rows=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL};p.addView(rows);val cached=prefs.getString("reciters","null")
        if(cached!="null")renderReciters(JSONArray(cached),rows)
        show(p);if(cached=="null")loadReciters(rows)
    }
    private fun loadReciters(target:LinearLayout){
        target.removeAllViews();target.addView(label("جارٍ تحميل القراء…"))
        io.execute{try{
            val list=api("https://api.mp3quran.net/v4/reciters?all=true&locale=ar").optJSONArray("data")?:JSONArray()
            val names=listOf("عبدالرحمن السديس","ماهر المعيقلي","ياسر الدوسري","بندر بليلة","عبدالله الجهني","سعود الشريم","علي الحذيفي","صلاح البدير","عبدالباري الثبيتي","ناصر القطامي","مشاري العفاسي","سعد الغامدي")
            val items=(0 until list.length()).map{list.getJSONObject(it)}.sortedWith(compareBy<JSONObject>{r->if(r.optString("country_code",r.optString("countryCode"))=="SA")0 else 1}.thenBy{r->val x=names.indexOfFirst{n->r.optString("name").contains(n)};if(x<0)999 else x})
            val sorted=JSONArray();items.forEach{sorted.put(it)};prefs.edit().putString("reciters",sorted.toString()).apply();runOnUiThread{renderReciters(sorted,target)}
        }catch(e:Exception){runOnUiThread{target.removeAllViews();target.addView(label("تعذر تحميل القائمة. تحقق من الإنترنت."))}}
        }
    }
    private fun renderReciters(list:JSONArray,target:LinearLayout){
        target.removeAllViews();for(i in 0 until list.length()){val r=list.getJSONObject(i);val row=panel().apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL};row.addView(label("🎙️",20f,gold));row.addView(label(r.optString("name","قارئ قرآن"),14f,ink,true),LinearLayout.LayoutParams(0,-2,1f));row.addView(btn("التلاوات"){loadRecitations(r)});target.addView(row)}
    }
    private fun loadRecitations(r:JSONObject){
        chosenReciter=r;status.text="جارٍ جلب الروايات…"
        io.execute{try{
            val j=api("https://api.mp3quran.net/v4/reciters/${Uri.encode(r.optString("code"))}?include=recitations&locale=ar")
            val all=j.optJSONObject("data")?.optJSONArray("recitations")?:JSONArray();val p=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL}
            runOnUiThread{p.addView(label(r.optString("name"),19f,green,true));for(i in 0 until all.length()){val rec=all.getJSONObject(i);if(rec.optJSONObject("coverage")?.optBoolean("complete")==true)p.addView(btn(rec.optString("name",rec.optString("style","رواية كاملة"))){showAudioSurahs(rec)})};show(p)}
        }catch(e:Exception){runOnUiThread{toast("تعذر تحميل الروايات")}}
        }
    }
    private fun showAudioSurahs(rec:JSONObject){
        val p=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL};p.addView(label("اختر سورة للتنزيل دون إنترنت",18f,green,true))
        val arr=rec.optJSONObject("coverage")?.optJSONArray("surahs")?:JSONArray()
        for(i in 0 until arr.length()){val n=arr.optInt(i);if(n in 1..114)p.addView(btn("${n}. ${surahs.getOrNull(n-1)?:"سورة $n"} · تنزيل"){downloadAudio(n,rec)})}
        show(p)
    }
    private fun downloadAudio(s:Int,rec:JSONObject){
        io.execute{try{
            val j=api("https://api.mp3quran.net/v4/recitations/${Uri.encode(rec.optString("code"))}/surahs/$s")
            val f=j.optJSONObject("data")?.optJSONObject("files")?:JSONObject();val file=f.optJSONObject("original")?:f.optJSONObject("mp3_64")?:throw Exception("ملف الصوت غير متاح")
            val url=file.optString("url");if(url.isBlank())throw Exception("الرابط غير متاح")
            val filename="${s.toString().padStart(3,'0')}_${chosenReciter?.optString("name")?:"قارئ"}.mp3".replace(Regex("[^\\p{L}\\p{N}_.-]"),"_")
            val req=DownloadManager.Request(Uri.parse(url)).setTitle(filename).setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED).setDestinationInExternalFilesDir(this,Environment.DIRECTORY_MUSIC,filename)
            (getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager).enqueue(req);runOnUiThread{toast("بدأ تنزيل السورة. ستظهر في محفوظاتي عند اكتمالها.")}
        }catch(e:Exception){runOnUiThread{toast("تعذر تنزيل التلاوة: ${e.message}")}}
        }
    }
    private fun library(){
        val p=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL};p.addView(label("التلاوات المحفوظة دون إنترنت",18f,green,true))
        val dir=getExternalFilesDir(Environment.DIRECTORY_MUSIC);val files=dir?.listFiles()?.filter{it.extension.equals("mp3",true)}?:emptyList()
        if(files.isEmpty())p.addView(label("لم تنزّل تلاوات بعد."))
        files.sortedByDescending{it.lastModified()}.forEach{f->val row=LinearLayout(this).apply{orientation=LinearLayout.HORIZONTAL;gravity=Gravity.CENTER_VERTICAL};row.addView(label(f.name,12f),LinearLayout.LayoutParams(0,48,1f));row.addView(btn("تشغيل"){play(f)});row.addView(btn("حذف"){f.delete();library()});p.addView(row)}
        p.addView(btn("إيقاف الصوت"){player?.pause()});p.addView(btn("نسخ احتياطي للحفظ"){exportBackup()});p.addView(btn("استيراد نسخة احتياطية"){importBackup()});show(p)
    }
    private fun play(f:File){runCatching{player?.release();player=MediaPlayer().apply{setDataSource(f.absolutePath);prepare();start()};toast("يعمل الآن: ${f.name}")}.onFailure{toast("تعذر تشغيل الملف")}}
    private fun exportBackup(){val obj=JSONObject().put("progress",progress()).put("daily",daily).put("surah",surah).put("ayah",ayah);val i=Intent(Intent.ACTION_CREATE_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="application/json";putExtra(Intent.EXTRA_TITLE,"mushaf-heart-backup.json")};backup=obj.toString(2);startActivityForResult(i,1)}
    private fun importBackup(){val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply{addCategory(Intent.CATEGORY_OPENABLE);type="application/json"};startActivityForResult(i,2)}
    private var backup=""
    override fun onActivityResult(req:Int,result:Int,data:Intent?){super.onActivityResult(req,result,data);if(result!=RESULT_OK)return;val uri=data?.data?:return;runCatching{if(req==1)contentResolver.openOutputStream(uri)?.bufferedWriter()?.use{it.write(backup)}else if(req==2){val j=JSONObject(contentResolver.openInputStream(uri)!!.bufferedReader().use{it.readText()});prefs.edit().putString("progress",j.optJSONObject("progress")?.toString()?:"{}").putInt("daily",j.optInt("daily",5)).putInt("surah",j.optInt("surah",1)).putInt("ayah",j.optInt("ayah",1)).apply()};toast("تمت عملية النسخ الاحتياطي")}.onFailure{toast("تعذرت قراءة الملف أو حفظه")}}
    private fun api(url:String):JSONObject{val c=URL(url).openConnection() as HttpURLConnection;c.connectTimeout=18000;c.readTimeout=30000;try{if(c.responseCode !in 200..299)throw Exception("HTTP ${c.responseCode}");return JSONObject(c.inputStream.bufferedReader(Charsets.UTF_8).use{it.readText()})}finally{c.disconnect()}}
    private fun toast(s:String){runOnUiThread{Toast.makeText(this,s,Toast.LENGTH_SHORT).show()}}
    override fun onDestroy(){player?.release();io.shutdown();super.onDestroy()}
}
