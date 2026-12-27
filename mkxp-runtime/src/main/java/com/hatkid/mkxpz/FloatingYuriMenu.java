package com.hatkid.mkxpz;

import android.app.Activity;
import android.content.SharedPreferences;
import android.os.Build;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.WindowInsets;
import android.widget.ImageButton;
import android.widget.RelativeLayout;
import com.hatkid.mkxpz.touch.TouchOverlay;
import com.hatkid.mkxpz.ui.Ui;
import java.util.ArrayList;

/** Drag the small Yuri button without stealing game input or opening its menu accidentally. */
final class FloatingYuriMenu{
 private final Activity activity;
 private final RelativeLayout parent;
 private final ImageButton button;
 private final View fps;
 private final TouchOverlay touch;
 private final SharedPreferences prefs;
 private final String key;
 private final int size,gap,slop;
 private float wantedX,wantedY,startRawX,startRawY;
 private int startX,startY,pointer=-1;
 private boolean dragged,closed;
 private final View.OnLayoutChangeListener layout=(v,l,t,r,b,ol,ot,or,ob)->reposition();
 FloatingYuriMenu(Activity a,RelativeLayout parent,ImageButton button,View fps,TouchOverlay touch,String gameId){
  activity=a;this.parent=parent;this.button=button;this.fps=fps;this.touch=touch;
  prefs=a.getSharedPreferences("yuri-floating-menu",0);key=gameId;
  wantedX=prefs.getFloat(key+"-x",1f);wantedY=prefs.getFloat(key+"-y",0f);
  size=button.getLayoutParams()!=null&&button.getLayoutParams().width>0?button.getLayoutParams().width:Ui.dp(a,32);gap=Ui.dp(a,4);slop=ViewConfiguration.get(a).getScaledTouchSlop();
  button.setContentDescription("Mở điều khiển trò chơi • kéo để di chuyển");
  button.setOnTouchListener(this::onTouch);
  parent.addOnLayoutChangeListener(layout);fps.addOnLayoutChangeListener(layout);
  parent.post(this::reposition);
 }
 private int[] bounds(){
  int w=parent.getWidth(),h=parent.getHeight(),left=gap,top=gap,right=gap,bottom=gap;
  WindowInsets insets=parent.getRootWindowInsets();
  if(insets!=null&&Build.VERSION.SDK_INT>=28&&insets.getDisplayCutout()!=null){
   android.view.DisplayCutout cutout=insets.getDisplayCutout();
   left+=cutout.getSafeInsetLeft();right+=cutout.getSafeInsetRight();top+=cutout.getSafeInsetTop();bottom+=cutout.getSafeInsetBottom();
  }
  left=Math.min(left,Math.max(0,w-size));top=Math.min(top,Math.max(0,h-size));
  return new int[]{left,top,Math.max(left,w-size-right),Math.max(top,h-size-bottom)};
 }
 private ArrayList<int[]> obstacles(){
  ArrayList<int[]> blocked=touch==null?new ArrayList<>():touch.menuObstacles(parent.getWidth(),parent.getHeight());
  if(fps.getVisibility()==View.VISIBLE&&fps.getWidth()>0&&fps.getHeight()>0)blocked.add(new int[]{fps.getLeft(),fps.getTop(),fps.getRight(),fps.getBottom()});
  return blocked;
 }
 private void place(int x,int y){
  RelativeLayout.LayoutParams p=(RelativeLayout.LayoutParams)button.getLayoutParams();
  if(p.leftMargin==x&&p.topMargin==y)return;p.leftMargin=x;p.topMargin=y;button.setLayoutParams(p);
 }
 private int[] avoid(int x,int y,int[] b){return FloatingMenuPosition.nearest(x,y,b[0],b[1],b[2],b[3],size,gap,obstacles());}
 void reposition(){
  if(closed||pointer!=-1||parent.getWidth()<size||parent.getHeight()<size)return;
  int[] b=bounds();int[] point=FloatingMenuPosition.nearest(FloatingMenuPosition.position(wantedX,b[0],b[2]),FloatingMenuPosition.position(wantedY,b[1],b[3]),b[0],b[1],b[2],b[3],size,gap,obstacles(),wantedX==1f&&wantedY==0f);place(point[0],point[1]);
 }
 private float rawX(MotionEvent e,int i){return e.getRawX()+e.getX(i)-e.getX(0);}
 private float rawY(MotionEvent e,int i){return e.getRawY()+e.getY(i)-e.getY(0);}
 private boolean onTouch(View v,MotionEvent e){
  if(closed)return false;
  int action=e.getActionMasked(),i=e.getActionIndex();
  if(action==MotionEvent.ACTION_DOWN){
   pointer=e.getPointerId(i);startRawX=rawX(e,i);startRawY=rawY(e,i);
   RelativeLayout.LayoutParams p=(RelativeLayout.LayoutParams)button.getLayoutParams();startX=p.leftMargin;startY=p.topMargin;
   dragged=false;button.setPressed(true);parent.requestDisallowInterceptTouchEvent(true);return true;
  }
  if(action==MotionEvent.ACTION_MOVE&&pointer!=-1){
   i=e.findPointerIndex(pointer);if(i<0)return true;
   float dx=rawX(e,i)-startRawX,dy=rawY(e,i)-startRawY;
   if(!dragged&&dx*dx+dy*dy>slop*slop){dragged=true;button.setPressed(false);}
   if(dragged){int[] b=bounds();place(FloatingMenuPosition.clamp(startX+Math.round(dx),b[0],b[2]),FloatingMenuPosition.clamp(startY+Math.round(dy),b[1],b[3]));}return true;
  }
  if(action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_CANCEL||action==MotionEvent.ACTION_POINTER_UP&&e.getPointerId(i)==pointer){
   boolean complete=action!=MotionEvent.ACTION_CANCEL&&pointer!=-1;
   pointer=-1;button.setPressed(false);parent.requestDisallowInterceptTouchEvent(false);
   if(dragged&&complete){
    int[] b=bounds();RelativeLayout.LayoutParams p=(RelativeLayout.LayoutParams)button.getLayoutParams();int[] point=avoid(p.leftMargin,p.topMargin,b);
    wantedX=FloatingMenuPosition.fraction(point[0],b[0],b[2]);wantedY=FloatingMenuPosition.fraction(point[1],b[1],b[3]);
    // Separate RGSS process terminates after game exit: sync once when the drag completes.
    prefs.edit().putFloat(key+"-x",wantedX).putFloat(key+"-y",wantedY).commit();place(point[0],point[1]);
   }else if(action==MotionEvent.ACTION_UP&&complete){button.performClick();}else reposition();
   dragged=false;return true;
  }
  return true;
 }
 void close(){closed=true;pointer=-1;button.setOnTouchListener(null);parent.removeOnLayoutChangeListener(layout);fps.removeOnLayoutChangeListener(layout);}
}
