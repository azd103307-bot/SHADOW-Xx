package com.shadowx.mushaf
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.*
import android.widget.*
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import java.util.UUID
class AiRoomActivity:Activity(){
 private val ps=RoomParticipants.create().toMutableList()
 private lateinit var repo:RoomRepository;private lateinit var store:SessionStore;private lateinit var adapter:RoomAdapter;private lateinit var manager:TurnManager
 private lateinit var root:FrameLayout;private lateinit var web:FrameLayout;private lateinit var left:LinearLayout;private lateinit var right:LinearLayout;private lateinit var panel:LinearLayout;private lateinit var box:LinearLayout;private lateinit var logs:TextView
 private val req=mutableMapOf<String,String>();private val pending=mutableMapOf<String,String>();private val btn=mutableMapOf<String,TextView>();private val h=Handler(Looper.getMainLooper());private var messagesExpanded=false;private lateinit var messageHeader:TextView;private lateinit var messageScroll:ScrollView;private lateinit var browserParams:FrameLayout.LayoutParams
 private var selected="chatgpt-1";private var max=30;private var seconds=60;private var stopWord="انتهينا";private var exportType="txt";private var full=false;private var showLog=false
 private val hide=Runnable{}
 override fun onCreate(b:Bundle?){super.onCreate(b);requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);window.decorView.systemUiVisibility=5894 or 1024 or 512
 if(!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)||!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){AlertDialog.Builder(this).setMessage("حدّث Android System WebView").setPositiveButton("موافق"){_,_->finish()}.show();return}
 repo=RoomRepository(this);store=SessionStore(this);build();ps.forEach{store.restore(it);add(it)};adapter.render(repo.all());manager=buildManager();schedule()}
 private fun d(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
 private fun icon(s:String,a:()->Unit)=TextView(this).apply{text=s;textSize=15f;gravity=Gravity.CENTER;setTextColor(-1);setBackgroundColor(0x990F172A.toInt());setOnClickListener{a();reveal()};layoutParams=LinearLayout.LayoutParams(d(30),d(30)).apply{bottomMargin=d(4)}}
 private fun build(){
  root=FrameLayout(this).apply{setBackgroundColor(Color.BLACK)}
  web=FrameLayout(this)
  browserParams=FrameLayout.LayoutParams(-1,-1).apply{leftMargin=d(38);rightMargin=d(38);bottomMargin=d(42)}
  root.addView(web,browserParams)
  left=LinearLayout(this).apply{orientation=1;setPadding(d(2),d(4),d(2),d(4));setBackgroundColor(0x66000000)}
  val sc=ScrollView(this).apply{isVerticalScrollBarEnabled=false;addView(this@AiRoomActivity.left)}
  root.addView(sc,FrameLayout.LayoutParams(d(38),-1).apply{gravity=Gravity.START})
  right=LinearLayout(this).apply{orientation=1;setPadding(d(3),d(5),d(3),d(5));setBackgroundColor(0x66000000)}
  listOf("▶" to {topic()},"Ⅱ" to {manager.pause()},"↻" to {manager.resume()},"■" to {manager.stop()},"⇩" to {export("txt")},"⚙" to {settings()},"⛶" to {fullscreen()},"☰" to {togglePanel()},"!" to {toggleLogs()}).forEach{right.addView(icon(it.first,it.second))}
  root.addView(right,FrameLayout.LayoutParams(d(38),-2,Gravity.END or Gravity.CENTER_VERTICAL))
  panel=LinearLayout(this).apply{orientation=1;setBackgroundColor(0xDD111827.toInt())}
  val head=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL;setPadding(d(6),d(2),d(6),d(2))}
  messageHeader=TextView(this).apply{text="رسائل الغرفة  ▾";textSize=10f;gravity=Gravity.CENTER_VERTICAL;setTextColor(-1);setOnClickListener{togglePanel()}}
  head.addView(messageHeader,LinearLayout.LayoutParams(0,-1,1f))
  listOf("TXT" to {export("txt")},"JSON" to {export("json")},"×" to {togglePanel()}).forEach{(s,a)->head.addView(TextView(this).apply{text=s;textSize=9f;setTextColor(-1);setPadding(d(6),d(3),d(6),d(3));setOnClickListener{a()}})}
  panel.addView(head,LinearLayout.LayoutParams(-1,d(40)))
  messageScroll=ScrollView(this).apply{isVerticalScrollBarEnabled=false}
  box=LinearLayout(this).apply{orientation=1}
  messageScroll.addView(box)
  messageScroll.visibility=View.GONE
  panel.addView(messageScroll,LinearLayout.LayoutParams(-1,0,1f))
  logs=TextView(this).apply{textSize=9f;setTextColor(0xFFFFB4AB.toInt());maxLines=2;visibility=View.GONE}
  panel.addView(logs,LinearLayout.LayoutParams(-1,-2))
  root.addView(panel,FrameLayout.LayoutParams(-1,d(42),Gravity.BOTTOM).apply{leftMargin=d(38);rightMargin=d(38)})
  setContentView(root)
  adapter=RoomAdapter(this,box)
  root.setOnTouchListener{_,e->if(e.action==MotionEvent.ACTION_DOWN&&(e.x<d(18)||e.x>root.width-d(18)))reveal();false}
 }
 private fun add(p:Participant){val b=TextView(this).apply{text=p.name.takeLast(1);textSize=10f;gravity=Gravity.CENTER;setTextColor(-1);setBackgroundColor(p.color);contentDescription=p.name;isLongClickable=true;setOnClickListener{show(p.id);reveal()};setOnLongClickListener{p.enabled=!p.enabled;alpha=if(p.enabled)1f else .35f;log("${p.name}: ${if(p.enabled)"مفعّل" else "معطّل"}");true};layoutParams=LinearLayout.LayoutParams(d(29),d(29)).apply{bottomMargin=d(4)}};btn[p.id]=b;left.addView(b)}
 private fun buildManager():TurnManager{val active=ps.filter{it.enabled};return TurnManager(active,max,seconds*1000L,stopWord,{repo.all().joinToString("\n\n"){"${it.participantName}: ${it.text}"}},{p,t->send(p,t)},{p->cancel(p)},{p,t->p.lastMessage=t;repo.add(RoomMessage(repo.all().size+1,p.id,p.name,p.color,t,System.currentTimeMillis(),"complete"));adapter.render(repo.all())},{p,s->p.status=s;refresh()},{log(it)},{log("انتهت الغرفة")})}
 private fun ensure(p:Participant):WebView{p.webView?.let{p.lastUsedAt=System.currentTimeMillis();return it};val loaded=ps.filter{it.webView!=null};if(loaded.size>=3)loaded.filter{it.id!=p.id}.minByOrNull{it.lastUsedAt}?.let{evict(it)}
 val w=WebView(this);WebViewCompat.setProfile(w,p.profileName);w.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;databaseEnabled=true;javaScriptCanOpenWindowsAutomatically=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;allowFileAccess=false;allowContentAccess=false;loadsImagesAutomatically=true}
 w.setBackgroundColor(Color.BLACK);WebViewCompat.addWebMessageListener(w,"BnmRoom",setOf(p.site.origin)){_,m,o,main,_->if(main&&o.scheme=="https"&&o.host==p.site.host&&(o.port==-1||o.port==443))runCatching{val j=org.json.JSONObject(m.data);bridge(p.id,j.optString("type"),j.optString("text"),j.optString("requestId"))}}
 w.webChromeClient=object:WebChromeClient(){override fun onPermissionRequest(r:PermissionRequest){r.deny()}}
 w.webViewClient=object:WebViewClient(){override fun onPageFinished(v:WebView,url:String){super.onPageFinished(v,url);if(runCatching{Uri.parse(url).host}.getOrNull()==p.site.host){v.evaluateJavascript(observer(p),null);p.loggedIn=!url.contains("login",true)&&!url.contains("signin",true);pending.remove(p.id)?.let{sendNow(p,v,it)}}};override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest)=r.isForMainFrame&&r.url.scheme!="https"}
 p.webView=w;p.lastUsedAt=System.currentTimeMillis();web.addView(w,FrameLayout.LayoutParams(-1,-1));val saved=store.restore(p);val restored=saved!=null&&runCatching{w.restoreState(saved)!=null}.getOrDefault(false);if(!restored)w.loadUrl(store.url(p)?:p.site.url);w.visibility=if(p.id==selected)View.VISIBLE else View.GONE;return w}
 private fun observer(p:Participant):String{val c=SiteAdapter.config(p.site);return """(()=>{if(window.__bnmRoomObserverInstalled)return;window.__bnmRoomObserverInstalled=true;const c=$c;let id="",base="",last="",timer;const post=(type,text)=>{try{BnmRoom.postMessage(JSON.stringify({type,text:text||"",requestId:id}))}catch(e){}};const all=s=>{for(const q of s){try{let a=[...document.querySelectorAll(q)];if(a.length)return a}catch(e){}}return[]};const answer=()=>{let a=all(c.response);return a[a.length-1]||all(['[data-message-author-role=assistant]','[role=article]']).pop()};const stop=()=>all(c.stop).some(n=>n.offsetParent!==null&&!n.disabled);window.__bnmRoomArm=x=>{id=x||"";let n=answer();base=n?(n.innerText||n.textContent||"").trim():"";last=""};const inspect=()=>{if(!id)return;let n=answer(),t=n?(n.innerText||n.textContent||"").trim():"";if(!t||t===base||t===last)return;last=t;post("writing","");clearTimeout(timer);timer=setTimeout(()=>{let a=answer(),v=a?(a.innerText||a.textContent||"").trim():"";if(v&&v===last&&!stop()){post("complete",v);id=""}},1300)};new MutationObserver(inspect).observe(document.documentElement,{subtree:true,childList:true,characterData:true});setInterval(inspect,600)})();"""}
 private fun sendScript(p:Participant,t:String,id:String):String{val v=org.json.JSONObject.quote(t);val q=org.json.JSONObject.quote(id);val c=SiteAdapter.config(p.site);return """(()=>{const v=$v,id=$q,c=$c,method=c.method;const post=(type,text)=>{try{BnmRoom.postMessage(JSON.stringify({type,text:text||"",requestId:id}))}catch(e){}};const find=s=>{for(const q of s){try{let n=document.querySelector(q);if(n)return n}catch(e){}}return null};let n=find(c.input)||document.querySelector('[contenteditable=true],textarea,[role=textbox]');if(!n||!window.__bnmRoomArm){post("error","مربع الكتابة أو المراقب غير جاهز");return}window.__bnmRoomArm(id);n.focus();if(method==="contenteditable"&&n.isContentEditable){n.textContent=v}else if(n.tagName==="TEXTAREA"||n.tagName==="INPUT"){let p=n.tagName==="TEXTAREA"?HTMLTextAreaElement.prototype:HTMLInputElement.prototype,s=Object.getOwnPropertyDescriptor(p,"value")?.set;if(s)s.call(n,v);else n.value=v}else n.textContent=v;n.dispatchEvent(new InputEvent("input",{bubbles:true,inputType:"insertText",data:v}));n.dispatchEvent(new Event("change",{bubbles:true}));setTimeout(()=>{let b=find(c.send)||[...document.querySelectorAll("button")].find(x=>/send|submit|إرسال/i.test((x.getAttribute("aria-label")||"")+" "+(x.innerText||"")));if(!b||b.disabled){post("error","زر الإرسال غير متاح");return}b.click();post("sent","")},300)})();"""}
 private fun send(p:Participant,t:String){val w=ensure(p);if(runCatching{Uri.parse(w.url?:"").host}.getOrNull()==p.site.host&&w.progress>=100)sendNow(p,w,t)else pending[p.id]=t}
 private fun sendNow(p:Participant,w:WebView,t:String){if(!p.sending)return;val id=UUID.randomUUID().toString();req[p.id]=id;w.evaluateJavascript(sendScript(p,t,id),null)}
 private fun cancel(p:Participant){val c=SiteAdapter.config(p.site);p.webView?.evaluateJavascript("""(()=>{const c=$c;for(const s of c.stop){let b=document.querySelector(s);if(b&&!b.disabled){b.click();break}}if(window.__bnmRoomArm)window.__bnmRoomArm("")})()""",null);req.remove(p.id);pending.remove(p.id)}
 private fun evict(p:Participant){val w=p.webView?:return;runCatching{val b=Bundle();w.saveState(b);store.save(p,b,w.url)};runCatching{web.removeView(w);w.stopLoading();w.destroy()};p.webView=null;p.lastUsedAt=0;log("حُفظت جلسة ${p.name}")}
 private fun show(id:String){val p=ps.firstOrNull{it.id==id}?:return;selected=id;val w=ensure(p);ps.forEach{it.webView?.visibility=if(it.id==id)View.VISIBLE else View.GONE};w.visibility=View.VISIBLE;w.bringToFront();panel.bringToFront();left.bringToFront();right.bringToFront()}
 private fun bridge(id:String,type:String,text:String,token:String){val p=ps.firstOrNull{it.id==id}?:return;if(type=="ready")return;if(token.isBlank()||req[id]!=token){if(type=="error")log(text);return};when(type){"writing"->manager.onWriting(id);"sent"->manager.onSent(id);"complete"->{req.remove(id);manager.onComplete(id,text)};"error"->{req.remove(id);manager.onError(id,text)}}}
 private fun refresh(){ps.forEach{p->btn[p.id]?.apply{alpha=if(p.enabled)1f else .3f;text=when(p.status){ParticipantStatus.WRITING->"●";ParticipantStatus.WAITING->p.name.takeLast(1);ParticipantStatus.STOPPED->"·";ParticipantStatus.ERROR->"!"}}}}
 private fun log(s:String){runOnUiThread{logs.append("• $s\n");if(showLog)logs.visibility=View.VISIBLE}}
 private fun topic(){val x=EditText(this).apply{hint="موضوع النقاش"};AlertDialog.Builder(this).setTitle("ابدأ").setView(x).setPositiveButton("ابدأ"){_,_->val t=x.text.toString().trim();if(t.isBlank())return@setPositiveButton;if(manager.isRunning())manager.stop();if(ps.none{it.enabled})return@setPositiveButton;repo.clear();adapter.render(emptyList());manager.destroy();manager=buildManager();show(ps.first{it.enabled}.id);manager.start(t)}.setNegativeButton("إلغاء",null).show()}
 private fun settings(){val v=LinearLayout(this).apply{orientation=1;setPadding(d(16),d(8),d(16),d(4))};val m=EditText(this).apply{setText("$max");hint="حد الرسائل";inputType=2};val t=EditText(this).apply{setText("$seconds");hint="المهلة بالثواني";inputType=2};val s=EditText(this).apply{setText(stopWord);hint="كلمة الإيقاف"};v.addView(m);v.addView(t);v.addView(s);AlertDialog.Builder(this).setTitle("إعدادات").setView(v).setPositiveButton("حفظ"){_,_->max=(m.text.toString().toIntOrNull()?:30).coerceIn(1,200);seconds=(t.text.toString().toIntOrNull()?:60).coerceIn(5,600);stopWord=s.text.toString().ifBlank{"انتهينا"}}.setNegativeButton("إلغاء",null).show()}
 private fun export(k:String){exportType=k;startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply{addCategory(android.content.Intent.CATEGORY_OPENABLE);type=if(k=="json")"application/json" else "text/plain";putExtra(android.content.Intent.EXTRA_TITLE,if(k=="json")"ai-room.json" else "ai-room.txt")},71)}
 @Deprecated("Deprecated") override fun onActivityResult(r:Int,c:Int,data:android.content.Intent?){super.onActivityResult(r,c,data);if(r==71&&c==RESULT_OK){val u=data?.data?:return;val v=if(exportType=="json")repo.exportJson() else repo.exportTxt();runCatching{contentResolver.openOutputStream(u)?.use{it.write(v.toByteArray())}}}}
 private fun setMessageExpanded(expanded:Boolean){messagesExpanded=expanded;messageHeader.text=if(expanded)"رسائل الغرفة  ▴" else "رسائل الغرفة  ▾";messageScroll.visibility=if(expanded)View.VISIBLE else View.GONE;logs.visibility=if(expanded&&showLog)View.VISIBLE else View.GONE;val p=panel.layoutParams as FrameLayout.LayoutParams;p.height=d(if(expanded)184 else 42);panel.layoutParams=p;browserParams.bottomMargin=d(if(full)0 else if(expanded)184 else 42);web.layoutParams=browserParams}
  private fun togglePanel(){if(full)return;panel.visibility=View.VISIBLE;setMessageExpanded(!messagesExpanded);reveal()}
 private fun toggleLogs(){showLog=!showLog;if(showLog&&!messagesExpanded)setMessageExpanded(true)else logs.visibility=if(showLog&&messagesExpanded)View.VISIBLE else View.GONE;reveal()}
 private fun fullscreen(){full=!full;rails(!full);panel.visibility=if(full)View.GONE else View.VISIBLE;browserParams.bottomMargin=d(if(full)0 else if(messagesExpanded)184 else 42);web.layoutParams=browserParams;if(!full)schedule()}
 private fun rails(v:Boolean){left.visibility=if(v)View.VISIBLE else View.GONE;right.visibility=if(v)View.VISIBLE else View.GONE}
 private fun reveal(){if(!full){rails(true);panel.visibility=View.VISIBLE;schedule()}}
 private fun schedule(){h.removeCallbacks(hide)}
 override fun onPause(){ps.forEach{p->p.webView?.let{w->runCatching{val b=Bundle();w.saveState(b);store.save(p,b,w.url);w.onPause()}}};super.onPause()}
 override fun onDestroy(){if(::manager.isInitialized)manager.destroy();ps.forEach{p->p.webView?.let{w->runCatching{val b=Bundle();w.saveState(b);store.save(p,b,w.url);w.stopLoading();w.destroy()}}};super.onDestroy()}
}