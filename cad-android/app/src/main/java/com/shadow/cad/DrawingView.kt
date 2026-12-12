package com.shadow.cad

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.DashPathEffect
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.View
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.*
import java.util.Locale

data class CadLayer(var name:String,var color:Int,var visible:Boolean=true)
data class CadShape(var type:String,var x1:Float,var y1:Float,var x2:Float,var y2:Float,var layer:String="0")

class DrawingView(context:Context):View(context) {
 companion object {
  const val TOOL_SELECT="select"; const val TOOL_LINE="line"; const val TOOL_RECT="rect"; const val TOOL_CIRCLE="circle"
 }
 val layers= mutableListOf(CadLayer("0",Color.rgb(27,48,67)))
 var currentLayer="0"; private set
 var snapEnabled=true; private set
 private val shapes=mutableListOf<CadShape>()
 private var selected=-1; private var tool=TOOL_SELECT
 private var grid=true; private var dimensions=true
 private var zoom=1f; private var panX=0f; private var panY=0f
 private var drawing=false; private var moving=false; private var panning=false; private var changed=false
 private var sx=0f; private var sy=0f; private var lx=0f; private var ly=0f; private var px=0f; private var py=0f
 private var preview:CadShape?=null; private var multiX=0f; private var multiY=0f
 private var multiTouchActive=false; private var pinchInterrupted=false
 private var lineChainActive=false; private var choosingLineStart=false
 private var lineStartX=0f; private var lineStartY=0f; private var lineOriginX=0f; private var lineOriginY=0f
 private val lineChainSegments=mutableListOf<CadShape>()
 private var snapX=0f; private var snapY=0f; private var snapFound=false; private var snapKind=""
 private var exactW:Float?=null; private var exactH:Float?=null
 private val history= mutableListOf<String>(); private var hi=-1
 var onInfoChanged:((String)->Unit)?=null
 private val line=Paint(3).apply{style=Paint.Style.STROKE;strokeWidth=2f;color=Color.DKGRAY}
 private val chosen=Paint(3).apply{style=Paint.Style.STROKE;strokeWidth=3f;color=Color.rgb(0,137,123)}
 private val gridPaint=Paint(3).apply{style=Paint.Style.STROKE;strokeWidth=.7f;color=0xffe5ebef.toInt()}
 private val dash=Paint(3).apply{style=Paint.Style.STROKE;strokeWidth=2f;color=Color.rgb(0,137,123);pathEffect=DashPathEffect(floatArrayOf(7f,5f),0f)}
 private val text=Paint(3).apply{color=0xff006e65.toInt();textSize=12f}
 private val scale=ScaleGestureDetector(context,object:ScaleGestureDetector.SimpleOnScaleGestureListener(){
  override fun onScale(d:ScaleGestureDetector):Boolean {
   val old=zoom; val next=(zoom*d.scaleFactor).coerceIn(.2f,8f)
   val wx=(d.focusX-panX)/old; val wy=(d.focusY-panY)/old
   zoom=next;panX=d.focusX-wx*zoom;panY=d.focusY-wy*zoom;invalidate();return true
  }
 })
 init{setBackgroundColor(Color.WHITE);push()}
 fun setTool(t:String){if(tool==TOOL_LINE&&t!=TOOL_LINE)finishLine();tool=t;invalidate();notifyInfo()}
 fun finishLine(){lineChainActive=false;choosingLineStart=false;lineChainSegments.clear();preview=null;drawing=false;snapFound=false;invalidate();notifyInfo()}
 fun undoLineSegment():Boolean{
  if(tool!=TOOL_LINE||!lineChainActive||lineChainSegments.isEmpty())return false
  val last=lineChainSegments.removeAt(lineChainSegments.lastIndex)
  val index=shapes.indexOfFirst{it===last}
  if(index>=0)shapes.removeAt(index)
  val previous=lineChainSegments.lastOrNull()
  lineStartX=previous?.x2?:lineOriginX;lineStartY=previous?.y2?:lineOriginY
  selected=if(previous==null)-1 else shapes.indexOfFirst{it===previous}
  push();invalidate();notifyInfo();return true
 }
 fun closeLine():Boolean{
  if(tool!=TOOL_LINE||!lineChainActive||lineChainSegments.isEmpty())return false
  if(dist(lineStartX,lineStartY,lineOriginX,lineOriginY)>.01f)appendLineTo(lineOriginX,lineOriginY) else return false
  invalidate();notifyInfo();return true
 }
 private fun beginLineAt(x:Float,y:Float){
  require(x.isFinite()&&y.isFinite()){"إحداثيات نقطة البداية غير صالحة."}
  lineOriginX=x;lineOriginY=y;lineStartX=x;lineStartY=y;selected=-1
  lineChainSegments.clear();lineChainActive=true;choosingLineStart=false
  invalidate();notifyInfo()
 }
 private fun appendLineTo(x:Float,y:Float):Boolean{
  require(lineChainActive){"حدد نقطة البداية أولاً."}
  require(x.isFinite()&&y.isFinite()){"إحداثيات النهاية غير صالحة."}
  if(dist(lineStartX,lineStartY,x,y)<=.01f)return false
  val shape=CadShape(TOOL_LINE,lineStartX,lineStartY,x,y,currentLayer)
  shapes.add(shape);lineChainSegments.add(shape);selected=shapes.lastIndex
  lineStartX=x;lineStartY=y;push();invalidate();notifyInfo();return true
 }
 fun addLineCoordinates(x1:Float,y1:Float,x2:Float,y2:Float){
  require(listOf(x1,y1,x2,y2).all{it.isFinite()})
  require(dist(x1,y1,x2,y2)>.01f){"طول الخط يجب أن يكون أكبر من صفر."}
  finishLine();beginLineAt(x1,y1);appendLineTo(x2,y2)
 }
 fun addLineByLengthAngle(length:Float,angleDegrees:Float){
  require(length.isFinite()&&length>0f){"أدخل طولاً أكبر من صفر."}
  require(angleDegrees.isFinite()){"الزاوية غير صالحة."}
  if(!lineChainActive)beginLineAt(0f,0f)
  val a=Math.toRadians(angleDegrees.toDouble())
  appendLineTo(lineStartX+cos(a).toFloat()*length,lineStartY-sin(a).toFloat()*length)
 }
 fun submitLineInput(value:String):String{
  val input=value.trim().replace(" ","")
  require(input.isNotEmpty()){"أدخل إحداثيات أو طولاً وزاوية."}
  val relative=input.startsWith("@")
  val body=if(relative)input.substring(1) else input
  if(body.contains("<")){
   require(lineChainActive){"حدد نقطة البداية بإدخال مطلق مثل 0,0 أولاً."}
   val parts=body.split('<')
   require(parts.size==2){"صيغة الطول والزاوية: @100<45."}
   val length=parts[0].toFloatOrNull()?:throw IllegalArgumentException("الطول غير صالح.")
   val angle=parts[1].toFloatOrNull()?:throw IllegalArgumentException("الزاوية غير صالحة.")
   require(length.isFinite()&&length>0f){"الطول يجب أن يكون أكبر من صفر."}
   require(angle.isFinite()){"الزاوية يجب أن تكون رقمًا صالحًا."}
   val radians=Math.toRadians(angle.toDouble())
   val ok=appendLineTo(lineStartX+cos(radians).toFloat()*length,lineStartY-sin(radians).toFloat()*length)
   require(ok){"المقطع أقصر من الحد الأدنى للرسم."}
   return "تم رسم مقطع بطول "+length+" وزاوية "+angle+"°."
  }
  require(body.contains(',')){"الصيغة: X,Y مطلق أو @dx,dy نسبي أو @الطول<الزاوية قطبي."}
  val parts=body.split(',')
  require(parts.size==2){"أدخل قيمتين فقط مفصولتين بفاصلة: X,Y."}
  val x=parts[0].toFloatOrNull()?:throw IllegalArgumentException("قيمة X غير صالحة.")
  val y=parts[1].toFloatOrNull()?:throw IllegalArgumentException("قيمة Y غير صالحة.")
  require(x.isFinite()&&y.isFinite()){"الإحداثيات يجب أن تكون أرقامًا محدودة."}
  if(relative){
   require(lineChainActive){"الإحداثي النسبي يحتاج نقطة بداية. أدخل 0,0 أو أي نقطة مطلقة أولاً."}
   val ok=appendLineTo(lineStartX+x,lineStartY-y)
   require(ok){"المقطع صفري الطول؛ أدخل إزاحة مختلفة عن (0,0)."}
   return "تم رسم مقطع نسبي @"+x+","+y+"."
  }
  if(!lineChainActive){beginLineAt(x,-y);return "تم تحديد نقطة البداية المطلقة ("+x+","+y+"). أدخل إحداثيات النهاية."}
  val ok=appendLineTo(x,-y)
  require(ok){"نقطة النهاية مطابقة للبداية؛ أدخل نقطة مختلفة."}
  return "تم رسم المقطع إلى ("+x+","+y+")."
 }
 fun toggleGrid():Boolean{grid=!grid;invalidate();return grid}
 fun toggleDimensions():Boolean{dimensions=!dimensions;invalidate();return dimensions}
 fun previewSnapPoint(x:Float,y:Float):Pair<Float,Float> = snap(x,y)
 fun activeSnapLabel():String = if(snapFound)snapKind else ""
 fun toggleSnap():Boolean{snapEnabled=!snapEnabled;invalidate();return snapEnabled}
 fun zoomIn()=zoomAt(1.25f); fun zoomOut()=zoomAt(.8f)
 private fun zoomAt(f:Float){val old=zoom;val n=(zoom*f).coerceIn(.2f,8f);val x=(width/2f-panX)/old;val y=(height/2f-panY)/old;zoom=n;panX=width/2f-x*n;panY=height/2f-y*n;invalidate()}
 fun resetView(){zoom=1f;panX=0f;panY=0f;invalidate()}
 fun setExactDimensions(w:Float,h:Float=w){require(w>0&&h>0);exactW=w;exactH=h;if(tool==TOOL_SELECT)tool=TOOL_LINE}
 fun setCurrentLayer(n:String){require(layers.any{it.name==n&&it.visible});currentLayer=n;notifyInfo()}
 fun addLayer(n:String,c:Int){require(n.isNotBlank()&&layers.none{it.name.equals(n,true)});layers.add(CadLayer(n.trim(),c));currentLayer=n.trim();push();invalidate()}
 fun renameLayer(old:String,n:String){require(n.isNotBlank()&&layers.none{it.name.equals(n,true)&&it.name!=old});layers.first{it.name==old}.name=n;shapes.filter{it.layer==old}.forEach{it.layer=n};if(currentLayer==old)currentLayer=n;push();invalidate()}
 fun setLayerColor(n:String,c:Int){layers.first{it.name==n}.color=c;push();invalidate()}
 fun toggleLayerVisibility(n:String):Boolean{val l=layers.first{it.name==n};l.visible=!l.visible;if(!l.visible&&currentLayer==n)currentLayer=layers.firstOrNull{it.visible}?.name?: "0";invalidate();return l.visible}
 fun deleteSelected(){if(selected !in shapes.indices)return;shapes.removeAt(selected);selected=-1;push();invalidate();notifyInfo()}
 fun undo(){if(hi>0){hi--;load(history[hi],false)}}
 fun redo(){if(hi<history.lastIndex){hi++;load(history[hi],false)}}
 fun canUndo()=hi>0;fun canRedo()=hi in 0 until history.lastIndex
 private fun push(){val s=exportJson();while(history.size>hi+1)history.removeAt(history.lastIndex);if(history.lastOrNull()!=s){history.add(s);hi=history.lastIndex}}
 override fun onDraw(c:Canvas){
  super.onDraw(c);c.drawColor(Color.WHITE);c.save();c.translate(panX,panY);c.scale(zoom,zoom)
  if(grid){val l=-panX/zoom;val t=-panY/zoom;val r=(width-panX)/zoom;val b=(height-panY)/zoom;var x=floor(l/25)*25;while(x<r){c.drawLine(x,t,x,b,gridPaint);x+=25};var y=floor(t/25)*25;while(y<b){c.drawLine(l,y,r,y,gridPaint);y+=25}}
  shapes.forEachIndexed{i,s->val layer=layers.firstOrNull{it.name==s.layer};if(layer?.visible==true){line.color=layer.color;drawShape(c,s,if(i==selected)chosen else line)}}
  preview?.let{drawShape(c,it,dash)}
  if(snapFound){val r=7f/zoom;val marker=Paint(3).apply{color=Color.rgb(255,128,0);style=Paint.Style.STROKE;strokeWidth=2f/zoom};c.drawCircle(snapX,snapY,r,marker);c.drawLine(snapX-r*1.6f,snapY,snapX+r*1.6f,snapY,marker);c.drawLine(snapX,snapY-r*1.6f,snapX,snapY+r*1.6f,marker);text.textSize=12f/zoom;text.color=Color.rgb(220,105,0);c.drawText(snapKind,snapX+10f/zoom,snapY-10f/zoom,text);text.color=0xff006e65.toInt()}
  if(selected in shapes.indices&&dimensions)drawMeasure(c,shapes[selected])
  c.restore()
 }
 private fun drawShape(c:Canvas,s:CadShape,p:Paint){when(s.type){TOOL_LINE->c.drawLine(s.x1,s.y1,s.x2,s.y2,p);TOOL_RECT->c.drawRect(min(s.x1,s.x2),min(s.y1,s.y2),max(s.x1,s.x2),max(s.y1,s.y2),p);TOOL_CIRCLE->c.drawCircle(s.x1,s.y1,dist(s.x1,s.y1,s.x2,s.y2),p)}}
 private fun drawMeasure(c:Canvas,s:CadShape){val label=when(s.type){TOOL_LINE->"%.2f mm".format(Locale.US,dist(s.x1,s.y1,s.x2,s.y2));TOOL_RECT->"%.2f × %.2f mm".format(Locale.US,abs(s.x2-s.x1),abs(s.y2-s.y1));else->"D %.2f mm".format(Locale.US,dist(s.x1,s.y1,s.x2,s.y2)*2)};text.textSize=12f/zoom;c.drawText(label,s.x1,s.y1-8/zoom,text)}
 private fun snap(x:Float,y:Float):Pair<Float,Float>{
  snapFound=false;snapKind="";if(!snapEnabled)return x to y
  var bx=x;var by=y;var best=16f/zoom
  shapes.forEach{s->
   if(layers.firstOrNull{it.name==s.layer}?.visible!=true)return@forEach
   val pts=when(s.type){
    TOOL_LINE->listOf(Triple(s.x1,s.y1,"نهاية"),Triple(s.x2,s.y2,"نهاية"),Triple((s.x1+s.x2)/2f,(s.y1+s.y2)/2f,"منتصف"))
    TOOL_CIRCLE->listOf(Triple(s.x1,s.y1,"مركز"))
    else->emptyList()
   }
   pts.forEach{val d=dist(x,y,it.first,it.second);if(d<best){best=d;bx=it.first;by=it.second;snapKind=it.third}}
  }
  snapFound=snapKind.isNotEmpty();snapX=bx;snapY=by;return bx to by
 }
 private fun pointerCentroid(e:MotionEvent,skipIndex:Int=-1):Pair<Float,Float>{
  var x=0f;var y=0f;var count=0
  for(i in 0 until e.pointerCount){if(i==skipIndex)continue;x+=e.getX(i);y+=e.getY(i);count++}
  return if(count==0)0f to 0f else x/count to y/count
 }
 override fun onTouchEvent(e:MotionEvent):Boolean{
  scale.onTouchEvent(e)
  when(e.actionMasked){
   MotionEvent.ACTION_POINTER_DOWN->{
    val center=pointerCentroid(e);multiX=center.first;multiY=center.second;multiTouchActive=true
    drawing=false;preview=null;choosingLineStart=false;moving=false;panning=false;changed=false;snapFound=false
    pinchInterrupted=true;invalidate();notifyInfo();return true
   }
   MotionEvent.ACTION_MOVE->{
    if(e.pointerCount>1){
     val center=pointerCentroid(e)
     if(multiTouchActive){panX+=center.first-multiX;panY+=center.second-multiY}
     multiX=center.first;multiY=center.second;multiTouchActive=true
     invalidate();return true
    }
   }
   MotionEvent.ACTION_POINTER_UP->{
    val remaining=e.pointerCount-1
    if(remaining>1){val center=pointerCentroid(e,e.actionIndex);multiX=center.first;multiY=center.second;multiTouchActive=true}
    else multiTouchActive=false
    pinchInterrupted=true;drawing=false;preview=null;choosingLineStart=false;moving=false;panning=false;changed=false;snapFound=false
    invalidate();notifyInfo();return true
   }
  }
  if(pinchInterrupted&&e.actionMasked!=MotionEvent.ACTION_DOWN)return true
  if(e.pointerCount>1)return true
  when(e.actionMasked){
   MotionEvent.ACTION_DOWN->{
    pinchInterrupted=false;multiTouchActive=false;multiX=0f;multiY=0f;px=e.x;py=e.y
    val rawX=(e.x-panX)/zoom;val rawY=(e.y-panY)/zoom
    val q=if(tool==TOOL_SELECT)rawX to rawY else snap(rawX,rawY)
    sx=q.first;sy=q.second;lx=sx;ly=sy
    if(tool==TOOL_SELECT){selected=hit(sx,sy);moving=selected>=0;panning=selected<0;changed=false}
    else if(tool==TOOL_LINE){
     choosingLineStart=!lineChainActive
     preview=if(choosingLineStart)CadShape(TOOL_LINE,q.first,q.second,q.first,q.second,currentLayer)
       else CadShape(TOOL_LINE,lineStartX,lineStartY,q.first,q.second,currentLayer)
     drawing=true
    }else{preview=CadShape(tool,sx,sy,sx,sy,currentLayer);drawing=true}
    invalidate();notifyInfo();return true
   }
   MotionEvent.ACTION_MOVE->{
    val rawX=(e.x-panX)/zoom;val rawY=(e.y-panY)/zoom
    if(drawing){
     val q=snap(rawX,rawY)
     preview?.let{if(tool==TOOL_LINE&&choosingLineStart){it.x1=q.first;it.y1=q.second;it.x2=q.first;it.y2=q.second}else{it.x2=q.first;it.y2=q.second}}
    }else if(moving&&selected in shapes.indices){
     val dx=rawX-lx;val dy=rawY-ly;val shape=shapes[selected]
     shape.x1+=dx;shape.y1+=dy;shape.x2+=dx;shape.y2+=dy;changed=true
    }else if(panning){panX+=e.x-px;panY+=e.y-py}
    lx=rawX;ly=rawY;px=e.x;py=e.y;invalidate();notifyInfo();return true
   }
   MotionEvent.ACTION_UP->{
    if(drawing&&tool==TOOL_LINE){
     val rawX=(e.x-panX)/zoom;val rawY=(e.y-panY)/zoom
     val end=snap(rawX,rawY)
     if(choosingLineStart){beginLineAt(end.first,end.second)}
     else{
      var endX=end.first;var endY=end.second
      val exact=exactW
      if(exact!=null){
       val d=dist(lineStartX,lineStartY,endX,endY)
       if(d>.0001f){endX=lineStartX+(endX-lineStartX)/d*exact;endY=lineStartY+(endY-lineStartY)/d*exact}
       exactW=null;exactH=null
      }
      appendLineTo(endX,endY)
     }
    }else if(drawing){
     preview?.let{shape->
      val w=exactW;val h=exactH
      if(w!=null){
       when(shape.type){
        TOOL_RECT->{shape.x2=shape.x1+w;shape.y2=shape.y1+(h?:w)}
        TOOL_CIRCLE->{shape.x2=shape.x1+w/2f;shape.y2=shape.y1}
       }
       exactW=null;exactH=null
      }
      val valid=when(shape.type){TOOL_RECT->abs(shape.x2-shape.x1)>.01f&&abs(shape.y2-shape.y1)>.01f;TOOL_CIRCLE->dist(shape.x1,shape.y1,shape.x2,shape.y2)>.01f;else->false}
      if(valid){shapes.add(shape);selected=shapes.lastIndex;push()}
     }
    }else if(changed)push()
    preview=null;drawing=false;choosingLineStart=false;moving=false;panning=false;changed=false;snapFound=false
    invalidate();notifyInfo();return true
   }
   MotionEvent.ACTION_CANCEL->{
    preview=null;drawing=false;choosingLineStart=false;moving=false;panning=false;changed=false;snapFound=false
    invalidate();notifyInfo();return true
   }
  }
  return true
 }
 private fun dist(x:Float,y:Float,a:Float,b:Float)=hypot((x-a).toDouble(),(y-b).toDouble()).toFloat()
 private fun hit(x:Float,y:Float):Int{for(i in shapes.indices.reversed()){val s=shapes[i];if(layers.firstOrNull{it.name==s.layer}?.visible!=true)continue;val d=14f/zoom;val ok=when(s.type){TOOL_LINE->segment(x,y,s.x1,s.y1,s.x2,s.y2)<d;TOOL_RECT->x in (min(s.x1,s.x2)-d)..(max(s.x1,s.x2)+d)&&y in (min(s.y1,s.y2)-d)..(max(s.y1,s.y2)+d);else->abs(dist(x,y,s.x1,s.y1)-dist(s.x1,s.y1,s.x2,s.y2))<d};if(ok)return i};return -1}
 private fun segment(x:Float,y:Float,a:Float,b:Float,c:Float,d:Float):Float{val dx=c-a;val dy=d-b;val t=if(dx*dx+dy*dy==0f)0f else (((x-a)*dx+(y-b)*dy)/(dx*dx+dy*dy)).coerceIn(0f,1f);return dist(x,y,a+t*dx,b+t*dy)}
 fun exportJson():String{val root=JSONObject().put("format","shadow-cad").put("version",2).put("currentLayer",currentLayer);val la=JSONArray();layers.forEach{la.put(JSONObject().put("name",it.name).put("color",it.color).put("visible",it.visible))};val a=JSONArray();shapes.forEach{s->a.put(JSONObject().put("type",s.type).put("x1",s.x1).put("y1",s.y1).put("x2",s.x2).put("y2",s.y2).put("layer",s.layer))};return root.put("layers",la).put("shapes",a).toString(2)}
 fun importJson(json:String){load(json,true)}
 private fun load(json:String,reset:Boolean){lineChainActive=false;choosingLineStart=false;lineChainSegments.clear();preview=null;drawing=false;val o=JSONObject(json);require(o.optString("format")=="shadow-cad");val ls=mutableListOf<CadLayer>();val la=o.optJSONArray("layers");if(la!=null)for(i in 0 until la.length()){val l=la.getJSONObject(i);ls.add(CadLayer(l.getString("name"),l.optInt("color",Color.DKGRAY),l.optBoolean("visible",true)))};if(ls.isEmpty())ls.add(CadLayer("0",Color.DKGRAY));val ss=mutableListOf<CadShape>();val a=o.optJSONArray("shapes")?:JSONArray();for(i in 0 until a.length()){val s=a.getJSONObject(i);val layer=s.optString("layer","0");if(ls.none{it.name==layer})ls.add(CadLayer(layer,Color.DKGRAY));ss.add(CadShape(s.getString("type"),s.getDouble("x1").toFloat(),s.getDouble("y1").toFloat(),s.getDouble("x2").toFloat(),s.getDouble("y2").toFloat(),layer))};layers.clear();layers.addAll(ls);shapes.clear();shapes.addAll(ss);currentLayer=o.optString("currentLayer","0").takeIf{n->layers.any{it.name==n&&it.visible}}?:layers.first().name;selected=-1;if(reset){history.clear();hi=-1;push()};invalidate();notifyInfo()}
 fun exportDxf(): String {
  val out = StringBuilder()
  out.append("0\nSECTION\n2\nHEADER\n9\n\$INSUNITS\n70\n4\n0\nENDSEC\n")
  out.append("0\nSECTION\n2\nTABLES\n0\nTABLE\n2\nLAYER\n70\n").append(layers.size).append("\n")
  layers.forEach { layer ->
   out.append("0\nLAYER\n2\n").append(dxfLayerName(layer.name))
    .append("\n70\n").append(if (layer.visible) 0 else 1)
    .append("\n62\n").append(colorIndex(layer.color)).append("\n6\nCONTINUOUS\n")
  }
  out.append("0\nENDTAB\n0\nENDSEC\n0\nSECTION\n2\nENTITIES\n")
  shapes.forEach { shape ->
   if (layers.firstOrNull { it.name == shape.layer }?.visible == false) return@forEach
   val layerName = dxfLayerName(shape.layer)
   when (shape.type) {
    TOOL_LINE -> appendDxfLine(out, layerName, shape.x1, shape.y1, shape.x2, shape.y2)
    TOOL_CIRCLE -> out.append("0\nCIRCLE\n8\n").append(layerName)
     .append("\n10\n").append(dxfNum(shape.x1)).append("\n20\n").append(dxfNum(-shape.y1))
     .append("\n30\n0\n40\n").append(dxfNum(dist(shape.x1,shape.y1,shape.x2,shape.y2))).append("\n")
    TOOL_RECT -> {
     val left=min(shape.x1,shape.x2); val right=max(shape.x1,shape.x2)
     val top=min(shape.y1,shape.y2); val bottom=max(shape.y1,shape.y2)
     appendDxfLine(out,layerName,left,top,right,top)
     appendDxfLine(out,layerName,right,top,right,bottom)
     appendDxfLine(out,layerName,right,bottom,left,bottom)
     appendDxfLine(out,layerName,left,bottom,left,top)
    }
   }
  }
  return out.append("0\nENDSEC\n0\nEOF\n").toString()
 }
 private fun dxfNum(value:Float)=String.format(Locale.US,"%.4f",value)
 private fun dxfLayerName(value:String)=value.replace(Regex("[^A-Za-z0-9_-]"),"_").ifBlank { "Layer" }
 private fun appendDxfLine(out:StringBuilder,layer:String,x:Float,y:Float,a:Float,b:Float) {
  out.append("0\nLINE\n8\n").append(layer).append("\n10\n").append(dxfNum(x))
   .append("\n20\n").append(dxfNum(-y)).append("\n30\n0\n11\n").append(dxfNum(a))
   .append("\n21\n").append(dxfNum(-b)).append("\n31\n0\n")
 }
 private fun colorIndex(c:Int)=when{Color.red(c)>200&&Color.green(c)<100->1;Color.green(c)>150->3;Color.blue(c)>150->5;else->7}
 fun getSelectionInfo():String{if(selected !in shapes.indices)return "الطبقة: $currentLayer • وحدات الرسم mm";val s=shapes[selected];return "${s.type} • ${s.layer} • "+String.format(Locale.US,"%.2f mm",dist(s.x1,s.y1,s.x2,s.y2))}
 private fun notifyInfo(){onInfoChanged?.invoke(if(tool==TOOL_LINE)if(lineChainActive)"حدد النقطة التالية • ${currentLayer}" else "حدد نقطة البداية • ${currentLayer}" else getSelectionInfo())}
}
