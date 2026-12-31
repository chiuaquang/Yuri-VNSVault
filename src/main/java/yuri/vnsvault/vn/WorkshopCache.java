package yuri.vnsvault.vn;

import java.io.File;
import java.util.*;
import org.json.JSONObject;

/** Two small process-local caches backed by existing private catalog/dictionary
 * files. Only callers on workers perform file reads. Catalogs are read-only
 * after publication; explicitly rescanning replaces the cached instance. */
final class WorkshopCache {
 private static final int MAX_ROWS=100000;
 private static final class Entry<T> {
  final long stamp,size;
  final T value;
  Entry(File f,T v){stamp=f.lastModified();size=f.length();value=v;}
  boolean matches(File f){return f.isFile()&&stamp==f.lastModified()&&size==f.length();}
 }
 private static final LinkedHashMap<String,Entry<TranslationCore.Catalog>> catalogs=new LinkedHashMap<>(4,.75f,true);
 private static final LinkedHashMap<String,Entry<TranslationCore.Catalog>> compatibleCatalogs=new LinkedHashMap<>(4,.75f,true);
 private static final LinkedHashMap<String,Entry<Map<String,String>>> dictionaries=new LinkedHashMap<>(4,.75f,true);
 private static <T> void put(LinkedHashMap<String,Entry<T>> m,File f,T value){
  m.put(f.getAbsolutePath(),new Entry<>(f,value));
  while(m.size()>2)m.remove(m.keySet().iterator().next());
 }
 static TranslationCore.Catalog readCatalog(File file)throws Exception{
  if(!file.isFile())return null;
  synchronized(catalogs){Entry<TranslationCore.Catalog> e=catalogs.get(file.getAbsolutePath());if(e!=null&&e.matches(file))return e.value;}
  long stamp=file.lastModified(),len=file.length();
  JSONObject saved=new JSONObject(TranslationCore.read(file));TranslationCore.Catalog result=new TranslationCore.Catalog();
  for(Iterator<String> it=saved.keys();it.hasNext();){TranslationCore.checkInterrupted();String key=it.next();Object context=saved.get(key);if(!(context instanceof String))return null;if(TranslationCore.safeSource(key,(String)context))result.context.put(key,(String)context);else result.rejected.add(key);}
  if(result.context.isEmpty()&&result.rejected.isEmpty())return null;
  if(stamp==file.lastModified()&&len==file.length())rememberCatalog(file,result);
  return result;
 }
 /** Reuse the current or any known previous extraction schema. The legacy
  * JSON is source -> context metadata in every supported version. Preserve
  * the original cache on disk; revalidate with today's safety rules. */
 static File catalogFile(File files,String id,String engine,String source){
  boolean mv=engine.startsWith("RPG Maker M"),pair=mv||engine.startsWith("Ren'Py")||Game.rgss(engine);
  return new File(files,(mv?"catalog-mv-v2/":engine.startsWith("Ren'Py")?"catalog-renpy-v8/":engine.equals("RPG Maker 2000/2003")?"catalog-easyrpg-v1/":engine.equals("NScripter")?"catalog-ons-v1/":engine.equals("TyranoScript")?"catalog-tyrano-v2/":"catalog-v5/")+id+(pair?"-"+source:"")+".json");
 }
 static TranslationCore.Catalog readCompatible(File files,String id,String engine,String source)throws Exception{
  File target=catalogFile(files,id,engine,source);
  synchronized(compatibleCatalogs){Entry<TranslationCore.Catalog> entry=compatibleCatalogs.get(target.getAbsolutePath());if(entry!=null&&entry.matches(target))return entry.value;}
  boolean renpy=engine.startsWith("Ren'Py"),rgss=Game.rgss(engine);
  List<File> choices=new ArrayList<>();choices.add(target);
  for(String folder:(renpy||engine.startsWith("RPG Maker M")||engine.equals("RPG Maker 2000/2003")||engine.equals("NScripter")||engine.equals("TyranoScript"))?new String[0]:new String[]{"catalog-v4","catalog-v3","catalog-v2","catalog-v1","catalog"}){
   if(renpy||rgss)choices.add(new File(files,folder+"/"+id+"-"+source+".json"));
   if(!renpy||source.equals("en")||source.equals("auto"))choices.add(new File(files,folder+"/"+id+".json"));
  }
  for(File f:choices){
   if(!f.isFile())continue;
   try{
    TranslationCore.Catalog parsed=readCatalog(f);if(parsed==null)continue;
    TranslationCore.Catalog safe=new TranslationCore.Catalog();safe.rejected.addAll(parsed.rejected);
    for(Map.Entry<String,String> row:parsed.context.entrySet()){
     TranslationCore.checkInterrupted();
     if((renpy||rgss)&&"en".equals(source)&&!(renpy&&row.getValue().startsWith("tl/english/")?RenpySourceFilter.designatedEnglish(row.getKey()):RenpySourceFilter.englishScript(row.getKey())))safe.rejected.add(row.getKey());
     else safe.context.put(row.getKey(),row.getValue());
    }
    // Copy *validated structured data*, including excluded context metadata,
    // so excluded legacy rows cannot reappear as context-free dictionary extras.
    // No rewriting of source game, and no destructive migration of old files.
    if(!f.equals(target)){
     safe.migrated=true;
     try{yuri.vnsvault.shared.TranslationStorage.write(target,TranslationCore.read(f));rememberCatalog(target,parsed);}catch(Exception ignored){}
    }
    if(target.isFile()&&safe.context.size()+safe.rejected.size()<=MAX_ROWS)synchronized(compatibleCatalogs){
     // Do not cache a migration flag: only the first caller should copy progress.
     if(!safe.migrated)put(compatibleCatalogs,target,safe);
    }
    return safe;
   }catch(java.util.concurrent.CancellationException e){throw e;}
   catch(Exception ignored){/* malformed newest data: try compatible old cache */}
  }
  return null;
 }
 /** Runtime captures are separately persisted and refreshed on every open,
  * including valid static catalogs. Never mutate shared cached instances. */
 static TranslationCore.Catalog withRenpyRuntime(File files,String id,String engine,String source,TranslationCore.Catalog catalog){
  if(!engine.startsWith("Ren'Py")||catalog==null)return catalog;
  Map<String,String> rows;try{rows=RenpyRuntimeCapture.read(files,id,source);}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){return catalog;}
  if(rows.isEmpty())return catalog;
  TranslationCore.Catalog merged=new TranslationCore.Catalog();merged.context.putAll(catalog.context);merged.errors.addAll(catalog.errors);merged.rejected.addAll(catalog.rejected);merged.migrated=catalog.migrated;
  for(Map.Entry<String,String> row:rows.entrySet()){
   TranslationCore.checkInterrupted();String text=row.getKey();
   if(TranslationCore.safeSource(text,row.getValue())&&(!"en".equals(source)||RenpySourceFilter.englishScript(text))&&!merged.rejected.contains(text))merged.context.putIfAbsent(text,row.getValue());
  }return merged;
 }
 static void migrateRenpyLiteralProgress(TranslationCore.Catalog catalog,File dictionary)throws Exception{
  Map<String,String> existing=readDictionary(dictionary);if(existing.isEmpty())return;
  Map<String,String> recovered=new LinkedHashMap<>();
  for(String key:catalog.context.keySet()){TranslationCore.checkInterrupted();if(existing.containsKey(key))continue;
   for(char quote:new char[]{'"','\''}){String raw=RenpyLocalization.encode(key,quote);String old=existing.get(raw);if(old==null)continue;String translated=RenpyLocalization.decode(old);if(TranslationCore.valid(key,translated)){recovered.put(key,translated);break;}}
  }if(!recovered.isEmpty())ManualDictionary.mergeMissing(dictionary,recovered);
 }
 static void migrateEnglishProgress(File files,String id,TranslationCore.Catalog catalog,File dictionary)throws Exception{
  // Earlier installations could use Auto -> Vietnamese and later default to
  // English. Copy only matching approved English keys, never overwrite edits.
  File legacy=TranslationLanguage.dictionary(files,id,"auto","vi");
  if(legacy.equals(dictionary)||!legacy.isFile())return;
  LinkedHashMap<String,String> compatible=new LinkedHashMap<>();
  for(Map.Entry<String,String> row:readDictionary(legacy).entrySet())
   if(catalog.context.containsKey(row.getKey())&&RenpySourceFilter.englishScript(row.getKey())&&!catalog.rejected.contains(row.getKey()))compatible.put(row.getKey(),row.getValue());
  if(!compatible.isEmpty())ManualDictionary.mergeMissing(dictionary,compatible);
 }
 static void rememberCatalog(File file,TranslationCore.Catalog c){
  synchronized(compatibleCatalogs){compatibleCatalogs.remove(file.getAbsolutePath());}
  synchronized(catalogs){catalogs.remove(file.getAbsolutePath());if(file.isFile()&&c.context.size()+c.rejected.size()<=MAX_ROWS&&(!c.context.isEmpty()||!c.rejected.isEmpty()))put(catalogs,file,c);}
 }
 static void invalidateDictionary(File file){synchronized(dictionaries){dictionaries.remove(file.getAbsolutePath());}}
 static Map<String,String> readDictionary(File file)throws Exception{
  if(!file.isFile())return Collections.emptyMap();
  synchronized(dictionaries){Entry<Map<String,String>> e=dictionaries.get(file.getAbsolutePath());if(e!=null&&e.matches(file))return e.value;}
  long stamp=file.lastModified(),len=file.length();
  Map<String,String> rows=Collections.unmodifiableMap(ManualDictionary.read(file));
  synchronized(dictionaries){if(stamp==file.lastModified()&&len==file.length()&&rows.size()<=MAX_ROWS)put(dictionaries,file,rows);}
  return rows;
 }
}
