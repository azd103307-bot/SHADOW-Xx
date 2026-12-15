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
 private lateinit var conversationPanel:LinearLayout;private lateinit var accountPanel:LinearLayout;private lateinit var webContainer:FrameLayout;private lateinit var statusText:TextView;private lateinit var maxInput:EditText;private lateinit var timeoutInput:EditText;private lateinit var stopWordInput:EditText
 private var selectedProvider="chatgpt"
 private val req=mutableMapOf<String,String>();private val pending=mutableMapOf<String,String>();private val btn=mutableMapOf<String,TextView>();private val h=Handler(Looper.getMainLooper());private var messagesExpanded=false;private lateinit var messageHeader:TextView;private lateinit var messageScroll:ScrollView;private lateinit var browserParams:FrameLayout.LayoutParams
 private var selected="chatgpt-1";private var max=30;private var seconds=60;private var stopWord="انتهينا";private var exportType="txt";private var full=false;private var showLog=false
 private val hide=Runnable{}
 override fun onCreate(b:Bundle?){super.onCreate(b);requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);window.decorView.systemUiVisibility=5894 or 1024 or 512
 if(!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)||!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){AlertDialog.Builder(this).setMessage("حدّث Android System WebView").setPositiveButton("موافق"){_,_->finish()}.show();return}
 repo=RoomRepository(this);store=SessionStore(this);build();ps.forEach{store.restore(it);add(it)};adapter.render(repo.all());manager=buildManager();schedule()}
 private fun d(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
 private fun icon(s:String,a:()->Unit)=TextView(this).apply{text=s;textSize=15f;gravity=Gravity.CENTER;setTextColor(-1);setBackgroundColor(0x990F172A.toInt());setOnClickListener{a();reveal()};layoutParams=LinearLayout.LayoutParams(d(30),d(30)).apply{bottomMargin=d(4)}}
 private fun button(label:String,action:()->Unit)=TextView(this).apply{text=label;textSize=12f;gravity=Gravity.CENTER;setTextColor(Color.rgb(49,82,57));setBackgroundColor(Color.WHITE);setPadding(d(5),d(4),d(5),d(4));setOnClickListener{action()}}
 private fun build(){
  root=FrameLayout(this).apply{setBackgroundColor(Color.rgb(239,244,239))}
  val page=LinearLayout(this).apply{orientation=1;setPadding(d(10),d(8),d(10),d(8))}
  root.addView(ScrollView(this).apply{isFillViewport=true;addView(page)},FrameLayout.LayoutParams(-1,-1))
  val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
  header.addView(button("رجوع"){finish()},LinearLayout.LayoutParams(-2,d(42)))
  header.addView(TextView(this).apply{text="غرفة الذكاء";textSize=21f;gravity=Gravity.CENTER;setTextColor(Color.rgb(49,82,57))},LinearLayout.LayoutParams(0,d(42),1f));page.addView(header)
  val config=LinearLayout(this)
  maxInput=EditText(this).apply{hint="حد الرسائل";setText("20");inputType=2};timeoutInput=EditText(this).apply{hint="المهلة (ث)";setText("90");inputType=2};stopWordInput=EditText(this).apply{hint="كلمة الإيقاف";setText("انتهينا")}
  config.addView(maxInput,LinearLayout.LayoutParams(0,d(50),1f));config.addView(timeoutInput,LinearLayout.LayoutParams(0,d(50),1f));config.addView(stopWordInput,LinearLayout.LayoutParams(0,d(50),1.2f));page.addView(config)
  val stopTimeout=CheckBox(this).apply{text="إيقاف الغرفة عند انتهاء المهلة";isChecked=false;setTextColor(Color.DKGRAY)};page.addView(stopTimeout)
  val controls=LinearLayout(this);listOf("ابدأ" to {topic(stopTimeout.isChecked)},"إيقاف مؤقت" to {manager.pause()},"استئناف" to {manager.resume()},"إيقاف نهائي" to {manager.stop()}).forEach{(t,a)->controls.addView(button(t,a),LinearLayout.LayoutParams(0,d(44),1f))};page.addView(controls)
  val exports=LinearLayout(this);listOf("TXT" to {export("txt")},"JSON" to {export("json")},"مسح الغرفة" to {clearRoom()}).forEach{(t,a)->exports.addView(button(t,a),LinearLayout.LayoutParams(0,d(42),1f))};page.addView(exports)
  val views=LinearLayout(this);views.addView(button("المحادثة"){showConversation()},LinearLayout.LayoutParams(0,d(42),1f));views.addView(button("الحسابات"){showAccounts()},LinearLayout.LayoutParams(0,d(42),1f));page.addView(views)
  statusText=TextView(this).apply{text="المشاركون: ينتظرون";setTextColor(Color.DKGRAY);setPadding(0,d(6),0,d(6))};page.addView(statusText)
  conversationPanel=LinearLayout(this).apply{orientation=1};box=LinearLayout(this).apply{orientation=1};val chatScroll=ScrollView(this);chatScroll.addView(box);conversationPanel.addView(chatScroll,LinearLayout.LayoutParams(-1,d(160)));logs=TextView(this).apply{textSize=10f;setTextColor(Color.rgb(157,55,55));maxLines=3};conversationPanel.addView(logs);page.addView(conversationPanel)
  accountPanel=LinearLayout(this).apply{orientation=1;visibility=View.GONE}
  val providers=LinearLayout(this);val providerScroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(providers)}
  SiteAdapter.sites.forEach{site->providers.addView(button(site.name){selectedProvider=site.id;renderAccountRows();showAccounts()},LinearLayout.LayoutParams(-2,d(40)).apply{rightMargin=d(4)})};accountPanel.addView(providerScroll)
  left=LinearLayout(this);accountPanel.addView(HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(this@AiRoomActivity.left)})
  webContainer=FrameLayout(this).apply{setBackgroundColor(Color.WHITE)};accountPanel.addView(webContainer,LinearLayout.LayoutParams(-1,d(440)))
  page.addView(accountPanel,LinearLayout.LayoutParams(-1,0,1f));setContentView(root);adapter=RoomAdapter(this,box);renderAccountRows()
 }
 private fun renderAccountRows(){left.removeAllViews();ps.filter{it.site.id==selectedProvider}.forEach{p->val b=button(p.name.substringAfterLast(" ")){show(p.id)};b.setBackgroundColor(p.color);left.addView(b,LinearLayout.LayoutParams(d(54),d(42)).apply{rightMargin=d(5)})}}
 private fun showConversation(){accountPanel.visibility=View.GONE;conversationPanel.visibility=View.VISIBLE;ps.forEach{it.webView?.visibility=View.GONE}}
 private fun showAccounts(){conversationPanel.visibility=View.GONE;accountPanel.visibility=View.VISIBLE;renderAccountRows();ps.firstOrNull{it.site.id==selectedProvider}?.let{show(it.id)}}
 private fun clearRoom(){AlertDialog.Builder(this).setMessage("مسح سجل غرفة الذكاء؟").setPositiveButton("مسح"){_,_->if(manager.isRunning())manager.stop();repo.clear();adapter.render(emptyList());logs.text=""}.setNegativeButton("إلغاء",null).show()}
 private fun add(p:Participant){btn[p.id]=button(p.name.substringAfterLast(" ")){selectedProvider=p.site.id;renderAccountRows();show(p.id)}}
 private fun buildManager():TurnManager{val active=ps.filter{it.enabled};return TurnManager(active,max,seconds*1000L,stopWord,{repo.all().joinToString("\n\n"){"${it.participantName}: ${it.text}"}},{p,t->send(p,t)},{p->cancel(p)},{p,t->p.lastMessage=t;repo.add(RoomMessage(repo.all().size+1,p.id,p.name,p.color,t,System.currentTimeMillis(),"complete"));adapter.render(repo.all())},{p,s->p.status=s;refresh()},{log(it)},{log("انتهت الغرفة")})}
 private fun ensure(p:Participant):WebView{p.webView?.let{p.lastUsedAt=System.currentTimeMillis();return it};val loaded=ps.filter{it.webView!=null};if(loaded.size>=3)loaded.filter{it.id!=p.id}.minByOrNull{it.lastUsedAt}?.let{evict(it)}
 val w=WebView(this);WebViewCompat.setProfile(w,p.profileName);w.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;databaseEnabled=true;javaScriptCanOpenWindowsAutomatically=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;allowFileAccess=false;allowContentAccess=false;loadsImagesAutomatically=true}
 w.setBackgroundColor(Color.BLACK);WebViewCompat.addWebMessageListener(w,"BnmRoom",setOf(p.site.origin)){_,m,o,main,_->if(main&&o.scheme=="https"&&o.host==p.site.host&&(o.port==-1||o.port==443))runCatching{val j=org.json.JSONObject(m.data);bridge(p.id,j.optString("type"),j.optString("text"),j.optString("requestId"))}}
 w.webChromeClient=object:WebChromeClient(){override fun onPermissionRequest(r:PermissionRequest){r.deny()}}
 w.webViewClient=object:WebViewClient(){override fun onPageFinished(v:WebView,url:String){super.onPageFinished(v,url);if(runCatching{Uri.parse(url).host}.getOrNull()==p.site.host){v.evaluateJavascript(observer(p),null);p.loggedIn=!url.contains("login",true)&&!url.contains("signin",true);pending.remove(p.id)?.let{sendNow(p,v,it)}}};override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest)=r.isForMainFrame&&r.url.scheme!="https"}
 p.webView=w;p.lastUsedAt=System.currentTimeMillis();webContainer.addView(w,FrameLayout.LayoutParams(-1,-1));val saved=store.restore(p);val restored=saved!=null&&runCatching{w.restoreState(saved)!=null}.getOrDefault(false);if(!restored)w.loadUrl(store.url(p)?:p.site.url);w.visibility=if(p.id==selected)View.VISIBLE else View.GONE;return w}
 private fun observer(p:Participant):String{val c=SiteAdapter.config(p.site);return """(()=>{if(window.__bnmRoomObserverInstalled)return;window.__bnmRoomObserverInstalled=true;const c=$c;let id="",base="",last="",timer;const post=(type,text)=>{try{BnmRoom.postMessage(JSON.stringify({type,text:text||"",requestId:id}))}catch(e){}};const all=s=>{for(const q of s){try{let a=[...document.querySelectorAll(q)];if(a.length)return a}catch(e){}}return[]};const answer=()=>{let a=all(c.response);return a[a.length-1]||all(['[data-message-author-role=assistant]','[role=article]']).pop()};const stop=()=>all(c.stop).some(n=>n.offsetParent!==null&&!n.disabled);window.__bnmRoomArm=x=>{id=x||"";let n=answer();base=n?(n.innerText||n.textContent||"").trim():"";last=""};const inspect=()=>{if(!id)return;let n=answer(),t=n?(n.innerText||n.textContent||"").trim():"";if(!t||t===base||t===last)return;last=t;post("writing","");clearTimeout(timer);timer=setTimeout(()=>{let a=answer(),v=a?(a.innerText||a.textContent||"").trim():"";if(v&&v===last&&!stop()){post("complete",v);id=""}},1300)};new MutationObserver(inspect).observe(document.documentElement,{subtree:true,childList:true,characterData:true});setInterval(inspect,600)})();"""}
 private fun sendScript(p:Participant,t:String,id:String):String{val v=org.json.JSONObject.quote(t);val q=org.json.JSONObject.quote(id);val c=SiteAdapter.config(p.site);return """(()=>{const v=$v,id=$q,c=$c,method=c.method;const post=(type,text)=>{try{BnmRoom.postMessage(JSON.stringify({type,text:text||"",requestId:id}))}catch(e){}};const find=s=>{for(const q of s){try{let n=document.querySelector(q);if(n)return n}catch(e){}}return null};let n=find(c.input)||document.querySelector('[contenteditable=true],textarea,[role=textbox]');if(!n||!window.__bnmRoomArm){post("error","مربع الكتابة أو المراقب غير جاهز");return}window.__bnmRoomArm(id);n.focus();if(method==="contenteditable"&&n.isContentEditable){n.textContent=v}else if(n.tagName==="TEXTAREA"||n.tagName==="INPUT"){let p=n.tagName==="TEXTAREA"?HTMLTextAreaElement.prototype:HTMLInputElement.prototype,s=Object.getOwnPropertyDescriptor(p,"value")?.set;if(s)s.call(n,v);else n.value=v}else n.textContent=v;n.dispatchEvent(new InputEvent("input",{bubbles:true,inputType:"insertText",data:v}));n.dispatchEvent(new Event("change",{bubbles:true}));setTimeout(()=>{let b=find(c.send)||[...document.querySelectorAll("button")].find(x=>/send|submit|إرسال/i.test((x.getAttribute("aria-label")||"")+" "+(x.innerText||"")));if(!b||b.disabled){post("error","زر الإرسال غير متاح");return}b.click();post("sent","")},300)})();"""}
 private fun send(p:Participant,t:String){val w=ensure(p);if(runCatching{Uri.parse(w.url?:"").host}.getOrNull()==p.site.host&&w.progress>=100)sendNow(p,w,t)else pending[p.id]=t}
 private fun sendNow(p:Participant,w:WebView,t:String){if(!p.sending)return;val id=UUID.randomUUID().toString();req[p.id]=id;w.evaluateJavascript(sendScript(p,t,id),null)}
 private fun cancel(p:Participant){val c=SiteAdapter.config(p.site);p.webView?.evaluateJavascript("""(()=>{const c=$c;for(const s of c.stop){let b=document.querySelector(s);if(b&&!b.disabled){b.click();break}}if(window.__bnmRoomArm)window.__bnmRoomArm("")})()""",null);req.remove(p.id);pending.remove(p.id)}
 private fun evict(p:Participant){val w=p.webView?:return;runCatching{val b=Bundle();w.saveState(b);store.save(p,b,w.url)};runCatching{web.removeView(w);w.stopLoading();w.destroy()};p.webView=null;p.lastUsedAt=0;log("حُفظت جلسة ${p.name}")}
 private fun show(id:String){val p=ps.firstOrNull{it.id==id}?:return;selected=id;selectedProvider=p.site.id;val w=ensure(p);ps.forEach{it.webView?.visibility=if(it.id==id)View.VISIBLE else View.GONE};if(w.parent==null)webContainer.addView(w,FrameLayout.LayoutParams(-1,-1));w.visibility=View.VISIBLE;w.bringToFront();renderAccountRows();refresh()}
 private fun bridge(id:String,type:String,text:String,token:String){val p=ps.firstOrNull{it.id==id}?:return;if(type=="ready")return;if(token.isBlank()||req[id]!=token){if(type=="error")log(text);return};when(type){"writing"->manager.onWriting(id);"sent"->manager.onSent(id);"complete"->{req.remove(id);manager.onComplete(id,text)};"error"->{req.remove(id);manager.onError(id,text)}}}
 private fun refresh(){ps.forEach{p->btn[p.id]?.alpha=if(p.enabled)1f else .3f};if(::statusText.isInitialized)statusText.text=ps.joinToString("   "){p->val state=when(p.status){ParticipantStatus.WRITING->"يكتب";ParticipantStatus.WAITING->"ينتظر";ParticipantStatus.STOPPED->"متوقف";ParticipantStatus.ERROR->"خطأ"};"${p.name}: $state"}}
 private fun log(s:String){runOnUiThread{if(::logs.isInitialized)logs.append("• $s\n")}}
 private fun topic(stopOnTimeout:Boolean=false){val x=EditText(this).apply{hint="موضوع النقاش"};AlertDialog.Builder(this).setTitle("ابدأ غرفة الذكاء").setView(x).setPositiveButton("ابدأ"){_,_->val t=x.text.toString().trim();if(t.isBlank())return@setPositiveButton;if(manager.isRunning())manager.stop();if(ps.none{it.enabled})return@setPositiveButton;repo.clear();adapter.render(emptyList());logs.text="";manager.destroy();max=maxInput.text.toString().toIntOrNull()?:20;seconds=timeoutInput.text.toString().toIntOrNull()?:90;stopWord=stopWordInput.text.toString().ifBlank{"انتهينا"};manager=buildManager();showAccounts();manager.start(t)}.setNegativeButton("إلغاء",null).show()}
 private fun settings(){AlertDialog.Builder(this).setMessage("تُضبط الإعدادات من خانات الغرفة أعلى الشاشة.").setPositiveButton("موافق",null).show()}
 private fun export(k:String){exportType=k;startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply{addCategory(android.content.Intent.CATEGORY_OPENABLE);type=if(k=="json")"application/json" else "text/plain";putExtra(android.content.Intent.EXTRA_TITLE,if(k=="json")"ai-room.json" else "ai-room.txt")},71)}
 @Deprecated("Deprecated") override fun onActivityResult(r:Int,c:Int,data:android.content.Intent?){super.onActivityResult(r,c,data);if(r==71&&c==RESULT_OK){val u=data?.data?:return;val v=if(exportType=="json")repo.exportJson() else repo.exportTxt();runCatching{contentResolver.openOutputStream(u)?.use{it.write(v.toByteArray())}}}}
 private fun setMessageExpanded(expanded:Boolean){messagesExpanded=expanded;messageHeader.text=if(expanded)"رسائل الغرفة  ▴" else "رسائل الغرفة  ▾";messageScroll.visibility=if(expanded)View.VISIBLE else View.GONE;logs.visibility=if(expanded&&showLog)View.VISIBLE else View.GONE;val p=panel.layoutParams as FrameLayout.LayoutParams;p.height=d(if(expanded)184 else 42);panel.layoutParams=p;browserParams.bottomMargin=d(if(full)0 else if(expanded)184 else 42);web.layoutParams=browserParams}
  private fun togglePanel(){showAccounts()}
 private fun toggleLogs(){showConversation()}
 private fun fullscreen(){full=!full;window.decorView.systemUiVisibility=if(full)5894 or 1024 or 512 else View.SYSTEM_UI_FLAG_VISIBLE}
 private fun rails(v:Boolean){}
 private fun reveal(){}
 private fun schedule(){h.removeCallbacks(hide)}

 override fun onPause(){ps.forEach{p->p.webView?.let{w->runCatching{val b=Bundle();w.saveState(b);store.save(p,b,w.url);w.onPause()}}};super.onPause()}
 override fun onDestroy(){if(::manager.isInitialized)manager.destroy();ps.forEach{p->p.webView?.let{w->runCatching{val b=Bundle();w.saveState(b);store.save(p,b,w.url);w.stopLoading();w.destroy()}}};super.onDestroy()}
}