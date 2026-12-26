package yuri.vnsvault.renpy;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ListView;
import org.json.JSONArray;
import org.json.JSONObject;
import android.widget.TextView;
import java.io.File;
import java.io.FileOutputStream;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w852dp-h393dp-land-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RenpyOverlayTest {
 private View find(View v,String text){if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View result=find(g.getChildAt(i),text);if(result!=null)return result;}}return null;}
 @Test public void landscapeMenuRoundIconAndActions()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();AtomicInteger calls=new AtomicInteger();
  FrameLayout icon=RenpyOverlay.avatar(a,48,()->calls.incrementAndGet());
  assertTrue(icon.getChildAt(0).getClipToOutline());
  assertEquals(GradientDrawable.OVAL,((GradientDrawable)icon.getChildAt(0).getBackground()).getShape());
  assertTrue(icon.performClick());assertEquals(1,calls.get());
  RenpyOverlay.menu(a,"Yuri VNSVault","Ren’Py 8.5.3 • Trợ giúp trò chơi",
   new RenpyOverlay.Action("translate","Việt hóa trò chơi","Tiếng Anh → Tiếng Việt",()->calls.incrementAndGet()),
   new RenpyOverlay.Action("trainer","Cheat Mod • Trainer","Tiền, vật phẩm, thiện cảm",()->calls.incrementAndGet()),
   new RenpyOverlay.Action("switch","Tắt Cheat Mod","Đang bật",()->calls.incrementAndGet()),
   new RenpyOverlay.Action("exit","Thoát về thư viện","Lưu tiến trình trước khi thoát",()->calls.incrementAndGet()));
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  Dialog d=ShadowDialog.getLatestDialog();assertNotNull(d);assertTrue(d.isShowing());
  View root=d.findViewById(android.R.id.content);assertNotNull(find(root,"Cheat Mod • Trainer"));assertNotNull(find(root,"Tiếp tục chơi"));
  assertTrue(d.getWindow().getAttributes().width<=RenpyOverlay.dp(a,350));
  int width=RenpyOverlay.dp(a,350),height=RenpyOverlay.dp(a,370);
  root.measure(View.MeasureSpec.makeMeasureSpec(width,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.AT_MOST));root.layout(0,0,width,root.getMeasuredHeight());
  assertTrue(root.getMeasuredHeight()>RenpyOverlay.dp(a,150));assertTrue(root.getMeasuredHeight()<=height);
  Bitmap bitmap=Bitmap.createBitmap(width,root.getMeasuredHeight(),Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);canvas.drawColor(Color.BLACK);root.draw(canvas);
  File output=new File("build/overlay-preview.png");output.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(output)){assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG,100,out));}
  View row=find(root,"Cheat Mod • Trainer");while(row!=null&&!row.isClickable())row=(View)row.getParent();assertNotNull(row);assertTrue(row.performClick());assertEquals(2,calls.get());assertFalse(d.isShowing());
  a.finish();
 }
 private ListView list(View v){if(v instanceof ListView)return (ListView)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){ListView result=list(g.getChildAt(i));if(result!=null)return result;}}return null;}
 @Test public void trainerOpeningOnlyShowsSafeTranslationFriendlyValues() throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  NativeTrainerBridge.configure(true);
  try{
   JSONArray rows=new JSONArray()
    .put(new JSONObject().put("key","[[\"store\",\"playerGold\"]]").put("name","playerGold").put("type","integer").put("value",100))
    .put(new JSONObject().put("key","[[\"store\",\"guiGold\"]]").put("name","guiGold").put("type","integer").put("value",5))
    .put(new JSONObject().put("key","[[\"store\",\"route\"]]").put("name","route").put("type","string").put("value","chapter1"));
   NativeTrainerBridge.publish(new JSONObject().put("epoch",NativeTrainerBridge.epoch()).put("session","ui-test").put("ready",true).put("variables",rows).toString());
   NativeTrainerUi.show(a);Shadows.shadowOf(Looper.getMainLooper()).idle();
   Dialog d=ShadowDialog.getLatestDialog();assertTrue(d.isShowing());
   View root=d.findViewById(android.R.id.content);assertNotNull(find(root,"Cheat Mod"));
   ListView lv=list(root);assertNotNull(lv);assertEquals(1,lv.getAdapter().getCount());
   View row=lv.getAdapter().getView(0,null,lv);assertNotNull(find(row,"Vàng"));assertNotNull(find(row,"100"));
   assertNull(find(row,"playerGold"));assertNull(find(root,"guiGold"));assertNull(find(root,"chapter1"));
   lv.performItemClick(row,0,0);Shadows.shadowOf(Looper.getMainLooper()).idle();
   Dialog edit=ShadowDialog.getLatestDialog();assertTrue(edit.isShowing());View editRoot=edit.findViewById(android.R.id.content);
   assertNotNull(find(editRoot,"Giá trị hiện tại: 100"));assertNull(find(editRoot,"playerGold"));assertNotNull(find(editRoot,"Áp dụng"));
   edit.dismiss();
  }finally{NativeTrainerBridge.configure(false);a.finish();}
 }

}
