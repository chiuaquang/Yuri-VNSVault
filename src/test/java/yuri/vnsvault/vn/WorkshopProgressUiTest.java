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
 @Test public void automaticLastStockRowPersistsWithoutPreparingAnUnauthorizedProvider()throws Exception{
  Context context=RuntimeEnvironment.getApplication();File root=new File(context.getCacheDir(),"stock-401-fixture");root.mkdirs();
  Game game=new Game("Stock fixture","RPG Maker MV",root,"index.html");
  context.getSharedPreferences("translation",0).edit().putString(game.id+"-source-lang","en").putString(game.id+"-target-lang","vi").commit();
  context.getSharedPreferences("translation_models",0).edit().putString("yuri-free.endpoint","invalid-endpoint").commit();
  String drain="Stole %3 of %1's %2!",translated="Đã lấy %3 %2 của %1!";
  LinkedHashMap<String,String> catalog=new LinkedHashMap<>(),saved=new LinkedHashMap<>();
  for(int i=0;i<11321;i++){String row="Saved dialogue "+i;catalog.put(row,"lang/en/Map001.json/event 401");saved.put(row,"Đã dịch "+i);}
  catalog.put(drain,"lang/en/System.json/terms/messages/enemyDrain");
  AutoTranslationService.Job job=new AutoTranslationService.Job(context,game,"en","vi","yuri-free","",20,catalog,0,false);
  ManualDictionary.mergeMissing(job.file,saved);
  job.run();
  assertNull("no provider session for the only missing local row",job.session);
  assertEquals("complete",job.snapshot.state);assertEquals(11322,job.snapshot.done);
  Map<String,String> result=ManualDictionary.read(job.file);assertEquals(11322,result.size());assertEquals(translated,result.get(drain));
  for(Map.Entry<String,String> e:saved.entrySet())assertEquals(e.getValue(),result.get(e.getKey()));
 }
 @Test public void automaticLocalStockStaysSavedEvenWhenOtherRowsCannotAuthenticate()throws Exception{
  Context context=RuntimeEnvironment.getApplication();File root=new File(context.getCacheDir(),"stock-mixed-401-fixture");root.mkdirs();
  Game game=new Game("Mixed stock fixture","RPG Maker MV",root,"index.html");
  context.getSharedPreferences("translation_models",0).edit().putString("yuri-free.endpoint","invalid-endpoint").commit();
  String drain="Stole %3 of %1's %2!",old="Hello there",other="Open the door.";
  Map<String,String> catalog=Map.of(old,"lang/en/Map001.json/event 401",drain,"lang/en/System.json/terms/messages/enemyDrain",other,"lang/en/Map001.json/event 401");
  AutoTranslationService.Job job=new AutoTranslationService.Job(context,game,"en","vi","yuri-free","",20,catalog,0,false);
  ManualDictionary.mergeMissing(job.file,Map.of(old,"Xin chào"));
  job.run();
  assertEquals("incomplete",job.snapshot.state);assertEquals(2,job.snapshot.done);
  Map<String,String> result=ManualDictionary.read(job.file);assertEquals("Đã lấy %3 %2 của %1!",result.get(drain));assertEquals("Xin chào",result.get(old));assertFalse(result.containsKey(other));
 }
 @Test public void largeWorkshopPageButtonsRenderSynchronouslyAndReuseCards()throws Exception{
  Context context=RuntimeEnvironment.getApplication();File root=new File(context.getCacheDir(),"large-workshop-index");root.mkdirs();
  Game g=new Game("Large fixture","RPG Maker MV",root,"index.html");
  context.getSharedPreferences("translation",0).edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
  JSONObject catalog=new JSONObject();for(int i=0;i<11322;i++)catalog.put("Visible dialogue number "+i,"Map001.json/event 401");
  Map<String,String> saved=new LinkedHashMap<>();for(int i=0;i<25;i++)saved.put("Visible dialogue number "+i,"Câu đã dịch "+i);
  ManualDictionary.mergeMissing(AssistConfig.dictionaryFile(context,g),saved);
  yuri.vnsvault.shared.TranslationStorage.write(WorkshopCache.catalogFile(context.getFilesDir(),g.id,g.engine,"en"),catalog.toString());
  Intent launch=new Intent(context,TranslatorActivity.class).putExtra("game",g.json().toString());
  org.robolectric.android.controller.ActivityController<TranslatorActivity> controller=Robolectric.buildActivity(TranslatorActivity.class,launch).setup();
  TranslatorActivity a=controller.get();waitForIndexedPage(a);
  assertEquals(11322,a.pageIndex.matches);assertEquals("Trang 1 / 567",a.pageTitle.getText().toString());assertEquals(20,a.pageRows.size());
  WorkshopPage.Index same=a.pageIndex;TranslatorActivity.PageRow first=a.pageRows.get(0);long revision=a.viewRevision;
  android.view.View next=findText(a.findViewById(android.R.id.content),"Trang sau ›"),previous=findText(a.findViewById(android.R.id.content),"‹ Trang trước");
  assertNotNull(next);assertNotNull(previous);
  // A background refresh must not block the actual navigation controls.
  a.viewBuilding=true;
  for(int i=1;i<=5;i++){assertTrue(next.performClick());assertEquals(i,a.page);assertEquals("Trang "+(i+1)+" / 567",a.pageTitle.getText().toString());assertEquals(same.page(i).rows.get(0),a.pageRows.get(0).key);assertSame(first,a.pageRows.get(0));assertSame(same,a.pageIndex);assertEquals(revision,a.viewRevision);}
  assertTrue(previous.performClick());assertEquals(4,a.page);assertSame(first,a.pageRows.get(0));
  a.page=565;assertTrue(next.performClick());assertEquals(566,a.page);assertEquals("Trang 567 / 567",a.pageTitle.getText().toString());assertEquals(android.view.View.GONE,a.pageRows.get(19).box.getVisibility());
  assertTrue(next.performClick());assertEquals(566,a.page);
  // Toggle the existing missing-only switch with the worker deliberately busy.
  a.missingFilter.performClick();assertTrue("actual Switch changed to checked",a.missingFilter.isChecked());assertTrue("missing-only listener executed synchronously",a.missingOnly);assertEquals(11297,a.pageIndex.matches);assertEquals(0,a.page);assertSame(first,a.pageRows.get(0));assertEquals(revision,a.viewRevision);
  for(String key:a.pageIndex.page(0).rows)assertFalse(saved.containsKey(key));
  a.missingFilter.performClick();assertFalse("actual Switch changed to unchecked",a.missingFilter.isChecked());assertFalse("missing-only listener executed synchronously",a.missingOnly);assertEquals(11322,a.pageIndex.matches);assertEquals(0,a.page);assertEquals(revision,a.viewRevision);
  a.viewBuilding=false;
  a.search.setText("Visible dialogue number 11321");waitForIndexedPage(a);assertEquals(1,a.pageIndex.matches);assertEquals("Trang 1 / 1",a.pageTitle.getText().toString());assertEquals("Visible dialogue number 11321",a.pageRows.get(0).key);assertEquals(android.view.View.GONE,a.pageRows.get(1).box.getVisibility());
  controller.pause().stop().destroy();
 }
 private void waitForIndexedPage(TranslatorActivity a)throws Exception{
  for(int i=0;i<400;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();if(a.indexMatches()&&!a.viewBuilding&&!a.busy)return;Thread.sleep(20);}
  fail("Workshop index did not finish: "+a.stats.getText());
 }
 private android.view.View findText(android.view.View view,String wanted){
  if(view instanceof android.widget.TextView&&wanted.contentEquals(((android.widget.TextView)view).getText()))return view;
  if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++){android.view.View found=findText(group.getChildAt(i),wanted);if(found!=null)return found;}}
  return null;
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
