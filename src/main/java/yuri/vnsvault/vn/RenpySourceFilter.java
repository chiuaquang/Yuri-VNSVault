package yuri.vnsvault.vn;
import java.util.*;
/** Preserve English dialogue, reject obvious foreign scripts and confidently identified foreign prose. */
final class RenpySourceFilter {
 interface Detector{String language(String text)throws Exception;}
 static String visible(String text){
  return TranslationCore.PROTECTED.matcher(text).replaceAll(" ").replaceAll("\\\\[nrt]"," ").trim();
 }
 static boolean designatedEnglish(String text){
  String s=visible(text);boolean latin=false;
  for(int i=0;i<s.length();){int cp=s.codePointAt(i);i+=Character.charCount(cp);if(!Character.isLetter(cp))continue;Character.UnicodeScript sc=Character.UnicodeScript.of(cp);if(sc==Character.UnicodeScript.LATIN)latin=true;else if(sc!=Character.UnicodeScript.COMMON&&sc!=Character.UnicodeScript.INHERITED)return false;}
  return latin;
 }
 static boolean englishScript(String text){
  String s=visible(text);boolean latin=false;
  for(int i=0;i<s.length();){int cp=s.codePointAt(i);i+=Character.charCount(cp);if(!Character.isLetter(cp))continue;Character.UnicodeScript sc=Character.UnicodeScript.of(cp);if(sc==Character.UnicodeScript.LATIN)latin=true;else if(sc!=Character.UnicodeScript.COMMON&&sc!=Character.UnicodeScript.INHERITED)return false;}
  if(!latin)return false;
  // Vietnamese-specific letters/diacritics are not part of English prose.
  if(s.matches("(?s).*[ăâđêôơưĂÂĐÊÔƠƯ\\u1EA0-\\u1EF9].*"))return false;
  return true;
 }
 static boolean acceptEnglish(String text,Detector detector){
  if(!englishScript(text))return false;
  String s=visible(text);int letters=(int)s.codePoints().filter(Character::isLetter).count();
  // Keep names and short UI labels when language ID cannot reliably classify them.
  if(letters<12)return true;
  try{String lang=detector==null?null:detector.language(s);return lang==null||lang.equals("und")||lang.equals("en");}catch(Exception e){return true;}
 }
}
