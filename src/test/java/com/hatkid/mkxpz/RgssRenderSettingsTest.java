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
 @Test public void detectsActualBattleIconCaseMismatchBeforeSkippingResourceCache()throws Exception{
  File root=Files.createTempDirectory("windows-assets").toFile();
  File system=new File(root,"Graphics/System");assertTrue(system.mkdirs());
  File actual=new File(system,"IconSet.png");assertTrue(actual.createNewFile());
  assertTrue(RgssRenderSettings.requiresCaseCache(root));
  JSONObject cfg=new JSONObject().put("pathCache",false);
  assertTrue(RgssRenderSettings.applyResourceCaseCompatibility(cfg,root));assertTrue(cfg.getBoolean("pathCache"));
  assertTrue(actual.delete());assertTrue(new File(system,"Iconset.png").createNewFile());
  assertFalse(RgssRenderSettings.requiresCaseCache(root));
  File window=new File(system,"window.png");assertTrue(window.createNewFile());assertTrue(RgssRenderSettings.requiresCaseCache(root));
  assertTrue(window.delete());assertFalse(RgssRenderSettings.requiresCaseCache(root));
  File alt=new File(root,"graphics");assertTrue(new File(root,"Graphics").renameTo(alt));
  assertTrue(RgssRenderSettings.requiresCaseCache(root));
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
