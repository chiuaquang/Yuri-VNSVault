package yuri.vnsvault.vn;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.*;
public final class TyranoLiveLaunchTest{
 static void ok(boolean b,String msg){SavedTranslationLaunchTest.ok(b,msg);}
 static JSONObject bridge(LocalServer server,String... texts)throws Exception{
  HttpURLConnection live=(HttpURLConnection)new URL(server.host()+"/__yuri_assist__/live").openConnection();
  live.setRequestProperty("Cookie",server.cookie());live.setRequestProperty("X-Tsumigeya-Token",server.token);live.setRequestMethod("POST");live.setDoOutput(true);
  try(OutputStream out=live.getOutputStream()){out.write(new JSONObject().put("texts",new JSONArray(java.util.Arrays.asList(texts))).toString().getBytes(StandardCharsets.UTF_8));}
  try{return new JSONObject(CoreTest.body(live)).getJSONObject("translations");}finally{live.disconnect();}
 }
 static HttpURLConnection saveRequest(LocalServer server,String method,String token)throws Exception{
  HttpURLConnection h=(HttpURLConnection)new URL(server.host()+"/__tsumigeya__/save/tyrano/Z2FtZV9zZg.json").openConnection();
  h.setRequestMethod(method);h.setRequestProperty("Cookie",server.cookie());h.setRequestProperty("X-Tsumigeya-Token",token);
  return h;
 }
 static final class LanguageTransport implements LiveTranslationSession.Transport{
  final java.util.List<String> from=new java.util.ArrayList<>();
  public String detect(String sample){if(sample.contains("Bonjour"))return "fr";if(sample.contains("The door"))return "en";return "und";}
  public String mlkit(String text,String source,String target){from.add(source);return "Dịch: "+text;}
  public String http(String u,String b,String a){throw new AssertionError("Unexpected network");}
  public String offline(String p,String t,String f,String to){throw new AssertionError("Unexpected provider");}
 }

 public static void main(String[] args)throws Exception{
  File tmp=Files.createTempDirectory("tyrano-live").toFile();
  Environment.downloads=new File(tmp,"Download");
  Context c=new Context(new File(tmp,"app"),new File("src/main/assets"));
  File root=new File(tmp,"Tyrano"),index=new File(root,"index.html"),scenario=new File(root,"data/scenario/scene.ks");
  SavedTranslationLaunchTest.write(index,"<html><head></head><body></body></html>");
  SavedTranslationLaunchTest.write(new File(root,"tyrano/libs.js"),"// original library fixture");
  SavedTranslationLaunchTest.write(scenario,"Hello world[l]\n");
  Game g=Game.detect(root);
  ok(g!=null&&g.engine.equals("TyranoScript"),"Tyrano fixture recognized");
  SharedPreferences p=c.getSharedPreferences("translation",0);
  p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
  File dict=TranslationLanguage.dictionary(c.getFilesDir(),g.id,"en","vi");
  SavedTranslationLaunchTest.write(dict,new JSONObject().put("Hello world","Xin chào thế giới").toString());
  ok(AssistConfig.translationEnabled(c,g),"Tyrano defaults to saved translations if no explicit toggle");
  p.edit().putBoolean(g.id,false).commit();
  ok(!AssistConfig.translationEnabled(c,g),"Tyrano explicitly disabled remains disabled despite saved dictionary");
  p.edit().remove(g.id).commit();
  p.edit().putString(g.id+"-source-lang","zh-CN").commit();
  ok(!AssistConfig.translationEnabled(c,g),"Tyrano cache never enables a different source language pair");
  p.edit().putString(g.id+"-source-lang","en").commit();
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(c,g)){
   ok(SavedTranslationLaunchTest.response(server,"config.json").getBoolean("translation"),"Tyrano saved-only config enabled before first native render");
   ok(SavedTranslationLaunchTest.response(server,"translations.json").optString("Hello world").equals("Xin chào thế giới"),"Saved Tyrano dictionary served at launch");
   HttpURLConnection page=server.openLocal(server.url(),"GET",java.util.Collections.emptyMap());
   try{String html=CoreTest.body(page);ok(html.contains("android-loader.js")&&!html.contains("src=\"/__yuri_assist__/live.js"),"Tyrano uses own text/tag hook, never MV hook");}finally{page.disconnect();}
   HttpURLConnection lib=server.openLocal(server.host()+"/tyrano/libs.js","GET",java.util.Collections.emptyMap());
   try{String response=CoreTest.body(lib);ok(response.startsWith("// original library fixture")&&response.contains("__YuriTyranoSave"),"Tyrano save bootstrap appended before game init");}finally{lib.disconnect();}
   HttpURLConnection save=saveRequest(server,"PUT",server.token);save.setDoOutput(true);
   try(OutputStream out=save.getOutputStream()){out.write("{\"chapter\":3}".getBytes(StandardCharsets.UTF_8));}
   try{ok(save.getResponseCode()==200,"Tyrano private save write over token bridge");}finally{save.disconnect();}
   HttpURLConnection blocked=saveRequest(server,"GET","invalid-token");
   try{ok(blocked.getResponseCode()==403,"Tyrano save private bridge blocks invalid session token");}finally{blocked.disconnect();}
   JSONObject appearance=server.setTyranoAppearance(YuriFonts.SANS,70,true,60);
   ok(appearance.optString("selectedFontId").equals(YuriFonts.SANS)&&Math.abs(appearance.optDouble("fontScale")-.70)<.001&&Math.abs(appearance.optDouble("wrapWidth")-.60)<.001&&appearance.getBoolean("wordWrap"),"Tyrano appearance applies font, size and wrap width in active session");
   String liveFont=appearance.getString("tyranoFontUrl");
   HttpURLConnection font=server.openLocal(server.host()+liveFont,"GET",java.util.Collections.emptyMap());
   try(InputStream fin=font.getInputStream()){ok(font.getResponseCode()==200&&"font/ttf".equals(font.getContentType())&&fin.read()==0,"Tyrano user-selected registered font served in active session");}finally{font.disconnect();}
   boolean badFont=false;try{server.setTyranoAppearance("../unknown.ttf",70,true,60);}catch(IOException e){badFont=true;}
   ok(badFont&&SavedTranslationLaunchTest.response(server,"config.json").getString("selectedFontId").equals(YuriFonts.SANS),"Tyrano unregistered font rejected without losing active font");
   JSONObject original=server.setTyranoAppearance("",100,false,100);
   ok(!original.getBoolean("selectedFont")&&original.optString("tyranoFontUrl").isEmpty()&&!original.getBoolean("wordWrap"),"Tyrano original font and wrapping restored");
   HttpURLConnection staleFont=server.openLocal(server.host()+liveFont,"GET",java.util.Collections.emptyMap());
   try{ok(staleFont.getResponseCode()==404,"Tyrano stale dynamic font URL no longer serves old selected face");}finally{staleFont.disconnect();}
   server.setTyranoAppearance(YuriFonts.SERIF,80,true,75);
   ok(server.startLive("google","")&&server.live!=null,"Tyrano accepts existing Android live provider");
   ok(SavedTranslationLaunchTest.response(server,"config.json").getBoolean("liveTranslation"),"Tyrano config exposes enabled live translation");
   ok(bridge(server,"Hello world").optString("Hello world").equals("Xin chào thế giới"),"Tyrano live HTTP bridge returns cached translation with no provider network");
   server.editTranslation("Hello world","Chào thế giới","en","vi");
   ok(SavedTranslationLaunchTest.response(server,"translations.json").optString("Hello world").equals("Chào thế giới"),"Manual edit updates Tyrano runtime dictionary");
   server.stopLive();
   ok(!SavedTranslationLaunchTest.response(server,"config.json").getBoolean("liveTranslation"),"Tyrano live can stop");
  }
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(c,g,true)){
   JSONObject conf=SavedTranslationLaunchTest.response(server,"config.json");
   ok(YuriFonts.SERIF.equals(conf.getString("selectedFontId"))&&Math.abs(conf.optDouble("fontScale")-.8)<.001&&Math.abs(conf.optDouble("wrapWidth")-.75)<.001,"Tyrano appearance persisted per game at new launch");
   ok(SavedTranslationLaunchTest.response(server,"translations.json").has("Hello world"),"Tyrano changing font does not change dictionary or selected language pair");
  }
  // Same actual HTTP bridge and pair pinning used by the new Tyrano JS
  // hook. An injected ML Kit transport makes the tests network-independent.
  String english="The door is locked [name] and I cannot open it.",japanese="日本語の台詞です。",french="Bonjour, je parle français ici.";
  for(String source:new String[]{"en","auto"}){
   p.edit().putString(g.id+"-source-lang",source).commit();
   LanguageTransport transport=new LanguageTransport();
   try(LocalServer server=SavedTranslationLaunchTest.openTestServer(c,g,true)){
    server.live=new LiveTranslationSession(server.dictionary,source,"vi","mlkit","","","",transport);
    JSONObject rows=bridge(server,english,japanese,french,"&f.secret_code","voice_id123.ogg");
    ok(rows.has(english)&&rows.optString(english).contains("[name]")&&TranslationCore.valid(english,rows.optString(english)),"Tyrano "+source+" bridge preserves protected parameters");
    ok(!rows.has("&f.secret_code")&&!rows.has("voice_id123.ogg"),"Tyrano "+source+" bridge does not translate game identifiers");
    if(source.equals("en"))ok(rows.length()==1&&!transport.from.isEmpty()&&transport.from.stream().allMatch("en"::equals),"Tyrano explicit English only");
    else ok(rows.length()==3&&new java.util.ArrayList<>(new java.util.LinkedHashSet<>(transport.from)).equals(java.util.Arrays.asList("en","ja","fr")),"Tyrano auto mixed languages");
   }
  }
  p.edit().putString(g.id+"-source-lang","en").putBoolean(g.id+"-live",true).commit();
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(c,g,true)){
   ok(!SavedTranslationLaunchTest.response(server,"config.json").getBoolean("liveTranslation"),"Tyrano skip-live opens without model");
   HttpURLConnection saved=saveRequest(server,"GET",server.token);
   try{ok(new JSONObject(CoreTest.body(saved)).getInt("chapter")==3,"Tyrano private save persists across new game session");}finally{saved.disconnect();}

   ok(bridge(server,"Hello world").length()==0&&SavedTranslationLaunchTest.response(server,"translations.json").has("Hello world"),"Tyrano skip-live preserves saved dictionary");
  }
  yuri.vnsvault.shared.RpgAssistSettings.save(p,g.id,false,true,true,true,"yuri-free","translated",true,1f);
  try(LocalServer free=SavedTranslationLaunchTest.openTestServer(c,g)){
   ok(free.live!=null&&"yuri-free".equals(free.live.provider)&&SavedTranslationLaunchTest.response(free,"config.json").getBoolean("liveTranslation"),"Tyrano Yuri Free direct translation starts");
  }
  Game other=Game.detect(root);
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(c,other,true)){
   HttpURLConnection missing=saveRequest(server,"GET",server.token);
   try{ok(missing.getResponseCode()==404,"Tyrano same save key is isolated by game id");}finally{missing.disconnect();}
  }
  // Exact sample packaging shape: standalone PC saves beside the EXE,
  // loose browser game in resources/app, project config selects file mode.
  File desktop=new File(tmp,"desktop"),app=new File(desktop,"resources/app");
  SavedTranslationLaunchTest.write(new File(app,"index.html"),"<html></html>");
  SavedTranslationLaunchTest.write(new File(app,"tyrano/libs.js"),"// fixture");
  SavedTranslationLaunchTest.write(new File(app,"data/system/Config.tjs"),";configSave=file\n;projectID=fixture\n");
  File outerSave=new File(desktop,"fixture_sf.sav");
  SavedTranslationLaunchTest.write(outerSave,"%7B%22slot%22%3A1%7D");
  SavedTranslationLaunchTest.write(new File(desktop,"other_sf.sav"),"not this project");
  Game electronGame=Game.detect(app);
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(c,electronGame,true)){
   String route=server.host()+"/__yuri_assist__/tyrano-legacy-save/";
   HttpURLConnection permitted=server.openLocal(route+"fixture_sf.sav","GET",java.util.Collections.singletonMap("X-Tsumigeya-Token",server.token));
   try{ok(CoreTest.body(permitted).equals("%7B%22slot%22%3A1%7D"),"Tyrano signed route reads declared project outer save");}finally{permitted.disconnect();}
   HttpURLConnection otherSave=server.openLocal(route+"other_sf.sav","GET",java.util.Collections.singletonMap("X-Tsumigeya-Token",server.token));
   try{ok(otherSave.getResponseCode()==404,"Tyrano outer route excludes other project");}finally{otherSave.disconnect();}
   HttpURLConnection noToken=server.openLocal(route+"fixture_sf.sav","GET",java.util.Collections.emptyMap());
   try{ok(noToken.getResponseCode()==403,"Tyrano legacy save requires token");}finally{noToken.disconnect();}
  }
  boolean traversalRejected=false;try{LocalServer.tyranoLegacySave(app,"../fixture_sf.sav");}catch(IOException e){traversalRejected=true;}
  ok(traversalRejected,"Tyrano legacy save rejects traversal");
  File symlink=new File(desktop,"fixture_tyrano_data.sav");Files.createSymbolicLink(symlink.toPath(),outerSave.toPath());
  boolean linkRejected=false;try{LocalServer.tyranoLegacySave(app,symlink.getName());}catch(IOException e){linkRejected=true;}
  ok(linkRejected,"Tyrano legacy save refuses symlinks");
  ok(Files.readString(outerSave.toPath()).equals("%7B%22slot%22%3A1%7D"),"Tyrano outer PC save untouched");
  File assets=new File(tmp,"asset-case");assets.mkdirs();
  File bg=new File(assets,"BgImage");bg.mkdirs();
  for(int i=0;i<512;i++)SavedTranslationLaunchTest.write(new File(bg,"Image"+i+".PNG"),"fixture");
  LocalServer.CaseIndex cache=new LocalServer.CaseIndex();
  for(int i=0;i<512;i++){
   File hit=LocalServer.gameResource(assets,"bgimage/image"+i+".png",false,cache);
   if(!hit.getName().equals("Image"+i+".PNG"))throw new AssertionError("Wrong case match "+i);
  }
  ok(cache.scanCount()==2,"Tyrano 512 Windows-case asset lookups list only two directories");
  File ambig=new File(bg,"duplicate.png"),ambig2=new File(bg,"DUPLICATE.PNG");
  SavedTranslationLaunchTest.write(ambig,"a");SavedTranslationLaunchTest.write(ambig2,"b");
  LocalServer.CaseIndex fresh=new LocalServer.CaseIndex();
  ok(LocalServer.gameResource(assets,"BgImage/duplicate.png",false,fresh).equals(ambig.getCanonicalFile()),"Tyrano case collision exact filename takes precedence");
  ok(!LocalServer.gameResource(assets,"BgImage/Duplicate.png",false,fresh).isFile(),"Tyrano ambiguous case alias rejected");
  File outside=new File(tmp,"outside.txt");SavedTranslationLaunchTest.write(outside,"private");
  Files.createSymbolicLink(new File(bg,"Unsafe.png").toPath(),outside.toPath());
  boolean rejected=false;try{LocalServer.gameResource(assets,"bgimage/unsafe.png",false,new LocalServer.CaseIndex());}catch(IOException e){rejected=true;}
  ok(rejected,"Tyrano cached case alias cannot escape game root");
  ok(Files.readString(new File(root,"tyrano/libs.js").toPath()).equals("// original library fixture"),"Tyrano original engine code preserved");
  ok(Files.readString(scenario.toPath()).equals("Hello world[l]\n"),"Tyrano original script preserved");
 }
}
