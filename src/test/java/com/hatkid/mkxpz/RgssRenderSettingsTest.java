package com.hatkid.mkxpz;
import android.app.*;
import android.content.Context;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w852dp-h393dp-land-xhdpi")
public class RgssRenderSettingsTest {
 @Test public void optionsPreserveLogicalResolutionCompatibilityAndOneShot()throws Exception{
  JSONObject config=new JSONObject().put("defScreenW",816).put("defScreenH",624).put("pathCache",false).put("fixedFramerate",60);
  RgssRenderSettings.applyOptions(config,new RgssRenderSettings.Options(RgssRenderSettings.SMOOTH,false,true),false,false);
  assertTrue(config.getBoolean("smoothScaling"));assertTrue(config.getBoolean("fixedAspectRatio"));assertTrue(config.getBoolean("frameSkip"));assertFalse(config.getBoolean("integerScalingActive"));assertFalse(config.getBoolean("pathCache"));
  assertEquals(816,config.getInt("defScreenW"));assertEquals(624,config.getInt("defScreenH"));assertEquals(60,config.getInt("fixedFramerate"));
  RgssRenderSettings.applyOptions(config,new RgssRenderSettings.Options(RgssRenderSettings.SMOOTH,true,true),true,false);
  assertFalse(config.getBoolean("smoothScaling"));assertFalse(config.getBoolean("frameSkip"));assertFalse(config.getBoolean("pathCache"));assertEquals(60,config.getInt("fixedFramerate"));
  JSONObject compatibility=new JSONObject().put("pathCache",true);
  RgssRenderSettings.applyOptions(compatibility,new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false),false,true);assertFalse(compatibility.getBoolean("pathCache"));
  JSONObject standard=new JSONObject().put("pathCache",true);
  RgssRenderSettings.applyOptions(standard,new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false),false,false);assertTrue(standard.getBoolean("pathCache"));assertFalse(standard.getBoolean("smoothScaling"));
 }
 @Test public void cap60IsOptInAndNativeConfigPreservesOtherGames()throws Exception{
  JSONObject uncapped=new JSONObject().put("fixedFramerate",0).put("syncToRefreshrate",true);
  RgssRenderSettings.applyOptions(uncapped,new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false),false,false);
  assertEquals(0,uncapped.getInt("fixedFramerate"));assertTrue(uncapped.getBoolean("syncToRefreshrate"));
  JSONObject capped=new JSONObject().put("fixedFramerate",0).put("syncToRefreshrate",true);
  RgssRenderSettings.applyOptions(capped,new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false,false,true),false,false);
  assertEquals(60,capped.getInt("fixedFramerate"));assertFalse(capped.getBoolean("syncToRefreshrate"));
  Context app=RuntimeEnvironment.getApplication();
  RgssRenderSettings.save(app,"fps-game",new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false,false,true));
  assertTrue(RgssRenderSettings.get(app,"fps-game").cap60);
  assertFalse(RgssRenderSettings.get(app,"other-fps-game").cap60);
 }
 @Test public void startupLogoPreservedByDefaultAndAutoConfirmIsPerGameOptIn()throws Exception{
  Context app=RuntimeEnvironment.getApplication();
  assertFalse(RgssRenderSettings.get(app,"new-logo-game").skipLogo);
  JSONObject config=new JSONObject().put("yuriSkipLogoConfirm",true);
  RgssRenderSettings.applyOptions(config,RgssRenderSettings.get(app,"new-logo-game"),false,false);
  assertFalse(config.getBoolean("yuriSkipLogoConfirm"));
  RgssRenderSettings.save(app,"old-logo-game",new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false,true));
  assertTrue(RgssRenderSettings.get(app,"old-logo-game").skipLogo);
  RgssRenderSettings.applyOptions(config,RgssRenderSettings.get(app,"old-logo-game"),false,false);
  assertTrue(config.getBoolean("yuriSkipLogoConfirm"));
  RgssRenderSettings.applyOptions(config,RgssRenderSettings.get(app,"old-logo-game"),true,false);
  assertFalse(config.getBoolean("yuriSkipLogoConfirm"));
  RgssRenderSettings.applyOptions(config,RgssRenderSettings.get(app,"old-logo-game"),false,true);
  assertFalse(config.getBoolean("yuriSkipLogoConfirm"));
 }
 @Test public void wfcryptAndCompatibilityNeverForceRecursiveCache()throws Exception{
  assertFalse(RgssRenderSettings.initialPathCache(true));
  assertTrue(RgssRenderSettings.initialPathCache(false));
  JSONObject wf=new JSONObject().put("pathCache",RgssRenderSettings.initialPathCache(true));
  RgssRenderSettings.applyOptions(wf,new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false),false,false);
  assertFalse(wf.getBoolean("pathCache"));
  JSONObject diagnostic=new JSONObject().put("pathCache",true);
  RgssRenderSettings.applyOptions(diagnostic,new RgssRenderSettings.Options(RgssRenderSettings.SHARP,false,false),false,true);
  assertFalse(diagnostic.getBoolean("pathCache"));
 }
 @Test public void settingsAtomicFileIsolationAndRealPreload()throws Exception{
  Context app=RuntimeEnvironment.getApplication();String id="game-A",other="game-B";
  assertEquals(RgssRenderSettings.SHARP,RgssRenderSettings.get(app,id).filter);
  RgssRenderSettings.save(app,id,new RgssRenderSettings.Options(RgssRenderSettings.SMOOTH,true,true));
  assertEquals(RgssRenderSettings.SMOOTH,RgssRenderSettings.get(app,id).filter);assertTrue(RgssRenderSettings.get(app,id).fastStart);assertEquals(RgssRenderSettings.SHARP,RgssRenderSettings.get(app,other).filter);
  JSONObject conf=new JSONObject();RgssRenderSettings.apply(app,id,conf,false,true);assertTrue(conf.getBoolean("smoothScaling"));
  File f=RgssRenderSettings.preload(app,conf);assertEquals(AppPaths.runtime(app).getCanonicalFile(),f.getParentFile().getCanonicalFile());
  String script=new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8);assertTrue(script.contains("Graphics.smooth_scaling = true"));assertFalse(script.contains("alias_method"));assertFalse(script.contains("Graphics.update"));
  File trace=new File(AppPaths.runtime(app),"rgss_trace_detail");assertEquals("1",new String(Files.readAllBytes(trace.toPath()),StandardCharsets.UTF_8));
  RgssRenderSettings.apply(app,other,new JSONObject(),false,false);assertEquals("0",new String(Files.readAllBytes(trace.toPath()),StandardCharsets.UTF_8));
 }
 @Test public void menuSavesSelectedOptionsWithoutRelaunch() {
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  RgssRenderSettings.show(a,"ui-game");AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);
  View root=d.getWindow().getDecorView();RadioButton smooth=(RadioButton)find(root,"Mượt (Linear) · giảm răng cưa nhưng có thể mờ");CheckBox fast=(CheckBox)find(root,"Bỏ quét toàn bộ thư mục lúc khởi chạy");assertNotNull(smooth);assertNotNull(fast);
  smooth.performClick();fast.performClick();d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  RgssRenderSettings.Options saved=RgssRenderSettings.get(a,"ui-game");assertEquals(RgssRenderSettings.SMOOTH,saved.filter);assertTrue(saved.fastStart);assertFalse(saved.frameSkip);
 }
 private static View find(View v,String t){
  if(v instanceof TextView&&t.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View found=find(g.getChildAt(i),t);if(found!=null)return found;}}
  return null;
 }
}
