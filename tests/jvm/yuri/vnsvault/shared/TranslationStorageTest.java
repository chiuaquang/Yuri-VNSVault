package yuri.vnsvault.shared;
import java.io.File;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
public final class TranslationStorageTest {
 static void ok(boolean b,String n){if(!b)throw new AssertionError(n);System.out.println("PASS "+n);}
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory("yuri-storage-test").toFile(),root=new File(base,"Game");new File(root,"game").mkdirs();
  File f=TranslationStorage.renpy(root,"en","vi");ok(f.getPath().endsWith("game/tl/vietnamese/yuri-en-vi.json"),"RenPy vietnamese destination");
  File original=new File(f.getParentFile(),"script.rpy");original.getParentFile().mkdirs();Files.write(original.toPath(),"translate vietnamese test:\n    pass".getBytes(StandardCharsets.UTF_8));
  TranslationStorage.write(f,"{\"Hello\":\"Xin chào\"}");ok(f.isFile()&&Files.readString(f.toPath()).contains("Xin chào"),"Visible dictionary stored as UTF-8");
  TranslationStorage.write(f,"{\"Hello\":\"Chào anh\"}");ok(Files.readString(f.toPath()).contains("Chào anh")&&Files.readString(original.toPath()).contains("translate vietnamese"),"Atomic replacement preserves existing game translation script");
  File g=TranslationStorage.download(base,"../Test / RPG","12345678-abcd","auto","vi");ok(g.getCanonicalPath().startsWith(base.getCanonicalPath()+"/Yuri VNSVault/Translations/")&&g.getName().equals("yuri-auto-vi.json"),"RPG public path sanitizes title");
  String title="Meritocracy of the Oni & Blade";
  String id="3343ce86-abcd-ef01",otherId="1234abcd-0000";
  File trRoot=new File(base,"Yuri VNSVault/Translations"),legacy=new File(trRoot,title+"-3343ce86");
  File old=new File(legacy,"yuri-en-vi.json"),oldPatch=new File(legacy,"patch-en-vi/data/Actors.json");
  TranslationStorage.write(old,"{\"Hello\":\"Bản dịch cũ\"}");TranslationStorage.write(oldPatch,"[\"old patch\"]");
  File migrated=TranslationStorage.downloadExisting(base,title,id,"en","vi");
  ok(migrated.getParentFile().getName().equals(title)&&migrated.isFile()&&!legacy.exists()&&new File(migrated.getParentFile(),"patch-en-vi/data/Actors.json").isFile(),"Old ID-suffixed export migrates all files under exact title");
  ok(Files.readString(migrated.toPath()).contains("Bản dịch cũ")&&migrated.equals(TranslationStorage.download(base,title,id,"en","vi"))&&!TranslationStorage.migrateLegacy(base,title,id),"Migration preserves edited contents and is idempotent");
  File otherGame=TranslationStorage.download(base,title,otherId,"en","vi");
  ok(otherGame.getParentFile().getName().equals(title+" (2)")&&!otherGame.equals(migrated),"Only true collisions get human-readable numbered names");
  TranslationStorage.write(otherGame,"{\"Hello\":\"Other game\"}");
  ok(Files.readString(migrated.toPath()).contains("Bản dịch cũ")&&TranslationStorage.download(base,title,otherId,"ja","vi").getParentFile().equals(otherGame.getParentFile()),"Same-title games and language pairs remain distinct and stable");
  File unowned=new File(trRoot,"Unowned");unowned.mkdirs();File sentinel=new File(unowned,"yuri-en-vi.json");TranslationStorage.write(sentinel,"{\"unrelated\":true}");
  File unownedNext=TranslationStorage.download(base,"Unowned","aabbccdd-1122","en","vi");
  ok(unownedNext.getParentFile().getName().equals("Unowned (2)")&&Files.readString(sentinel.toPath()).contains("unrelated"),"Unowned existing folder never adopted or overwritten");
  File oldCollision=new File(trRoot,"Unowned-8899aabb");File collisionDict=new File(oldCollision,"yuri-en-vi.json");TranslationStorage.write(collisionDict,"{\"other old\":true}");
  File collisionMigrated=TranslationStorage.downloadExisting(base,"Unowned","8899aabb-0011","en","vi");
  ok(collisionMigrated.getParentFile().getName().equals("Unowned (3)")&&Files.readString(collisionMigrated.toPath()).contains("other old")&&sentinel.isFile(),"Legacy migration avoids unowned folders and previous collision folders");
  File unknownOld=new File(trRoot,"Mystery-abcabcab");unknownOld.mkdirs();new File(unknownOld,"not-a-translation.txt").createNewFile();
  ok(!TranslationStorage.migrateLegacy(base,"Mystery","abcabcab-1234")&&unknownOld.isDirectory(),"Unknown old directory is not moved");
  File renamedOld=new File(trRoot,"Previous title-ddeeff00/yuri-en-vi.json");TranslationStorage.write(renamedOld,"{}");
  File renamed=TranslationStorage.downloadExisting(base,"Current title","ddeeff00-0000","en","vi");
  ok(renamed.isFile()&&renamed.getParentFile().getName().equals("Current title")&&!renamedOld.exists(),"Legacy export migrates even if game title later changed");
  File ambiguous1=new File(trRoot,"Older name-99887766/yuri-en-vi.json"),ambiguous2=new File(trRoot,"Other name-99887766/yuri-en-vi.json");TranslationStorage.write(ambiguous1,"{}");TranslationStorage.write(ambiguous2,"{}");
  ok(!TranslationStorage.migrateLegacy(base,"New name","99887766-1234")&&ambiguous1.isFile()&&ambiguous2.isFile(),"Ambiguous old exports are never moved or merged");
  File missBase=Files.createTempDirectory("yuri-no-export").toFile();
  ok(!TranslationStorage.downloadExisting(missBase,"Missing","abc12345-0000","en","vi").exists()&&!new File(missBase,"Yuri VNSVault").exists(),"Missing lookup creates no export directories");
  ok(!TranslationStorage.renpy(root,"ja","vi").equals(f)&&!TranslationStorage.renpy(root,"en","ja").equals(f),"Separate source and destination caches");
  boolean reject=false;try{TranslationStorage.renpy(root,"../en","vi");}catch(Exception expected){reject=true;}ok(reject,"Reject unsafe language path");
  File other=new File(base,"other");other.mkdirs();File evil=new File(base,"evil");new File(evil,"game").mkdirs();Files.createSymbolicLink(new File(evil,"game/tl").toPath(),other.toPath());reject=false;try{TranslationStorage.renpy(evil,"en","vi");}catch(Exception expected){reject=true;}ok(reject,"Reject symlink outside game");
  ok(LiveChoices.valid("index2")&&LiveChoices.model("index2").equals("Index-Translate-2B")&&LiveChoices.model("index9").equals("Index-Translate-9B")&&LiveChoices.model("index35").equals("Index-Translate-35B-A3B"),"All three Index models map to canonical API IDs");
  ok(!LiveChoices.online("mlkit")&&LiveChoices.online("google")&&LiveChoices.online("index9")&&!LiveChoices.valid("unknown"),"Provider choice validation and local/online split");
 }
}
