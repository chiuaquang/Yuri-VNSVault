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
  LinkedHashMap<String,String> c=new LinkedHashMap<>(),dict=new LinkedHashMap<>();for(int i=0;i<100003;i++){String key="Dialogue number "+i;c.put(key,"Map001.json");if(i<80000)dict.put(key,"Câu đã dịch "+i);}
  dict.put("Extra dialogue","Một dòng khác");
  WorkshopPage.Result page=WorkshopPage.build(c,dict,"",999999,true,(x,y)->true);
  check(page.rows.size()==4&&page.page==5000&&page.done==80000&&page.total==100003,"100k rows: bounded final page, preserved translated count");
  WorkshopPage.Result search=WorkshopPage.build(c,dict,"Câu đã dịch 79999",0,true,(x,y)->true);
  check(search.matches==1&&search.rows.get(0).equals("Dialogue number 79999"),"Search includes translation; no full result list");
 }
}
