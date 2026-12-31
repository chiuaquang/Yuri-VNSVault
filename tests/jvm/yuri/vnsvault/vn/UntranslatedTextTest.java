package yuri.vnsvault.vn;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
public final class UntranslatedTextTest {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);System.out.println("PASS "+m);}
 public static void main(String[] args)throws Exception{
  String line="I want to go home.";
  check(UntranslatedText.suspect("en","vi",line,line),"English dialogue echo detected");
  check(UntranslatedText.suspect("en","vi","New Game","New Game"),"unchanged menu detected");
  check(UntranslatedText.suspect("auto","vi","Hello","Hello"),"auto English greeting detected");
  check(!UntranslatedText.suspect("en","vi","The Imperial Gatekeeper","The Imperial Gatekeeper"),"proper name preserved");
  check(UntranslatedText.suspect("auto","vi","이름","이름")&&UntranslatedText.suspect("auto","vi","Rent","Rent"),"Unchanged Korean text and known English UI are eligible for retry");
  check(!UntranslatedText.suspect("en","vi","Alice","Alice")&&!UntranslatedText.suspect("en","vi","HP","HP"),"names and acronyms preserved");
  check(!UntranslatedText.suspect("ja","vi",line,line)&&!UntranslatedText.suspect("auto","en",line,line),"explicit source and target honored");
  check(UntranslatedText.suspect("en","vi","Hello \\V[1] I want to go home.","Chào \\V[1] I want to go home."),"partly unchanged protected dialogue detected");
  check(!UntranslatedText.suspect("en","vi",line,"Tôi muốn về nhà."),"real translation accepted");
  List<String> originals=Arrays.asList(line,"Alice","Continue"),answers=Arrays.asList(line,"Alice","Tiếp tục");
  check(UntranslatedText.filter(originals,answers,"en","vi").equals(Arrays.asList("","Alice","Tiếp tục")),"provider filter preserves valid siblings");
  File file=Files.createTempFile("identity-retry",".json").toFile();file.delete();
  try{
   ManualDictionary.mergeMissing(file,Map.of(line,line,"Alice","Alice","Continue","Tiếp tục","New Game","New Game"));
   Set<String> found=UntranslatedText.candidates(Map.of(line,"dialogue","Alice","name","Continue","menu","New Game","menu"),ManualDictionary.read(file),"en","vi");
   check(found.equals(Set.of(line,"New Game")),"legacy retry only high confidence identity rows");
   ManualDictionary.update(file,"New Game","Trò chơi mới");
   check(ManualDictionary.removeUntranslatedIdentity(file,found,"en","vi")==1,"retry CAS preserves concurrently corrected row");
   Map<String,String> after=ManualDictionary.read(file);
   check(!after.containsKey(line)&&after.get("Alice").equals("Alice")&&after.get("Continue").equals("Tiếp tục")&&after.get("New Game").equals("Trò chơi mới"),"only omitted identity removed; all good translations preserved");
  }finally{file.delete();}
 }
}
