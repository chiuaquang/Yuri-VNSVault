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
  for(Iterator<String> it=saved.keys();it.hasNext();){TranslationCore.checkInterrupted();String key=it.next();Object context=saved.get(key);if(!(context instanceof String))return null;if(TranslationCore.safeSource(key,(String)context))result.context.put(key,(String)context);}
  if(result.context.isEmpty())return null;
  if(stamp==file.lastModified()&&len==file.length())rememberCatalog(file,result);
  return result;
 }
 static void rememberCatalog(File file,TranslationCore.Catalog c){
  synchronized(catalogs){catalogs.remove(file.getAbsolutePath());if(file.isFile()&&c.context.size()<=MAX_ROWS&&!c.context.isEmpty())put(catalogs,file,c);}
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
