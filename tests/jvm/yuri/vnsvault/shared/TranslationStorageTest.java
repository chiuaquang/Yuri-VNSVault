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
  ok(!TranslationStorage.renpy(root,"ja","vi").equals(f)&&!TranslationStorage.renpy(root,"en","ja").equals(f),"Separate source and destination caches");
  boolean reject=false;try{TranslationStorage.renpy(root,"../en","vi");}catch(Exception expected){reject=true;}ok(reject,"Reject unsafe language path");
  File other=new File(base,"other");other.mkdirs();File evil=new File(base,"evil");new File(evil,"game").mkdirs();Files.createSymbolicLink(new File(evil,"game/tl").toPath(),other.toPath());reject=false;try{TranslationStorage.renpy(evil,"en","vi");}catch(Exception expected){reject=true;}ok(reject,"Reject symlink outside game");
  ok(LiveChoices.valid("index2")&&LiveChoices.model("index2").equals("Index-Translate-2B")&&LiveChoices.model("index9").equals("Index-Translate-9B")&&LiveChoices.model("index35").equals("Index-Translate-35B-A3B"),"All three Index models map to canonical API IDs");
  ok(!LiveChoices.online("mlkit")&&LiveChoices.online("google")&&LiveChoices.online("index9")&&!LiveChoices.valid("unknown"),"Provider choice validation and local/online split");
 }
}
