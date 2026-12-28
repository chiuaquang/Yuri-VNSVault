package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import yuri.vnsvault.shared.TranslationStorage;

public class TyranoPatchWriterTest {
 static int passed;
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);passed++;System.out.println("PASS "+label);}
 static void put(File f,String text)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),text.getBytes(StandardCharsets.UTF_8));}
 static String read(File f)throws Exception{return Files.readString(f.toPath());}
 static Game game(File root)throws Exception{put(new File(root,"www/index.html"),"<html/>");put(new File(root,"www/tyrano/tyrano.js"),"");return Game.detect(root);}
 static File output(Game g,String rel){return new File(g.root(),"Translations/patch-en-vi/data/scenario/"+rel);}
 static void await(File f,String value)throws Exception{
  long end=System.currentTimeMillis()+10000;while(System.currentTimeMillis()<end){if(f.isFile()&&read(f).contains(value))return;Thread.sleep(50);}throw new AssertionError("Patch not written: "+f+" expected "+value);
 }
 public static void main(String[] args)throws Exception{
  File temp=Files.createTempDirectory("tyrano-patch").toFile(),downloads=new File(temp,"Download"),privateFiles=new File(temp,"private");downloads.mkdirs();privateFiles.mkdirs();
  try{
   Game g=game(new File(temp,"LooseGame"));
   check(g!=null&&g.engine.equals("TyranoScript"),"Loose Tyrano detected");
   File source=new File(g.root(),"www/data/scenario/chapter/scene.ks");
   String original="; comment\r\n*start\r\nHello world.[p]\r\n[iscript]\r\nvar code='Hello world.';\r\n[endscript]\r\nStill original.[r]\r\n";
   put(source,original);put(new File(g.root(),"www/data/scenario/other.ks"),"Second sentence.[p]\n");
   File dictionary=TranslationLanguage.dictionary(privateFiles,g.id,"en","vi");
   // Actual durable LiveTranslationSession.save and edit entry points, not a
   // mock network request. Provider is never called by these methods.
   try(LiveTranslationSession session=new LiveTranslationSession(dictionary,"en","vi","google",IndexTranslate.MODELS[0],"","")){
    session.configureNativePatch(g,downloads);
    session.save(Collections.singletonMap("Hello world.","Xin chào thế giới."));
    File scene=output(g,"chapter/scene.ks");await(scene,"Xin chào thế giới.");
    check(read(scene).contains("Xin chào thế giới.[p]\r\n")&&read(scene).contains("var code='Hello world.';")&&read(scene).contains("Still original.[r]"),"Live checkpoint emits real .ks dialogue and keeps controls/script/unknown text");
    check(read(source).equals(original),"Loose original bytes unchanged");
    File patchRoot=new File(g.root(),"Translations/patch-en-vi"),nestedMarker=new File(patchRoot,"Yuri/data/scenario/chapter/.yuri-ks-scene.ks"),legacyMarker=new File(scene.getParentFile(),".yuri-ks-scene.ks");
    await(nestedMarker,NativePatchMetadata.hash(scene));
    check(!legacyMarker.exists()&&nestedMarker.isFile(),"Fresh Tyrano marker stored in central patch/Yuri while preserving nested paths");
    Files.move(nestedMarker.toPath(),legacyMarker.toPath());
    AssistConfig.writeNativePatch(g,dictionary,"en","vi",downloads);
    check(nestedMarker.isFile()&&!legacyMarker.exists(),"Verified Tyrano legacy marker moved on unchanged export");
    Files.move(nestedMarker.toPath(),legacyMarker.toPath());
    put(legacyMarker,"f".repeat(64)+"\n"+NativePatchMetadata.hash(scene)+"\n");
    AssistConfig.writeNativePatch(g,dictionary,"en","vi",downloads);
    check(nestedMarker.isFile()&&!legacyMarker.exists(),"Interrupted Tyrano new-output ownership retained on migration");

    File other=output(g,"other.ks");await(other,"Second sentence.");
    long otherStamp=other.lastModified();
    session.edit("Hello world.","Chào anh.");
    await(scene,"Chào anh.");
    check(read(scene).contains("Chào anh.[p]")&&other.lastModified()==otherStamp,"Manual live edit updates only affected .ks and reuses unmodified file");
    check(ManualDictionary.read(dictionary).get("Hello world.").equals("Chào anh.")&&!new File(g.root(),"Translations/yuri-en-vi.json").exists(),"Private dictionary remains authoritative; no public JSON");
   }
   File zip=new File(temp,"patch.zip");TranslationCore.exportPatch(g,ManualDictionary.read(dictionary),zip);
   try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(zip)){check(z.getEntry("www/data/scenario/chapter/scene.ks")!=null,"Existing native patch ZIP export remains usable");}
   File otherPair=TranslationLanguage.dictionary(privateFiles,g.id,"en","fr");ManualDictionary.update(otherPair,"Hello world.","Bonjour monde.");
   File fr=AssistConfig.writeNativePatch(g,otherPair,"en","fr",downloads);
   check(read(new File(fr,"data/scenario/chapter/scene.ks")).contains("Bonjour monde.")&&read(output(g,"chapter/scene.ks")).contains("Chào anh."),"Separate language-pair directories");
   check(new File(fr,"Yuri/data/scenario/chapter/.yuri-ks-scene.ks").isFile(),"Language pairs own separate Yuri metadata folders");
   File externallyEdited=output(g,"chapter/scene.ks");String userEdit="User-authored patch.[p]";put(externallyEdited,userEdit);
   ManualDictionary.update(dictionary,"Hello world.","Chào lần nữa.");
   File safeFallback=AssistConfig.writeNativePatch(g,dictionary,"en","vi",downloads);
   check(read(externallyEdited).equals(userEdit)&&read(new File(safeFallback,"data/scenario/chapter/scene.ks")).contains("Chào lần nữa."),"External native edit preserved; generated update uses safe fallback");
   check(new File(safeFallback,"Yuri/data/scenario/chapter/.yuri-ks-scene.ks").isFile(),"Fallback Tyrano metadata grouped in Yuri");
   // Ensure fallback even under a privileged JVM: make Translations a regular file.
   Game readonly=game(new File(temp,"ReadOnly"));put(new File(readonly.root(),"www/data/scenario/start.ks"),"Hello there.[p]");put(new File(readonly.root(),"Translations"),"do not replace");
   File rd=TranslationLanguage.dictionary(privateFiles,readonly.id,"en","vi");ManualDictionary.update(rd,"Hello there.","Chào bạn.");
   File fallback=AssistConfig.writeNativePatch(readonly,rd,"en","vi",downloads);
   check(fallback.getCanonicalPath().startsWith(new File(downloads,"Yuri VNSVault/Translations").getCanonicalPath()+File.separator)&&read(new File(fallback,"data/scenario/start.ks")).contains("Chào bạn."),"Unwritable game-local output falls back to public Downloads");
   check(read(new File(readonly.root(),"Translations")).equals("do not replace"),"Conflicting original path not overwritten");
   File legacy=TranslationStorage.download(downloads,readonly.title,readonly.id,"en","vi");String old="{\"Hello there.\":\"Bản dịch cũ.\"}";put(legacy,old);AssistConfig.writeNativePatch(readonly,rd,"en","vi",downloads);
   check(read(legacy).equals(old),"Existing user public JSON preserved, never replaced");
   Game unmarked=game(new File(temp,"Unmarked"));put(new File(unmarked.root(),"www/data/scenario/start.ks"),"Hello there.[p]");
   File ud=TranslationLanguage.dictionary(privateFiles,unmarked.id,"en","vi");ManualDictionary.update(ud,"Hello there.","Chào bạn.");
   File unmarkedRoot=AssistConfig.writeNativePatch(unmarked,ud,"en","vi",downloads),um=new File(unmarkedRoot,"Yuri/data/scenario/.yuri-ks-start.ks"),uf=new File(unmarkedRoot,"data/scenario/start.ks");um.delete();
   AssistConfig.writeNativePatch(unmarked,ud,"en","vi",downloads);
   check(!um.exists(),"Exact unchanged unmarked .ks not blindly assigned ownership");
   ManualDictionary.update(ud,"Hello there.","Chào anh.");
   File newRoot=AssistConfig.writeNativePatch(unmarked,ud,"en","vi",downloads);
   check(!newRoot.equals(unmarkedRoot)&&read(uf).contains("Chào bạn."),"Differing unmarked file retained; update uses fallback");
   Game blocked=game(new File(temp,"Blocked"));put(new File(blocked.root(),"www/data/scenario/start.ks"),"Hello there.[p]");
   File bd=TranslationLanguage.dictionary(privateFiles,blocked.id,"en","vi");ManualDictionary.update(bd,"Hello there.","Chào bạn.");
   File blockedPatch=new File(blocked.root(),"Translations/patch-en-vi"),outside=new File(temp,"Outside");blockedPatch.mkdirs();outside.mkdir();Files.createSymbolicLink(new File(blockedPatch,"Yuri").toPath(),outside.toPath());
   File safe=AssistConfig.writeNativePatch(blocked,bd,"en","vi",downloads);
   check(!safe.equals(blockedPatch)&&outside.list().length==0,"Symlink Yuri folder cannot escape export root");
   // Rehydrate an old public dictionary through the actual launch restore path.
   Game migrated=game(new File(temp,"Legacy"));put(new File(migrated.root(),"www/data/scenario/start.ks"),"Hello from old save.[p]");
   File oldFile=TranslationStorage.download(downloads,migrated.title,migrated.id,"en","vi");put(oldFile,"{\"Hello from old save.\":\"Xin chào từ bản cũ.\"}");
   AssistConfig.restoreForLaunch(privateFiles,migrated,"en","vi",downloads);await(output(migrated,"start.ks"),"Xin chào từ bản cũ.");
   check(oldFile.isFile()&&TranslationLanguage.dictionary(privateFiles,migrated.id,"en","vi").isFile(),"Old JSON restored privately then native .ks generated without deleting legacy");
   File packedRoot=new File(temp,"PackedGame"),archive=AsarImportTest.fixture(packedRoot,"resources/app.asar","app/dist/web/",true,true,false);
   byte[] originalArchive=Files.readAllBytes(archive.toPath());
   Game packed=Game.detect(packedRoot);
   if(packed==null||!packed.packedAsar()){List<Game> found=new ArrayList<>();GameFolders.scan(Collections.singletonList(packedRoot),found,null);packed=found.get(0);}
   check(packed.packedAsar(),"Packed ASAR Tyrano fixture detected");
   File pd=TranslationLanguage.dictionary(privateFiles,packed.id,"en","vi");ManualDictionary.update(pd,"Hello from the archive.","Chào từ kho lưu trữ.");
   File patch=AssistConfig.writeNativePatch(packed,pd,"en","vi",downloads);
   Asar.Reader packedReader=Asar.open(packed);
   check(read(new File(patch,"data/scenario/scene.ks")).equals(packedReader.text(packedReader.find("data/scenario/scene.ks")).replace("Hello from the archive.","Chào từ kho lưu trữ.")),"ASAR nested web prefix removed from native output; real .ks translation");
   check(Arrays.equals(originalArchive,Files.readAllBytes(archive.toPath()))&&!new File(packedRoot,"lx-asar-extracted").exists(),"ASAR unchanged and no full extraction");
   System.out.println("TyranoPatchWriterTest: "+passed+" checks passed");
  }finally{FilesUtil.remove(temp);}
 }
}
