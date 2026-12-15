package com.shadowx.mushaf
import android.webkit.WebView
enum class ParticipantStatus { WRITING, WAITING, STOPPED, ERROR }
data class Participant(val id:String,val name:String,val color:Int,val role:String,val profileName:String,val site:SiteAdapter.Site,var webView:WebView?=null,var status:ParticipantStatus=ParticipantStatus.WAITING,var sending:Boolean=false,var enabled:Boolean=true,var lastUsedAt:Long=0L,var lastMessage:String="",var loggedIn:Boolean=false)
object RoomParticipants{
 val roles=listOf("المقترح: قدم حلاً أولياً مع أسبابه.","المعترض: افحص نقاط الضعف والمخاطر والبدائل.","الحكم: قارن الآراء بحياد.","الملخص: لخص الاتفاق والاختلاف.","النتيجة: اكتب خلاصة عملية.")
 fun create()=SiteAdapter.sites.flatMap{s->(1..s.sessions).map{n->Participant("${s.id}-$n",if(s.sessions==1)s.name else "${s.name} $n",s.colors[(n-1)%s.colors.size],roles[(n-1)%5],"bnm_room_${s.id}_$n",s)}}
}
data class RoomMessage(val turn:Int,val participantId:String,val participantName:String,val color:Int,val text:String,val timestamp:Long,val status:String,val cycle:Int=1)
