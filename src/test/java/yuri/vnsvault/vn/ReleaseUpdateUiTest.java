package yuri.vnsvault.vn;
import android.app.AlertDialog;
import android.graphics.*;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ReleaseUpdateUiTest{
 private boolean contains(View v,String value){
  if(v instanceof TextView&&((TextView)v).getText().toString().contains(value))return true;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)if(contains(g.getChildAt(i),value))return true;}
  return false;
 }
 @Test public void realUpdateDialogWithDemoRelease()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.getSharedPreferences("release_update",0).edit().putBoolean("automatic",false).commit();
  a.getSharedPreferences("appearance",0).edit().putString("mode","Tối").commit();YuriUi.apply(a);a.theme();
  a.introShowing=false;a.introFirst=false;a.tab="Cài đặt";a.render();a.showUpdateInfo();
  String future="0.2."+(Integer.parseInt(a.versionName().split("\\.")[2])+1),tag="v"+future;
  ReleaseUpdate.Info demo=new ReleaseUpdate.Info(future,tag,"• Ví dụ: cải thiện tốc độ dịch.\n• Ví dụ: giảm giật khi chơi RPG Maker.\n• Ví dụ: sửa lỗi giao diện.\n\nDữ liệu minh họa, không phải bản phát hành thật.",ReleaseUpdate.REPO+"/releases/tag/"+tag,ReleaseUpdate.REPO+"/releases/download/"+tag+"/Yuri-VNSVault-"+tag+"-arm64.apk",null,48900000);
  AlertDialog d=a.releaseNotice().createDialog(demo);d.show();Shadows.shadowOf(Looper.getMainLooper()).idle();
  View root=d.getWindow().getDecorView();
  assertTrue(contains(root,"Có bản cập nhật mới"));assertTrue(contains(root,"v"+a.versionName()));assertTrue(contains(root,tag));
  assertTrue(contains(root,"Nội dung cập nhật"));assertTrue(contains(root,"Ví dụ: cải thiện tốc độ dịch."));
  assertEquals("Tải cập nhật",d.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString().trim());assertNotNull(d.getButton(AlertDialog.BUTTON_NEUTRAL));assertNotNull(d.getButton(AlertDialog.BUTTON_NEGATIVE));
  float density=a.getResources().getDisplayMetrics().density;int w=Math.round(393*density),h=Math.round(760*density);
  root.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.AT_MOST));
  root.layout(0,0,root.getMeasuredWidth(),root.getMeasuredHeight());assertTrue(root.getWidth()>0&&root.getHeight()>0);
  Bitmap b=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff181818);root.draw(c);
  File out=new File("build/update-demo");out.mkdirs();try(FileOutputStream stream=new FileOutputStream(new File(out,"update-dialog-demo.png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,stream));}
  assertEquals("", a.getSharedPreferences("release_update",0).getString("snoozed",""));
  d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();assertFalse(d.isShowing());
  assertEquals(future,a.getSharedPreferences("release_update",0).getString("snoozed",""));a.finish();
 }
 @Test public void coldOpenShowsUpdateOnLibraryEvenAfterRecentFailure()throws Exception{
  org.robolectric.android.controller.ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class);
  MainActivity a=controller.get();
  a.getPreferences(0).edit().putBoolean("intro-seen",true).commit();
  android.content.SharedPreferences p=a.getSharedPreferences("release_update",0);
  p.edit().putBoolean("automatic",true).putBoolean("background",false).putBoolean("last_success",false)
   .putString("last_attempt_version",a.versionName()).putLong("last_attempt",System.currentTimeMillis()).commit();
  String version="9.99.99",tag="v"+version;
  ReleaseUpdate.Info result=new ReleaseUpdate.Info(version,tag,"Kiểm thử cập nhật ngay",ReleaseUpdate.REPO+"/releases/tag/"+tag,ReleaseUpdate.REPO+"/releases/download/"+tag+"/Yuri-VNSVault-"+tag+"-arm64.apk",null,123456);
  java.util.concurrent.atomic.AtomicInteger calls=new java.util.concurrent.atomic.AtomicInteger();
  java.lang.reflect.Field notice=MainActivity.class.getDeclaredField("releaseNotice");notice.setAccessible(true);
  notice.set(a,new UpdateNotice(a,()->{calls.incrementAndGet();return result;},Runnable::run));
  try{
   controller.create().start().resume().visible().windowFocusChanged(true);
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   assertEquals("Thư viện",a.tab);
   assertEquals("Check immediately after a recent non-rate-limit failure",1,calls.get());
   AlertDialog d=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
   assertNotNull(d);assertTrue(d.isShowing());assertTrue(contains(d.getWindow().getDecorView(),"Có bản cập nhật mới"));
   assertTrue(contains(d.getWindow().getDecorView(),tag));
   assertEquals("Showing the dialog must not snooze the new version","",p.getString("snoozed",""));
   assertEquals("Showing the dialog must not suppress future background notification","",p.getString("notified_version",""));
   d.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
   assertEquals(version,p.getString("snoozed",""));assertEquals(version,p.getString("notified_version",""));
  }finally{controller.pause().stop().destroy();}
 }
 @Test public void packagedCurrentUpdateBeginsWithExactCreditsAndRecentVersionsAppear()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  try{
   java.util.List<yuri.vnsvault.shared.ReleaseHistory.Entry> rows;
   try(Reader r=new InputStreamReader(a.getAssets().open("Ver.md"),java.nio.charset.StandardCharsets.UTF_8)){rows=yuri.vnsvault.shared.ReleaseHistory.read(r);}
   assertFalse(rows.isEmpty());assertEquals("0.2.74",rows.get(0).version);
   assertTrue(rows.get(0).details.startsWith("Cảm ơn đặc biệt Ziolken đã hỗ trợ dự án.\nCảm ơn Lemmi201102 Lem đã xuất bản Godot hỗ trợ."));
   assertEquals("0.2.73",rows.get(1).version);assertEquals("0.2.72",rows.get(2).version);assertEquals("0.2.71",rows.get(3).version);
   a.introShowing=false;a.introFirst=false;a.tab="Cài đặt";a.render();a.showUpdateInfo();View content=a.findViewById(android.R.id.content);
   assertTrue(contains(content,"Cảm ơn đặc biệt Ziolken đã hỗ trợ dự án."));
   assertTrue(contains(content,"Cảm ơn Lemmi201102 Lem đã xuất bản Godot hỗ trợ."));
  }finally{a.finish();}
 }
}
