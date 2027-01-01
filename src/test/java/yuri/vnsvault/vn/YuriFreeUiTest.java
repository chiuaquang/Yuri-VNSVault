package yuri.vnsvault.vn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class YuriFreeUiTest {
 @Test public void defaultFreeModelHasNoApiKeyAndMigratesOldTrial()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  a.getSharedPreferences("translation_models",0).edit().clear().putString("yuri-free.endpoint","https://api.meoai.top/v1").commit();
  ModelSettings.Profile profile=ModelSettings.get(a,"yuri-free");
  assertEquals(ModelSettings.defaultEndpoint("yuri-free"),profile.endpoint);assertTrue(profile.keys.isEmpty());
  assertEquals(YuriFreeSettings.MODEL,profile.model);a.finish();
 }
 @Test public void translationSettingsRemainAndChatActivityIsAbsent()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  YuriFreeSettings.show(a);
  AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);
  assertEquals("Relay mặc định",dialog.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());
  dialog.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  assertEquals(ModelSettings.defaultEndpoint("yuri-free"),ModelSettings.get(a,"yuri-free").endpoint);
  try{a.getPackageManager().getActivityInfo(new ComponentName(a,"yuri.vnsvault.vn.YuriChatActivity"),0);fail("Chat remains externally launchable");}catch(PackageManager.NameNotFoundException expected){}
  a.finish();
 }
}
