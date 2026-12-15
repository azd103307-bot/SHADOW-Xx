package com.shadowx.mushaf
import android.content.Context
import android.os.Bundle
import android.os.Parcel
import android.util.Base64
import org.json.JSONObject
import java.io.File
class SessionStore(c:Context){
 private val dir=File(c.filesDir,"ai-room-sessions").apply{mkdirs()}
 fun save(p:Participant,b:Bundle,url:String?){runCatching{val q=Parcel.obtain();q.writeBundle(b);val bytes=q.marshall();q.recycle();p.loggedIn=url?.contains(p.site.host,true)==true&&!url.contains("login",true)&&!url.contains("signin",true);File(dir,"${p.id}.json").writeText(JSONObject().put("state",Base64.encodeToString(bytes,Base64.NO_WRAP)).put("lastMessage",p.lastMessage).put("loggedIn",p.loggedIn).put("url",url?:p.site.url).toString())}}
 fun restore(p:Participant):Bundle?=runCatching{val f=File(dir,"${p.id}.json");if(!f.exists())return null;val j=JSONObject(f.readText());p.lastMessage=j.optString("lastMessage");p.loggedIn=j.optBoolean("loggedIn");val a=Base64.decode(j.optString("state"),Base64.DEFAULT);val q=Parcel.obtain();q.unmarshall(a,0,a.size);q.setDataPosition(0);val b=q.readBundle(javaClass.classLoader);q.recycle();b}.getOrNull()
 fun url(p:Participant)=runCatching{val f=File(dir,"${p.id}.json");if(f.exists())JSONObject(f.readText()).optString("url")else null}.getOrNull()
}