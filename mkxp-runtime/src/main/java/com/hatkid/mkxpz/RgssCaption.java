package com.hatkid.mkxpz;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.View;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.util.TypedValue;
import com.hatkid.mkxpz.ui.Ui;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.JSONObject;

/** Safe visual replacement of a late result, above the game but inside the current dialogue area.
 * Never reruns event commands/escape sequences or modifies the RGSS message/bitmap itself.
 */
final class RgssCaption {
 private final Activity activity; private final RelativeLayout parent; private final TextView label; private final View pendingDot,menuButton;
 private final File file; private final Handler handler=new Handler(Looper.getMainLooper());
 private long stamp=-1,length=-1; private JSONObject state=new JSONObject(); boolean closed,covering;
 private final Runnable tick=new Runnable(){@Override public void run(){if(closed||activity.isFinishing()||activity.isDestroyed())return;refresh();handler.postDelayed(this,150);}};
 RgssCaption(Activity a,RelativeLayout p,File directory,View menu){
  activity=a;parent=p;menuButton=menu;file=new File(directory,"caption.json");
  label=new TextView(a);label.setTextColor(0xffffffff);label.setTextSize(16);
  label.setPadding(Ui.dp(a,12),Ui.dp(a,7),Ui.dp(a,12),Ui.dp(a,7));
  label.setBackground(Ui.rounded(0xe6171821,Ui.dp(a,10)));label.setGravity(Gravity.CENTER);label.setClickable(false);label.setFocusable(false);label.setVisibility(View.GONE);
  RelativeLayout.LayoutParams params=new RelativeLayout.LayoutParams(Ui.dp(a,360),RelativeLayout.LayoutParams.WRAP_CONTENT);
  params.addRule(RelativeLayout.ALIGN_PARENT_LEFT);params.addRule(RelativeLayout.ALIGN_PARENT_TOP);parent.addView(label,params);
  // Status never covers dialogue or gameplay controls. Keep it beside Yuri's menu,
  // not in the large caption view used for translated text.
  pendingDot=new View(a);pendingDot.setBackground(Ui.rounded(0xfff9bd57,Ui.dp(a,6)));
  pendingDot.setContentDescription("Đang dịch");pendingDot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
  pendingDot.setClickable(false);pendingDot.setFocusable(false);pendingDot.setVisibility(View.GONE);
  RelativeLayout.LayoutParams dotParams=new RelativeLayout.LayoutParams(Ui.dp(a,10),Ui.dp(a,10));
  dotParams.addRule(RelativeLayout.ALIGN_RIGHT,menu.getId());dotParams.addRule(RelativeLayout.ALIGN_TOP,menu.getId());
  dotParams.rightMargin=Ui.dp(a,2);dotParams.topMargin=Ui.dp(a,2);parent.addView(pendingDot,dotParams);
  parent.addOnLayoutChangeListener(layout);parent.post(()->position());handler.post(tick);
 }
 private final View.OnLayoutChangeListener layout=(v,l,t,r,b,ol,ot,or,ob)->position();
 // Geometry is the logical rectangle of the message TEXT, excluding the game portrait/frame.
 static int[] geometry(JSONObject s,int width,int height){
  if(s==null||width<=0||height<=0)return null;
  double sw=s.optDouble("screenWidth",0),sh=s.optDouble("screenHeight",0),x=s.optDouble("x",-1),y=s.optDouble("y",-1),w=s.optDouble("width",0),h=s.optDouble("height",0);
  if(!Double.isFinite(sw)||!Double.isFinite(sh)||!Double.isFinite(x)||!Double.isFinite(y)||!Double.isFinite(w)||!Double.isFinite(h)
    ||sw<100||sh<100||sw>8192||sh>8192||x<0||y<0||w<20||h<15||x+w>sw+1||y+h>sh+1)return null;
  double scale=Math.min(width/sw,height/sh),left=(width-sw*scale)/2,top=(height-sh*scale)/2;
  return new int[]{(int)Math.round(left+x*scale),(int)Math.round(top+y*scale),(int)Math.round(w*scale),(int)Math.round(h*scale)};
 }
 private void position(){
  int pw=parent.getWidth(),ph=parent.getHeight();if(closed||pw<=0||ph<=0)return;
  boolean result=!state.optString("translated","").trim().isEmpty();
  int[] box=result?geometry(state,pw,ph):null;boolean cover=box!=null;
  int w,h,x,y;
  if(cover){x=box[0];y=box[1];w=box[2];h=box[3];}
  else{w=Math.min(Ui.dp(activity,620),(int)(pw*.60f));h=RelativeLayout.LayoutParams.WRAP_CONTENT;x=(pw-w)/2;y=(int)(ph*.69f);}
  if(cover!=covering){covering=cover;
   label.setBackground(cover?Ui.rounded(0xff211f26,Ui.dp(activity,3)):Ui.rounded(0xe6171821,Ui.dp(activity,10)));
   label.setGravity(cover?Gravity.TOP|Gravity.LEFT:Gravity.CENTER);
   int padding=Ui.dp(activity,cover?4:9);label.setPadding(padding,padding,padding,padding);
   if(cover){label.setAutoSizeTextTypeUniformWithConfiguration(10,20,1,TypedValue.COMPLEX_UNIT_SP);}
   else{label.setAutoSizeTextTypeWithDefaults(TextView.AUTO_SIZE_TEXT_TYPE_NONE);label.setTextSize(16);}
  }
  RelativeLayout.LayoutParams lp=(RelativeLayout.LayoutParams)label.getLayoutParams();
  if(lp.width!=w||lp.height!=h||lp.leftMargin!=x||lp.topMargin!=y){lp.width=w;lp.height=h;lp.leftMargin=x;lp.topMargin=y;label.setLayoutParams(lp);}
 }
 static String presentation(JSONObject state,double now){
  if(!current(state,now))return "";
  String translated=state.optString("translated","").trim();
  if(!translated.isEmpty())return translated.length()<=4096?translated:translated.substring(0,4096);
  return "";
 }
 static boolean current(JSONObject state,double now){
  if(state==null||!state.optBoolean("active"))return false;
  double age=now-state.optDouble("updated",0);return Double.isFinite(age)&&age>=-2&&age<=5;
 }
 static boolean pending(JSONObject state,double now){
  return current(state,now)&&state.optBoolean("pending")&&presentation(state,now).isEmpty();
 }
 private void refresh(){
  try{
   if(!file.isFile()||file.length()>32768){state=new JSONObject();stamp=-1;length=-1;}
   else if(file.lastModified()!=stamp||file.length()!=length){long time=file.lastModified(),n=file.length();state=new JSONObject(new String(Files.readAllBytes(file.toPath()),StandardCharsets.UTF_8));stamp=time;length=n;}
  }catch(Exception ignored){state=new JSONObject();stamp=-1;length=-1;}
  double now=System.currentTimeMillis()/1000.0;
  pendingDot.setVisibility(pending(state,now)&&menuButton.isShown()?View.VISIBLE:View.GONE);
  String text=presentation(state,now);
  if(text.isEmpty()){label.setVisibility(View.GONE);return;}
  if(!text.contentEquals(label.getText()))label.setText(text);
  position();label.setVisibility(View.VISIBLE);
 }
 void close(){closed=true;handler.removeCallbacks(tick);parent.removeOnLayoutChangeListener(layout);parent.removeView(label);parent.removeView(pendingDot);}
}
