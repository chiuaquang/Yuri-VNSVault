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
   File renpy=new File(gameRoot,"renpy");renpy.mkdirs();
   Files.write(new File(renpy,"vc_version.py").toPath(),"version = '8.2.3.24061702'".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Files.write(new File(gameRoot,"game/script_version.txt").toPath(),"(7, 4, 5)".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   RenpyNative.RuntimeInfo autoRuntime=new RenpyNative.RuntimeInfo(ctx,g);
   ok(autoRuntime.engine.equals("8.2.3")&&autoRuntime.script.equals("7.4.5")&&autoRuntime.selected.equals("8.2.3")&&autoRuntime.override.isEmpty(),"Main Plugin Renpy uses executable version, not stale script version");
   RenpyNative.setRuntimeOverride(ctx,g,"7.4.11");
   ok(new RenpyNative.RuntimeInfo(ctx,g).selected.equals("7.4.11"),"Manual runtime preference applies only when explicitly set");
   Game otherGame=new Game("Another","Ren'Py",gameRoot,"");ok(RenpyNative.runtimeOverride(ctx,otherGame).isEmpty(),"Runtime choices stay separate for each game");
   RenpyNative.setRuntimeOverride(ctx,g,"");ok(new RenpyNative.RuntimeInfo(ctx,g).selected.equals("8.2.3"),"Switching Plugin Renpy to automatic restores correct engine selection");
   Files.write(new File(renpy,"vc_version.py").toPath(),"version = u'7.6.3.23091805'".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Files.write(new File(gameRoot,"game/script_version.txt").toPath(),"(7, 6, 3)".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   RenpyNative.RuntimeInfo compat=new RenpyNative.RuntimeInfo(ctx,g);
   ok(compat.engine.equals("7.6.3")&&compat.selected.equals("7.6.3")&&!compat.compatibilityFallback&&compat.autoLabel().contains("7.6.3"),"Plugin UI reports actual engine and exact 7.6.3");
   RenpyNative.setRuntimeOverride(ctx,g,"7.5.3");
   ok(new RenpyNative.RuntimeInfo(ctx,g).selected.equals("7.5.3"),"User's manual choice remains authoritative");
   RenpyNative.setRuntimeOverride(ctx,g,"");
   ok(AssistConfig.source(ctx,g).equals("auto"),"New RenPy game starts with default/base source");
   File exported=TranslationStorage.renpy(gameRoot,"en","vi");TranslationStorage.write(exported,new JSONObject().put("Hello world","Xin chào").toString());
   SharedPreferences prefs=ctx.getSharedPreferences("translation",0);
   ok(AssistConfig.source(ctx,g).equals("en"),"Prior English dictionary preserves English source on upgrade");
   prefs.edit().putString(g.id+"-source-lang","en").commit();
   RenpyNative.LaunchState state=RenpyNative.prepareLaunchState(ctx,g);
   ok(state.enabled&&state.only&&state.hasPref&&state.uri.endsWith("/"+g.id+"/en/vi"),"RenPy saved local dictionary restored and pair-pinned for existing companion, no live provider");
   ok(ManualDictionary.read(TranslationLanguage.dictionary(ctx.getFilesDir(),g.id,"en","vi")).get("Hello world").equals("Xin chào"),"RenPy actual private saved dictionary contains restored text");
   prefs.edit().putBoolean(g.id,false).commit();
   ok(!RenpyNative.prepareLaunchState(ctx,g).enabled,"RenPy explicitly disabled translation remains off");
   prefs.edit().putBoolean(g.id,true).putBoolean(g.id+"-dictionary-only",false).commit();
   RenpyNative.LaunchState live=RenpyNative.prepareLaunchState(ctx,g);
   ok(live.enabled&&!live.only,"RenPy existing explicit live mode unchanged");

   // Exact settings sequence: Auto -> Vietnamese gameplay/export, then
   // English -> Vietnamese after a public live cache already exists.
   prefs.edit().putString(g.id+"-source-lang","auto").commit();
   File autoPublic=TranslationStorage.renpy(gameRoot,"auto","vi");
   TranslationStorage.write(autoPublic,new JSONObject().put("Hello world","Bản Auto cũ").toString());
   RenpyNative.LaunchState autoState=RenpyNative.prepareLaunchState(ctx,g);
   File autoPrivate=TranslationLanguage.dictionary(ctx.getFilesDir(),g.id,"auto","vi");
   ok(autoState.source.equals("auto")&&ManualDictionary.read(autoPrivate).get("Hello world").equals("Bản Auto cũ"),"Auto live public cache restored separately before source switch");
   String autoSaved=Files.readString(autoPrivate.toPath());
   File vi=new File(gameRoot,"game/tl/vietnamese");vi.mkdirs();File fallback=new File(vi,"yuri_runtime_strings.rpy");
   Files.writeString(fallback.toPath(),RenpyLocalization.MARK+"\n# Legacy Auto fallback\ntranslate vietnamese strings:\n    old \"Hello world\"\n    new \"Bản Auto cũ\"\n");
   File current=new File(vi,"yuri_generated/script.rpy");current.getParentFile().mkdirs();
   Files.writeString(current.toPath(),RenpyLocalization.MARK+"\n"+RenpyLocalization.ENGLISH_MARK+"\ntranslate vietnamese strings:\n    old \"Hello world\"\n    new \"Xin chào\"\n");
   RenpyLocalization.schedule(ctx,g,java.util.Collections.singletonMap("Hello world","Bản Auto cũ"),"auto");
   prefs.edit().putString(g.id+"-source-lang","en").commit();
   RenpyNative.prepareLaunchState(ctx,g);
   ok(!Files.readString(fallback.toPath()).contains("old \"Hello world\"")&&Files.readString(current.toPath()).contains("Xin chào"),"Companion launch preflight repairs duplicate legacy Auto translation before engine load");
   ok(Files.readString(autoPrivate.toPath()).equals(autoSaved)&&new JSONObject(Files.readString(autoPublic.toPath())).getString("Hello world").equals("Bản Auto cũ"),"Auto public and private cache survive selecting English");
   Thread.sleep(3500);
   ok(!Files.readString(fallback.toPath()).contains("old \"Hello world\"")&&Files.readString(current.toPath()).contains("Xin chào")&&!Files.readString(current.toPath()).contains("Bản Auto cũ"),"Queued export of previous source cannot reactivate old translations after pair switch");
   prefs.edit().putString(g.id+"-target-lang","ja").commit();
   RenpyNative.LaunchState other=RenpyNative.prepareLaunchState(ctx,g);
   ok(other.target.equals("ja")&&other.uri==null,"RenPy does not apply Vietnamese cache to Japanese target pair");
  } finally{Environment.downloads=null;FilesUtil.remove(root);}
 }
}
