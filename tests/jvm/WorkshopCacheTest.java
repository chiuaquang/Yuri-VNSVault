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
  TranslationCore.Catalog mvCache=WorkshopCache.readCompatible(dir,"mv-old","RPG Maker MV","auto");
  check(mvCache.context.size()==2&&mvCache.rejected.size()==2,"MV old cache retains visible dialogue/speaker and blocks scripts/face assets");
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
  check(search.matches==1&&search.rows.get(0).equals("Dialogue number 79999"),"Search includes translation; no full result list");
 }
}
