package yuri.vnsvault.renpy;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.view.WindowManager;
import android.widget.Toast;

/** Explicit, per-game Ren'Py display preferences and measured engine frames.
 * The rendering callback reads only volatile primitives, never performs IPC. */
public final class NativePerformance {
 private static final String[] MODES={"Theo game","Mượt • không giảm FPS khi tĩnh","Nhẹ • ưu tiên 30 FPS"};
 private static final String[] TEXT_SPEEDS={"Theo game","Hiện ngay","60 ký tự/giây","90 ký tự/giây"};
 private static final int[] CPS={-1,0,60,90};
 private static volatile int mode=0,speed=-1;
 private static volatile String sample="Chưa có số đo";
 private static volatile long stamp=0;
 private static SharedPreferences prefs;
 private static String id="";
 public static void configure(Activity a,String gameId){
  id=gameId==null?"":gameId;
  prefs=a.getApplicationContext().getSharedPreferences("native_performance",Context.MODE_PRIVATE);
  mode=Math.max(0,Math.min(2,prefs.getInt(id+".mode",0)));
  speed=prefs.getInt(id+".cps",-1);
  if(speed!=-1&&speed!=0&&speed!=60&&speed!=90)speed=-1;
  sample="Chưa có số đo";stamp=0;
  applyDisplay(a);
 }
 private static void applyDisplay(Activity a){
  try{
   // A 60 Hz display request avoids unnecessary 90/120 Hz rendering
   // on phones that support 60 Hz. Android may decline this preference.
   WindowManager.LayoutParams attrs=a.getWindow().getAttributes();
   attrs.preferredRefreshRate=mode==0?0f:60f;
   a.getWindow().setAttributes(attrs);
  }catch(Exception ignored){}
 }
 public static int mode(){return mode;}
 public static int speed(){return speed;}
 public static void publishSample(double fps,String renderer){
  if(!Double.isFinite(fps)||fps<0||fps>1000)return;
  String r=renderer==null?"":renderer.replaceAll("[\r\n\t]"," ");
  if(r.length()>70)r=r.substring(0,70);
  sample=(fps>0?String.format(java.util.Locale.ROOT,"%.1f FPS vẽ của engine",fps):"Chưa đo được FPS")+(r.isEmpty()?"":" • "+r);
  stamp=System.currentTimeMillis();
 }
 public static String status(){return stamp>0&&System.currentTimeMillis()-stamp<5000?sample:"Chưa có số đo mới";}
 public static void open(Activity a){
  RenpyOverlay.menu(a,"Hiệu năng Ren’Py",status(),
   new RenpyOverlay.Action("status","Chế độ hình ảnh",MODES[mode],()->RenpyOverlay.select(a,"Hiệu năng",MODES,mode,idx->{
    if(idx<0||idx>=MODES.length)return;mode=idx;if(prefs!=null)prefs.edit().putInt(id+".mode",idx).apply();applyDisplay(a);
    Toast.makeText(a,"Chế độ mới áp dụng khi engine hỗ trợ; mở lại game nếu FPS chưa đổi.",Toast.LENGTH_LONG).show();
   })),
   new RenpyOverlay.Action("edit","Tốc độ thoại",TEXT_SPEEDS[speedIndex()],()->RenpyOverlay.select(a,"Tốc độ thoại",TEXT_SPEEDS,speedIndex(),idx->{
    if(idx<0||idx>=CPS.length)return;speed=CPS[idx];if(prefs!=null)prefs.edit().putInt(id+".cps",speed).apply();
    Toast.makeText(a,"Áp dụng cho thoại tiếp theo; không bỏ qua lệnh chờ của game.",Toast.LENGTH_SHORT).show();
   })));
 }
 private static int speedIndex(){for(int i=0;i<CPS.length;i++)if(CPS[i]==speed)return i;return 0;}
 private NativePerformance(){}
}
