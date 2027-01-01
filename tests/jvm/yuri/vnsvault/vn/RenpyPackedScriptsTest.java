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
  File frenchZip=new File(root,"fr-vi-patch.zip");RenpyLocalization.zip(g,Collections.singletonMap("Le jardin est ouvert.","Vườn mở cửa."),frenchZip,"fr");
  try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(frenchZip)){java.util.zip.ZipEntry entry=zip.getEntry("game/tl/vietnamese/yuri_generated/packed/scene.rpy");check(entry!=null&&new String(zip.getInputStream(entry).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).contains("# Yuri source policy: fr"),"ZIP uses selected French source and actual native old key");}
  // Regression: v0.2.64 legacy Auto runtime fallback had no source policy.
  // An English packed localization emits the same engine old key.
  File englishCompiled=new File(root,"game/tl/english/quest.rpyc");englishCompiled.getParentFile().mkdirs();
  Files.copy(new File(root,"english-switch.fixture").toPath(),englishCompiled.toPath());
  TranslationCore.Catalog rescanned=TranslationCore.extract(g,"auto");
  check(rescanned.context.keySet().containsAll(Arrays.asList("이름","Rent","A hidden original line.")),"Auto includes original UI and name keys marked in translation tables");
  check(!rescanned.context.containsKey("Name")&&!rescanned.context.containsKey("The English localized line.")&&!rescanned.context.containsKey("internal_flag"),"Auto does not mix foreign new text or code-like identifiers");
  // Export via Auto even when an English localization exists: use the same
  // base catalog as the active Auto dictionary, not tl/english.
  File compiledScreen=new File(root,"game/screens.rpyc");Files.copy(new File(root,"original-screens.fixture").toPath(),compiledScreen.toPath());
  byte[] oldScreen=Files.readAllBytes(compiledScreen.toPath());
  String recovered=Files.readString(new File(root,"recovered-screens.fixture").toPath());
  File autoZip=new File(root,"auto-vi-patch.zip");
  RenpyLocalization.zip(g,translated,autoZip,"auto","vi",pickle->{
   check(Arrays.equals(pickle,RenpyPackedScripts.pickleData(oldScreen)),"Decoder gets only the actual original compiled screen AST");return recovered;
  });
  try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(autoZip)){
   java.util.zip.ZipEntry entry=zip.getEntry("game/tl/vietnamese/yuri_generated/packed/chapters/script.rpy");
   check(entry!=null&&new String(zip.getInputStream(entry).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8).contains("# Yuri source policy: auto"),"Auto ZIP uses base script even with English tl present");
   check(zip.getEntry("game/zz_yuri_vietnamese_lang.rpy")==null&&zip.getEntry("game/zz_yuri_vietnamese_screens.rpy")==null,"No forced language or floating overlay");
   java.util.zip.ZipEntry options=zip.getEntry("game/screens.rpy");check(options!=null&&zip.getEntry("game/yuri_language/screens.rpy")==null,"Compiled-only menu is recovered at native game/screens.rpy, no helper");
   String optionBody=new String(zip.getInputStream(options).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
   check(optionBody.replace("        textbutton \"Tiếng Việt\" action Language(\"vietnamese\")\n","").equals(recovered)&&Arrays.equals(oldScreen,Files.readAllBytes(compiledScreen.toPath())),"Only one button added, original compiled bytes unchanged");
  }
  File unsupported=new File(root,"unsupported-screens.zip");String warning=RenpyLocalization.zip(g,translated,unsupported,"auto","vi",pickle->{throw new IOException("unsupported");});
  try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(unsupported)){check(z.getEntry("game/screens.rpy")==null&&z.getEntry("game/yuri_language/screens.rpy")==null&&warning.contains("Chưa khôi phục"),"Incomplete recovery does not replace menus; export reports skipped menu");}
  Files.delete(compiledScreen.toPath());
  String menu="screen preferences():\n    vbox:\n        label \"Language\"\n        hbox:\n            textbutton \"English\" action Language(\"english\")\n            textbutton \"Korean\" action Language(None)\n    textbutton \"Back\" action Return()\n";
  File screen=new File(root,"game/screens.rpy");Files.writeString(screen.toPath(),menu);
  File direct=new File(root,"direct-menu.zip");RenpyLocalization.zip(g,translated,direct,"auto");
  try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(direct)){
   String patched=new String(z.getInputStream(z.getEntry("game/screens.rpy")).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
   check(patched.equals(menu.replace("    textbutton \"Back\"","            textbutton \"Tiếng Việt\" action Language(\"vietnamese\")\n    textbutton \"Back\""))&&z.getEntry("game/yuri_language/screens.rpy")==null&&Files.readString(screen.toPath()).equals(menu),"Loose source receives native button exactly in language row, original unchanged");
   check(RenpyLanguageMenu.patchSource(patched).equals(patched),"Source patch idempotent");
  }Files.delete(screen.toPath());
  String dynamic="init python:\n    def info():\n        \"\"\"Docstring in unrelated code\"\"\"\n        return 1\n\nscreen preferences():\n    hbox:\n        for code, name in available_languages():\n            textbutton name action Language(code)\n    textbutton \"Back\" action Return()\n";
  check(RenpyLanguageMenu.patchSource(dynamic).equals(dynamic.replace("    textbutton \"Back\"","        textbutton \"Tiếng Việt\" action Language(\"vietnamese\")\n    textbutton \"Back\"")),"Inline docstrings don't block original dynamic menu patch");
  File helper=new File(root,"game/yuri_language/screens.rpy");helper.getParentFile().mkdirs();Files.writeString(helper.toPath(),RenpyLocalization.MARK+"\n# Native Vietnamese choice in the existing settings layout (compiled-only safe).\n");
  File helperCompiled=new File(helper.getPath()+"c");Files.writeString(helperCompiled.toPath(),"compiled");RenpyLanguageMenu.retireLegacy(g);check(!helper.exists()&&!helperCompiled.exists(),"Retire only old Yuri-created menu helper");
  File conflict=new File(root,"game/zz_yuri_vietnamese_lang.rpy");Files.writeString(conflict.toPath(),"# Original game file");
  RenpyLanguageMenu.retireLegacy(g);check(conflict.isFile(),"Unowned startup script remains intact");Files.delete(conflict.toPath());
  Files.writeString(conflict.toPath(),RenpyLocalization.MARK+"\n# Portable translation: select the exported language at startup.\n");
  File stale=new File(conflict.getPath()+"c");Files.writeString(stale.toPath(),"compiled");
  RenpyLanguageMenu.retireLegacy(g);check(!conflict.exists()&&!stale.exists(),"Remove only known Yuri-generated obsolete forced language files");
  File autoFrenchZip=new File(root,"auto-fr-patch.zip");RenpyLocalization.zip(g,Collections.singletonMap("The garden is open.","Le jardin ouvre."),autoFrenchZip,"auto","fr");
  try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(autoFrenchZip)){
   java.util.zip.ZipEntry entry=zip.getEntry("game/tl/french/yuri_generated/packed/chapters/script.rpy");
   String body=entry==null?"":new String(zip.getInputStream(entry).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
   check(body.contains("translate french strings:")&&body.contains("old \"The garden is open.\"")&&body.contains("new \"Le jardin ouvre.\"")&&!body.contains("translate vietnamese"),"Auto to French ZIP builds the correct native target blocks without replacing original key");
  }
  Map<String,String> liveAuto=new LinkedHashMap<>();liveAuto.put("A saved English dialogue [name].","Một câu thoại đã lưu [name].");liveAuto.put("The English localized line.","Dòng bản địa hóa đã dịch.");liveAuto.put("A dialogue with other commands.","Thoại có lệnh khác.");liveAuto.put("Different English dialogue.","Tiếng Anh đã dịch.");liveAuto.put("Bonjour tout le monde.","Tiếng Pháp đã dịch.");
  RenpyLocalization.Result mapped=RenpyLocalization.generate(g,liveAuto,false,"auto");
  String nativeQuest=mapped.files.get("yuri_generated/packed/quest.rpy"),fallbackText=mapped.files.get("yuri_runtime_strings.rpy");
  check(nativeQuest!=null&&nativeQuest.contains("translate vietnamese intro_safe_one:")&&nativeQuest.contains("translate vietnamese intro_safe_two:")&&nativeQuest.contains("hero \"Một câu thoại đã lưu [name].\""),"Auto exports every verified localized dialogue ID in the source script instead of a single fallback");
  check(nativeQuest.contains("old \"A hidden original line.\"")&&nativeQuest.contains("new \"Dòng bản địa hóa đã dịch.\""),"Auto maps localized string back to engine original key");
  check(!nativeQuest.contains("translate vietnamese complex_dialogue:")&&!nativeQuest.contains("dangerous_expression")&&fallbackText.contains("Thoại có lệnh khác."),"Multi-command blocks are not reconstructed; keep saved text in fallback");
  check(!nativeQuest.contains("translate vietnamese same_id_conflict:")&&fallbackText.contains("Tiếng Anh đã dịch.")&&fallbackText.contains("Tiếng Pháp đã dịch."),"Conflicting localized ID mappings do not choose an arbitrary translation or duplicate IDs");
  File autoMappedDir=RenpyLocalization.languageDir(g.root(),"vietnamese");RenpyLocalization.writeResult(g,liveAuto,"auto");
  Map<String,String> reimport=RenpyLocalization.readVietnamese(g,"auto");
  check("Một câu thoại đã lưu [name].".equals(reimport.get("A saved English dialogue [name]."))&&"Dòng bản địa hóa đã dịch.".equals(reimport.get("The English localized line.")),"Auto native RPY reimport restores the original cache keys from provenance");
  FilesUtil.remove(autoMappedDir);
  File target=new File(root,"game/tl/vietnamese");target.mkdirs();
  File legacyFallback=new File(target,"yuri_runtime_strings.rpy"),legacyCompiled=new File(target,"yuri_runtime_strings.rpyc");
  String legacy=RenpyLocalization.MARK+"\n# Live dictionary fallback: not a dialogue-ID mapping.\ntranslate vietnamese strings:\n    old \"A hidden original line.\"\n    new \"Dòng Auto cũ.\"\n";
  Files.writeString(legacyFallback.toPath(),legacy);Files.writeString(legacyCompiled.toPath(),"stale compiled Yuri cache");
  Map<String,String> englishDict=Collections.singletonMap("The English localized line.","Dòng tiếng Anh đã dịch.");
  File autoDict=TranslationLanguage.dictionary(privateDir,g.id,"auto","vi");
  File enDict=TranslationLanguage.dictionary(privateDir,g.id,"en","vi");
  ManualDictionary.mergeMissing(autoDict,Collections.singletonMap("A hidden original line.","Dòng Auto cũ."));
  ManualDictionary.mergeMissing(enDict,englishDict);
  String oldAuto=Files.readString(autoDict.toPath()),oldEnglish=Files.readString(enDict.toPath());
  File manual=new File(target,"my-translation.rpy");String manualBody="translate vietnamese strings:\n    old \"Private manual key.\"\n    new \"Giữ bản dịch riêng.\"\n";
  Files.writeString(manual.toPath(),manualBody);
  File oldPacked=new File(target,"yuri_generated/packed/quest.rpy");oldPacked.getParentFile().mkdirs();
  Files.writeString(oldPacked.toPath(),RenpyLocalization.MARK+"\n"+RenpyLocalization.ENGLISH_MARK+"\ntranslate vietnamese strings:\n    old \"A hidden original line.\"\n    new \"Dòng tiếng Anh đã dịch.\"\n");
  check(activeOwners(target,"A hidden original line.")==2,"Fixture reproduces duplicate RenPy string owners before launch");
  RenpyLocalization.reconcileBeforeLaunch(g,enDict,"en");
  check(activeOwners(target,"A hidden original line.")==1&&Files.readString(oldPacked.toPath()).contains("Dòng tiếng Anh đã dịch."),"Launch heals stale Auto fallback before entering packed English");
  check(!legacyCompiled.exists()&&Files.readString(new File(target,"Yuri/yuri_runtime_strings.rpy.yuri-legacy.bak").toPath()).equals(legacy),"Retire owned legacy source and invalidate its compiled sibling, preserve previous RPY");
  check(Files.readString(manual.toPath()).equals(manualBody),"Launch does not alter an external native Vietnamese script");
  check(Files.readString(autoDict.toPath()).equals(oldAuto)&&Files.readString(enDict.toPath()).equals(oldEnglish),"Both source-pair dictionaries are preserved byte-for-byte");
  RenpyLocalization.writeResult(g,ManualDictionary.read(autoDict),"auto");
  check(activeOwners(target,"A hidden original line.")==1&&Files.readString(legacyFallback.toPath()).contains("# Yuri source policy: auto"),"Switch back to Auto: fallback has selected source marker and packed English is retired");
  RenpyLocalization.writeResult(g,ManualDictionary.read(enDict),"en");
  check(activeOwners(target,"A hidden original line.")==1&&!Files.readString(legacyFallback.toPath()).contains("old \"A hidden original line.\""),"Direct export also switches Auto to packed English without duplicate");
  // No selected dictionary: clear only generated mappings even if the user
  // has an opaque standalone compiled translation.
  // A legacy native translation with a removed literal escape must be
  // retired on next launch, without touching external scripts or valid rows.
  File escapedLegacy=new File(target,"legacy-bracket.rpy");
  String escapedSource="Open [[Map] now.",badEscape="Mở [Map] ngay.";
  Files.writeString(escapedLegacy.toPath(),RenpyLocalization.MARK+"\n"+RenpyLocalization.ENGLISH_MARK+"\ntranslate vietnamese strings:\n    old \""+escapedSource+"\"\n    new \""+badEscape+"\"\n");
  File escapedCompiled=new File(escapedLegacy.getPath()+"c");Files.writeString(escapedCompiled.toPath(),"old compiled cache");
  RenpyLocalization.reconcileBeforeLaunch(g,enDict,"en");
  check(!Files.readString(escapedLegacy.toPath()).contains(badEscape)&&!escapedCompiled.exists()&&Files.readString(manual.toPath()).equals(manualBody),"Repair old unsafe literal bracket in Yuri-owned native scripts; retain external translation");
  File unknownCompiled=new File(target,"external.rpyc");Files.writeString(unknownCompiled.toPath(),"external opaque");
  RenpyLocalization.reconcileBeforeLaunch(g,new File(root,"no-dictionary"),"ja");
  check(activeOwners(target,"A hidden original line.")==0&&Files.readString(unknownCompiled.toPath()).equals("external opaque")&&Files.readString(manual.toPath()).equals(manualBody),"Unknown compiled translations survive launch; only stale generated rows retired");

 }
 static int activeOwners(File target,String key)throws IOException{
  int count=0;for(RenpyLocalization.Script script:RenpyLocalization.scripts(target,"vietnamese"))
   for(RenpyLocalization.Block block:script.blocks)if("strings".equals(block.id))
    for(RenpyLocalization.Entry entry:block.entries)if(key.equals(entry.oldKey))count++;
  return count;
 }
}
