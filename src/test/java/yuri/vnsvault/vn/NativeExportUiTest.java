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
  Shadows.shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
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
  a.exportEngineFiles();
  Intent exportStart=Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
  assertNotNull(exportStart);assertEquals(TranslationExportService.START,exportStart.getAction());
  TranslationExportService export=Robolectric.buildService(TranslationExportService.class).create().get();
  export.onStartCommand(exportStart,0,1);
  android.app.NotificationManager nm=context.getSystemService(android.app.NotificationManager.class);
  assertNotNull(nm.getNotificationChannel(TranslationExportService.CHANNEL));
  waitFor(a,false);
  assertNotNull(Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION));
  assertEquals("Yuri • Đã xuất bản dịch",Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION).extras.getCharSequence(android.app.Notification.EXTRA_TITLE));
  assertFalse(TranslationExportService.running(g));
  File patch=AssistConfig.mvPatchDirectory(a,g);
  assertTrue(new String(Files.readAllBytes(new File(patch,"data/Map002.json").toPath()),StandardCharsets.UTF_8).contains("Hãy mở cánh cửa."));
  assertEquals(2,ManualDictionary.read(dictionary).size());
  // The ZIP button may be clicked after another provider row is saved.
  ManualDictionary.update(dictionary,fr,"Xin chào mọi người");
  assertFalse(a.dict.containsKey(fr));
  android.widget.TextView pack=findText(a.getWindow().getDecorView(),TranslatorActivity.packedExportLabel(g));
  assertNotNull(pack);assertTrue(pack.isShown());
  android.widget.TextView loose=findText(a.getWindow().getDecorView(),"Xuất các file data JSON đã dịch");assertNotNull(loose);assertSame(pack.getParent(),loose.getParent());android.view.ViewGroup buttons=(android.view.ViewGroup)pack.getParent();assertTrue(buttons.indexOfChild(pack)<buttons.indexOfChild(loose));pack.performClick();
  org.robolectric.shadows.ShadowActivity.IntentForResult picked=Shadows.shadowOf(a).getNextStartedActivityForResult();
  assertNotNull(picked);assertEquals(a.PATCH,picked.requestCode);assertEquals(Intent.ACTION_CREATE_DOCUMENT,picked.intent.getAction());assertEquals("application/zip",picked.intent.getType());
  File zip=new File(context.getCacheDir(),"native-ui-"+UUID.randomUUID()+".zip");
  a.onActivityResult(a.PATCH,android.app.Activity.RESULT_OK,new Intent().setData(Uri.fromFile(zip)));
  Intent patchStart=Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
  assertNotNull(patchStart);assertEquals(TranslationExportService.START,patchStart.getAction());assertTrue(TranslationExportService.running(g));
  TranslationExportService patchService=Robolectric.buildService(TranslationExportService.class).create().get();patchService.onStartCommand(patchStart,0,1);waitFor(a,false);
  assertNotNull(Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION));
  assertEquals("Yuri • Đã xuất bản dịch",Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION).extras.getCharSequence(android.app.Notification.EXTRA_TITLE));
  assertFalse(TranslationExportService.running(g));
  try(ZipFile z=new ZipFile(zip)){assertTrue(new String(z.getInputStream(z.getEntry("data/Map003.json")).readAllBytes(),StandardCharsets.UTF_8).contains("Xin chào mọi người"));}
  assertTrue(new String(Files.readAllBytes(new File(data,"Map003.json").toPath()),StandardCharsets.UTF_8).contains(fr));assertEquals(3,ManualDictionary.read(dictionary).size());
  // Export dictionary also sees a freshly reviewed row rather than stale UI.
  ManualDictionary.update(dictionary,fr,"Xin chào tất cả mọi người");
  File json=new File(context.getCacheDir(),"dictionary-"+UUID.randomUUID()+".json");
  a.onActivityResult(a.EXPORT,android.app.Activity.RESULT_OK,new Intent().setData(Uri.fromFile(json)));
  Intent jsonStart=Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
  assertNotNull(jsonStart);assertTrue(TranslationExportService.running(g));
  TranslationExportService jsonService=Robolectric.buildService(TranslationExportService.class).create().get();jsonService.onStartCommand(jsonStart,0,1);waitFor(a,false);
  assertEquals("Xin chào tất cả mọi người",new JSONObject(new String(Files.readAllBytes(json.toPath()),StandardCharsets.UTF_8)).getString(fr));
  assertEquals("Yuri • Đã xuất bản dịch",Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION).extras.getCharSequence(android.app.Notification.EXTRA_TITLE));
  assertFalse(TranslationExportService.running(g));
  File bundle=new File(context.getCacheDir(),"share-"+UUID.randomUUID()+".zip");
  a.onActivityResult(TranslationShareUi.EXPORT_PACKAGE,android.app.Activity.RESULT_OK,new Intent().setData(Uri.fromFile(bundle)));
  Intent shareStart=Shadows.shadowOf(RuntimeEnvironment.getApplication()).getNextStartedService();
  assertNotNull(shareStart);assertEquals(TranslationExportService.START,shareStart.getAction());
  TranslationExportService share=Robolectric.buildService(TranslationExportService.class).create().get();
  share.onStartCommand(shareStart,0,1);waitFor(a,false);
  try(InputStream in=new FileInputStream(bundle)){assertEquals(3,PortableTranslation.read(in).entries.size());}
  assertNotNull(Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION));
  assertEquals("Yuri • Đã xuất bản dịch",Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION).extras.getCharSequence(android.app.Notification.EXTRA_TITLE));
  assertFalse(TranslationExportService.running(g));
  controller.pause().stop().destroy();
 }
 @Test public void exportNotificationShowsActualProgressAndClearsOnCompletion()throws Exception{
  android.app.Application app=RuntimeEnvironment.getApplication();
  Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
  android.app.Activity a=Robolectric.buildActivity(android.app.Activity.class).setup().get();
  File root=new File(app.getCacheDir(),"notification-export-"+UUID.randomUUID());root.mkdirs();
  Game g=new Game("Notification fixture","RPG Maker MV",root,"index.html");
  java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
  java.util.concurrent.atomic.AtomicBoolean complete=new java.util.concurrent.atomic.AtomicBoolean(false);
  TranslationExportService.launch(a,g,"Đang xuất file bản dịch",false,progress->{
   progress.files(0,5);started.countDown();
   if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("Timeout");
   progress.files(5,5);return "ok";
  },(message,success)->complete.set(success));
  Intent intent=Shadows.shadowOf(app).getNextStartedService();assertNotNull(intent);
  TranslationExportService service=Robolectric.buildService(TranslationExportService.class).create().get();
  service.onStartCommand(intent,0,1);
  try{
   assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS));
   android.app.NotificationManager nm=app.getSystemService(android.app.NotificationManager.class);
   android.app.Notification running=Shadows.shadowOf(nm).getNotification(TranslationExportService.NOTIFICATION);
   assertNotNull(running);assertEquals(5,running.extras.getInt(android.app.Notification.EXTRA_PROGRESS_MAX));
   assertEquals(0,running.extras.getInt(android.app.Notification.EXTRA_PROGRESS));
   assertFalse(running.extras.getBoolean(android.app.Notification.EXTRA_PROGRESS_INDETERMINATE));
   assertTrue(TranslationExportService.running(g));
  }finally{release.countDown();}
  for(int i=0;i<300&&!complete.get();i++){Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(10);}
  assertTrue(complete.get());assertFalse(TranslationExportService.running(g));
  android.app.NotificationManager nm=app.getSystemService(android.app.NotificationManager.class);
  assertNull(Shadows.shadowOf(nm).getNotification(TranslationExportService.NOTIFICATION));
  assertNotNull(Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION));
 }
 @Test public void documentExportShowsByteProgressAndFinishesAfterWorkshopCloses()throws Exception{
  android.app.Application app=RuntimeEnvironment.getApplication();Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS);
  org.robolectric.android.controller.ActivityController<android.app.Activity> controller=Robolectric.buildActivity(android.app.Activity.class).setup();android.app.Activity activity=controller.get();
  File root=new File(app.getCacheDir(),"document-export-"+UUID.randomUUID());root.mkdirs();Game g=new Game("Document export","RPG Maker MV",root,"index.html");
  File src=new File(root,"source.json"),dest=new File(root,"destination.json");Files.write(src.toPath(),"{\"hello\":\"Xin chào\"}".getBytes(StandardCharsets.UTF_8));
  java.util.concurrent.CountDownLatch started=new java.util.concurrent.CountDownLatch(1),release=new java.util.concurrent.CountDownLatch(1);
  java.util.concurrent.atomic.AtomicBoolean complete=new java.util.concurrent.atomic.AtomicBoolean(false);
  TranslationExportService.launch(activity,g,"Đang xuất từ điển JSON",false,progress->{
   progress.bytes(1,2);started.countDown();if(!release.await(5,java.util.concurrent.TimeUnit.SECONDS))throw new IOException("Timeout");
   TranslatorActivity.copyExportDocument(app.getContentResolver(),Uri.fromFile(dest),src,progress);return "ok";
  },(message,ok)->complete.set(ok));
  Intent intent=Shadows.shadowOf(app).getNextStartedService();assertNotNull(intent);TranslationExportService service=Robolectric.buildService(TranslationExportService.class).create().get();service.onStartCommand(intent,0,1);
  try{
   assertTrue(started.await(5,java.util.concurrent.TimeUnit.SECONDS));
   android.app.NotificationManager nm=app.getSystemService(android.app.NotificationManager.class);android.app.Notification running=Shadows.shadowOf(nm).getNotification(TranslationExportService.NOTIFICATION);
   assertNotNull(running);assertEquals(1000,running.extras.getInt(android.app.Notification.EXTRA_PROGRESS_MAX));assertEquals(500,running.extras.getInt(android.app.Notification.EXTRA_PROGRESS));assertFalse(running.extras.getBoolean(android.app.Notification.EXTRA_PROGRESS_INDETERMINATE));
   controller.pause().stop().destroy();assertTrue(TranslationExportService.running(g));
  }finally{release.countDown();}
  for(int j=0;j<300&&!complete.get();j++){Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(10);}
  assertTrue(complete.get());assertArrayEquals(Files.readAllBytes(src.toPath()),Files.readAllBytes(dest.toPath()));
  android.app.NotificationManager nm=app.getSystemService(android.app.NotificationManager.class);
  assertNull(Shadows.shadowOf(nm).getNotification(TranslationExportService.NOTIFICATION));assertNotNull(Shadows.shadowOf(nm).getNotification(TranslationExportService.RESULT_NOTIFICATION));
 }
 private android.widget.TextView findText(android.view.View v,String text){
  if(v instanceof android.widget.TextView&&text.contentEquals(((android.widget.TextView)v).getText()))return (android.widget.TextView)v;
  if(v instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)v;for(int i=0;i<group.getChildCount();i++){android.widget.TextView found=findText(group.getChildAt(i),text);if(found!=null)return found;}}
  return null;
 }
 private void waitFor(TranslatorActivity a,boolean initial)throws Exception{
  for(int i=0;i<500;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();if(!a.busy&&(!initial||a.catalog!=null&&a.visibleCatalog==a.catalog&&!a.viewBuilding))return;Thread.sleep(20);}
  fail("Workshop export timed out");
 }
}
