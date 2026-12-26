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
}
