package com.shadowx.mushaf
import android.os.Handler
import android.os.Looper
class TurnManager(private val ps:List<Participant>,private val limit:Int,private val wait:Long,private val stopWord:String,private val transcript:()->String,private val prompt:(Participant,String)->Unit,private val cancel:(Participant)->Unit,private val message:(Participant,String)->Unit,private val status:(Participant,ParticipantStatus)->Unit,private val log:(String)->Unit,private val finished:()->Unit){
 private val h=Handler(Looper.getMainLooper());private var i=0;private var count=0;private var retry=0;private var active=false;private var paused=false;private var stopped=false;private var topic="";private var current="";private var pending:Pair<String,String>?=null
 private fun cur()=ps.getOrNull(i);fun isRunning()=active&&!stopped
 private val timeout=Runnable{val p=cur()?:return@Runnable;p.sending=false;cancel(p);status(p,ParticipantStatus.ERROR);log("انتهت مهلة ${p.name}");count++;advanceFailure()}
 fun start(t:String){if(active||ps.isEmpty())return;topic=t;i=0;count=0;retry=0;active=true;paused=false;stopped=false;val p=ps[0];send("الموضوع: $topic\nدورك: ${p.role}")}
 fun pause(){if(!active||paused||stopped)return;paused=true;h.removeCallbacks(timeout)}
 fun resume(){if(!active||!paused||stopped)return;paused=false;val x=pending;if(x!=null){pending=null;complete(x.first,x.second)}else if(cur()?.sending==true)h.postDelayed(timeout,wait)else send(current)}
 fun stop(){if(stopped)return;cur()?.let{if(it.sending)cancel(it);it.sending=false};stopped=true;active=false;paused=false;h.removeCallbacks(timeout);ps.forEach{it.sending=false;status(it,ParticipantStatus.STOPPED)};finished()}
 fun onSent(id:String){cur()?.takeIf{it.id==id&&active&&!paused&&!stopped}?.let{it.sending=true;status(it,ParticipantStatus.WRITING)}}
 fun onWriting(id:String){cur()?.takeIf{it.id==id&&active&&!paused&&!stopped}?.let{status(it,ParticipantStatus.WRITING)}}
 fun onComplete(id:String,t:String){if(!active||stopped||cur()?.id!=id||t.isBlank())return;if(paused){pending=id to t;return};complete(id,t)}
 private fun complete(id:String,t:String){val p=cur()?:return;if(!active||paused||stopped||p.id!=id)return;h.removeCallbacks(timeout);p.sending=false;count++;message(p,t);status(p,ParticipantStatus.WAITING);if(stopWord.isNotBlank()&&t.contains(stopWord,true)){stop();return};if(count>=limit){stop();return};next();val n=cur()?:run{stop();return};send("الموضوع: $topic\nدورك: ${n.role}\nالحوار:\n${transcript()}\nتابع.")}
 fun onError(id:String,e:String){val p=cur()?:return;if(!active||paused||stopped||p.id!=id)return;h.removeCallbacks(timeout);p.sending=false;cancel(p);if(retry++<1){log("إعادة محاولة ${p.name}: $e");send(current)}else{status(p,ParticipantStatus.ERROR);count++;advanceFailure()}}
 private fun next(){i=(i+1)%ps.size;retry=0}
 private fun advanceFailure(){h.removeCallbacks(timeout);if(!active||paused||stopped)return;if(count>=limit){stop();return};next();val p=cur()?:run{stop();return};send("الموضوع: $topic\nدورك: ${p.role}\nالحوار:\n${transcript()}")}
 private fun send(t:String){if(!active||paused||stopped)return;val p=cur()?:run{stop();return};if(!p.enabled){count++;advanceFailure();return};if(p.sending){log("منع الإرسال المزدوج");return};current=t;p.sending=true;status(p,ParticipantStatus.WAITING);h.removeCallbacks(timeout);h.postDelayed(timeout,wait);prompt(p,t)}
 fun destroy(){h.removeCallbacksAndMessages(null)}
}