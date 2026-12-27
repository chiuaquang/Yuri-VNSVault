package yuri.vnsvault.vn;
import java.io.*;import java.util.*;import org.json.*;

/** Source-only rendered text from the signed Ren'Py companion, separate from static catalog. */
final class RenpyRuntimeCapture {
 static final String CONTEXT="Ren'Py runtime";
 static final int MAX_ROWS=10000, MAX_BYTES=8*1024*1024;
 static File file(File files,String id,String source){UUID.fromString(id);if(!source.equals(TranslationLanguage.normalize(source,true)))throw new IllegalArgumentException("Invalid source");return new File(files,"renpy-runtime/"+id+"-"+source+".json");}
 static boolean approved(String text,String source){return text!=null&&text.length()<=8192&&TranslationCore.safeSource(text,CONTEXT)&&(!"en".equals(source)||RenpySourceFilter.englishScript(text));}
 static synchronized Map<String,String> read(File files,String id,String source)throws Exception{File f=file(files,id,source);Map<String,String> out=new LinkedHashMap<>();if(!f.isFile())return out;if(f.length()>MAX_BYTES)throw new IOException("Runtime catalog too large");JSONObject obj=new JSONObject(TranslationCore.read(f));for(Iterator<String> it=obj.keys();it.hasNext()&&out.size()<MAX_ROWS;){String key=it.next();if(approved(key,source))out.put(key,CONTEXT);}return out;}
 static synchronized void merge(File files,String id,String source,Collection<String> entries)throws Exception{
  if(entries.size()>128)throw new IOException("Runtime batch too large");Map<String,String> saved=read(files,id,source);JSONObject data=new JSONObject(saved);boolean dirty=false;int bytes=data.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8).length;
  for(String text:entries){if(saved.size()>=MAX_ROWS)break;if(!approved(text,source)||saved.containsKey(text))continue;int extra=JSONObject.quote(text).getBytes(java.nio.charset.StandardCharsets.UTF_8).length+64;if(bytes+extra>MAX_BYTES)break;saved.put(text,CONTEXT);data.put(text,CONTEXT);bytes+=extra;dirty=true;}
  if(dirty)yuri.vnsvault.shared.TranslationStorage.write(file(files,id,source),data.toString());
 }
}
