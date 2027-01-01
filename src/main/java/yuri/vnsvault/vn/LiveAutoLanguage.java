package yuri.vnsvault.vn;

import java.util.*;

/** Per-sentence source recognition with bounded local context. No language is
 * permanently locked to a mixed-language game. Ambiguous strings can use
 * established context, but never force an arbitrary English guess. */
final class LiveAutoLanguage {
 interface Detector {String identify(String sample)throws Exception;}
 static final String WAITING="ML Kit: đang chờ thêm câu thoại để nhận diện ngôn ngữ nguồn";
 private static final int LIMIT=48, MAX_SAMPLE=4000;
 private static final Set<String> EN_MENU=new HashSet<>(Arrays.asList(
     "new game","load game","save game","continue game","exit game","quit game","game over","press start","start game"));
 private final LinkedHashSet<String> observed=new LinkedHashSet<>(),catalog=new LinkedHashSet<>();
 private final LinkedHashMap<String,String> detections=new LinkedHashMap<>();
 private String lastReliable="";
 static String clean(String s){
  if(s==null||s.length()>4096||!TranslationCore.useful(s))return "";
  return TranslationCore.PROTECTED.matcher(s).replaceAll(" ").replaceAll("\\s+"," ").trim();
 }
 private static void add(LinkedHashSet<String> set,Iterable<String> lines,int scan){
  if(lines==null)return;
  int n=0;for(String raw:lines){if(++n>scan)break;String s=clean(raw);if(s.isEmpty())continue;if(set.add(s)&&set.size()>LIMIT){String shortest=null;for(String x:set)if(shortest==null||x.length()<shortest.length())shortest=x;set.remove(shortest);}}
 }
 synchronized void observe(Iterable<String> lines){add(observed,lines,128);}
 synchronized void hints(Iterable<String> lines){add(catalog,lines,1500);}
 private static String sample(Set<String> set){
  ArrayList<String> sorted=new ArrayList<>(set);sorted.sort(Comparator.comparingInt(String::length).reversed());
  StringBuilder out=new StringBuilder();for(String line:sorted){int remaining=MAX_SAMPLE-out.length()-1;if(remaining<=0)break;out.append(line,0,Math.min(remaining,line.length())).append('\n');}
  return out.toString();
 }
 private static int letters(String text){return (int)text.codePoints().filter(Character::isLetter).count();}
 private static boolean menu(String text){return EN_MENU.contains(text.toLowerCase(Locale.ROOT).replaceAll("[.!?]+$","").trim());}
 /** High confidence script indicators. Han alone is not enough to choose
  * between Japanese and Chinese; send it to the local detector. */
 private static String script(String text){
  int latin=0,kana=0,han=0,hangul=0,thai=0;
  for(int i=0;i<text.length();){int cp=text.codePointAt(i);i+=Character.charCount(cp);Character.UnicodeScript sc=Character.UnicodeScript.of(cp);
   if(Character.isLetter(cp)&&sc==Character.UnicodeScript.LATIN)latin++;
   else if(sc==Character.UnicodeScript.HIRAGANA||sc==Character.UnicodeScript.KATAKANA)kana++;
   else if(sc==Character.UnicodeScript.HAN)han++;
   else if(sc==Character.UnicodeScript.HANGUL)hangul++;
   else if(sc==Character.UnicodeScript.THAI&&Character.isLetter(cp))thai++;
  }
  if(kana>0&&kana+han>=Math.max(2,latin))return "ja";
  if(hangul>=Math.max(2,latin)||yuri.vnsvault.shared.AutoSourceHints.onlyHangul(text))return "ko";
  if(thai>=Math.max(2,latin))return "th";
  return "";
 }
 static String explicitScript(String original){
  String text=clean(original),known=script(text);if(!known.isEmpty())return known;
  // Han-only text is not enough to distinguish Japanese or Chinese, but
  // is strong foreign-script evidence when it dominates a Latin pack.
  int latin=0,han=0,cyrillic=0,arabic=0,devanagari=0;
  for(int cp:text.codePoints().toArray()){
   Character.UnicodeScript sc=Character.UnicodeScript.of(cp);
   if(sc==Character.UnicodeScript.HAN)han++;
   else if(sc==Character.UnicodeScript.CYRILLIC&&Character.isLetter(cp))cyrillic++;
   else if(sc==Character.UnicodeScript.ARABIC&&Character.isLetter(cp))arabic++;
   else if(sc==Character.UnicodeScript.DEVANAGARI&&Character.isLetter(cp))devanagari++;
   else if(sc==Character.UnicodeScript.LATIN&&Character.isLetter(cp))latin++;
  }
  if(han>=Math.max(2,latin))return "zh";
  if(cyrillic>=Math.max(2,latin))return "cyrillic";
  if(arabic>=Math.max(2,latin))return "ar";
  if(devanagari>=Math.max(2,latin))return "hi";
  return "";
 }
 private static boolean han(String s){return s.codePoints().anyMatch(c->Character.UnicodeScript.of(c)==Character.UnicodeScript.HAN);}
 private static String normalize(String code){String v=TranslationLanguage.detectedCode(code);return v==null?"":v;}
 private String detectRaw(String evidence,Detector detector,int minimum)throws Exception{
  if(letters(evidence)<minimum)return "";
  String saved=detections.get(evidence);if(saved!=null)return saved;
  String raw=detector.identify(evidence);String result=raw==null?"":raw;detections.put(evidence,result);
  while(detections.size()>128)detections.remove(detections.keySet().iterator().next());
  return result;
 }
 private String detect(String evidence,Detector detector,int minimum)throws Exception{return normalize(detectRaw(evidence,detector,minimum));}
 /** High-confidence classification for explicit source filtering. Short
  * ambiguous names are not assigned a foreign language by guessing. */
 synchronized String certain(String text,Detector detector)throws Exception{
  String clean=clean(text);if(clean.isEmpty())return "";
  String script=script(clean);if(!script.isEmpty())return script;
  if(menu(clean))return "en";
  String raw=detectRaw(clean,detector,han(clean)?3:14);if("zh".equalsIgnoreCase(raw))return "zh";return normalize(raw);
 }
 synchronized String choose(String text,Detector detector)throws Exception{
  String line=clean(text);if(line.isEmpty())return "";
  String nativeScript=script(line);if(!nativeScript.isEmpty()){lastReliable=nativeScript;return nativeScript;}
  // An English menu phrase should translate immediately even if the dialogue
  // later uses another language. Never use it as the language of all dialogue.
  if(menu(line)||yuri.vnsvault.shared.AutoSourceHints.englishUi(line))return "en";
  String direct=detect(line,detector,han(line)?3:yuri.vnsvault.shared.AutoSourceHints.onlyLatin(line)?4:9);
  if(yuri.vnsvault.shared.AutoSourceHints.compatibleContext(line,direct)){lastReliable=direct;return direct;}
  // A new long paragraph that the detector cannot classify must wait instead
  // of inheriting a potentially incorrect language from an unrelated title.
  if(letters(line)>=18)return "";
  observe(Collections.singletonList(text));
  if(yuri.vnsvault.shared.AutoSourceHints.compatibleContext(line,lastReliable))return lastReliable;
  String context=sample(observed),resolved=detect(context,detector,18);
  if(!yuri.vnsvault.shared.AutoSourceHints.compatibleContext(line,resolved))resolved=detect(sample(catalog),detector,18);
  if(yuri.vnsvault.shared.AutoSourceHints.compatibleContext(line,resolved))return resolved;
  if(yuri.vnsvault.shared.AutoSourceHints.onlyLatin(line)&&observed.stream().anyMatch(LiveAutoLanguage::menu))return "en";
  return "";
 }
}
