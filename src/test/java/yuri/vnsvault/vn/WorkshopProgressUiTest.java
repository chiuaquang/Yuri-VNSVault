package yuri.vnsvault.vn;
import android.content.Context;
import android.content.Intent;
import android.os.Looper;
import java.io.File;
import java.util.*;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class WorkshopProgressUiTest {
 @Test public void completedSourcePairShowsAccurateProgressAndLegacyMissingRows()throws Exception{
  Context context=RuntimeEnvironment.getApplication();
  File root=new File(context.getCacheDir(),"progress-fixture");root.mkdirs();
  Game g=new Game("Progress fixture","RPG Maker MV",root,"index.html");
  context.getSharedPreferences("translation",0).edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
  File dictionary=AssistConfig.dictionaryFile(context,g);
  ManualDictionary.mergeMissing(dictionary,Map.of("Good morning","Chào buổi sáng","Welcome home","Welcome home"));
  File catalog=WorkshopCache.catalogFile(context.getFilesDir(),g.id,g.engine,"en");
  yuri.vnsvault.shared.TranslationStorage.write(catalog,new JSONObject().put("Good morning","Map001.json/event 401/0").put("Welcome home","Map001.json/event 401/0").put("Bonjour tout le monde","Map001.json/event 401/0").toString());
  String key=AutoTranslationService.key(g,"en","vi");
  AutoTranslationService.Snapshot legacy=new AutoTranslationService.Snapshot(key,"complete","",2,2,0,0,0,1,0,1);
  context.getSharedPreferences("auto_translation_jobs",0).edit().putString(key,legacy.json().toString()).commit();
  Intent launch=new Intent(context,TranslatorActivity.class).putExtra("game",g.json().toString());
  org.robolectric.android.controller.ActivityController<TranslatorActivity> first=Robolectric.buildActivity(TranslatorActivity.class,launch).setup();
  TranslatorActivity a=first.get();waitForPage(a);
  assertTrue(hasText(a.findViewById(android.R.id.content),"Tự động phát hiện ngôn ngữ"));
  assertTrue(hasText(a.findViewById(android.R.id.content),"Kiểm tra câu giữ nguyên"));
  assertTrue(a.stats.getText().toString(),a.stats.getText().toString().contains("2 / 3 mục đã xử lý"));
  assertTrue(a.autoStatus.getText().toString().contains("1 mục chưa xác minh"));
  first.pause().stop().destroy();
  WorkshopPage.saveSourceSkips(dictionary,Collections.singleton("Bonjour tout le monde"));
  AutoTranslationService.Snapshot current=new AutoTranslationService.Snapshot(key,"complete","",2,2,0,0,0,1,1,2);
  context.getSharedPreferences("auto_translation_jobs",0).edit().putString(key,current.json().toString()).commit();
  org.robolectric.android.controller.ActivityController<TranslatorActivity> second=Robolectric.buildActivity(TranslatorActivity.class,launch).setup();
  a=second.get();waitForPage(a);
  String stats=a.stats.getText().toString();
  assertTrue(stats,stats.contains("2 / 2 mục đã xử lý")&&stats.contains("100.0%")&&stats.contains("1 ngoài ngôn ngữ gốc")&&stats.contains("1 giữ nguyên"));
  assertEquals(10000,a.progress.getProgress());
  assertTrue(a.autoStatus.getText().toString().contains("1 ngoài ngôn ngữ gốc"));
  assertEquals(2,ManualDictionary.read(dictionary).size());
  second.pause().stop().destroy();
 }
 @Test public void stopSignalsWorkerBeforeDictionaryMonitorIsReleased()throws Exception{
  Context context=RuntimeEnvironment.getApplication();File root=new File(context.getCacheDir(),"stop-fixture");root.mkdirs();
  Game g=new Game("Stop fixture","RPG Maker MV",root,"index.html");
  AutoTranslationService.Job job=new AutoTranslationService.Job(context,g,"en","vi","yuri-free","",20,Map.of("Hello","Dialogue"),0,false);
  job.session=new LiveTranslationSession(null,"en","vi","yuri-free","","","");
  Thread worker=new Thread(()->{try{Thread.sleep(10000);}catch(InterruptedException expected){}});job.worker=worker;worker.start();
  Thread stopper=new Thread(job::stop);
  synchronized(job){stopper.start();stopper.join(1000);assertFalse("stop must not wait for checkpoint monitor",stopper.isAlive());assertTrue(job.stopped);assertFalse(job.session.enabled);}
  worker.join(1000);assertFalse("worker interrupted",worker.isAlive());
 }
 private boolean hasText(android.view.View view,String wanted){
  if(view instanceof android.widget.TextView&&wanted.contentEquals(((android.widget.TextView)view).getText()))return true;
  if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)if(hasText(group.getChildAt(i),wanted))return true;}
  return false;
 }
 private void waitForPage(TranslatorActivity a)throws Exception{
  for(int i=0;i<200;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();if(a.catalog!=null&&a.visibleCatalog==a.catalog&&!a.viewBuilding&&!a.busy)return;Thread.sleep(20);}
  fail("Workshop did not finish loading: "+a.stats.getText());
 }
}
