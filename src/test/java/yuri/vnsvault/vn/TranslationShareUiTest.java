package yuri.vnsvault.vn;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34, qualifiers="w393dp-h852dp-xhdpi")
public class TranslationShareUiTest {
 private static void write(File f,String t)throws Exception{f.getParentFile().mkdirs();try(OutputStream out=new FileOutputStream(f)){out.write(t.getBytes(java.nio.charset.StandardCharsets.UTF_8));}}
 private Game fixture(File base,String name)throws Exception{
  write(new File(base,"www/index.html"),"<!doctype html>");
  write(new File(base,"www/js/rpg_core.js"),"// Test");
  write(new File(base,"www/data/Map001.json"),"[{\"code\":401,\"parameters\":[\"Welcome to the garden!\"]}]");
  Game g=Game.detect(base);assertNotNull(g);g.title=name;return g;
 }
 private static View findText(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View r=findText(g.getChildAt(i),text);if(r!=null)return r;}}
  return null;
 }
 interface Check{boolean ready()throws Exception;}
 private static void waitUntil(Check check)throws Exception{
  for(int i=0;i<200;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();if(check.ready())return;Thread.sleep(20);}
  throw new AssertionError("Timed out waiting for workshop operation");
 }
 @Test public void importPackageAndApplyWithoutProvider()throws Exception{
  Application app=RuntimeEnvironment.getApplication();
  Game original=fixture(new File(app.getCacheDir(),"share-original"),"Garden original");
  Game received=fixture(new File(app.getCacheDir(),"share-received"),"Garden copy");
  File zip=new File(app.getCacheDir(),"garden.yuri-translation.zip");
  try(OutputStream o=new FileOutputStream(zip)){PortableTranslation.write(original,"en","vi",Collections.singletonMap("Welcome to the garden!","Chào mừng đến khu vườn!"),o);}
  Intent open=new Intent(app,TranslatorActivity.class).putExtra("game",received.json().toString());
  TranslatorActivity a=Robolectric.buildActivity(TranslatorActivity.class,open).setup().get();
  waitUntil(()->!a.busy&&a.catalog!=null);
  View auto=findText(a.root,"Tự động dịch hết game"),importButton=findText(a.root,"Nhập gói bản dịch");
  assertNotNull(auto);assertNotNull(importButton);
  assertTrue(importButton.performClick());
  org.robolectric.shadows.ShadowActivity.IntentForResult launched=Shadows.shadowOf(a).getNextStartedActivityForResult();
  assertNotNull(launched);assertEquals(Intent.ACTION_OPEN_DOCUMENT,launched.intent.getAction());
  assertEquals(TranslationShareUi.IMPORT_PACKAGE,launched.requestCode);
  a.onActivityResult(launched.requestCode,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(zip)));
  waitUntil(()->ShadowAlertDialog.getLatestAlertDialog()!=null&&ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE)!=null&&"Nhập và áp dụng".contentEquals(ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).getText()));
  AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);
  assertEquals("Nhập và áp dụng",dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  waitUntil(()->app.getSharedPreferences("translation",0).getBoolean(received.id+"-dictionary-only",false));
  File f=TranslationLanguage.dictionary(app.getFilesDir(),received.id,"en","vi");
  assertEquals("Chào mừng đến khu vườn!",ManualDictionary.read(f).get("Welcome to the garden!"));
  assertTrue(app.getSharedPreferences("translation",0).getBoolean(received.id,false));
  assertFalse(app.getSharedPreferences("translation",0).getBoolean(received.id+"-live",false));
 }

 @Test public void serviceFinishesAlreadyTranslatedCatalogWithoutCallingProvider()throws Exception{
  Application app=RuntimeEnvironment.getApplication();
  Game g=fixture(new File(app.getCacheDir(),"auto-finished"),"Garden");
  app.getSharedPreferences("translation",0).edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
  File dictionary=TranslationLanguage.dictionary(app.getFilesDir(),g.id,"en","vi");
  ManualDictionary.update(dictionary,"Welcome to the garden!","Chào mừng đến khu vườn!");
  AutoTranslationService.launch(app,g,"en","vi","mlkit",IndexTranslate.MODELS[0],20,
      Collections.singletonMap("Welcome to the garden!","Map001.json"),0,false);
  Intent start=Shadows.shadowOf(app).getNextStartedService();
  assertNotNull(start);assertEquals(AutoTranslationService.START,start.getAction());
  AutoTranslationService service=Robolectric.buildService(AutoTranslationService.class).create().get();
  service.onStartCommand(start,0,1);
  waitUntil(()->!AutoTranslationService.runningGame(g));
  AutoTranslationService.Snapshot state=AutoTranslationService.status(app,g,"en","vi");
  assertNotNull(state);assertEquals("complete",state.state);assertEquals(1,state.done);assertEquals(1,state.total);
  assertEquals("Chào mừng đến khu vườn!",ManualDictionary.read(dictionary).get("Welcome to the garden!"));
 }
}
