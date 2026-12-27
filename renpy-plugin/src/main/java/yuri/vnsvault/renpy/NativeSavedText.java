package yuri.vnsvault.renpy;

import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.*;

/** Exact keys always win. Whitespace aliases never choose between two distinct sources. */
final class NativeSavedText {
 private final Map<String,String> keys=new ConcurrentHashMap<>();
 private static final Pattern COSMETIC=Pattern.compile("\\{/?(?:b|i|u|s|plain|color|font|size|outlinecolor)(?:=[^{}\\r\\n]*)?\\}");
 private static final Pattern SPACES=Pattern.compile("[\\s\\p{Z}]+");
 static String key(String text){return SPACES.matcher(Normalizer.normalize(strip(text),Normalizer.Form.NFC)).replaceAll(" ").trim();}
 private static String strip(String text){return COSMETIC.matcher(text).replaceAll("");}
 private static String forDisplay(String original,String value){if(value==null)return null;if(NativeText.compatibleLayout(original,value))return value;String plain=strip(value);if(original.equals(strip(original))&&NativeText.compatibleLayout(original,plain))return plain;return null;}
 void add(String text){String k=key(text);if(!k.isEmpty())keys.merge(k,text,(a,b)->a.equals(b)?a:"");}
 void reset(Map<String,String> source){keys.clear();for(String text:source.keySet())add(text);}
 String lookup(Map<String,String> source,String text){
  String direct=source.get(text);if(direct!=null)return direct;
  String aliased=keys.get(key(text));if(aliased!=null&&!aliased.isEmpty()){
   String value=source.get(aliased);
   // The normalized comparison must not change tags/variables. Line endings
   // are display whitespace, not game syntax, but all other tokens must match.
   String displayed=forDisplay(text,value);if(displayed!=null)return displayed;
  }
  // Legacy catalogs sometimes store each line of a paragraph individually.
  // Use the complete paragraph only when *every* nonblank line is translated.
  if(text.indexOf('\n')>=0){String[] lines=text.split("\\n",-1);StringJoiner joined=new StringJoiner("\n");boolean changed=false;for(String line:lines){if(line.trim().isEmpty()){joined.add(line);continue;}String val=source.get(line);if(val==null){String k=keys.get(key(line));if(k!=null&&!k.isEmpty())val=source.get(k);}val=forDisplay(line,val);if(val==null)return null;joined.add(val);changed|=!line.equals(val);}if(changed)return joined.toString();}
  return null;
 }
}
