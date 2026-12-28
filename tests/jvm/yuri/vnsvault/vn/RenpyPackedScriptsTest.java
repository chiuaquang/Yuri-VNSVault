package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class RenpyPackedScriptsTest {
 static void check(boolean ok,String msg){if(!ok)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 public static void main(String[] args)throws Exception{
  File root=new File(args[0]);Game g=Game.detect(root);check(g!=null&&g.engine.equals("Ren'Py"),"Packed-only RenPy archive game recognized");
  TranslationCore.Catalog base=TranslationCore.extract(g);
  check(base.errors.isEmpty(),"Packed RPYC1/RPYC2 and RPA3 decode without errors: "+base.errors);
  Set<String> keys=base.context.keySet();
  check(keys.containsAll(Arrays.asList("The garden is open.","Go outside","A second line.","The original paragraph.","Another compiled chapter.","Archived source dialogue.","A loose compiled statement.","日本語だけの台詞です。","Prefer fresh source.")),"Base reads all original source, RPYC1, RPYC2, archive and menu branches");
  check(keys.containsAll(Arrays.asList("Open inventory now.","Dialogue after a custom screen.","Change the settings."))&&"screens/inventory.rpyc:39".equals(base.context.get("Open inventory now.")),"Real protocol 2/4 container opcodes preserve screen literals, their line location, and following dialogue");
  boolean invalidRejected=false;try{new RenpyPackedScripts.Reader(new byte[]{'K',1,'K',2,'K',3,'s','.'}).read();}catch(IOException e){invalidRejected=true;}
  check(invalidRejected,"Invalid scalar SETITEM stays rejected; only inert object containers are accepted");
  check(!keys.contains("Never translate metadata.")&&!keys.contains("Never translate Python data."),"Opaque custom container properties do not become dialogue");
  check(!keys.contains("Never use the foreign block.")&&!keys.contains("Bonjour tout le monde.")&&!keys.contains("こんにちは世界！")&&!keys.contains("Bản dịch không được trộn."),"Never mix foreign tl into base");
  check(!keys.contains("Stale duplicate compiled dialogue.")&&!keys.contains("Outside path must be ignored.")&&!keys.contains("This is executable code, not dialog.")&&!Files.exists(Path.of("/tmp/yuri-pickle-should-never-execute")),"Do not execute pickle or game code, traverse outside paths, or duplicate loose source");
  TranslationCore.Catalog en=new TranslationCore.Catalog();check(!RenpyLocalization.preferred(g,en,"en")&&en.context.isEmpty(),"Explicit English absent in tl falls back to base, not French or Japanese");
  TranslationCore.Catalog fr=new TranslationCore.Catalog();check(RenpyLocalization.preferred(g,fr,"fr")&&fr.context.keySet().equals(new LinkedHashSet<>(Arrays.asList("Bonjour tout le monde.","Le jardin est ouvert.","Afficher le menu."))),"Selected French reads only packed French dialogue and new values");
  TranslationCore.Catalog ja=new TranslationCore.Catalog();check(RenpyLocalization.preferred(g,ja,"ja")&&ja.context.keySet().equals(Collections.singleton("こんにちは世界！")),"Selected Japanese reads only packed Japanese");
  check(!RenpyLocalization.preferred(g,new TranslationCore.Catalog(),"auto"),"Auto always selects base scripts");
  File privateDir=new File(root,"private");File d=TranslationLanguage.dictionary(privateDir,g.id,"en","vi");ManualDictionary.mergeMissing(d,Collections.singletonMap("The garden is open.","Vườn đã mở cửa."));
  File old=new File(privateDir,"catalog-renpy-v7/"+g.id+"-en.json");old.getParentFile().mkdirs();Files.writeString(old.toPath(),"{\"The garden is open.\":\"Runtime\"}");
  check(WorkshopCache.readCompatible(privateDir,g.id,g.engine,"en")==null&&WorkshopCache.readDictionary(d).size()==1,"Upgrade rescans incomplete catalog and preserves prior translations");
  Map<String,String> translated=new LinkedHashMap<>();translated.put("The garden is open.","Vườn đã mở cửa.");translated.put("Another compiled chapter.","Một chương khác.");translated.put("Archived source dialogue.","Lời thoại lưu trữ.");
  RenpyLocalization.Result result=RenpyLocalization.generate(g,translated,false,"auto");
  check(result.files.keySet().containsAll(Arrays.asList("yuri_generated/packed/chapters/script.rpy","yuri_generated/packed/chapters/second.rpy","yuri_generated/packed/chapters/source.rpy")),"Packed translation exports individual .rpy files by source name");
  RenpyLocalization.Result french=RenpyLocalization.generate(g,Collections.singletonMap("Le jardin est ouvert.","Vườn mở cửa."),false,"fr");
  check(french.files.get("yuri_generated/packed/scene.rpy").contains("old \"The garden is open.\""),"Compiled named language string export keeps engine original old key");
 }
}
