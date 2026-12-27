package yuri.vnsvault.vn;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import java.io.*;
import java.nio.file.*;
import org.json.JSONObject;
import yuri.vnsvault.shared.TranslationStorage;
public final class RenpySavedLaunchTest {
 static void ok(boolean value,String label){if(!value)throw new AssertionError(label);System.out.println("PASS "+label);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("renpy-saved-launch").toFile();
  try {
   Environment.downloads=new File(root,"Download");
   Context ctx=new Context(new File(root,"app"),new File("src/main/assets"));
   File gameRoot=new File(root,"Game");File scripts=new File(gameRoot,"game/script.rpy");scripts.getParentFile().mkdirs();
   Files.write(scripts.toPath(),"label start:\n    \"Hello world\"\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Game g=Game.detect(gameRoot);if(g==null||!g.engine.equals("Ren'Py")){g=new Game(new JSONObject().put("id",java.util.UUID.randomUUID().toString()).put("title","Saved VN").put("path",gameRoot.getPath()).put("engine","Ren'Py"));}
   File exported=TranslationStorage.renpy(gameRoot,"en","vi");TranslationStorage.write(exported,new JSONObject().put("Hello world","Xin chào").toString());
   SharedPreferences prefs=ctx.getSharedPreferences("translation",0);
   RenpyNative.LaunchState state=RenpyNative.prepareLaunchState(ctx,g);
   ok(state.enabled&&state.only&&state.hasPref&&state.uri.endsWith("/"+g.id+"/en/vi"),"RenPy saved local dictionary restored and pair-pinned for existing companion, no live provider");
   ok(ManualDictionary.read(TranslationLanguage.dictionary(ctx.getFilesDir(),g.id,"en","vi")).get("Hello world").equals("Xin chào"),"RenPy actual private saved dictionary contains restored text");
   prefs.edit().putBoolean(g.id,false).commit();
   ok(!RenpyNative.prepareLaunchState(ctx,g).enabled,"RenPy explicitly disabled translation remains off");
   prefs.edit().putBoolean(g.id,true).putBoolean(g.id+"-dictionary-only",false).commit();
   RenpyNative.LaunchState live=RenpyNative.prepareLaunchState(ctx,g);
   ok(live.enabled&&!live.only,"RenPy existing explicit live mode unchanged");
   prefs.edit().putString(g.id+"-target-lang","ja").commit();
   RenpyNative.LaunchState other=RenpyNative.prepareLaunchState(ctx,g);
   ok(other.target.equals("ja")&&other.uri==null,"RenPy does not apply Vietnamese cache to Japanese target pair");
  } finally{Environment.downloads=null;FilesUtil.remove(root);}
 }
}
