package ru.reset.renplay.utils;
import android.content.Context;
import java.io.*;import java.util.*;import org.json.*;
/** Compatibility bridge for the upstream RenPlay native text hook. Only reads
 * the explicitly enabled Yuri dictionary. No network, no model download. */
public final class RenPlayTranslator {
 private static Map<String,String> words=Collections.emptyMap();private static final ArrayDeque<String> queue=new ArrayDeque<>();
 public static synchronized void initializeFromPrefs(Context context){
  words=Collections.emptyMap();queue.clear();
  File f=new File(context.getFilesDir(),"active-dictionary.json");if(!f.isFile()||f.length()>16*1024*1024)return;
  try(FileInputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);JSONObject json=new JSONObject(out.toString("UTF-8"));Map<String,String> map=new HashMap<>();Iterator<String> keys=json.keys();
   while(keys.hasNext()){String original=keys.next();Object val=json.opt(original);if(!(val instanceof String))continue;String translated=(String)val;if(original.isEmpty()||translated.isEmpty()||original.contains("|||")||translated.contains("|||"))continue;Masked a=mask(original),b=mask(translated);if(a.tags.equals(b.tags))map.put(a.text,b.text);}
   words=map;
  }catch(Exception ignored){}
 }
 static final class Masked {String text;List<String> tags=new ArrayList<>();}
 static Masked mask(String s){Masked m=new Masked();StringBuilder out=new StringBuilder();for(int i=0;i<s.length();){char c=s.charAt(i);if(c=='\\'&&i+1<s.length()){out.append(c).append(s.charAt(i+1));i+=2;continue;}if(c=='{'||c=='['){int j=s.indexOf(c=='{'?'}':']',i+1);if(j<0)j=s.length()-1;out.append("XTAG").append(m.tags.size()).append('X');m.tags.add(s.substring(i,j+1));i=j+1;continue;}out.append(c);i++;}m.text=out.toString();return m;}
 public static synchronized void requestTranslation(String text){if(text==null||text.contains("|||")||queue.size()>1024)throw new IllegalArgumentException("Original text");String result=words.get(text);queue.add(text+"|||"+(result==null?text:result)+"|||");}
 public static synchronized String getTranslatedItemsStr(){if(queue.isEmpty())return null;StringBuilder out=new StringBuilder();while(!queue.isEmpty()&&out.length()<262144)out.append(queue.remove());return out.toString();}
 public static synchronized void destroy(){words=Collections.emptyMap();queue.clear();}
}
