package yuri.vnsvault.vn;

import java.util.*;

/** Bounded saved-dictionary rewrite candidates; source keys and control tokens never change. */
final class YuriChatRewrite {
 static final int LIMIT=100, BATCH=16, MAX_ROW=1200;
 static LinkedHashMap<String,String> select(Map<String,String> source,String filter,int limit){
  LinkedHashMap<String,String> out=new LinkedHashMap<>();String q=filter==null?"":filter.trim().toLowerCase(Locale.ROOT);
  for(Map.Entry<String,String> e:source.entrySet()){
   String key=e.getKey(),value=e.getValue();if(value==null||value.length()>MAX_ROW||!TranslationCore.useful(value)||!TranslationCore.valid(key,value))continue;
   if(!q.isEmpty()&&!value.toLowerCase(Locale.ROOT).contains(q)&&!key.toLowerCase(Locale.ROOT).contains(q))continue;
   out.put(key,value);if(out.size()>=Math.max(1,Math.min(LIMIT,limit)))break;
  }
  return out;
 }
 static LinkedHashMap<String,String> changed(Map<String,String> before,List<String> result)throws java.io.IOException{
  if(result==null||result.size()!=before.size())throw new java.io.IOException("AI trả sai số câu");LinkedHashMap<String,String> out=new LinkedHashMap<>();int i=0;
  for(Map.Entry<String,String> e:before.entrySet()){
   String value=result.get(i++);if(value==null||value.equals(e.getValue())||!TranslationCore.valid(e.getKey(),value)||!TranslationCore.valid(e.getValue(),value))continue;
   try{ManualDictionary.requireValid(e.getKey(),value);}catch(java.io.IOException unsafe){continue;}
   out.put(e.getKey(),value);
  }
  return out;
 }
 private YuriChatRewrite(){}
}
