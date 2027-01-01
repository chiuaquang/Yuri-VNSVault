package yuri.vnsvault.vn;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.LiveChoices;
import yuri.vnsvault.shared.TranslationStorage;

/** Same-UID bridge from the isolated mkxp process to the application's translation state. */
public final class RgssTranslationProvider extends ContentProvider {
 private static final Map<String,Session> sessions=new HashMap<>();
 private static final RgssLivePoll.Captures captures=new RgssLivePoll.Captures();
 private static final class Session {
  final String source,target,choice;final LiveTranslationSession live;long mirroredStamp=-1,mirroredSize=-1,lastMirror=0;volatile RgssAhead catalogAhead;List<String> scenarioAhead=Collections.emptyList(),scenarioCurrent;List<String> observedCurrent=Collections.emptyList(),observedAhead=Collections.emptyList(),observedFallback=Collections.emptyList();
  Session(Context c,Game g,String source,String target,String choice)throws Exception{
   this.source=source;this.target=target;this.choice=choice;
   SharedPreferences p=c.getSharedPreferences("translate_settings",0);
   String provider=LiveChoices.provider(choice);
   live=new LiveTranslationSession(TranslationLanguage.dictionary(c.getFilesDir(),g.id,source,target),source,target,provider,LiveChoices.model(choice),TranslationPrompt.combine(c,p.getString(g.id+"-prompt","")),p.getString(g.id+"-glossary",""));
   live.configureOffline(c);if(LiveChoices.configuredService(provider))live.configurePaid(ModelSettings.get(c,provider));
   // Workshop data, if already present, can predict TES dialogue that is
   // dynamically assembled by custom scripts. Never scan a game on the live worker.
   File catalog=WorkshopCache.catalogFile(c.getFilesDir(),g.id,g.engine,source);
   if(catalog.isFile())new Thread(()->{try{TranslationCore.Catalog ready=WorkshopCache.readCatalog(catalog);if(ready!=null&&live.enabled){catalogAhead=new RgssAhead(ready.context);live.offerCatalogSource(ready.context.keySet());}}catch(Exception ignored){}},"rgss-ahead-cache").start();
  }
  boolean matches(String s,String t,String c){return source.equals(s)&&target.equals(t)&&choice.equals(c);}
 }
 private Game game(String id)throws Exception {
  if(Binder.getCallingUid()!=android.os.Process.myUid())throw new SecurityException("Yuri only");
  UUID.fromString(id);
  JSONArray library=new JSONArray(getContext().getSharedPreferences("library",0).getString("games","[]"));
  for(int i=0;i<library.length();i++){Game g=new Game(library.getJSONObject(i));if(g.id.equals(id)&&Game.rgss(g.engine))return g;}
  throw new IOException("Không tìm thấy game RPG Maker XP/VX/Ace");
 }
 private static synchronized void close(String id){Session s=sessions.remove(id);if(s!=null)s.live.close();}
 private static synchronized Session existing(String id){return sessions.get(id);}
 private static synchronized Session session(Context c,Game g,String s,String t,String choice)throws Exception{
  Session previous=sessions.get(g.id);
  if(previous!=null&&previous.matches(s,t,choice))return previous;
  close(g.id);Session fresh=new Session(c,g,s,t,choice);sessions.put(g.id,fresh);return fresh;
 }
 static List<String> captured(Context c,Game g,String file,int max)throws Exception{
  File dir=AssistConfig.directory(c,g),f=RenpyLocalization.safe(dir,new File(dir,file));
  if(max>5000)return readCaptured(f,max); // workshop extraction must see fresh complete rows
  return captures.read(f,max,android.os.SystemClock.elapsedRealtime(),RgssTranslationProvider::readCaptured);
 }
 private static List<String> readCaptured(File f,int max)throws Exception{
  if(!f.isFile())return Collections.emptyList();JSONArray values=new JSONArray(TranslationCore.read(f));ArrayList<String> out=new ArrayList<>();
  for(int i=0;i<Math.min(values.length(),max);i++){TranslationCore.checkInterrupted();Object v=values.opt(i);if(v instanceof String&&((String)v).length()<=4096&&TranslationCore.useful((String)v))out.add((String)v);}
  return out;
 }
 /** Small pair-pinned reply for the waiting RGSS message fiber. The full
  * durable dictionary remains authoritative; this is a bounded fast path. */
 static synchronized void publishCurrent(Context c,Game g,String source,String target,Map<String,String> translations){
  publishRows(c,g,source,target,translations,false);
 }
 static void publishAuto(Context c,Game g,String source,String target,Map<String,String> dictionary,Map<String,String> newlyAccepted){
  LinkedHashMap<String,String> delta=new LinkedHashMap<>(newlyAccepted);
  try{LinkedHashSet<String> keys=new LinkedHashSet<>(captured(c,g,"current.json",32));keys.addAll(captured(c,g,"prefetch.json",48));keys.addAll(captured(c,g,"recent.json",15));for(String key:keys){String v=dictionary.get(key);if(v!=null)delta.put(key,v);}}catch(Exception ignored){}
  publishRows(c,g,source,target,delta,true);
 }
 private static synchronized void publishRows(Context c,Game g,String source,String target,Map<String,String> translations,boolean liveDelta){
  if(!Game.rgss(g.engine)||translations.isEmpty())return;try{
   if(!source.equals(AssistConfig.source(c,g))||!target.equals(AssistConfig.target(c,g)))return;
   LinkedHashSet<String> keys=new LinkedHashSet<>(captured(c,g,"current.json",32));keys.addAll(captured(c,g,"prefetch.json",48));keys.addAll(captured(c,g,"recent.json",15));if(keys.isEmpty()&&!liveDelta)return;
   File dir=AssistConfig.directory(c,g);File f=RenpyLocalization.safe(dir,new File(dir,"dialogue-response.json"));
   Map<String,String> previous=new LinkedHashMap<>();if(f.isFile())try{JSONObject old=new JSONObject(TranslationCore.read(f));if(source.equals(old.optString("source"))&&target.equals(old.optString("target"))){JSONObject r=old.optJSONObject("translations");if(r!=null)for(Iterator<String> it=r.keys();it.hasNext()&&previous.size()<256;){String k=it.next();String v=r.optString(k,null);if(v!=null)previous.put(k,v);}}}catch(Exception ignored){}
   // Auto passes the entire durable dictionary; select only the current
   // priority keys. Live passes a bounded delta of actually completed rows.
   Map<String,String> delta=translations;
   if(!liveDelta){delta=new LinkedHashMap<>();for(String k:keys){String v=translations.get(k);if(v!=null)delta.put(k,v);}}
   boolean changed=false;for(Map.Entry<String,String> row:delta.entrySet())if(!Objects.equals(row.getValue(),previous.get(row.getKey()))){changed=true;break;}
   if(!changed)return;
   JSONObject reply=new JSONObject(RgssLivePoll.replyRows(keys,delta,previous));
   if(reply.length()==0)return;
   String body=new JSONObject().put("source",source).put("target",target).put("translations",reply).toString();
   if(f.isFile()&&f.length()==body.getBytes(java.nio.charset.StandardCharsets.UTF_8).length&&TranslationCore.read(f).equals(body))return;
   TranslationStorage.write(f,body);
  }catch(Exception ignored){}
 }
 static boolean accepts(Game g,String source,String text){return TranslationCore.useful(text)&&(!"en".equals(source)||RenpySourceFilter.englishScript(text));}
 static void augment(Context c,Game g,String source,TranslationCore.Catalog catalog){
  for(String name:new String[]{"extracted.json","missing.json","recent.json","current.json","prefetch.json"})try{for(String t:captured(c,g,name,50000))if(accepts(g,source,t))catalog.context.putIfAbsent(t,"RGSS • Nội dung khi chơi");}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){catalog.errors.add("RGSS "+name+": "+ProviderFailure.reason(e));}
  if("en".equals(source))catalog.context.keySet().removeIf(t->!accepts(g,source,t));
 }
 private static void stopped(Context c,Game g,Session s,boolean failed){
  try{File f=new File(AssistConfig.directory(c,g),"dialogue-state.json");if(!failed){if(f.exists())f.delete();return;}
   TranslationStorage.write(f,new JSONObject().put("source",s.source).put("target",s.target).put("provider",s.live.provider).put("stopped",true).put("updated",System.currentTimeMillis()/1000.0).toString());
  }catch(Exception ignored){}
 }
 private static void mirrorThrottled(Context c,Game g,Session s)throws Exception{
  long now=android.os.SystemClock.elapsedRealtime();
  if(now-s.lastMirror<RgssLivePoll.MIRROR_INTERVAL_MS)return;
  s.lastMirror=now;
  long stamp=s.live.file.lastModified(),length=s.live.file.length();
  if(s.mirroredStamp!=stamp||s.mirroredSize!=length){mirror(c,g);s.mirroredStamp=stamp;s.mirroredSize=length;}
 }
 private static String choice(Context c,Game g){return ModelSettings.gameChoice(c,g);}
 private static int mode(Context c,Game g){SharedPreferences p=c.getSharedPreferences("translation",0);return !AssistConfig.translationEnabled(c,g)?0:(!yuri.vnsvault.shared.RpgAssistSettings.live(p,g.id,true)||yuri.vnsvault.shared.SessionLiveOverride.skipped(g.id))?1:2;}
 private static void mirror(Context c,Game g)throws Exception{if(AssistConfig.dictionaryFile(c,g).isFile())try{AssistConfig.mirrorDictionary(c,g);}catch(Exception ignored){}else AssistConfig.syncRgss(c,g);}
 private static Bundle state(Context c,Game g)throws Exception{
  String source=AssistConfig.source(c,g),target=AssistConfig.target(c,g);Bundle out=new Bundle();out.putBoolean("ok",true);out.putString("game",g.json().toString());out.putString("source",source);out.putString("target",target);out.putString("choice",choice(c,g));out.putInt("mode",mode(c,g));out.putBoolean("trainer",c.getSharedPreferences("translation",0).getBoolean(g.id+"-trainer",false));
  AutoTranslationService.Snapshot auto=AutoTranslationService.status(c,g,source,target);
  boolean running=AutoTranslationService.runningFor(g,source,target);
  out.putBoolean("auto",running);out.putBoolean("paused",auto!=null&&"paused".equals(auto.state));out.putString("progress",auto==null?"Chưa bắt đầu tự động dịch":auto.text());if(auto!=null){out.putInt("done",auto.done);out.putInt("total",auto.total);}
  Session s=existing(g.id);out.putString("error",s==null?"":s.live.error);out.putInt("currentCount",captured(c,g,"current.json",32).size());if("mlkit".equals(LiveChoices.provider(choice(c,g))))out.putString("modelStatus",s==null?"ML Kit: chờ văn bản hiện tại":s.live.effectiveSource.isEmpty()?"ML Kit: đang kiểm tra ngôn ngữ/model":"ML Kit • "+TranslationLanguage.label(s.live.effectiveSource)+" → "+TranslationLanguage.label(target));
  // Only the active, pair-pinned launch configuration determines the choices
  // offered by the in-game menu. Imported fonts not mounted at startup need
  // a relaunch and are deliberately omitted.
  try{
   File file=new File(AssistConfig.directory(c,g),"config.json");JSONObject active=new JSONObject(TranslationCore.read(file));
   if(AssistConfig.activeRgssPair(c,g,active)){
    out.putBoolean("layoutReady",true);
    out.putInt("fontPercent",Math.max(50,Math.min(100,(int)Math.round(active.optDouble("fontScale",.92)*100))));
    out.putBoolean("wordWrap",active.optBoolean("wordWrap",true));
    out.putInt("wrapPercent",Math.max(50,Math.min(100,(int)Math.round(active.optDouble("wrapWidth",1)*100))));
    out.putString("fontId",active.optString("selectedFontId",""));
    ArrayList<String> ids=new ArrayList<>(),labels=new ArrayList<>();ids.add("");labels.add("Font gốc của game");
    for(String id:AssistConfig.rgssMountedFontIds(active)){YuriFonts.Entry font=YuriFonts.byId(c,id);if(font!=null){ids.add(font.id);labels.add(font.label());}}
    out.putStringArrayList("layoutFontIds",ids);out.putStringArrayList("layoutFontLabels",labels);
   }
  }catch(Exception ignored){}
  ArrayList<String> recent=new ArrayList<>(captured(c,g,"recent.json",15));out.putStringArrayList("recent",recent);
  return out;
 }
 @Override public Bundle call(String method,String arg,Bundle extras){
  Bundle out=new Bundle();try{
   Context c=getContext();Game g=game(arg);String source=AssistConfig.source(c,g),target=AssistConfig.target(c,g),choice=choice(c,g);
   if("detach".equals(method)){close(g.id);captures.forget(AssistConfig.directory(c,g));yuri.vnsvault.shared.SessionLiveOverride.set(g.id,false);try{mirror(c,g);AssistConfig.scheduleRgss(c,g,WorkshopCache.readDictionary(AssistConfig.dictionaryFile(c,g)));}catch(Exception ignored){}out.putBoolean("ok",true);return out;}
   if("state".equals(method))return state(c,g);
   if("mode".equals(method)){out.putBoolean("ok",true);out.putInt("mode",mode(c,g));return out;}
   if("poll".equals(method)){
    if(mode(c,g)!=2){close(g.id);out.putBoolean("ok",true);return out;}
    // A separate visible engine cannot change the active language pair mid-message.
    File config=new File(AssistConfig.directory(c,g),"config.json");
    JSONObject active=new JSONObject(TranslationCore.read(config));
    if(!source.equals(active.optString("sourceLanguage"))||!target.equals(active.optString("targetLanguage")))throw new IOException("Cặp ngôn ngữ đã đổi; mở lại trò chơi.");
    List<String> current=captured(c,g,"current.json",32);out.putBoolean("current",!current.isEmpty());List<String> ahead=captured(c,g,"prefetch.json",48),recent=captured(c,g,"recent.json",15);LinkedHashSet<String> missing=new LinkedHashSet<>(current);
    missing.addAll(ahead);missing.addAll(recent);
    Session oldSession=existing(g.id);if(oldSession!=null&&oldSession.matches(source,target,choice)&&oldSession.catalogAhead!=null){
     if(!current.isEmpty()&&(oldSession.scenarioCurrent==null||!oldSession.scenarioCurrent.equals(current))){oldSession.scenarioAhead=oldSession.catalogAhead.after(current);oldSession.scenarioCurrent=new ArrayList<>(current);}
     missing.addAll(oldSession.scenarioAhead);
    }
    if(current.isEmpty())missing.addAll(captured(c,g,"missing.json",5000));
    if(missing.isEmpty()){Session old=existing(g.id);if(old!=null&&old.matches(source,target,choice))mirrorThrottled(c,g,old);out.putBoolean("ok",true);return out;}
    Session s=session(c,g,source,target,choice);
    // Observe all currently captured rows before the provider batch cap.
    // Otherwise a stale short menu label can starve longer new dialogue.
    if("mlkit".equals(s.live.provider)&&TranslationLanguage.AUTO.equals(source)){
     if(!current.equals(s.observedCurrent)){s.live.observeSourceContext(current);s.observedCurrent=current;}
     if(!ahead.equals(s.observedAhead)){s.live.observeSourceContext(ahead);s.observedAhead=ahead;}
     if(current.isEmpty()&&ahead.isEmpty()){
      ArrayList<String> fallback=new ArrayList<>();for(String row:missing){if(fallback.size()>=128)break;fallback.add(row);}
      if(!fallback.equals(s.observedFallback)){s.live.observeSourceContext(fallback);s.observedFallback=fallback;}
     }
    }
    JSONArray lines=new JSONArray();LinkedHashMap<String,String> immediate=new LinkedHashMap<>();
    Set<String> currentSet=new HashSet<>(current);
    if(!s.live.lock.tryLock()){out.putBoolean("ok",true);out.putBoolean("busy",true);return out;}
    try{
     s.live.refreshShared();
     // Skip prior translations (including staged auto work) before applying the batch cap.
     // A stale missing.json cannot starve later unseen keys.
     // Publish every already-resolved visible key, even if an earlier
     // uncached row fills the next provider batch.
     LinkedHashSet<String> visible=new LinkedHashSet<>(current);visible.addAll(recent);visible.addAll(ahead);
     for(String t:visible){String v=s.live.cache.get(t);if(v==null)v=TranslationReservation.value(s.live.file,t);if(v!=null)immediate.put(t,v);}
     HashSet<String> seen=new HashSet<>();
     for(String t:missing){
      if(!seen.add(t)||s.live.cache.containsKey(t)||s.live.translatedValues.contains(t)||s.live.invalidRows.getOrDefault(t,0)>=3||!s.live.canTry(t))continue;
      if(TranslationReservation.value(s.live.file,t)!=null||!accepts(g,source,t))continue;
      if(!RgssLivePoll.addCandidate(lines,t,currentSet,s.live.provider))break;
     }
    }finally{s.live.lock.unlock();}
    publishRows(c,g,source,target,immediate,true);
    if(lines.length()==0){
     mirrorThrottled(c,g,s);
     out.putBoolean("ok",true);return out;
    }
    out.putBoolean("work",true);
    JSONObject result=s.live.translate(lines,values->{
     immediate.putAll(values);
     if(s.live.enabled&&existing(g.id)==s&&source.equals(AssistConfig.source(c,g))&&target.equals(AssistConfig.target(c,g)))publishRows(c,g,source,target,immediate,true);
    },()->{
     try{return !current.equals(captured(c,g,"current.json",32)) || existing(g.id)!=s;}
     catch(Exception ignored){return true;}
    });
    if(s.live.enabled&&existing(g.id)==s&&result.getJSONObject("translations").length()>0){JSONObject accepted=result.getJSONObject("translations");for(Iterator<String> it=accepted.keys();it.hasNext();){String k=it.next();immediate.put(k,accepted.optString(k));}publishRows(c,g,source,target,immediate,true);mirrorThrottled(c,g,s);}
    if(existing(g.id)==s)stopped(c,g,s,!s.live.enabled);out.putBoolean("ok",true);out.putString("error",result.optString("error",""));out.putBoolean("stopped",!s.live.enabled);out.putBoolean("busy",result.optBoolean("busy"));
    if(!s.live.enabled&&result.optString("error","").startsWith("ML Kit chưa tải:")){out.putBoolean("modelMissing",true);out.putString("modelSource",s.live.effectiveSource.isEmpty()?source:s.live.effectiveSource);out.putString("modelTarget",target);out.putString("modelChoice",choice);}
    return out;
   }
   if("layout".equals(method)){
    if(extras==null||!extras.containsKey("fontId")||!extras.containsKey("fontPercent")||!extras.containsKey("wordWrap")||!extras.containsKey("wrapPercent"))throw new IOException("Thiếu cấu hình chữ");
    AssistConfig.saveRgssLayout(c,g,extras.getString("fontId"),extras.getInt("fontPercent",-1),extras.getBoolean("wordWrap"),extras.getInt("wrapPercent",-1));
    return state(c,g);
   }
   if("trainer".equals(method)){if(extras==null||!extras.containsKey("enabled"))throw new IOException("Thiếu cấu hình Trainer");c.getSharedPreferences("translation",0).edit().putBoolean(g.id+"-trainer",extras.getBoolean("enabled")).commit();AssistConfig.syncRgss(c,g);return state(c,g);}
   if("settings".equals(method)){
    if(extras==null)throw new IOException("Thiếu cấu hình");int m=extras.getInt("mode",-1);String next=extras.getString("choice","");
    if(m<0||m>2||!LiveChoices.valid(next))throw new IOException("Cấu hình không hợp lệ");
    if(source.equals(target))throw new IOException("Chọn cặp ngôn ngữ khác nhau trong Xưởng Việt hóa.");
    close(g.id);yuri.vnsvault.shared.SessionLiveOverride.set(g.id,false);new File(AssistConfig.directory(c,g),"dialogue-state.json").delete();SharedPreferences prefs=c.getSharedPreferences("translation",0);SharedPreferences.Editor settings=prefs.edit().putBoolean(g.id,m>0).putBoolean(g.id+"-rgss-live",m==2).putBoolean(g.id+"-dictionary-only",m==1).putString(g.id+"-rgss-live-choice",next);
    if(m>0)settings.putString(g.id+"-display",yuri.vnsvault.shared.RpgAssistSettings.displayOnEnable(prefs.getString(g.id+"-display","translated")));
    settings.commit();mirror(c,g);return state(c,g);
   }
   if("lookup".equals(method)||"edit".equals(method)){
    String original=extras==null?"":extras.getString("text","");
    if(!accepts(g,source,original))throw new IOException("Văn bản gốc không hợp lệ");
    File file=TranslationLanguage.dictionary(c.getFilesDir(),g.id,source,target);
    String current=ManualDictionary.lookup(file,original);
    if(current==null&&!captured(c,g,"recent.json",15).contains(original))throw new IOException("Câu không còn trong lịch sử hiện tại");
    if("edit".equals(method)){ManualDictionary.update(file,original,extras.getString("translation",""));close(g.id);mirror(c,g);current=ManualDictionary.lookup(file,original);publishCurrent(c,g,source,target,Collections.singletonMap(original,current));}
    out.putBoolean("ok",true);out.putString("translation",current==null?"":current);return out;
   }
   if("autoStart".equals(method)){
    if(AutoTranslationService.busy())throw new IOException("Đang có tác vụ tự động dịch.");
    String from=source,to=target,selected=choice;
    if(from.equals(to))throw new IOException("Chọn cặp ngôn ngữ khác nhau");
    TranslationCore.Catalog catalog=TranslationCore.extract(g);augment(c,g,from,catalog);
    if(catalog.context.isEmpty())throw new IOException("Chưa đọc được văn bản; vào game để thu thập rồi thử lại.");
    AutoTranslationService.launch(c,g,from,to,LiveChoices.provider(selected),LiveChoices.model(selected),12,catalog.context,catalog.errors.size(),false);
    mirror(c,g);return state(c,g);
   }
   if("autoToggle".equals(method)){AutoTranslationService.toggle(g,source,target);return state(c,g);}
   if("autoStop".equals(method)){AutoTranslationService.stop(g,source,target);return state(c,g);}
   throw new IOException("Yuri RGSS: thao tác không hỗ trợ");
  }catch(SecurityException e){throw e;}catch(Exception e){out.putString("error",ProviderFailure.reason(e));out.putBoolean("ok",false);return out;}
 }
 @Override public boolean onCreate(){return true;}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 @Override public String getType(Uri u){return null;}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
