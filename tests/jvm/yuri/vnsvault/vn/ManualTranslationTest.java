package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import yuri.vnsvault.shared.ManualTranslation;
import yuri.vnsvault.shared.TranslationStorage;
public class ManualTranslationTest {
 static void ok(boolean test,String msg){if(!test)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 public static void main(String[] args)throws Exception{
  String raw="Hello \\C[27] [name] {fast} %1\n$speaker", translated="Xin chào \\C[27] [name] {fast} %1\n$speaker";
  ok(ManualTranslation.valid(raw,translated),"Manual edit preserves RPG and Ren'Py controls");
  ok(!ManualTranslation.valid(raw,translated.replace("%1","%2")),"Manual edit rejects changed indexed placeholders");
  ok(!ManualTranslation.valid(raw,translated.replace("[name]","name")),"Manual edit rejects removed interpolation");
  ok(!ManualTranslation.valid(raw,translated.replace("\n"," ")),"Manual edit rejects changed newline count");
  ManualTranslation.Recent history=new ManualTranslation.Recent(2);
  history.add("one");history.add("two");history.add("one");history.add("three");
  ok(history.newest().equals(Arrays.asList("three","one")),"Bounded source history orders most recent exact keys");
  File dir=Files.createTempDirectory("manual-edits").toFile(),dict=new File(dir,"dict.json");
  try{
   TranslationStorage.write(dict,"{\"Hello\":\"Cũ\",\"Other\":\"Khác\"}");
   LinkedHashMap<String,String> result=ManualDictionary.update(dict,"Hello","Mới");
   ok(result.get("Hello").equals("Mới")&&result.get("Other").equals("Khác"),"Manual save replaces only exact source");
   try{ManualDictionary.update(dict,"Hello \\C[27]","Mất mã");throw new AssertionError("Unsafe edit accepted");}catch(IOException expected){}
   ok(ManualDictionary.read(dict).equals(result),"Invalid edit leaves persisted dictionary untouched");
   LiveTranslationSession session=new LiveTranslationSession(dict,"en","vi","google","", "", "");
   session.enabled=false;
   session.edit("Hello","Đã chỉnh");
   ok(session.cache.get("Hello").equals("Đã chỉnh")&&ManualDictionary.read(dict).get("Hello").equals("Đã chỉnh"),"Manual edit applies to cache even when live task has stopped");
   session.close();
  }finally{FilesUtil.remove(dir);}
 }
}
