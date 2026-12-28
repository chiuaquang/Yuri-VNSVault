package yuri.vnsvault.vn;
import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import java.io.File;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class RgssAssistUiTest {
 private View find(View v,String title){if(v instanceof TextView&&title.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View x=find(group.getChildAt(i),title);if(x!=null)return x;}}return null;}
 @Test public void rgssSettingsPersistTrainerAndModels()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();Game g=new Game("Test","RPG Maker VX Ace",new File(a.getCacheDir(),"vx"),"");
  a.getSharedPreferences("translation",0).edit().putString(g.id+"-rgss-live-choice","mlkit").commit();
  a.assistMenu(g);AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);
  View root=d.getWindow().getDecorView();CheckBox cheat=(CheckBox)find(root,"Bật Trainer / Cheat mod"),live=(CheckBox)find(root,"Tự dịch văn bản chưa có bản dịch");assertNotNull(cheat);assertNotNull(live);
  cheat.setChecked(true);live.setChecked(true);d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id+"-trainer",false));assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id+"-rgss-live",false));assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id,false));assertFalse(a.getSharedPreferences("translation",0).getBoolean(g.id+"-dictionary-only",true));
  assertNotNull(AssistConfig.prepareRgss(a,g));assertTrue(new File(AssistConfig.directory(a,g),"rgss.rb").isFile());
 }

 private View described(View v,String label){if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View x=described(group.getChildAt(i),label);if(x!=null)return x;}}return null;}
 @Test public void inGameFontAndWordWrapControlsWriteRunningConfig()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();Game g=new Game("Live layout","RPG Maker VX Ace",new File(a.getCacheDir(),"vx-live"),"");
  a.getSharedPreferences("translation",0).edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").putBoolean(g.id,true).commit();
  AssistConfig.prepareRgss(a,g,java.util.Arrays.asList(YuriFonts.SANS,YuriFonts.SERIF));
  android.os.Bundle current=new android.os.Bundle();
  current.putStringArrayList("layoutFontIds",new java.util.ArrayList<>(java.util.Arrays.asList("",YuriFonts.SANS,YuriFonts.SERIF)));
  current.putStringArrayList("layoutFontLabels",new java.util.ArrayList<>(java.util.Arrays.asList("Font gốc","Noto Sans","Noto Serif")));
  current.putInt("fontPercent",92);current.putInt("wrapPercent",100);current.putBoolean("wordWrap",true);
  java.util.concurrent.atomic.AtomicReference<android.os.Bundle> applied=new java.util.concurrent.atomic.AtomicReference<>();
  AlertDialog dialog=RgssTranslationUi.showLayout(a,current,extras->{applied.set(extras);try{AssistConfig.saveRgssLayout(a,g,extras.getString("fontId"),extras.getInt("fontPercent"),extras.getBoolean("wordWrap"),extras.getInt("wrapPercent"));}catch(Exception e){throw new AssertionError(e);}});
  View root=dialog.getWindow().getDecorView();Spinner font=(Spinner)described(root,"Font bản dịch");SeekBar size=(SeekBar)described(root,"Cỡ chữ bản dịch"),width=(SeekBar)described(root,"Độ rộng xuống dòng");CheckBox wrap=(CheckBox)find(root,"Tự xuống dòng");
  assertNotNull(font);assertNotNull(size);assertNotNull(width);assertNotNull(wrap);
  font.setSelection(2);org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();size.setProgress(28);wrap.setChecked(false);assertFalse(width.isEnabled());wrap.setChecked(true);assertTrue(width.isEnabled());width.setProgress(20);
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  assertNotNull("Apply button did not invoke the callback",applied.get());assertEquals(YuriFonts.SERIF,applied.get().getString("fontId"));
  org.json.JSONObject config=new org.json.JSONObject(TranslationCore.read(new File(AssistConfig.directory(a,g),"config.json")));
  assertEquals("Noto Serif",config.getString("fontFamily"));assertEquals(.78,config.getDouble("fontScale"),.0001);assertEquals(.7,config.getDouble("wrapWidth"),.0001);assertTrue(config.getBoolean("wordWrap"));
 }
}
