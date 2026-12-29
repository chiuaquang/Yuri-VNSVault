package yuri.vnsvault.vn;

import android.content.*;
import android.net.Uri;
import android.os.Looper;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class NativeExportUiTest {
 @Test public void actualAutoButtonsReadRowsSavedAfterWorkshopOpened()throws Exception{
  Context context=RuntimeEnvironment.getApplication();
  File root=new File(context.getCacheDir(),"native-auto-ui-"+UUID.randomUUID());root.mkdirs();
  File data=new File(root,"data");data.mkdirs();
  String en="Open the door.",jp="扉を開けてください。",fr="Bonjour tout le monde";
  for(int i=0;i<3;i++){
   File map=new File(data,"Map00"+(i+1)+".json");
   Files.write(map.toPath(),new JSONObject().put("events",new JSONArray().put(new JSONObject().put("code",401).put("parameters",new JSONArray().put(Arrays.asList(en,jp,fr).get(i))))).toString().getBytes(StandardCharsets.UTF_8));
  }
  Game g=new Game("Native Auto UI","RPG Maker MV",root,"index.html");
  context.getSharedPreferences("translation",0).edit().putString(g.id+"-source-lang","auto").putString(g.id+"-target-lang","vi").commit();
  File dictionary=AssistConfig.dictionaryFile(context,g);ManualDictionary.update(dictionary,en,"Mở cửa đi.");
  Intent launch=new Intent(context,TranslatorActivity.class).putExtra("game",g.json().toString());
  org.robolectric.android.controller.ActivityController<TranslatorActivity> controller=Robolectric.buildActivity(TranslatorActivity.class,launch).setup();
  TranslatorActivity a=controller.get();waitFor(a,true);
  assertFalse(a.dict.containsKey(jp));
  ManualDictionary.update(dictionary,jp,"Hãy mở cánh cửa.");
  // Same handler the actual "Xuất các file data JSON đã dịch" button calls.
  a.exportEngineFiles();waitFor(a,false);
  File patch=AssistConfig.mvPatchDirectory(a,g);
  assertTrue(new String(Files.readAllBytes(new File(patch,"data/Map002.json").toPath()),StandardCharsets.UTF_8).contains("Hãy mở cánh cửa."));
  assertEquals(2,ManualDictionary.read(dictionary).size());
  // The ZIP button may be clicked after another provider row is saved.
  ManualDictionary.update(dictionary,fr,"Xin chào mọi người");
  assertFalse(a.dict.containsKey(fr));File zip=new File(context.getCacheDir(),"native-ui-"+UUID.randomUUID()+".zip");
  a.onActivityResult(a.PATCH,android.app.Activity.RESULT_OK,new Intent().setData(Uri.fromFile(zip)));waitFor(a,false);
  try(ZipFile z=new ZipFile(zip)){assertTrue(new String(z.getInputStream(z.getEntry("data/Map003.json")).readAllBytes(),StandardCharsets.UTF_8).contains("Xin chào mọi người"));}
  assertTrue(new String(Files.readAllBytes(new File(data,"Map003.json").toPath()),StandardCharsets.UTF_8).contains(fr));assertEquals(3,ManualDictionary.read(dictionary).size());
  controller.pause().stop().destroy();
 }
 private void waitFor(TranslatorActivity a,boolean initial)throws Exception{
  for(int i=0;i<500;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();if(!a.busy&&(!initial||a.catalog!=null&&a.visibleCatalog==a.catalog&&!a.viewBuilding))return;Thread.sleep(20);}
  fail("Workshop export timed out");
 }
}
