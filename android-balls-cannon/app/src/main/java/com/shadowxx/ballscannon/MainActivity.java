package com.shadowxx.ballscannon;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.view.WindowManager;
import android.view.MotionEvent;
import android.graphics.*;
import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioManager;
import android.media.ToneGenerator;
import android.os.Vibrator;
import android.os.Build;
import android.os.VibrationEffect;
import java.util.*;

public class MainActivity extends Activity {
  @Override public void onCreate(Bundle b){super.onCreate(b);getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);getWindow().setStatusBarColor(Color.rgb(13,12,39));setContentView(new GameView(this));}
  static class Ball {int color;float x,y,r;boolean alive=true;Ball(int c,float x,float y,float r){color=c;this.x=x;this.y=y;this.r=r;}}
  static class Particle {float x,y,vx,vy,life;int color;Particle(float x,float y,float vx,float vy,int c){this.x=x;this.y=y;this.vx=vx;this.vy=vy;color=c;life=1;}}
  static class GameView extends View {
    final int[] palette={Color.rgb(32,225,255),Color.rgb(255,65,190),Color.rgb(174,255,61),Color.rgb(255,177,48),Color.rgb(160,102,255),Color.rgb(255,80,95)};
    final ArrayList<Ball> balls=new ArrayList<>();final ArrayList<Particle> particles=new ArrayList<>();final Random rng=new Random();
    final Paint p=new Paint(3);final SharedPreferences prefs;final ToneGenerator tone;
    float w,h,cx,cy,ballR,aim=-1.5708f,shake=0;int score=0,level=1,best,current,next,shots=0,streak=0,clearedTotal=0;
    boolean dragging=false,paused=false,over=false,sound=true,fireReady=false,bombReady=false;
    long last=0,lastDrop=System.currentTimeMillis();final float[][] stars=new float[72][3];
    GameView(Context c){super(c);setLayerType(View.LAYER_TYPE_SOFTWARE,null);prefs=c.getSharedPreferences("balls_cannon",0);best=prefs.getInt("best",0);tone=new ToneGenerator(AudioManager.STREAM_MUSIC,55);for(int i=0;i<stars.length;i++){stars[i][0]=rng.nextFloat();stars[i][1]=rng.nextFloat();stars[i][2]=1+rng.nextFloat()*2;}reset();}
    void reset(){balls.clear();particles.clear();score=0;level=1;shots=0;streak=0;clearedTotal=0;fireReady=false;bombReady=false;over=false;paused=false;for(int row=0;row<5;row++)for(int col=0;col<9;col++){if(row>2&&rng.nextFloat()<.16)continue;float x=col*ballR*2+(row%2)*ballR+ballR;float y=row*ballR*1.72f+ballR;balls.add(new Ball(rng.nextInt(palette.length),x,y,ballR));}current=randomColor();next=randomColor();invalidate();}
    int randomColor(){return rng.nextInt(palette.length);}
    @Override protected void onSizeChanged(int a,int b,int olda,int oldb){w=a;h=b;cx=w/2f;cy=h*.83f;ballR=Math.max(15,Math.min(w/19f,h/38f));for(Ball z:balls){z.r=ballR;z.x=Math.max(ballR,Math.min(w-ballR,z.x));}}
    void vibrate(long ms){try{Vibrator v=(Vibrator)getContext().getSystemService(VIBRATOR_SERVICE);if(v!=null){if(Build.VERSION.SDK_INT>=26)v.vibrate(VibrationEffect.createOneShot(ms,65));else v.vibrate(ms);}}catch(Exception ignored){}}
    void beep(int t){if(sound)try{tone.startTone(t,75);}catch(Exception ignored){}}
    @Override protected void onDraw(Canvas c){super.onDraw(c);if(w==0)return;c.save();if(shake>0)c.translate((rng.nextFloat()-.5f)*shake,(rng.nextFloat()-.5f)*shake);drawBackground(c);drawHud(c);drawBalls(c);drawAim(c);drawCannon(c);drawParticles(c);if(paused)drawOverlay(c,"متوقف مؤقتاً","المس للمتابعة");if(over)drawOverlay(c,"انتهت اللعبة","نتيجتك: "+score+"   أفضل نتيجة: "+best);c.restore();if(!paused&&!over)tick();}
    void drawBackground(Canvas c){p.setShader(new LinearGradient(0,0,w,h,new int[]{0xff0b102d,0xff17113f,0xff29144a},null,Shader.TileMode.CLAMP));c.drawRect(0,0,w,h,p);p.setShader(null);for(float[] s:stars){p.setColor(Color.argb((int)(90+80*Math.abs(Math.sin(System.currentTimeMillis()/700.0+s[0]*20))),210,220,255));c.drawCircle(s[0]*w,s[1]*h,s[2],p);}p.setColor(0x223c7dff);c.drawCircle(w*.15f,h*.45f,w*.22f,p);p.setColor(0x223c1c91);c.drawCircle(w*.9f,h*.62f,w*.24f,p);}
    void text(Canvas c,String t,float x,float y,float size,int color,Paint.Align align){p.setShader(null);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(size);p.setColor(color);p.setTextAlign(align);c.drawText(t,x,y,p);}
    void drawHud(Canvas c){p.setColor(0x66333a70);c.drawRoundRect(14,14,w-14,86,25,25,p);text(c,"النقاط",w-48,40,12,0xffaab7e8,Paint.Align.RIGHT);text(c,""+score,w-48,69,23,Color.WHITE,Paint.Align.RIGHT);text(c,"المستوى "+level,w/2,58,17,Color.WHITE,Paint.Align.CENTER);text(c,"الأفضل "+best,48,40,12,0xffaab7e8,Paint.Align.LEFT);text(c,""+best,48,69,22,Color.WHITE,Paint.Align.LEFT);p.setColor(0x66333a70);c.drawCircle(w*.5f,120,ballR*1.25f,p);drawOrb(c,w*.5f,120,ballR*.8f,next);text(c,"التالية",w*.5f,160,12,0xffc4c9ef,Paint.Align.CENTER);roundButton(c,w-45,120,sound?"♫":"×");roundButton(c,w-45,174,"Ⅱ");roundButton(c,45,120,"↻");}
    void roundButton(Canvas c,float x,float y,String s){p.setColor(0x663f4a85);c.drawCircle(x,y,22,p);text(c,s,x,y+7,19,Color.WHITE,Paint.Align.CENTER);}
    void drawOrb(Canvas c,float x,float y,float r,int color){p.setColor(color);p.setShadowLayer(13,0,0,color);c.drawCircle(x,y,r,p);p.clearShadowLayer();p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(2);p.setColor(0x99ffffff);c.drawCircle(x-r*.25f,y-r*.28f,r*.68f,p);p.setStyle(Paint.Style.FILL);p.setColor(0x88ffffff);c.drawCircle(x-r*.28f,y-r*.3f,r*.18f,p);}
    void drawBalls(Canvas c){for(Ball b:balls)if(b.alive)drawOrb(c,b.x,b.y,b.r,palette[b.color]);}
    void drawAim(Canvas c){if(over||paused)return;float dx=(float)Math.cos(aim),dy=(float)Math.sin(aim),x=cx,y=cy-ballR*1.6f;p.setColor(0xbbe7edff);p.setStrokeWidth(3);p.setPathEffect(new DashPathEffect(new float[]{7,9},0));for(int i=0;i<42;i++){x+=dx*ballR*.42f;y+=dy*ballR*.42f;if(x<ballR||x>w-ballR){dx=-dx;x=Math.max(ballR,Math.min(w-ballR,x));}if(y<100)break;if(i%3==0)c.drawCircle(x,y,2.5f,p);}p.setPathEffect(null);}
    void drawCannon(Canvas c){c.save();c.rotate((float)Math.toDegrees(aim)+90,cx,cy);p.setColor(0xffa6b2e9);c.drawRoundRect(cx-13,cy-58,cx+13,cy+20,12,12,p);p.setColor(0xff3b467d);c.drawRoundRect(cx-20,cy-30,cx+20,cy+24,12,12,p);c.restore();p.setColor(0xffe6eaff);c.drawCircle(cx,cy+8,ballR*1.22f,p);drawOrb(c,cx,cy+8,ballR*.9f,palette[current]);if(fireReady||bombReady)text(c,fireReady?"كرة نارية جاهزة":"قنبلة نجمية جاهزة",cx,cy+ballR*3,15,0xffffd56b,Paint.Align.CENTER);}
    void drawParticles(Canvas c){Iterator<Particle> it=particles.iterator();while(it.hasNext()){Particle q=it.next();p.setColor(q.color);p.setAlpha((int)(255*q.life));c.drawCircle(q.x,q.y,ballR*.18f*q.life,p);q.x+=q.vx;q.y+=q.vy;q.vy+=.13f;q.life-=.045f;if(q.life<=0)it.remove();}}
    void tick(){long now=System.currentTimeMillis();if(last==0)last=now;if(now-last>16){if(shake>0)shake*=.84f;if(now-lastDrop>Math.max(6500,19000-level*900)){descend();lastDrop=now;}last=now;}postInvalidateDelayed(16);}
    void descend(){for(Ball b:balls){b.y+=ballR*.65f;if(b.y>cy-ballR*3){finish();return;}}}
    void finish(){over=true;if(score>best){best=score;prefs.edit().putInt("best",best).apply();}vibrate(100);}
    void drawOverlay(Canvas c,String title,String sub){p.setColor(0xdd090b25);c.drawRect(0,0,w,h,p);text(c,title,cx,h*.43f,31,Color.WHITE,Paint.Align.CENTER);text(c,sub,cx,h*.49f,18,0xffd4d9ff,Paint.Align.CENTER);p.setColor(0xff6956db);c.drawRoundRect(cx-100,h*.55f,cx+100,h*.55f+58,25,25,p);text(c,over?"إعادة اللعب":"متابعة",cx,h*.55f+37,19,Color.WHITE,Paint.Align.CENTER);}
    @Override public boolean onTouchEvent(MotionEvent e){float x=e.getX(),y=e.getY();if(e.getAction()==MotionEvent.ACTION_DOWN){if(over){if(y>h*.52f&&y<h*.68f)reset();return true;}if(paused){paused=false;invalidate();return true;}if(y<205){if(x>w-80&&y<155){sound=!sound;return true;}if(x>w-80&&y<210){paused=true;invalidate();return true;}if(x<85&&y<155){reset();return true;}}dragging=true;setAim(x,y);return true;}if(e.getAction()==MotionEvent.ACTION_MOVE&&dragging){setAim(x,y);return true;}if(e.getAction()==MotionEvent.ACTION_UP&&dragging){setAim(x,y);dragging=false;shoot();return true;}return true;}
    void setAim(float x,float y){aim=(float)Math.atan2(y-(cy-ballR*1.4f),x-cx);aim=Math.max(-Math.PI+.18f,Math.min(-.18f,aim));invalidate();}
    void shoot(){float dx=(float)Math.cos(aim),dy=(float)Math.sin(aim);if(dy>-.08f)return;float x=cx,y=cy-ballR*1.6f;for(int i=0;i<220;i++){x+=dx*4;y+=dy*4;if(x<ballR||x>w-ballR){dx=-dx;x=Math.max(ballR,Math.min(w-ballR,x));}Ball hit=null;for(Ball b:balls)if(b.alive&&Math.hypot(x-b.x,y-b.y)<ballR*1.8f){hit=b;break;}if(hit!=null||y<105){place(x,y);break;}}beep(ToneGenerator.TONE_PROP_BEEP);vibrate(18);current=next;next=randomColor();shots++;if(shots%7==0)level++;invalidate();}
    void place(float x,float y){Ball b=new Ball(current,x,y,ballR);balls.add(b);if(fireReady){fireReady=false;for(Ball z:balls)if(Math.abs(z.x-x)<ballR*1.1f)z.alive=false;explode(x,y,balls.size());removeDead();return;}if(bombReady){bombReady=false;for(Ball z:balls)if(Math.hypot(z.x-x,z.y-y)<ballR*3.1f)z.alive=false;explode(x,y,12);removeDead();return;}ArrayList<Ball> group=cluster(b);if(group.size()>=3){for(Ball z:group){z.alive=false;score+=10;clearedTotal++;}explode(x,y,group.size());shake=12;vibrate(32);beep(ToneGenerator.TONE_PROP_ACK);streak++;if(streak>=7){fireReady=true;streak=0;}if(clearedTotal>=10){bombReady=true;clearedTotal-=10;}removeDead();dropFloating();}else streak=0;if(balls.size()>125)descend();}
    ArrayList<Ball> cluster(Ball start){ArrayList<Ball> found=new ArrayList<>();ArrayDeque<Ball> q=new ArrayDeque<>();HashSet<Ball> seen=new HashSet<>();q.add(start);seen.add(start);while(!q.isEmpty()){Ball a=q.remove();found.add(a);for(Ball z:balls)if(z.alive&&z.color==start.color&&!seen.contains(z)&&Math.hypot(a.x-z.x,a.y-z.y)<ballR*2.35f){seen.add(z);q.add(z);}}return found;}
    void removeDead(){balls.removeIf(z->!z.alive);}
    void dropFloating(){HashSet<Ball> connected=new HashSet<>();ArrayDeque<Ball> q=new ArrayDeque<>();for(Ball b:balls)if(b.y<ballR*2.5f){connected.add(b);q.add(b);}while(!q.isEmpty()){Ball a=q.remove();for(Ball z:balls)if(!connected.contains(z)&&Math.hypot(a.x-z.x,a.y-z.y)<ballR*2.35f){connected.add(z);q.add(z);}}int drop=0;for(Ball b:balls)if(!connected.contains(b)){drop++;score+=20;spawn(b.x,b.y,palette[b.color]);}balls.removeIf(b->!connected.contains(b));if(drop>0){clearedTotal+=drop;if(clearedTotal>=10){bombReady=true;clearedTotal-=10;}shake=Math.max(shake,drop>5?15:7);}}
    void explode(float x,float y,int n){for(int i=0;i<Math.min(60,n*7);i++){double a=rng.nextDouble()*Math.PI*2;float speed=1+rng.nextFloat()*7;particles.add(new Particle(x,y,(float)Math.cos(a)*speed,(float)Math.sin(a)*speed,palette[rng.nextInt(palette.length)]));}}
    void spawn(float x,float y,int col){for(int i=0;i<5;i++){double a=rng.nextDouble()*6.28;particles.add(new Particle(x,y,(float)Math.cos(a)*3,(float)Math.sin(a)*3,col));}}
  }
}
