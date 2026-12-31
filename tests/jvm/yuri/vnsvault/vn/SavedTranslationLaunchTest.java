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
import yuri.vnsvault.shared.RpgAssistSettings;
import yuri.vnsvault.shared.RenpyAssistSettings;
import yuri.vnsvault.shared.LiveChoices;
public final class SavedTranslationLaunchTest {
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 static void write(File f,String data)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),data.getBytes(StandardCharsets.UTF_8));}
 static JSONObject response(LocalServer s,String path)throws Exception{
  HttpURLConnection c=s.openLocal(s.host()+"/__yuri_assist__/"+path,"GET",Collections.emptyMap());
  try{return new JSONObject(CoreTest.body(c));}finally{c.disconnect();}
 }
 // Tests share a host with other fixtures; pick a fresh loopback port for each launch.
 static LocalServer openTestServer(Context c,Game g)throws Exception{return openTestServer(c,g,false);}
 static LocalServer openTestServer(Context c,Game g,boolean skipLive)throws Exception{
  for(int i=0;i<8;i++){try(ServerSocket probe=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){g.port=probe.getLocalPort();}
   try{return new LocalServer(c,g,skipLive);}catch(BindException collision){if(i==7)throw collision;}
  }throw new AssertionError("No test port available");
 }
 static void setupLegacy(File downloads,Game g,String pair)throws Exception{
  File folder=new File(downloads,"Yuri VNSVault/Translations/"+g.title+"-"+g.id.substring(0,8));
  write(new File(folder,"yuri-"+pair+".json"),new JSONObject().put("Hello world","Xin chào").put("With \\C[1] code","Sai mã").put("Obsolete row",new JSONObject().put("old",true)).toString());
 }
 public static void main(String[] args)throws Exception{
  ok("translated".equals(RpgAssistSettings.displayOnEnable("original")),"Enabling in-game translation restores translated display instead of original-only");
  ok("bilingual".equals(RpgAssistSettings.displayOnEnable("bilingual")),"Explicit bilingual preference survives in-game translation mode selection");
  File tmp=Files.createTempDirectory("saved-translation-launch").toFile(),downloads=new File(tmp,"Download");
  Environment.downloads=downloads;
  Context ctx=new Context(new File(tmp,"app"),new File("src/main/assets"));
  SharedPreferences p=ctx.getSharedPreferences("translation",0);
  try{
   for(String engine:new String[]{"RPG Maker MV","RPG Maker MZ","RPG Maker XP","RPG Maker VX","RPG Maker VX Ace","Ren'Py","RPG Maker 2000/2003","TyranoScript","NScripter"}){
    Game g=new Game("Pair test",engine,new File(tmp,"pair-"+engine),"");
    p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
    File old=AssistConfig.dictionaryFile(ctx,g);write(old,"{\"Hello world\":\"Xin chào\"}");
    AssistConfig.LanguagePair draft=new AssistConfig.LanguagePair(ctx,g);
    draft.from="auto";draft.to="ja";
    ok(draft.changed(ctx,g)&&AssistConfig.source(ctx,g).equals("en")&&AssistConfig.target(ctx,g).equals("vi"),engine+" help language picker remains a draft before Save");
    ok(draft.validationError(true,true).contains("dừng tác vụ")&&draft.validationError(false,true).isEmpty(),engine+" pair changes blocked for active automatic jobs");
    draft.from="ja";ok(!draft.validationError(true,false).isEmpty(),engine+" identical source and target rejected");draft.from="auto";
    SharedPreferences.Editor editor=draft.stage(p.edit(),g);
    if(Game.rgss(engine)||engine.startsWith("RPG Maker M"))RpgAssistSettings.stage(editor,g.id,Game.rgss(engine),true,true,false,"mlkit","translated",true,1f);
    else if(engine.equals("Ren'Py"))RenpyAssistSettings.stage(editor,g.id,true,true,false,"mlkit");
    else ModelSettings.stageGameChoice(editor,g,"mlkit").putBoolean(g.id,true);
    editor.apply();
    JSONObject config=AssistConfig.config(ctx,g);
    ok("auto".equals(config.getString("sourceLanguage"))&&"ja".equals(config.getString("targetLanguage"))&&"mlkit".equals(ModelSettings.gameChoice(ctx,g)),engine+" saved help pair shares canonical runtime/workshop preferences");
    ok(!old.equals(AssistConfig.dictionaryFile(ctx,g))&&"{\"Hello world\":\"Xin chào\"}".equals(TranslationCore.read(old)),engine+" previous dictionary preserved when switching languages");
   }
   for(String engine:new String[]{"MV","MZ"}){
    File root=new File(tmp,engine);write(new File(root,"index.html"),"<html><head></head><body>game</body></html>");
    write(new File(root,engine.equals("MV")?"js/rpg_core.js":"js/rmmz_core.js"),"// fixture");
    Game g=Game.detect(root);p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
    setupLegacy(downloads,g,"en-vi");
    p.edit().putString(g.id+YuriFonts.KEY,YuriFonts.SANS).commit();
    try(LocalServer fontServer=openTestServer(ctx,g,true)){
     ok(response(fontServer,"config.json").getBoolean("selectedFont"),engine+" chosen font bound to actual launch");
     HttpURLConnection fc=fontServer.openLocal(fontServer.host()+"/__yuri_assist__/selected-font","GET",Collections.emptyMap());
     try(InputStream fin=fc.getInputStream()){ok(fc.getResponseCode()==200&&"font/ttf".equals(fc.getContentType())&&fin.read()==0,engine+" per-game font served on guarded loopback");}finally{fc.disconnect();}
     p.edit().remove(g.id+YuriFonts.KEY).commit();
     ok(response(fontServer,"config.json").getBoolean("selectedFont"),engine+" running game retains previously selected font until reopen");
    }
    try(LocalServer noFont=openTestServer(ctx,g,true)){ok(!response(noFont,"config.json").getBoolean("selectedFont"),engine+" default font restored upon next launch");}
    try(LocalServer appearance=openTestServer(ctx,g,true)){
     JSONObject before=response(appearance,"config.json");ok(!before.getBoolean("fontSizeExplicit"),engine+" original size untouched before explicit appearance setting");
     JSONObject changed=appearance.setMvAppearance(YuriFonts.SANS,65,true,70);
     ok(changed.getBoolean("fontSizeExplicit")&&changed.getBoolean("selectedFont")&&Math.abs(changed.getDouble("fontScale")-.65)<.001&&Math.abs(changed.getDouble("wrapWidth")-.7)<.001,engine+" appearance applied to active native bitmap config without restarting");
     String path=changed.getString("mvFontUrl");HttpURLConnection font=appearance.openLocal(appearance.host()+path,"GET",Collections.emptyMap());
     try(InputStream fin=font.getInputStream()){ok(font.getResponseCode()==200&&"font/ttf".equals(font.getContentType())&&fin.read()==0,engine+" live selected font bytes served by guarded local endpoint");}finally{font.disconnect();}
     HttpURLConnection unauth=(HttpURLConnection)new URL(appearance.host()+path).openConnection();try{ok(unauth.getResponseCode()==403,engine+" unauthorized live font request blocked");}finally{unauth.disconnect();}
     boolean rejected=false;try{appearance.setMvAppearance("../unknown",70,true,80);}catch(IOException e){rejected=true;}
     ok(rejected&&response(appearance,"config.json").optString("selectedFontId").equals(YuriFonts.SANS),engine+" invalid live font rejected without changing active selection");
     JSONObject updated=appearance.setMvAppearance(YuriFonts.SERIF,80,false,90);
     HttpURLConnection stale=appearance.openLocal(appearance.host()+path,"GET",Collections.emptyMap());try{ok(stale.getResponseCode()==404&&!updated.getString("mvFontUrl").equals(path),engine+" switching font invalidates stale revision URL");}finally{stale.disconnect();}
     ok(!updated.getBoolean("wordWrap")&&Math.abs(updated.getDouble("fontScale")-.8)<.001,engine+" live word wrap and text size both changed");
    }
    try(LocalServer appearance=openTestServer(ctx,g,true)){
     JSONObject restored=response(appearance,"config.json");ok(restored.optString("selectedFontId").equals(YuriFonts.SERIF)&&restored.getBoolean("fontSizeExplicit")&&Math.abs(restored.getDouble("fontScale")-.8)<.001,engine+" live appearance saved per game and restored on next launch");
     JSONObject original=appearance.setMvAppearance("",100,true,100);ok(!original.getBoolean("selectedFont")&&original.getString("mvFontUrl").isEmpty()&&original.getDouble("fontScale")==1,engine+" original font and size restored during active game");
    }


    ModelSettings.setDefault(ctx,false,"index35");
    ok("index35".equals(ModelSettings.gameChoice(ctx,g)),engine+" unset game follows global model default");
    SharedPreferences legacySettings=ctx.getSharedPreferences("translate_settings",0);
    legacySettings.edit().putString(g.id+"-provider","Google ML Kit (offline)").commit();
    ok("mlkit".equals(ModelSettings.gameChoice(ctx,g)),engine+" upgrade retains old workshop provider selection");
    try(LocalServer server=openTestServer(ctx,g)){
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
    try(LocalServer reopened=openTestServer(ctx,g)){
     reopened.startLive("bing","");
     ok(reopened.live!=null&&"bing".equals(reopened.live.provider),"Bing accepted by "+engine+" selected provider dispatch (no network request made)");
    }
    // Exactly the same preference save method used by MainActivity's new
    // RPG help dialog. Check all model mappings, preserve legacy selections,
    // and then exercise the real launch/config endpoint without network calls.
    p.edit().putBoolean(g.id+"-live",true).putString(g.id+"-live-provider","index").putString(g.id+"-live-model","Index-Translate-2B").commit();
    ok(RpgAssistSettings.live(p,g.id,false)&&"index2".equals(RpgAssistSettings.choice(p,g.id,false,"mlkit")),engine+" legacy realtime selection shown in new panel");
    boolean mapped=true;
    for(String choice:LiveChoices.IDS){
     RpgAssistSettings.save(p,g.id,false,true,true,true,choice,"bilingual",false,.81f);
     mapped &= choice.equals(RpgAssistSettings.choice(p,g.id,false,"mlkit")) && LiveChoices.provider(choice).equals(p.getString(g.id+"-live-provider","")) && LiveChoices.model(choice).equals(p.getString(g.id+"-live-model",""));
    }
    ok(mapped,engine+" all 12 model choices roundtrip to native live preferences");
    ok("bing".equals(ModelSettings.gameChoice(ctx,g)),engine+" saved help-panel model is authoritative over stale legacy workshop value");
    ModelSettings.setDefault(ctx,false,"index2");
    ok("bing".equals(ModelSettings.gameChoice(ctx,g)),engine+" new global default cannot overwrite explicit selected model");
    ModelSettings.setGameChoice(ctx,g,"index35");
    ok("index35".equals(ModelSettings.gameChoice(ctx,g))&&p.getBoolean(g.id+"-live",false),engine+" workshop model selection updates same runtime model without changing live toggle");
    boolean labels=true;
    for(String choice:LiveChoices.IDS)labels &= choice.equals(ModelSettings.workshopChoice(ModelSettings.workshopLabel(choice),LiveChoices.model(choice),"index9"));
    ok(labels,engine+" workshop labels map back to all selected model IDs");
    p.edit().putString(g.id+"-target-lang","vi").commit();
    String providerChoice=engine.equals("MV")?"mlkit":"index35";
    RpgAssistSettings.save(p,g.id,false,true,true,true,providerChoice,"bilingual",false,.61f);
    p.edit().putInt(g.id+"-wrap-width",75).commit();
    try(LocalServer configured=openTestServer(ctx,g)){
     JSONObject conf=response(configured,"config.json");
     ok(configured.live!=null&&LiveChoices.provider(providerChoice).equals(configured.live.provider)&&LiveChoices.model(providerChoice).equals(configured.live.model)&&conf.getBoolean("liveTranslation"),engine+" new help settings automatically start selected provider at launch");
     ok(Math.abs(conf.getDouble("wrapWidth")-.75)<.0001,engine+" actual runtime receives configured wrap width");
     ok(conf.getBoolean("translation")&&conf.getBoolean("cheats")&&!conf.getBoolean("wordWrap")&&"bilingual".equals(conf.getString("displayMode"))&&Math.abs(conf.getDouble("fontScale")-.61)<.0001,engine+" new panel translation, trainer, font and wrapping reach actual runtime config");
     ok("en".equals(conf.getString("sourceLanguage"))&&"vi".equals(conf.getString("targetLanguage")),engine+" new panel preserves active language pair");
    }
    RpgAssistSettings.save(p,g.id,false,true,true,true,"yuri-free","bilingual",false,.61f);
    try(LocalServer free=openTestServer(ctx,g)){
     ok(free.live!=null&&"yuri-free".equals(free.live.provider)&&free.live.configuredModel.equals("deepseek/deepseek-v4.1-flash-1214-jb")&&response(free,"config.json").getBoolean("liveTranslation"),engine+" Yuri DeepSeek Free direct translation starts with fixed model and no key");
    }
    RpgAssistSettings.save(p,g.id,false,true,true,true,providerChoice,"bilingual",false,.61f);
    try(LocalServer skipped=openTestServer(ctx,g,true)){
     JSONObject conf=response(skipped,"config.json");
     ok(skipped.live==null&&!conf.getBoolean("liveTranslation")&&conf.getBoolean("translation")&&"Xin chào".equals(response(skipped,"translations.json").optString("Hello world")),engine+" explicitly skipping missing model enters with saved translation, never starts provider");
     ok(p.getBoolean(g.id+"-live",false)&&providerChoice.equals(ModelSettings.gameChoice(ctx,g)),engine+" skip is session-only; selected provider and live preference retained");
    }
    RpgAssistSettings.save(p,g.id,false,true,false,false,providerChoice,"translated",true,1f);
    try(LocalServer saved=openTestServer(ctx,g)){
     JSONObject conf=response(saved,"config.json");
     ok(saved.live==null&&!conf.getBoolean("liveTranslation")&&!conf.getBoolean("cheats")&&conf.getBoolean("wordWrap")&&conf.getBoolean("translation")&&"Xin chào".equals(response(saved,"translations.json").optString("Hello world")),engine+" disabling live still displays saved dictionary");
    }
    RpgAssistSettings.save(p,g.id,false,false,false,false,providerChoice,"original",true,.92f);
    try(LocalServer off=openTestServer(ctx,g)){
     JSONObject conf=response(off,"config.json");
     ok(!conf.getBoolean("translation")&&!conf.getBoolean("liveTranslation")&&"original".equals(conf.getString("displayMode")),engine+" explicit disable stays disabled at launch");
    }
   }
   yuri.vnsvault.shared.SessionLiveOverride.set("one-session",true);
   ok(yuri.vnsvault.shared.SessionLiveOverride.skipped("one-session")&&!yuri.vnsvault.shared.SessionLiveOverride.skipped("other-session"),"RGSS skip applies only to selected game session");
   yuri.vnsvault.shared.SessionLiveOverride.set("one-session",false);
   ok(!yuri.vnsvault.shared.SessionLiveOverride.skipped("one-session"),"RGSS normal next launch clears skip");
   // Real user-reported shape: selected en->vi, enabled=true, interrupted
   // batch, still more than sixteen thousand already translated rows.
   File largeRoot=new File(tmp,"Existing MV");write(new File(largeRoot,"index.html"),"<html><body>game</body></html>");write(new File(largeRoot,"js/rpg_core.js"),"// fixture");
   Game large=Game.detect(largeRoot);p.edit().putString(large.id+"-source-lang","en").putString(large.id+"-target-lang","vi").putBoolean(large.id,true).commit();
   JSONObject many=new JSONObject();
   for(int i=0;i<16428;i++)many.put("Visible dialogue number "+i,"Lời thoại số "+i);
   many.put("Start game","Bắt đầu").put("Hello \\C[27]","Xin chào \\C[27]");
   write(TranslationLanguage.dictionary(ctx.getFilesDir(),large.id,"en","vi"),many.toString());
   try(LocalServer boot=openTestServer(ctx,large)){
    JSONObject configuration=response(boot,"config.json"),state=response(boot,"dictionary-state.json"),dictionary=response(boot,"translations.json");
    ok(configuration.getBoolean("translation")&&!configuration.getBoolean("liveTranslation")&&!state.getBoolean("auto")&&dictionary.length()==16430,"Explicitly enabled interrupted MV launch loads all 16,430 existing selected-pair translations without a provider");
    ok("Bắt đầu".equals(dictionary.optString("Start game"))&&"Xin chào \\C[27]".equals(dictionary.optString("Hello \\C[27]"))&&"Lời thoại số 16000".equals(dictionary.optString("Visible dialogue number 16000")),"Actual loopback response preserves representative menu/dialogue/control text");
    ok(TranslationStorage.rpg(large.root(),"en","vi").isFile()&&ManualDictionary.read(TranslationStorage.rpg(large.root(),"en","vi")).size()==16430,"Existing 16,430-row selected dictionary is also saved beside original game without extra public directory");
    ok(AssistConfig.mirrorDictionary(ctx,large).equals(TranslationStorage.rpg(large.root(),"en","vi"))&&!new File(downloads,"Yuri VNSVault/Translations/"+large.title).exists(),"Automatic MV dictionary save is game-local only, no new public backup");
    LocalServer.DictionarySnapshot initial=boot.dictionarySnapshot();
    ok(boot.cachedDictionaryCount()==16430&&initial==boot.dictionarySnapshot(),"16,430-row title uses immutable already-encoded snapshot");
    for(int i=0;i<40;i++)if(boot.cachedDictionaryCount()!=16430||boot.dictionarySnapshot()!=initial)throw new AssertionError("Unchanged dictionary re-encoded");ok(true,"40 menu and dictionary reads reuse one encoded snapshot");
    File working=TranslationLanguage.dictionary(ctx.getFilesDir(),large.id,"en","vi");
    for(int i=0;i<20;i++)ManualDictionary.mergeMissing(working,Collections.singletonMap("New visible sentence "+i,"Bản dịch mới "+i));
    ok(boot.cachedDictionaryCount()==16430,"Menu count remains nonblocking while new dictionary waits for HTTP snapshot");
    LocalServer.DictionarySnapshot next=boot.dictionarySnapshot();
    ok(next!=initial&&next==boot.dictionarySnapshot()&&boot.cachedDictionaryCount()==16450&&response(boot,"translations.json").length()==16450,"Twenty live additions update large saved dictionary once and preserve all old rows");
    ManualDictionary.update(working,"Start game","Khởi đầu");
    JSONObject revised=response(boot,"translations.json");
    ok("Khởi đầu".equals(revised.optString("Start game"))&&revised.length()==16450,"Manual edit invalidates cache without deleting previous translations");

   }
   String[] variants={"XP","VX","VX Ace"},suffixes={"rxdata","rvdata","rvdata2"};
   for(int i=0;i<variants.length;i++){
    File root=new File(tmp,variants[i]);write(new File(root,"Data/Scripts."+suffixes[i]),"stub");
    Game g=Game.detect(root);p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").commit();
    setupLegacy(downloads,g,"en-vi");
    p.edit().putString(g.id+YuriFonts.KEY,YuriFonts.SERIF).commit();
    YuriFonts.Entry chosen=YuriFonts.selected(ctx,g);
    File mount=YuriFonts.prepare(ctx,chosen);
    ok(mount.isFile()&&mount.getParentFile().getName().equals("Fonts")&&mount.getParentFile().getParentFile().equals(YuriFonts.mount(ctx,chosen)),variants[i]+" selected native font is in private RTP Fonts root");
    JSONObject fontConfig=AssistConfig.config(ctx,g);
    ok(fontConfig.getBoolean("selectedFont")&&"Noto Serif".equals(fontConfig.getString("fontFamily")),variants[i]+" correct mkxp font family in launch configuration");
    p.edit().remove(g.id+YuriFonts.KEY).commit();
    File wrapper=AssistConfig.prepareRgss(ctx,g),folder=wrapper.getParentFile();
    JSONObject conf=new JSONObject(TranslationCore.read(new File(folder,"config.json"))),rows=new JSONObject(TranslationCore.read(new File(folder,"translations.json")));
    ok(wrapper.isFile()&&conf.getBoolean("translation")&&rows.length()==1&&"Xin chào".equals(rows.optString("Hello world")),variants[i]+" real RGSS preload has restored selected-pair safe dictionary at startup");
    p.edit().putBoolean(g.id,false).commit();AssistConfig.prepareRgss(ctx,g);
    ok(!new JSONObject(TranslationCore.read(new File(folder,"config.json"))).getBoolean("translation"),variants[i]+" explicit off respected after upgrade");
    RpgAssistSettings.save(p,g.id,true,true,true,true,"bing","bilingual",false,.82f);
    AssistConfig.prepareRgss(ctx,g);JSONObject common=new JSONObject(TranslationCore.read(new File(folder,"config.json")));
    ok("bing".equals(RpgAssistSettings.choice(p,g.id,true,"mlkit"))&&RpgAssistSettings.live(p,g.id,true)&&common.getBoolean("live")&&common.getBoolean("cheats")&&!common.getBoolean("wordWrap")&&"bilingual".equals(common.getString("displayMode"))&&Math.abs(common.getDouble("fontScale")-.82)<.0001,variants[i]+" shared panel retains original RGSS preference semantics");
    ok(!p.contains(g.id+"-live-provider"),variants[i]+" shared panel never writes MV/MZ provider keys for RGSS");
    // This is the actual provider's layout writer, not a mock of config.json.
    List<String> mounts=new ArrayList<>();for(YuriFonts.Entry e:YuriFonts.rgssLaunchEntries(ctx,g)){YuriFonts.prepare(ctx,e);mounts.add(e.id);}
    ok(mounts.contains(YuriFonts.SANS)&&mounts.contains(YuriFonts.SERIF)&&mounts.size()==2,variants[i]+" both bundled fonts are prepared for live switching");
    AssistConfig.prepareRgss(ctx,g,mounts);
    File configFile=new File(folder,"config.json"),dictionaryFile=new File(folder,"translations.json");
    String originalRows=TranslationCore.read(dictionaryFile);
    JSONObject liveLayout=AssistConfig.saveRgssLayout(ctx,g,YuriFonts.SERIF,76,true,67);
    ok(liveLayout.getBoolean("selectedFont")&&"Noto Serif".equals(liveLayout.getString("fontFamily"))&&YuriFonts.SERIF.equals(liveLayout.getString("selectedFontId"))&&liveLayout.getBoolean("wordWrap")&&Math.abs(liveLayout.getDouble("fontScale")-.76)<.0001&&Math.abs(liveLayout.getDouble("wrapWidth")-.67)<.0001,variants[i]+" running native config immediately receives font, size and wrap choices");
    ok(TranslationCore.read(configFile).equals(liveLayout.toString())&&originalRows.equals(TranslationCore.read(dictionaryFile))&&liveLayout.getBoolean("live")&&liveLayout.getBoolean("cheats")&&"bing".equals(ModelSettings.gameChoice(ctx,g)),variants[i]+" layout-only update leaves dictionary, live model and trainer unchanged");
    AssistConfig.syncRgssConfig(ctx,g);
    JSONObject retained=new JSONObject(TranslationCore.read(configFile));
    ok(AssistConfig.rgssMountedFontIds(retained).equals(mounts)&&YuriFonts.SERIF.equals(retained.getString("selectedFontId"))&&p.getInt(g.id+"-wrap-width",0)==67,variants[i]+" config sync retains mounted font allowlist and persisted layout");
    String beforeInvalid=TranslationCore.read(configFile);boolean invalid=false;
    try{AssistConfig.saveRgssLayout(ctx,g,YuriFonts.SANS,49,true,101);}catch(IOException expected){invalid=true;}
    ok(invalid&&beforeInvalid.equals(TranslationCore.read(configFile))&&p.getString(g.id+YuriFonts.KEY,"").equals(YuriFonts.SERIF),variants[i]+" invalid layout blocked without changing active config/preferences");
    AssistConfig.saveRgssLayout(ctx,g,"",92,false,100);
    JSONObject originalFont=new JSONObject(TranslationCore.read(configFile));
    ok(!originalFont.getBoolean("selectedFont")&&!originalFont.getBoolean("wordWrap")&&"Noto Sans".equals(originalFont.getString("fontVietnameseFallback")),variants[i]+" restore original font live keeps Vietnamese fallback available");
    AssistConfig.prepareRgss(ctx,g,Collections.singletonList(YuriFonts.SANS));
    String notMounted=TranslationCore.read(configFile);boolean refused=false;
    try{AssistConfig.saveRgssLayout(ctx,g,YuriFonts.SERIF,92,true,100);}catch(IOException expected){refused=true;}
    ok(refused&&notMounted.equals(TranslationCore.read(configFile)),variants[i]+" rejects a known font that was not mounted at startup");
    p.edit().putString(g.id+YuriFonts.KEY,YuriFonts.SERIF).commit();AssistConfig.syncRgssConfig(ctx,g);
    ok(!new JSONObject(TranslationCore.read(configFile)).getBoolean("selectedFont"),variants[i]+" external unmounted font selection waits for a fresh game launch");
    p.edit().remove(g.id+YuriFonts.KEY).putString(g.id+"-target-lang","ja").commit();String beforePair=TranslationCore.read(configFile);boolean mismatch=false;
    try{AssistConfig.saveRgssLayout(ctx,g,YuriFonts.SANS,88,true,75);}catch(IOException expected){mismatch=true;}
    ok(mismatch&&beforePair.equals(TranslationCore.read(configFile)),variants[i]+" live settings refuse workshop pair changes until reopen");
    p.edit().putString(g.id+"-target-lang","vi").commit();

   }
   // Mount budget uses a separate private library with registered synthetic
   // file lengths; actual font import parsing is covered by FontFile tests.
   Context fontCtx=new Context(new File(tmp,"mount-budget-app"),new File("src/main/assets"));
   File capRoot=new File(tmp,"Cap Ace");write(new File(capRoot,"Data/Scripts.rvdata2"),"stub");Game cap=Game.detect(capRoot);
   String chosenId=String.format("%064x",99),largeId=String.format("%064x",2);
   for(int i=0;i<12;i++){
    String id=i==0?chosenId:String.format("%064x",i);String family=i==0?"Z selected":String.format("A face %02d",i);
    YuriFonts.Entry e=new YuriFonts.Entry(id,family,null,"ttf",true);File file=YuriFonts.file(fontCtx,e);file.getParentFile().mkdirs();
    try(RandomAccessFile rf=new RandomAccessFile(file,"rw")){rf.setLength(i<=2?12L*1024*1024:1024L);}
    YuriFonts.prefs(fontCtx).edit().putString(id,family+"\nttf\ntrue").commit();
   }
   fontCtx.getSharedPreferences("translation",0).edit().putString(cap.id+YuriFonts.KEY,chosenId).commit();
   java.util.List<YuriFonts.Entry> offered=YuriFonts.rgssLaunchEntries(fontCtx,cap);java.util.List<String> ids=new ArrayList<>();long bytes=0;
   for(YuriFonts.Entry e:offered){ids.add(e.id);if(e.asset==null)bytes+=YuriFonts.file(fontCtx,e).length();}
   ok(ids.size()==YuriFonts.RGSS_MAX_MOUNTS&&ids.get(0).equals(chosenId)&&ids.contains(YuriFonts.SANS)&&ids.contains(YuriFonts.SERIF),"RGSS mount budget retains chosen first, both built-ins and multiple registered fonts");
   ok(bytes<=YuriFonts.RGSS_MAX_IMPORTED_BYTES&&!ids.contains(largeId),"RGSS imported font byte budget skips oversized aggregate and continues with small fonts");
   AssistConfig.prepareRgss(fontCtx,cap,ids);JSONObject mounted=new JSONObject(TranslationCore.read(new File(AssistConfig.directory(fontCtx,cap),"config.json")));
   ok(AssistConfig.rgssMountedFontIds(mounted).equals(ids),"RGSS active allowlist preserves all eight validated mount IDs");
   JSONObject imported=AssistConfig.saveRgssLayout(fontCtx,cap,ids.get(ids.size()-1),80,true,75);
   ok(imported.getBoolean("selectedFont")&&imported.getString("selectedFontId").equals(ids.get(ids.size()-1)),"RGSS second registered imported face switches in the active session");
   boolean unmounted=false;try{AssistConfig.saveRgssLayout(fontCtx,cap,largeId,80,true,75);}catch(IOException expected){unmounted=true;}
   ok(unmounted,"RGSS registered font excluded by byte budget requires reopening");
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
   ModelSettings.setDefault(ctx,true,"index2");
   ok("index2".equals(RenpyNative.liveChoice(ctx,ren)),"RenPy unset game uses its engine default");
   ModelSettings.setGameChoice(ctx,ren,"mlkit");ModelSettings.setDefault(ctx,true,"bing");
   ok("mlkit".equals(RenpyNative.liveChoice(ctx,ren))&&!p.contains(ren.id),"RenPy per-game model stays selected without enabling translation");
   write(localRen,new JSONObject().put("Welcome player","Chào người chơi").put("Wrong [player]","Sai mã").toString());
   AssistConfig.restoreForLaunch(ctx.getFilesDir(),ren,"en","vi",downloads);
   JSONObject renSaved=AssistConfig.dictionary(ctx,ren,"en","vi");
   ok(renSaved.length()==1&&"Chào người chơi".equals(renSaved.optString("Welcome player")),"RenPy current local tl/vietnamese saved dictionary restored before companion launch");
   ok(!RenpyAssistSettings.live(p,ren.id,true),"RenPy inferred enablement from stored translations remains dictionary-only");
   RenpyAssistSettings.save(p,ren.id,true,true,false,"bing");
   ok(p.getBoolean(ren.id,false)&&p.getBoolean(ren.id+"-trainer",false)&&!RenpyAssistSettings.live(p,ren.id,true)&&"bing".equals(ModelSettings.gameChoice(ctx,ren)),"RenPy help saves offline dictionary and provider independently");
   RenpyAssistSettings.save(p,ren.id,true,false,true,"mlkit");
   ok(RenpyAssistSettings.live(p,ren.id,true)&&!p.getBoolean(ren.id+"-trainer",true)&&"mlkit".equals(RenpyNative.liveChoice(ctx,ren)),"RenPy help uses actual runtime model and live preference");
   RenpyAssistSettings.save(p,ren.id,false,false,false,"index35");
   ok(!p.getBoolean(ren.id,true)&&!RenpyAssistSettings.live(p,ren.id,false)&&"index35".equals(RenpyNative.liveChoice(ctx,ren)),"RenPy disabling translation preserves selected model");
   File renFallbackRoot=new File(tmp,"Renpy fallback");write(new File(renFallbackRoot,"game/script.rpy"),"label start:\n    pass");
   Game renFallback=Game.detect(renFallbackRoot);setupLegacy(downloads,renFallback,"en-vi");
   AssistConfig.restoreForLaunch(ctx.getFilesDir(),renFallback,"en","vi",downloads);
   ok("Xin chào".equals(AssistConfig.dictionary(ctx,renFallback,"en","vi").optString("Hello world"))&&!TranslationLanguage.dictionary(ctx.getFilesDir(),renFallback.id,"en","ja").isFile(),"RenPy public legacy backup restored for selected language pair only");
   File malformed=new File(tmp,"malformed.json");write(malformed,new JSONObject().put("Hello world","Đã dịch").put("Old metadata",new JSONArray().put(2)).toString());
   ok(ManualDictionary.read(malformed).size()==1&&TranslationCore.read(malformed).contains("Old metadata"),"Legacy malformed row isolated without rewriting file");
  }finally{Environment.downloads=null;FilesUtil.remove(tmp);}
 }
}
