package yuri.vnsvault.renpy;

import java.text.Normalizer;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.*;

/** Exact keys always win. Whitespace aliases never choose between two distinct sources. */
final class NativeSavedText {
 private final Map<String,String> keys=new ConcurrentHashMap<>();
 private final Map<String,String> displayedEscapes=new ConcurrentHashMap<>();
 // Exact target values, as in a rendered-text cache, prevent a translation
 // from being sent back to the provider when custom screens reuse it.
 private final Map<String,Integer> targets=new ConcurrentHashMap<>();
 private final Map<String,String> targetBySource=new HashMap<>();
 private static final Pattern COSMETIC=Pattern.compile("\\{/?(?:b|i|u|s|plain|color|font|size|outlinecolor)(?:=[^{}\\r\\n]*)?\\}");
 private static final Pattern SPACES=Pattern.compile("[\\s\\p{Z}]+");
 private static String layoutKey(String text){return SPACES.matcher(Normalizer.normalize(text,Normalizer.Form.NFC)).replaceAll(" ").trim();}
 static String key(String text){return layoutKey(strip(text));}
 private static String unescapeDisplay(String text){return text.replace("%%","%").replace("[[","[");}
 private static String strip(String text){return COSMETIC.matcher(text).replaceAll("");}
 private static String forDisplay(String original,String value){if(value==null)return null;if(NativeText.compatibleLayout(original,value))return value;String plain=strip(value);if(original.equals(strip(original))&&NativeText.compatibleLayout(original,plain))return plain;return null;}
 private static void index(Map<String,String> map,String k,String text){if(!k.isEmpty())map.merge(k,text,(a,b)->a.equals(b)?a:"");}
 void add(String text){
  index(keys,key(text),text);
  // The parser stores Ren'Py's script-level literal %% escapes; the text
  // displayable receives a single %. Never change the original dictionary.
  if(text.contains("%%")||text.contains("[["))index(displayedEscapes,key(unescapeDisplay(text)),text);
 }
 synchronized void add(String text,String value){
  add(text);
  String old=targetBySource.remove(text);
  if(old!=null)targets.computeIfPresent(old,(k,count)->count==1?null:count-1);
  if(value!=null&&!text.equals(value)){
   targetBySource.put(text,value);targets.merge(value,1,Integer::sum);
  }
 }
 boolean isTarget(String text){return text!=null&&targets.containsKey(text);}
 synchronized void reset(Map<String,String> source){
  keys.clear();displayedEscapes.clear();targets.clear();targetBySource.clear();
  for(Map.Entry<String,String> e:source.entrySet())add(e.getKey(),e.getValue());
 }
 private String lookupLine(Map<String,String> source,String text){
  String direct=source.get(text);if(direct!=null)return direct;
  String k=key(text),ordinary=keys.get(k),escaped=displayedEscapes.get(k);
  // Only choose one unambiguous alias, including collisions between the
  // script form and a distinct literal display-form entry.
  if(ordinary!=null&&escaped!=null&&!ordinary.equals(escaped))return null;
  if(ordinary!=null&&!ordinary.isEmpty()){
   String value=forDisplay(text,source.get(ordinary));if(value!=null)return value;
  }
  if(escaped==null||escaped.isEmpty())return null;
  String value=source.get(escaped);
  if(value==null||!NativeText.compatibleLayout(escaped,value))return null;
  String decodedSource=unescapeDisplay(escaped),decodedTarget=unescapeDisplay(value);
  // Validate control codes while still escaped: a lone percent followed
  // by prose can look like printf "% d" even though it is literal text.
  if(layoutKey(decodedSource).equals(layoutKey(text)))return decodedTarget;
  if(text.equals(strip(text))&&key(decodedSource).equals(k))return strip(decodedTarget);
  return null;
 }
 String lookup(Map<String,String> source,String text){
  String result=lookupLine(source,text);if(result!=null)return result;
  // Legacy catalogs sometimes store each line of a paragraph individually.
  // Use the complete paragraph only when *every* nonblank line is translated.
  if(text.indexOf('\n')>=0){String[] lines=text.split("\\n",-1);StringJoiner joined=new StringJoiner("\n");boolean changed=false;for(String line:lines){if(line.trim().isEmpty()){joined.add(line);continue;}String val=lookupLine(source,line);if(val==null)return null;joined.add(val);changed|=!line.equals(val);}if(changed)return joined.toString();}
  return null;
 }
}
