package yuri.vnsvault.vn;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.TranslationStorage;
public final class SavedTranslationLaunchTest {
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 static void write(File f,String data)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),data.getBytes(StandardCharsets.UTF_8));}
 static JSONObject response(LocalServer s,String path)throws Exception{
  HttpURLConnection c=s.openLocal(s.host()+"/__yuri_assist__/"+path,"GET",Collections.emptyMap());
  try{return new JSONObject(CoreTest.body(c));}finally{c.disconnect();}
 }
 static void setupLegacy(File downloads,Game g,String pair)throws Exception{
  File folder=new File(downloads,"Yuri VNSVault/Translations/"+g.title+"-"+g.id.substring(0,8));
  write(new File(folder,"yuri-"+pair+".json"),new JSONObject().put("Hello world","Xin chào").put("With \\C[1] code","Sai mã").put("Obsolete row",new JSONObject().put("old",true)).toString());
 }
 public static void main(String[] args)throws Exception{
  File tmp=Files.createTempDirectory("saved-translation-launch").toFile(),downloads=new File(tmp,"Download");
  Environment.downloads=downloads;
  Context ctx=new Context(new File(tmp,"app"),new File("src/main/assets"));
  SharedPreferences p=ctx.getSharedPreferences("translation",0);
  try{
   for(String engine:new String[]{"MV","MZ"}){
    File root=new File(tmp,engine);write(new File(root,"index.html"),"<html><head></head><body>game</body></html>");
    write(new File(root,engine.equals("MV")?"js/rpg_core.js":"js/rmmz_core.js"),"// fixture");
    Game g=Game.detect(root);p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
    setupLegacy(downloads,g,"en-vi");
    try(LocalServer server=new LocalServer(ctx,g)){
     JSONObject conf=response(server,"config.json"),rows=response(server,"translations.json");
     ok(conf.getBoolean("translation")&&"en".equals(conf.optString("sourceLanguage"))&&"vi".equals(conf.optString("targetLanguage"))&&rows.length()==1&&"Xin chào".equals(rows.optString("Hello world")),engine+" dictionary-only actual launch loads migrated backup; invalid rows skipped");
     ok(TranslationStorage.rpg(g.root(),"en","vi").isFile(),engine+" old game dictionary moved beside game");
     File ja=TranslationLanguage.dictionary(ctx.getFilesDir(),g.id,"en","ja");
     write(ja,new JSONObject().put("Hello world","こんにちは").toString());
     p.edit().putString(g.id+"-target-lang","ja").commit();
     JSONObject still=response(server,"translations.json");
     ok("Xin chào".equals(still.optString("Hello world"))&&"vi".equals(response(server,"dictionary-state.json").optString("targetLanguage")),engine+" active launch stays pinned to selected pair when workshop pair changes");
     boolean rejected=false;try{server.startLive("google","");}catch(IOException e){rejected=true;}
     ok(rejected,engine+" mismatched live provider start blocked before any request");
     p.edit().putBoolean(g.id,false).commit();
     ok(!response(server,"dictionary-state.json").getBoolean("enabled"),engine+" user-disabled saved translation remains disabled");
    }
    try(LocalServer reopened=new LocalServer(ctx,g)){
     reopened.startLive("bing","");
     ok(reopened.live!=null&&"bing".equals(reopened.live.provider),"Bing accepted by "+engine+" selected provider dispatch (no network request made)");
    }
   }
   // Real user-reported shape: selected en->vi, enabled=true, interrupted
   // batch, still more than sixteen thousand already translated rows.
   File largeRoot=new File(tmp,"Existing MV");write(new File(largeRoot,"index.html"),"<html><body>game</body></html>");write(new File(largeRoot,"js/rpg_core.js"),"// fixture");
   Game large=Game.detect(largeRoot);p.edit().putString(large.id+"-source-lang","en").putString(large.id+"-target-lang","vi").putBoolean(large.id,true).commit();
   JSONObject many=new JSONObject();
   for(int i=0;i<16428;i++)many.put("Visible dialogue number "+i,"Lời thoại số "+i);
   many.put("Start game","Bắt đầu").put("Hello \\C[27]","Xin chào \\C[27]");
   write(TranslationLanguage.dictionary(ctx.getFilesDir(),large.id,"en","vi"),many.toString());
   try(LocalServer boot=new LocalServer(ctx,large)){
    JSONObject configuration=response(boot,"config.json"),state=response(boot,"dictionary-state.json"),dictionary=response(boot,"translations.json");
    ok(configuration.getBoolean("translation")&&!configuration.getBoolean("liveTranslation")&&!state.getBoolean("auto")&&dictionary.length()==16430,"Explicitly enabled interrupted MV launch loads all 16,430 existing selected-pair translations without a provider");
    ok("Bắt đầu".equals(dictionary.optString("Start game"))&&"Xin chào \\C[27]".equals(dictionary.optString("Hello \\C[27]"))&&"Lời thoại số 16000".equals(dictionary.optString("Visible dialogue number 16000")),"Actual loopback response preserves representative menu/dialogue/control text");
    ok(TranslationStorage.rpg(large.root(),"en","vi").isFile()&&ManualDictionary.read(TranslationStorage.rpg(large.root(),"en","vi")).size()==16430,"Existing 16,430-row selected dictionary is also saved beside original game without extra public directory");
    ok(AssistConfig.mirrorDictionary(ctx,large).equals(TranslationStorage.rpg(large.root(),"en","vi"))&&!new File(downloads,"Yuri VNSVault/Translations/"+large.title).exists(),"Automatic MV dictionary save is game-local only, no new public backup");
   }
   String[] variants={"XP","VX","VX Ace"},suffixes={"rxdata","rvdata","rvdata2"};
   for(int i=0;i<variants.length;i++){
    File root=new File(tmp,variants[i]);write(new File(root,"Data/Scripts."+suffixes[i]),"stub");
    Game g=Game.detect(root);p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
    setupLegacy(downloads,g,"en-vi");
    File wrapper=AssistConfig.prepareRgss(ctx,g),folder=wrapper.getParentFile();
    JSONObject conf=new JSONObject(TranslationCore.read(new File(folder,"config.json"))),rows=new JSONObject(TranslationCore.read(new File(folder,"translations.json")));
    ok(wrapper.isFile()&&conf.getBoolean("translation")&&rows.length()==1&&"Xin chào".equals(rows.optString("Hello world")),variants[i]+" real RGSS preload has restored selected-pair safe dictionary at startup");
    p.edit().putBoolean(g.id,false).commit();AssistConfig.prepareRgss(ctx,g);
    ok(!new JSONObject(TranslationCore.read(new File(folder,"config.json"))).getBoolean("translation"),variants[i]+" explicit off respected after upgrade");
   }
   File oldRoot=new File(tmp,"Legacy Ace");write(new File(oldRoot,"Data/Scripts.rvdata2"),"stub");
   Game legacy=Game.detect(oldRoot);p.edit().putString(legacy.id+"-source-lang","en").commit();
   File old=TranslationLanguage.dictionary(ctx.getFilesDir(),legacy.id,"auto","vi");
   write(old,new JSONObject().put("Hello world","Tiếng Việt").put("Unapproved label","Không được áp dụng").toString());
   write(new File(ctx.getFilesDir(),"catalog-v4/"+legacy.id+"-auto.json"),new JSONObject().put("Hello world","Map001.rvdata2/event 401").toString());
   // Old default catalog may be unpaired (earlier workshop versions).
   write(new File(ctx.getFilesDir(),"catalog-v4/"+legacy.id+".json"),new JSONObject().put("Hello world","Map001.rvdata2/event 401").toString());
   AssistConfig.prepareRgss(ctx,legacy);
   JSONObject legacyRows=AssistConfig.dictionary(ctx,legacy);
   ok(legacyRows.length()==1&&"Tiếng Việt".equals(legacyRows.optString("Hello world")),"Legacy auto-to-English migration restores approved matching lines without rescanning game");
   File active=TranslationLanguage.dictionary(ctx.getFilesDir(),legacy.id,"en","vi");
   write(active,"{}");WorkshopCache.invalidateDictionary(active);
   AssistConfig.restoreVisible(ctx,legacy);
   ok(AssistConfig.dictionary(ctx,legacy).length()==0,"Intentionally emptied current dictionary is not resurrected from stale backup");
   File renRoot=new File(tmp,"Renpy saved");write(new File(renRoot,"game/script.rpy"),"label start:\n    pass");
   Game ren=Game.detect(renRoot);File localRen=TranslationStorage.renpy(renRoot,"en","vi");
   write(localRen,new JSONObject().put("Welcome player","Chào người chơi").put("Wrong [player]","Sai mã").toString());
   AssistConfig.restoreForLaunch(ctx.getFilesDir(),ren,"en","vi",downloads);
   JSONObject renSaved=AssistConfig.dictionary(ctx,ren,"en","vi");
   ok(renSaved.length()==1&&"Chào người chơi".equals(renSaved.optString("Welcome player")),"RenPy current local tl/vietnamese saved dictionary restored before companion launch");
   File renFallbackRoot=new File(tmp,"Renpy fallback");write(new File(renFallbackRoot,"game/script.rpy"),"label start:\n    pass");
   Game renFallback=Game.detect(renFallbackRoot);setupLegacy(downloads,renFallback,"en-vi");
   AssistConfig.restoreForLaunch(ctx.getFilesDir(),renFallback,"en","vi",downloads);
   ok("Xin chào".equals(AssistConfig.dictionary(ctx,renFallback,"en","vi").optString("Hello world"))&&!TranslationLanguage.dictionary(ctx.getFilesDir(),renFallback.id,"en","ja").isFile(),"RenPy public legacy backup restored for selected language pair only");
   File malformed=new File(tmp,"malformed.json");write(malformed,new JSONObject().put("Hello world","Đã dịch").put("Old metadata",new JSONArray().put(2)).toString());
   ok(ManualDictionary.read(malformed).size()==1&&TranslationCore.read(malformed).contains("Old metadata"),"Legacy malformed row isolated without rewriting file");
  }finally{Environment.downloads=null;FilesUtil.remove(tmp);}
 }
}
