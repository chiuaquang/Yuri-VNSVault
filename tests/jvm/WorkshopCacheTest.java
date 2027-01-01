package yuri.vnsvault.vn;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import org.json.JSONObject;
public final class WorkshopCacheTest{
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);System.out.println("PASS "+label);}
 public static void main(String[] args)throws Exception{
  File dir=Files.createTempDirectory("workshop-cache").toFile(),f=new File(dir,"catalog.json");
  Files.write(f.toPath(),new JSONObject().put("First line","Map001.json/0/event 401").toString().getBytes("UTF-8"));
  TranslationCore.Catalog a=WorkshopCache.readCatalog(f),b=WorkshopCache.readCatalog(f);
  check(a==b&&a.context.size()==1,"Repeated workshop opening reuses parsed saved catalog");
  Files.write(f.toPath(),new JSONObject().put("First line","Map001.json/0/event 401").put("Another line","Map002.json/1/event 401").toString().getBytes("UTF-8"));
  check(WorkshopCache.readCatalog(f)!=a&&WorkshopCache.readCatalog(f).context.size()==2,"Changed cache is read again");
  File d=new File(dir,"dictionary.json");Files.write(d.toPath(),new JSONObject().put("First line","Dòng đầu tiên").toString().getBytes("UTF-8"));
  Map<String,String> first=WorkshopCache.readDictionary(d),again=WorkshopCache.readDictionary(d);
  check(first==again&&first.get("First line").equals("Dòng đầu tiên"),"Valid dictionary reused without reparsing");
  ManualDictionary.update(d,"First line","Lời thoại đầu");check("Lời thoại đầu".equals(WorkshopCache.readDictionary(d).get("First line")),"Manual edits invalidate cached dictionary");
  File old=new File(dir,"catalog-v4/game-old.json");
  old.getParentFile().mkdirs();
  String oldJson=new JSONObject().put("First line","Map001.rvdata2/0/event 401")
    .put("Another line","Map001.rvdata2/1/event 401")
    .put("Internal comment","Map001.rvdata2/2/event 108")
    .put("Face asset","Map001.rvdata2/3/event 101")
    .put("Internal map","MapInfos.rvdata2/0/@name")
    .put("こんにちは","Map002.rvdata2/0/event 401")
    .put("Look at [name]","Map001.rvdata2/4/event 401").toString();
  Files.write(old.toPath(),oldJson.getBytes("UTF-8"));
  TranslationCore.Catalog upgraded=WorkshopCache.readCompatible(dir,"game-old","RPG Maker VX Ace","en");
  check(upgraded.migrated&&upgraded.context.size()==3&&upgraded.rejected.size()==4,"Old v4 cache migrates without game directory; filters unsafe context and foreign dialogue");
  check(WorkshopCache.catalogFile(dir,"game-old","RPG Maker VX Ace","en").isFile()&&new String(Files.readAllBytes(old.toPath()),"UTF-8").equals(oldJson),"Legacy cache preserved and new cache available");
  File oldDict=TranslationLanguage.dictionary(dir,"game-old","auto","vi");oldDict.getParentFile().mkdirs();
  Files.write(oldDict.toPath(),new JSONObject().put("First line","Dòng cũ").put("Another line","Câu khác").put("Internal comment","Bình luận nội bộ").put("Look at [name]","Nhìn [name]").toString().getBytes("UTF-8"));
  File newDict=TranslationLanguage.dictionary(dir,"game-old","en","vi");
  ManualDictionary.update(newDict,"First line","Đã hiệu đính");
  WorkshopCache.migrateEnglishProgress(dir,"game-old",upgraded,newDict);
  Map<String,String> merged=ManualDictionary.read(newDict);
  check(merged.size()==3&&"Đã hiệu đính".equals(merged.get("First line"))&&!merged.containsKey("Internal comment")&&"Nhìn [name]".equals(merged.get("Look at [name]")),"Progress copied only for approved matching keys, preserving reviewed manual edits and placeholders");
  TranslationCore.Catalog reopened=WorkshopCache.readCompatible(dir,"game-old","RPG Maker VX Ace","en");
  check(!reopened.migrated&&reopened.rejected.contains("Internal comment")&&reopened==WorkshopCache.readCompatible(dir,"game-old","RPG Maker VX Ace","en"),"Reopen reuses filtered migrated catalog and keeps excluded keys");
  File mv=new File(dir,"catalog-v2/mv-old.json");mv.getParentFile().mkdirs();
  Files.write(mv.toPath(),new JSONObject().put("Start game","Map001.json/event 401/0").put("Not a dialogue","Map001.json/event 355/0").put("Face name","Map001.json/event 101/0").put("Speaker name","Map001.json/event 101/4").toString().getBytes("UTF-8"));
  check(WorkshopCache.readCompatible(dir,"mv-old","RPG Maker MV","auto")==null&&mv.isFile(),"Old MV root-only catalog triggers source-aware rescan and stays on disk");
  TranslationCore.Catalog mvCache=WorkshopCache.readCatalog(mv);
  check(mvCache.context.size()==2&&mvCache.rejected.size()==2,"MV legacy cache parser still blocks scripts/face assets");
  check(!WorkshopCache.catalogFile(dir,"mv-old","RPG Maker MV","auto").equals(WorkshopCache.catalogFile(dir,"mv-old","RPG Maker MV","en")),"MV cache is scoped to source language");
  File renOld=new File(dir,"catalog-v5/ren-en.json");renOld.getParentFile().mkdirs();
  Files.write(renOld.toPath(),new JSONObject().put("Truncated phrase","tl/english/script.rpy:9").toString().getBytes("UTF-8"));
  File renDict=TranslationLanguage.dictionary(dir,"ren","en","vi");ManualDictionary.update(renDict,"Previously translated phrase","Câu đã dịch");
  check(WorkshopCache.readCompatible(dir,"ren","Ren'Py","en")==null,"Old RenPy parser catalog triggers one re-extraction instead of preserving truncated source");
  check(ManualDictionary.read(renDict).get("Previously translated phrase").equals("Câu đã dịch"),"RenPy cache migration does not delete existing translations");
  File renNew=WorkshopCache.catalogFile(dir,"ren","Ren'Py","en");renNew.getParentFile().mkdirs();Files.write(renNew.toPath(),new JSONObject().put("Complete phrase now","tl/english/script.rpy:9").toString().getBytes("UTF-8"));
  check(WorkshopCache.readCompatible(dir,"ren","Ren'Py","en")==WorkshopCache.readCompatible(dir,"ren","Ren'Py","en"),"Once rebuilt, new RenPy catalog reuses cache on repeat openings");
  String runtimeId=UUID.randomUUID().toString();
  RenpyRuntimeCapture.merge(dir,runtimeId,"en",Arrays.asList("Previously unseen visible dialogue.","$invalid_code"));
  TranslationCore.Catalog staticCatalog=new TranslationCore.Catalog();staticCatalog.context.put("Previously extracted text.","tl/english/chapter.rpy:7");
  TranslationCore.Catalog refreshed=WorkshopCache.withRenpyRuntime(dir,runtimeId,"Ren'Py","en",staticCatalog);
  check(refreshed.context.size()==2&&refreshed.context.containsKey("Previously unseen visible dialogue.")&&staticCatalog.context.size()==1,"Stored visible RenPy text merges into reused catalog without altering cached snapshot");
  check(WorkshopCache.withRenpyRuntime(dir,runtimeId,"Ren'Py","ja",staticCatalog).context.size()==1,"Runtime capture stays scoped to selected source language");
  LinkedHashMap<String,String> c=new LinkedHashMap<>(),dict=new LinkedHashMap<>();for(int i=0;i<100003;i++){String key="Dialogue number "+i;c.put(key,"Map001.json");if(i<80000)dict.put(key,"Câu đã dịch "+i);}
  dict.put("Extra dialogue","Một dòng khác");
  WorkshopPage.Result page=WorkshopPage.build(c,dict,"",999999,true,(x,y)->true);
  check(page.rows.size()==4&&page.page==5000&&page.done==80000&&page.total==100003,"100k rows: bounded final page, preserved translated count");
  WorkshopPage.Result search=WorkshopPage.build(c,dict,"Câu đã dịch 79999",0,true,(x,y)->true);
  check(search.matches==1&&search.rows.get(0).equals("Dialogue number 79999"),"Search includes translation without rescanning on later pages");
  // Navigation reuses references into an immutable key index, not a fresh
  // 100k-entry scan. Also reuse the validated source across search/refresh.
  java.util.concurrent.atomic.AtomicInteger inspected=new java.util.concurrent.atomic.AtomicInteger();
  java.util.function.BiPredicate<String,String> counted=(x,y)->{inspected.incrementAndGet();return true;};
  WorkshopPage.SourceIndex approved=WorkshopPage.source(c,counted);
  WorkshopPage.Index index=WorkshopPage.index(approved,c,dict,"",true,counted,Collections.emptySet(),false);
  int afterIndex=inspected.get();long started=System.nanoTime();
  for(int i=0;i<10000;i++){int requested=i%5001;WorkshopPage.Result visible=index.page(requested);if(visible.page!=requested||visible.rows.size()!=(requested==5000?4:20))throw new AssertionError("wrong indexed page");}
  long elapsed=System.nanoTime()-started;
  check(inspected.get()==afterIndex&&afterIndex==100004,"10k cached page changes across 100k rows, zero source rescans");
  System.out.printf(java.util.Locale.ROOT,"BENCH cached page slices 10000: %.3f ms%n",elapsed/1e6);
  check(index.page(-1).page==0&&index.page(Integer.MAX_VALUE).rows.size()==4,"Index clamps page bounds");
  long flipStarted=System.nanoTime();for(int i=0;i<10000;i++){WorkshopPage.Index visible=index.select(i%2==0);if(visible.matches!=(i%2==0?20003:100004))throw new AssertionError("incorrect filter index");}
  check(inspected.get()==afterIndex&&index.select(true).page(0).rows.get(0).equals("Dialogue number 80000"),"10k missing-only filter toggles: correct results and zero source rescans");
  System.out.printf(java.util.Locale.ROOT,"BENCH cached filter toggles 10000: %.3f ms%n",(System.nanoTime()-flipStarted)/1e6);
  WorkshopPage.Index searchIndex=WorkshopPage.index(approved,c,dict,"Câu đã dịch 79999",true,counted,Collections.emptySet(),false);
  check(searchIndex.page(0).rows.equals(Collections.singletonList("Dialogue number 79999"))&&inspected.get()==afterIndex+1,"Search refresh reuses approved catalog and checks only dictionary-only entries");
  dict.put("Dialogue number 80000","Câu đã dịch mới");
  WorkshopPage.Index refreshedIndex=WorkshopPage.index(approved,c,dict,"",true,counted,Collections.emptySet(),true);
  check(refreshedIndex.done==80001&&refreshedIndex.page(0).rows.get(0).equals("Dialogue number 80001"),"Updated dictionary refreshes missing-only index without stale rows");
  // Reproduce the two different counts seen in a completed 19k-row MV job.
  LinkedHashMap<String,String> gameRows=new LinkedHashMap<>(),savedRows=new LinkedHashMap<>();
  Set<String> excluded=new HashSet<>();
  for(int i=0;i<19322;i++){String key="Game dialogue "+i;gameRows.put(key,"Map001.json");if(i<19277)savedRows.put(key,i<1250?key:"Câu đã dịch "+i);else excluded.add(key);}
  File pair=TranslationLanguage.dictionary(dir,"yukine-fixture","en","vi");
  WorkshopPage.saveSourceSkips(pair,excluded);
  Set<String> restored=WorkshopPage.readSourceSkips(pair);
  check(restored.equals(excluded)&&!pair.exists(),"Source skips persist separately; no fake dictionary entries");
  WorkshopPage.Result finished=WorkshopPage.build(gameRows,savedRows,"",0,false,(x,y)->true,restored);
  check(finished.done==19277&&finished.total==19277&&finished.excluded==45&&finished.unchanged==1250&&WorkshopPage.percent(finished.done,finished.total,finished.excluded)==100,"Exact 19277/19322 discrepancy: completed eligible rows 100%; 45 excluded separately");
  WorkshopPage.Result legacy=WorkshopPage.build(gameRows,savedRows,"",0,false,(x,y)->true);
  check(legacy.total==19322&&legacy.done==19277&&legacy.excluded==0&&WorkshopPage.percent(legacy.done,legacy.total,0)<100,"Legacy counters alone never mark unknown missing rows as skipped");
  check(WorkshopPage.readSourceSkips(TranslationLanguage.dictionary(dir,"yukine-fixture","auto","vi")).isEmpty()&&WorkshopPage.readSourceSkips(TranslationLanguage.dictionary(dir,"yukine-fixture","en","ja")).isEmpty(),"Source skips isolated by game and language pair");
  String excludedKey="Game dialogue 19277";savedRows.put(excludedKey,"Câu hiệu đính");
  WorkshopPage.Result edited=WorkshopPage.build(gameRows,savedRows,"",0,false,(x,y)->true,restored);
  check(edited.done==19278&&edited.total==19278&&edited.excluded==44,"Manual or live translation takes precedence over earlier language skip");
  gameRows.put("New missing dialogue","Map002.json");gameRows.put("100 + textSize * 10","Plugin");
  WorkshopPage.Result next=WorkshopPage.build(gameRows,savedRows,"",0,false,(x,y)->!x.startsWith("100 +"),restored);
  check(next.total-next.done==1&&next.excluded==44&&WorkshopPage.percent(next.done,next.total,next.excluded)<100,"New missing text stays pending; technical formula never counted or translated");
  WorkshopPage.Result missing=WorkshopPage.build(gameRows,savedRows,"",0,true,(x,y)->!x.startsWith("100 +"),restored,true);
  check(missing.matches==1&&missing.rows.equals(Collections.singletonList("New missing dialogue"))&&missing.done==next.done&&missing.total==next.total,"Missing-only filter excludes saved and foreign rows without changing progress");
  WorkshopPage.Result allSkipped=WorkshopPage.build(Collections.singletonMap("Foreign text","Map"),Collections.emptyMap(),"",0,false,(x,y)->true,Collections.singleton("Foreign text"));
  check(allSkipped.total==0&&allSkipped.done==0&&allSkipped.excluded==1&&WorkshopPage.percent(0,0,1)==100&&WorkshopPage.percent(0,0,0)==0,"Entirely foreign catalog reports no eligible rows; empty scan stays zero");

  Set<String> reclassified=new HashSet<>();int[] classificationRequests={0};
  AutoTranslationQueue.Result retried=AutoTranslationQueue.run(gameRows.keySet().stream().filter(x->!x.startsWith("100 +")&&!x.equals("New missing dialogue")).toList(),1,lines->{
   String line=lines.get(0);if(savedRows.containsKey(line))throw new AssertionError("Already saved row was requested again");
   classificationRequests[0]++;reclassified.add(line);return Collections.singletonList(null);
  },new AutoTranslationQueue.Store(){public boolean has(String line){return savedRows.containsKey(line)||reclassified.contains(line);}public void accept(Map<String,String> result){throw new AssertionError("Excluded text must not be saved as translation");}},
  new AutoTranslationQueue.Control(){public void await(){}public void backoff(long delay,String reason){throw new AssertionError("Language skip is not a provider failure");}public void report(int retries,int failed,String reason){}});
  check(retried.remaining==0&&classificationRequests[0]==44&&reclassified.size()==44,"Explicit retry visits only missing text; detected foreign rows never enter dictionary");

 }
}
