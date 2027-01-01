package yuri.vnsvault.shared;
import java.util.*;
/** Conservative short UI hints shared by the workshop and native live bridge.
 * Mixed games must never feed a Latin UI label to a Hangul/CJK model just
 * because the prior dialogue was Korean or Japanese. */
public final class AutoSourceHints {
 private AutoSourceHints(){}
 private static final Set<String> ENGLISH_UI=new HashSet<>(Arrays.asList(
  "new game","load game","save game","continue game","exit game","quit game","game over","press start","start game",
  "continue","start","save","load","exit","quit","back","next","previous","cancel","confirm","close","open","yes","no",
  "settings","options","language","help","inventory","status","name","character","characters","people","relationship",
  "room","rent","tenant","resident","landlord","guest","unknown","money","energy","health","mood","trust","reputation",
  "location","time","morning","afternoon","evening","night","calendar","day","sleep","talk","items","quests","map",
  "home","shop","buy","sell","level","affection","strength","difficulty","history","skip","auto","rollback",
  "quick saves","automatic saves","accessibility menu","renderer menu","reload","fullscreen","window","volume",
  "music volume","sound volume","voice volume","text speed","auto-forward time","voice after game menu",
  "new","resume","return","delete","select","choose","accept","reject","male","female","player","trainer"));
 private static String visible(String raw){return raw==null?"":GameTextSafety.PROTECTED.matcher(raw).replaceAll(" ").trim();}
 public static boolean englishUi(String raw){
  String t=visible(raw).toLowerCase(Locale.ROOT).replaceAll("^[\\p{P}\\s]+|[\\p{P}\\s]+$","").replaceAll("\\s+"," ");
  return ENGLISH_UI.contains(t);
 }
 public static boolean onlyLatin(String raw){boolean latin=false;for(int cp:visible(raw).codePoints().toArray()){
  if(!Character.isLetter(cp))continue;if(Character.UnicodeScript.of(cp)!=Character.UnicodeScript.LATIN)return false;latin=true;
 }return latin;}
 public static boolean onlyHangul(String raw){boolean hangul=false;for(int cp:visible(raw).codePoints().toArray()){
  if(!Character.isLetter(cp))continue;if(Character.UnicodeScript.of(cp)!=Character.UnicodeScript.HANGUL)return false;hangul=true;
 }return hangul;}
 public static boolean compatibleContext(String raw,String code){
  if(code==null||code.isEmpty())return false;
  if(onlyLatin(raw))return !Arrays.asList("ko","ja","zh","zh-CN","zh-TW","th","ru","uk","ar","hi").contains(code);
  if(onlyHangul(raw))return "ko".equals(code);
  return true;
 }
 public static boolean unchangedKnownUi(String raw,String result,String source,String target){
  if(raw==null||result==null||!raw.trim().equalsIgnoreCase(result.trim())||source==null||target==null||source.equals(target))return false;
  return ("auto".equals(source)||"en".equals(source))&&!"en".equals(target)&&englishUi(raw)
      ||("auto".equals(source)||"ko".equals(source))&&!"ko".equals(target)&&onlyHangul(raw);
 }
}
