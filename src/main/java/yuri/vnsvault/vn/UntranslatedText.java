package yuri.vnsvault.vn;

import java.util.*;
import java.util.regex.*;

/** Conservative language-aware quality check for provider results, not imports
 * or reviewed dictionaries. Names and ambiguous short labels may stay unchanged. */
final class UntranslatedText {
 private static final Pattern BOUNDARY=Pattern.compile(TranslationCore.PROTECTED.pattern()+"|\\r\\n|\\r|\\n");
 private static final Pattern WORD=Pattern.compile("[A-Za-z]+(?:'[A-Za-z]+)?");
 private static final Set<String> MENU=new HashSet<>(Arrays.asList("choose","select","save","load","start","continue","open","close","cancel","back","next","skip","accept","reject","yes","no","exit","return","welcome","mood","trust","reputation","settings","inventory","help","confirm","new game","game over","load game","save game","continue game","change settings","about dlc","start game","quit game","press start","try again","options","language","difficulty","obtained","weak","strong","hello","hi","good morning","good evening","good night","thank you","thanks","sorry","welcome home","come in","let's go","why","what","goodbye"));
 private static final Set<String> PRONOUN=new HashSet<>(Arrays.asList("i","you","he","she","we","they","it","my","your","our","their","his","her","this","that","these","those"));
 private static final Set<String> VERB=new HashSet<>(Arrays.asList("am","is","are","was","were","be","been","will","would","can","could","should","must","have","has","had","do","does","did","don't","can't","won't","want","need","know","think","go","come","make","take","see","get","feel","say","said","look","tell","like","love"));
 private static final Set<String> COMMAND=new HashSet<>(Arrays.asList("please","choose","open","close","select","save","load","press","start","continue","return","obtained","received","defeated","lost","gained","stole","use","equip","remove","enter","leave","go","find","take","talk","buy","sell"));
 private static String clean(String v){return v.trim().replaceAll("^[\\p{P}\\s]+|[\\p{P}\\s]+$","").replaceAll("\\s+"," ");}
 private static List<String> spans(String value){return Arrays.asList(BOUNDARY.split(value,-1));}
 static boolean recognizableEnglish(String raw){
  String text=clean(raw),lower=text.toLowerCase(Locale.ROOT);if(MENU.contains(lower))return true;
  if(text.isEmpty()||text.codePoints().anyMatch(c->Character.isLetter(c)&&c>127))return false;
  ArrayList<String> words=new ArrayList<>();Matcher m=WORD.matcher(text);boolean title=true;
  while(m.find()){String w=m.group();words.add(w.toLowerCase(Locale.ROOT));if(Character.isLowerCase(w.charAt(0))&&!Arrays.asList("of","the","and","in","to","a","for").contains(w))title=false;}
  if(words.size()<2)return false;
  boolean pronoun=words.stream().anyMatch(PRONOUN::contains),verb=words.stream().anyMatch(VERB::contains);
  if(COMMAND.contains(words.get(0))&&!title)return true;
  if(pronoun&&verb)return true;
  // Do not treat title-cased proper names, skills or item labels as omitted.
  if(title)return false;
  if(verb&&words.size()>=4)return true;
  return words.size()>=5&&words.stream().anyMatch(x->Arrays.asList("the","and","with","from","into","before","after","because","when","while").contains(x));
 }
 static boolean suspect(String source,String target,String original,String translated){
  if(original==null||translated==null||source==null||target==null||source.equals(target))return false;
  if(yuri.vnsvault.shared.AutoSourceHints.unchangedKnownUi(original,translated,source,target))return true;
  // Confidence over recall: English prose can be recognized in explicit English
  // or Auto, but never use this rule for an explicit non-English pair.
  if("en".equals(target)||!("en".equals(source)||"auto".equals(source)))return false;
  // A numbered battle template may have one word per span. Only for an
  // unchanged whole template, test the combined natural-language fragments.
  // Ambiguous short names and technical codes still use the conservative rule.
  if(original.equalsIgnoreCase(translated)&&yuri.vnsvault.shared.GameTextSafety.tokens(original).stream().filter(yuri.vnsvault.shared.GameTextSafety::positional).count()>=2
      &&recognizableEnglish(String.join(" ",spans(original))))return true;
  List<String> a=spans(original),b=spans(translated);if(a.size()!=b.size())return false;
  for(int i=0;i<a.size();i++){String s=clean(a.get(i)),t=clean(b.get(i));if(s.equalsIgnoreCase(t)&&recognizableEnglish(s))return true;}
  return false;
 }
 static List<String> filter(List<String> originals,List<String> output,String source,String target){
  ArrayList<String> safe=new ArrayList<>(output);for(int i=0;i<Math.min(originals.size(),safe.size());i++)if(suspect(source,target,originals.get(i),safe.get(i)))safe.set(i,"");return safe;
 }
 static Set<String> candidates(Map<String,String> catalog,Map<String,String> dictionary,String source,String target){
  Set<String> out=new LinkedHashSet<>();
  for(Map.Entry<String,String> item:catalog.entrySet()){String s=item.getKey(),v=dictionary.get(s);if(s.equals(v)&&TranslationCore.safeSource(s,item.getValue())&&suspect(source,target,s,v))out.add(s);}
  return out;
 }
 private UntranslatedText(){}
}
