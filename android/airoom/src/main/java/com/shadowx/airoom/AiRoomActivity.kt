package com.shadowx.airoom
import android.app.Activity
import android.app.AlertDialog
import android.content.pm.ActivityInfo
import android.content.ClipData
import android.content.ClipboardManager
import android.widget.Toast
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.Build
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
 private lateinit var root:LinearLayout;private lateinit var web:FrameLayout;private lateinit var left:LinearLayout;private lateinit var right:LinearLayout;private lateinit var panel:LinearLayout;private lateinit var box:LinearLayout;private lateinit var logs:TextView
 private lateinit var conversationPanel:LinearLayout;private lateinit var accountPanel:LinearLayout;private lateinit var roomControlsPanel:LinearLayout;private lateinit var finalPanel:LinearLayout;private lateinit var finalText:TextView;private lateinit var finalMeta:TextView;private lateinit var webContainer:FrameLayout;private val loadFailureViews=mutableMapOf<String,TextView>();private lateinit var statusText:TextView;private lateinit var topicInput:EditText;private lateinit var timeoutInput:EditText;private lateinit var stopWordInput:EditText;private var exportingFinal=false
 private var selectedProvider="chatgpt"
 private val req=mutableMapOf<String,String>();private val pending=mutableMapOf<String,String>();private val btn=mutableMapOf<String,TextView>();private val h=Handler(Looper.getMainLooper());private var messagesExpanded=false;private lateinit var messageHeader:TextView;private lateinit var messageScroll:ScrollView;private lateinit var browserParams:FrameLayout.LayoutParams
 private var selected="chatgpt-1";private var seconds=90;private var stopWord="انتهينا";private var exportType="txt";private var full=false;private var showLog=false
 private val hide=Runnable{}
 override fun onCreate(b:Bundle?){super.onCreate(b);requestedOrientation=ActivityInfo.SCREEN_ORIENTATION_PORTRAIT;window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);window.decorView.systemUiVisibility=5894 or 1024 or 512
 if(!WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)||!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)){AlertDialog.Builder(this).setMessage("حدّث Android System WebView").setPositiveButton("موافق"){_,_->finish()}.show();return}
 if((applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)WebView.setWebContentsDebuggingEnabled(true);repo=RoomRepository(this);store=SessionStore(this);build();ps.forEach{store.restore(it);add(it)};adapter.render(repo.all());manager=buildManager();schedule()}
 private fun d(v:Int)=(v*resources.displayMetrics.density+.5f).toInt()
 private fun icon(s:String,a:()->Unit)=TextView(this).apply{text=s;textSize=15f;gravity=Gravity.CENTER;setTextColor(-1);setBackgroundColor(0x990F172A.toInt());setOnClickListener{a();reveal()};layoutParams=LinearLayout.LayoutParams(d(30),d(30)).apply{bottomMargin=d(4)}}
 private fun button(label:String,action:()->Unit)=TextView(this).apply{text=label;textSize=12f;gravity=Gravity.CENTER;setTextColor(Color.rgb(49,82,57));setBackgroundColor(Color.WHITE);setPadding(d(5),d(4),d(5),d(4));setOnClickListener{action()}}
 private fun build(){
  root=LinearLayout(this).apply{orientation=1;setBackgroundColor(Color.rgb(239,244,239))}
  val page=LinearLayout(this).apply{orientation=1;setPadding(d(10),d(8),d(10),d(8))}
  root.addView(ScrollView(this).apply{isFillViewport=true;addView(page)},LinearLayout.LayoutParams(-1,0,1f))
  roomControlsPanel=LinearLayout(this).apply{orientation=1};val header=LinearLayout(this).apply{gravity=Gravity.CENTER_VERTICAL}
  header.addView(button("رجوع"){finish()},LinearLayout.LayoutParams(-2,d(42)))
  header.addView(TextView(this).apply{text="غرفة الذكاء";textSize=21f;gravity=Gravity.CENTER;setTextColor(Color.rgb(49,82,57))},LinearLayout.LayoutParams(0,d(42),1f));page.addView(header)
  topicInput=EditText(this).apply{hint="كلامي: اكتب موضوعك هنا";minLines=2;maxLines=4;gravity=Gravity.TOP or Gravity.START};page.addView(topicInput,LinearLayout.LayoutParams(-1,d(76)))
  val config=LinearLayout(this)
  timeoutInput=EditText(this).apply{hint="المهلة لكل دور (ث)";setText("90");inputType=2};stopWordInput=EditText(this).apply{hint="كلمة الإيقاف";setText("انتهينا")}
  config.addView(timeoutInput,LinearLayout.LayoutParams(0,d(50),1f));config.addView(stopWordInput,LinearLayout.LayoutParams(0,d(50),1f));roomControlsPanel.addView(config)
  val controls=LinearLayout(this);listOf("ابدأ" to {startRoom()},"إيقاف مؤقت" to {manager.pause()},"استئناف" to {manager.resume()},"إيقاف نهائي" to {manager.stop()}).forEach{(t,a)->controls.addView(button(t,a),LinearLayout.LayoutParams(0,d(44),1f))};roomControlsPanel.addView(controls)
  val exports=LinearLayout(this);listOf("TXT" to {export("txt")},"JSON" to {export("json")},"مسح الغرفة" to {clearRoom()}).forEach{(t,a)->exports.addView(button(t,a),LinearLayout.LayoutParams(0,d(42),1f))};roomControlsPanel.addView(exports)
  val views=LinearLayout(this);views.addView(button("المحادثة"){showConversation()},LinearLayout.LayoutParams(0,d(42),1f));views.addView(button("الحسابات"){showAccounts()},LinearLayout.LayoutParams(0,d(42),1f));views.addView(button("النتيجة النهائية"){showFinal()},LinearLayout.LayoutParams(0,d(42),1f));roomControlsPanel.addView(views)
  statusText=TextView(this).apply{text="المشاركون: ينتظرون";setTextColor(Color.DKGRAY);setPadding(0,d(6),0,d(6))};roomControlsPanel.addView(statusText)
  conversationPanel=LinearLayout(this).apply{orientation=1};box=LinearLayout(this).apply{orientation=1};val chatScroll=ScrollView(this);chatScroll.addView(box);conversationPanel.addView(chatScroll,LinearLayout.LayoutParams(-1,d(160)));logs=TextView(this).apply{textSize=10f;setTextColor(Color.rgb(157,55,55));maxLines=3};conversationPanel.addView(logs)
  accountPanel=LinearLayout(this).apply{orientation=1;visibility=View.GONE}
  val providers=LinearLayout(this);val providerScroll=HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(providers)}
  SiteAdapter.sites.forEach{site->providers.addView(button(site.name){selectedProvider=site.id;renderAccountRows();showAccounts()},LinearLayout.LayoutParams(-2,d(40)).apply{rightMargin=d(4)})};accountPanel.addView(providerScroll)
  left=LinearLayout(this);accountPanel.addView(HorizontalScrollView(this).apply{isHorizontalScrollBarEnabled=false;addView(this@AiRoomActivity.left)})
  roomControlsPanel.addView(accountPanel)
  page.addView(folded(roomControlsPanel));page.addView(conversationPanel);finalPanel=LinearLayout(this).apply{orientation=1;visibility=View.GONE;setPadding(d(8),d(8),d(8),d(8))};finalPanel.addView(TextView(this).apply{text="النتيجة النهائية";textSize=19f;setTextColor(Color.rgb(49,82,57))});finalMeta=TextView(this).apply{setTextColor(Color.DKGRAY);textSize=12f};finalPanel.addView(finalMeta);finalText=TextView(this).apply{setTextColor(Color.BLACK);textSize=14f;setTextIsSelectable(true);setPadding(0,d(10),0,d(10))};finalPanel.addView(finalText);val finalActions=LinearLayout(this);finalActions.addView(button("نسخ"){copyFinal()},LinearLayout.LayoutParams(0,d(42),1f));finalActions.addView(button("TXT"){exportFinal("txt")},LinearLayout.LayoutParams(0,d(42),1f));finalActions.addView(button("JSON"){exportFinal("json")},LinearLayout.LayoutParams(0,d(42),1f));finalPanel.addView(finalActions);page.addView(finalPanel);webContainer=FrameLayout(this).apply{setBackgroundColor(Color.WHITE);visibility=View.GONE};root.addView(webContainer,LinearLayout.LayoutParams(-1,0,2f));setContentView(root);adapter=RoomAdapter(this,box);renderAccountRows();updateFinalPreview()
 }
 private fun folded(content:View):LinearLayout{val wrap=LinearLayout(this).apply{orientation=1};wrap.addView(content);val arrow=button("⌃"){};arrow.setOnClickListener{val hidden=content.visibility!=View.GONE;content.visibility=if(hidden)View.GONE else View.VISIBLE;arrow.text=if(hidden)"⌄" else "⌃"};wrap.addView(arrow,LinearLayout.LayoutParams(-1,d(24)));return wrap}
 private fun renderAccountRows(){left.removeAllViews();ps.filter{it.site.id==selectedProvider}.forEach{p->val b=button(p.name.substringAfterLast(" ")){show(p.id)};b.setBackgroundColor(p.color);left.addView(b,LinearLayout.LayoutParams(d(54),d(42)).apply{rightMargin=d(5)})}}
 private fun showConversation(){finalPanel.visibility=View.GONE;accountPanel.visibility=View.GONE;webContainer.visibility=View.GONE;conversationPanel.visibility=View.VISIBLE;ps.forEach{it.webView?.visibility=View.GONE}}
 private fun showAccounts(){finalPanel.visibility=View.GONE;conversationPanel.visibility=View.GONE;accountPanel.visibility=View.VISIBLE;webContainer.visibility=View.VISIBLE;renderAccountRows();ps.firstOrNull{it.site.id==selectedProvider}?.let{show(it.id)}}
 private fun showFinal(){conversationPanel.visibility=View.GONE;accountPanel.visibility=View.GONE;webContainer.visibility=View.GONE;finalPanel.visibility=View.VISIBLE;ps.forEach{it.webView?.visibility=View.GONE};updateFinalPreview()}
 private fun updateFinalPreview(){if(!::finalText.isInitialized)return;val last=repo.all().lastOrNull();if(last==null){finalText.text="لا توجد نتيجة بعد.";finalMeta.text="";return};finalText.text=last.text;val time=java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss",java.util.Locale.getDefault()).format(java.util.Date(last.timestamp));finalMeta.text="آخر تحديث: $time    •    آخر مشارك: ${last.participantName}    •    الدورة: ${last.cycle}    •    الرد: ${last.turn}"}
 private fun copyFinal(){val last=repo.all().lastOrNull();if(last==null){Toast.makeText(this,"لا توجد نتيجة لنسخها",Toast.LENGTH_SHORT).show();return};val cm=getSystemService(CLIPBOARD_SERVICE) as ClipboardManager;cm.setPrimaryClip(ClipData.newPlainText("النتيجة النهائية",last.text));Toast.makeText(this,"تم نسخ النتيجة",Toast.LENGTH_SHORT).show()}
 private fun exportFinal(k:String){if(repo.all().isEmpty()){Toast.makeText(this,"لا توجد نتيجة لتصديرها",Toast.LENGTH_SHORT).show();return};exportingFinal=true;export(k)}
 private fun clearRoom(){AlertDialog.Builder(this).setMessage("مسح سجل غرفة الذكاء؟").setPositiveButton("مسح"){_,_->if(manager.isRunning())manager.stop();repo.clear();adapter.render(emptyList());logs.text="";updateFinalPreview()}.setNegativeButton("إلغاء",null).show()}
 private fun add(p:Participant){btn[p.id]=button(p.name.substringAfterLast(" ")){selectedProvider=p.site.id;renderAccountRows();show(p.id)}}
 private fun buildManager():TurnManager{val active=ps.filter{it.enabled};return TurnManager(active,seconds*1000L,stopWord,{p,t->send(p,t)},{p->cancel(p)},{p,t,cycle->p.lastMessage=t;repo.add(RoomMessage(repo.all().size+1,p.id,p.name,p.color,t,System.currentTimeMillis(),"complete",cycle));adapter.render(repo.all());updateFinalPreview()},{p,s->p.status=s;refresh()},{log(it)},{log("انتهت الغرفة")})}
 private fun ensure(p:Participant):WebView{p.webView?.let{p.lastUsedAt=System.currentTimeMillis();return it}
 val w=WebView(this);WebViewCompat.setProfile(w,p.profileName);w.settings.apply{javaScriptEnabled=true;domStorageEnabled=true;databaseEnabled=true;javaScriptCanOpenWindowsAutomatically=false;mixedContentMode=WebSettings.MIXED_CONTENT_NEVER_ALLOW;allowFileAccess=false;allowContentAccess=false;loadsImagesAutomatically=true;userAgentString="Mozilla/5.0 (Linux; Android ${Build.VERSION.RELEASE}; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"}
 CookieManager.getInstance().setAcceptCookie(true);CookieManager.getInstance().setAcceptThirdPartyCookies(w,true);w.setBackgroundColor(Color.WHITE);WebViewCompat.addWebMessageListener(w,"BnmRoom",setOf(p.site.origin)){_,m,o,main,_->if(main&&o.scheme=="https"&&o.host==p.site.host&&(o.port==-1||o.port==443))runCatching{val j=org.json.JSONObject(m.data);bridge(p.id,j.optString("type"),j.optString("text"),j.optString("requestId"))}}
 w.webChromeClient=object:WebChromeClient(){override fun onPermissionRequest(r:PermissionRequest){r.deny()};override fun onConsoleMessage(message:ConsoleMessage):Boolean{log("WebConsole | ${p.name} | ${message.messageLevel()} | ${message.message()} | ${message.sourceId()}:${message.lineNumber()}");return true}}
 w.webViewClient=object:WebViewClient(){override fun onPageStarted(v:WebView,url:String,icon:android.graphics.Bitmap?){super.onPageStarted(v,url,icon);clearLoadFailure(p)};override fun onReceivedError(v:WebView,r:WebResourceRequest,e:WebResourceError){super.onReceivedError(v,r,e);val u=r.url.toString();log("WebError | ${p.name} | code=${e.errorCode} | description=${e.description} | url=$u");if(r.isForMainFrame)showLoadFailure(p,e.errorCode,e.description?.toString()?:"غير معروف",u)};override fun onReceivedHttpError(v:WebView,r:WebResourceRequest,e:WebResourceResponse){super.onReceivedHttpError(v,r,e);val u=r.url.toString();log("WebHttpError | ${p.name} | code=${e.statusCode} | description=${e.reasonPhrase} | url=$u");if(r.isForMainFrame&&e.statusCode>=400)showLoadFailure(p,e.statusCode,e.reasonPhrase?:"HTTP error",u)};override fun onPageFinished(v:WebView,url:String){super.onPageFinished(v,url);if(runCatching{Uri.parse(url).host}.getOrNull()==p.site.host){v.evaluateJavascript(observer(p),null);p.loggedIn=!url.contains("login",true)&&!url.contains("signin",true);pending.remove(p.id)?.let{sendNow(p,v,it)}}};override fun shouldOverrideUrlLoading(v:WebView,r:WebResourceRequest)=r.isForMainFrame&&r.url.scheme!="https"}
 p.webView=w;p.lastUsedAt=System.currentTimeMillis();webContainer.addView(w,FrameLayout.LayoutParams(-1,-1));val saved=store.restore(p);if(saved!=null)runCatching{w.restoreState(saved)};if(w.url.isNullOrBlank())w.loadUrl(store.url(p)?.takeIf{it.isNotBlank()}?:p.site.url);w.visibility=if(p.id==selected)View.VISIBLE else View.GONE;return w}
 private fun showLoadFailure(p:Participant,code:Int,description:String,url:String){runOnUiThread{val view=loadFailureViews[p.id]?:TextView(this).apply{gravity=Gravity.CENTER;setPadding(d(18),d(18),d(18),d(18));textSize=16f;setTextColor(Color.rgb(49,82,57));setBackgroundColor(Color.WHITE)}.also{loadFailureViews[p.id]=it;webContainer.addView(it,FrameLayout.LayoutParams(-1,-1))};view.text="فشل تحميل الصفحة\nرمز الخطأ: $code\nالوصف: $description\nالرابط: $url";view.visibility=if(p.id==selected)View.VISIBLE else View.GONE}}
 private fun clearLoadFailure(p:Participant){loadFailureViews.remove(p.id)?.let{webContainer.removeView(it)}}
 private fun observer(p:Participant):String=ConnectorScript.observer(SiteAdapter.config(p.site))
 private fun sendScript(p:Participant,t:String,id:String):String=ConnectorScript.send(SiteAdapter.config(p.site),t,id)
 private fun send(p:Participant,t:String){show(p.id);val w=ensure(p);if(runCatching{Uri.parse(w.url?:"").host}.getOrNull()==p.site.host&&w.progress>=100)sendNow(p,w,t)else pending[p.id]=t}
 private fun sendNow(p:Participant,w:WebView,t:String){if(!p.sending)return;val id=UUID.randomUUID().toString();req[p.id]=id;w.evaluateJavascript(sendScript(p,t,id),null)}
 private fun cancel(p:Participant){val c=SiteAdapter.config(p.site);p.webView?.evaluateJavascript("""(()=>{const c=$c;for(const s of c.stop){let b=document.querySelector(s);if(b&&!b.disabled){b.click();break}}if(window.__bnmRoomArm)window.__bnmRoomArm("")})()""",null);req.remove(p.id);pending.remove(p.id)}
 private fun show(id:String){val p=ps.firstOrNull{it.id==id}?:return;selected=id;selectedProvider=p.site.id;finalPanel.visibility=View.GONE;conversationPanel.visibility=View.GONE;accountPanel.visibility=View.VISIBLE;webContainer.visibility=View.VISIBLE;val w=ensure(p);ps.forEach{it.webView?.visibility=if(it.id==id)View.VISIBLE else View.GONE;loadFailureViews[it.id]?.visibility=if(it.id==id)View.VISIBLE else View.GONE};if(w.parent==null)webContainer.addView(w,FrameLayout.LayoutParams(-1,-1));w.visibility=View.VISIBLE;w.bringToFront();loadFailureViews[id]?.let{it.visibility=View.VISIBLE;it.bringToFront()};renderAccountRows();refresh()}
 private fun bridge(id:String,type:String,text:String,token:String){val p=ps.firstOrNull{it.id==id}?:return;if(type=="ready")return;if(token.isBlank()||req[id]!=token){if(type=="error")log(text);return};when(type){"writing"->manager.onWriting(id);"sent"->manager.onSent(id);"complete"->{req.remove(id);manager.onComplete(id,text)};"error"->{req.remove(id);manager.onError(id,text)}}}
 private fun refresh(){ps.forEach{p->btn[p.id]?.alpha=if(p.enabled)1f else .3f};if(::statusText.isInitialized)statusText.text=ps.joinToString("   "){p->val state=when(p.status){ParticipantStatus.WRITING->"يكتب";ParticipantStatus.WAITING->"ينتظر";ParticipantStatus.STOPPED->"متوقف";ParticipantStatus.ERROR->"خطأ"};"${p.name}: $state"}}
 private fun log(s:String){runOnUiThread{if(::logs.isInitialized)logs.append("• $s\n")}}
 private fun startRoom(){val t=topicInput.text.toString().trim();if(t.isBlank()){Toast.makeText(this,"اكتب موضوعك في خانة كلامي أولاً",Toast.LENGTH_SHORT).show();topicInput.requestFocus();return};if(manager.isRunning())manager.stop();manager.destroy();if(ps.none{it.enabled})return;repo.clear();adapter.render(emptyList());logs.text="";seconds=(timeoutInput.text.toString().toIntOrNull()?:90).coerceAtLeast(10);stopWord=stopWordInput.text.toString().trim().ifBlank{"انتهينا"};manager=buildManager();showAccounts();manager.start(t)}
 private fun settings(){AlertDialog.Builder(this).setMessage("تُضبط الإعدادات من خانات الغرفة أعلى الشاشة.").setPositiveButton("موافق",null).show()}
 private fun export(k:String){exportType=k;startActivityForResult(android.content.Intent(android.content.Intent.ACTION_CREATE_DOCUMENT).apply{addCategory(android.content.Intent.CATEGORY_OPENABLE);type=if(k=="json")"application/json" else "text/plain";putExtra(android.content.Intent.EXTRA_TITLE,if(k=="json")"ai-room.json" else "ai-room.txt")},71)}
 @Deprecated("Deprecated") override fun onActivityResult(r:Int,c:Int,data:android.content.Intent?){super.onActivityResult(r,c,data);if(r==71&&c==RESULT_OK){val u=data?.data?:return;val last=repo.all().lastOrNull();val v=if(exportingFinal){if(exportType=="json")org.json.JSONObject().put("participant",last?.participantName).put("timestamp",last?.timestamp?:0L).put("text",last?.text?:"").toString(2) else last?.text.orEmpty()}else if(exportType=="json")repo.exportJson() else repo.exportTxt();exportingFinal=false;runCatching{contentResolver.openOutputStream(u)?.use{it.write(v.toByteArray())}}}}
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