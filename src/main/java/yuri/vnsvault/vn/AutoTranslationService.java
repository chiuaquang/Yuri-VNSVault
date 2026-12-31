package yuri.vnsvault.vn;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.TranslationStorage;

/** Explicit user-started foreground job; dictionary is the durable resume checkpoint. */
public final class AutoTranslationService extends Service {
 static final String CHANNEL="yuri-full-translation", START="yuri.auto.START", TOGGLE="yuri.auto.TOGGLE", STOP="yuri.auto.STOP";
 static final int NOTIFICATION=8172;
 private static volatile Job active;
 private static final Set<String> deletingGames=new HashSet<>();
 static final class Snapshot {
  final String key,state,reason;final int done,total,retries,failed,scanErrors,unchanged,excluded;final long revision;
  Snapshot(String key,String state,String reason,int done,int total,int retries,int failed,int scanErrors,int unchanged,int excluded,long revision){this.key=key;this.state=state;this.reason=reason;this.done=done;this.total=total;this.retries=retries;this.failed=failed;this.scanErrors=scanErrors;this.unchanged=unchanged;this.excluded=excluded;this.revision=revision;}
  boolean running(){return state.equals("running")||state.equals("paused")||state.equals("retry")||state.equals("preparing")||state.equals("stopping");}
  String label(){
   switch(state){case "preparing":return "Đang chuẩn bị";case "paused":return "Tạm dừng";case "retry":return "Chờ tự thử lại";case "stopping":return "Đang dừng";case "running":return "Đang tự động dịch";case "complete":return "Đã xử lý hết văn bản trích xuất";case "stopped":return "Đã dừng · Có thể tiếp tục";case "interrupted":return "Đã gián đoạn · Có thể tiếp tục";default:return "Chưa dịch hết · Có thể tiếp tục";}
  }
  String text(){return done+" / "+total+" câu · "+String.format(Locale.US,"%.1f%%",WorkshopPage.percent(done,total,excluded))+" • "+label()+(retries>0?" • "+retries+" lần thử lại":"")+(failed>0?" • "+failed+" câu chưa xử lý":"")+(unchanged>0?" • "+unchanged+" giữ nguyên":"")+(excluded>0?" • "+excluded+" ngoài ngôn ngữ gốc":"")+(scanErrors>0?" • "+scanErrors+" lỗi trích xuất":"")+(reason.isEmpty()?"":"\n"+reason);}
  JSONObject json()throws Exception{return new JSONObject().put("state",state).put("reason",reason).put("done",done).put("total",total).put("retries",retries).put("failed",failed).put("scanErrors",scanErrors).put("unchanged",unchanged).put("excluded",excluded).put("revision",revision);}
  static Snapshot from(String key,JSONObject o){return new Snapshot(key,o.optString("state","interrupted"),o.optString("reason"),o.optInt("done"),o.optInt("total"),o.optInt("retries"),o.optInt("failed"),o.optInt("scanErrors"),o.optInt("unchanged"),o.optInt("excluded"),o.optLong("revision"));}
 }
 static String key(Game game,String source,String target){return game.id+"--"+source+"--"+target;}
 static Snapshot status(Context c,Game game,String source,String target){
  String key=key(game,source,target);Job job=active;if(job!=null&&job.key.equals(key)){Snapshot s=job.snapshot;if(job.stopped&&!job.finished&&s.running())return new Snapshot(key,"stopping","Đang ngắt kết nối và lưu tiến độ",s.done,s.total,s.retries,s.failed,s.scanErrors,s.unchanged,s.excluded,s.revision);return s;}
  try{String saved=c.getSharedPreferences("auto_translation_jobs",0).getString(key,"");if(saved.isEmpty())return null;Snapshot s=Snapshot.from(key,new JSONObject(saved));if(s.running())return new Snapshot(key,"interrupted","Android đã ngắt tiến trình; bấm tự động dịch để tiếp tục các câu còn thiếu.",s.done,s.total,s.retries,s.failed,s.scanErrors,s.unchanged,s.excluded,s.revision);return s;}catch(Exception ignored){return null;}
 }
 static boolean busy(){Job j=active;return j!=null;}
 static boolean runningFor(Game game,String source,String target){Job j=active;return j!=null&&j.key.equals(key(game,source,target));}
 static boolean runningGame(Game game){Job j=active;return j!=null&&j.game.id.equals(game.id);}
 static Map<String,String> currentCatalog(Game game,String source,String target){Job j=active;return j!=null&&j.key.equals(key(game,source,target))?j.catalog:null;}
 static Map<String,String> currentDictionary(Game game,String source,String target){Job j=active;return j!=null&&j.key.equals(key(game,source,target))?j.visibleDictionary:null;}
 static Set<String> currentSourceSkips(Game game,String source,String target){Job j=active;return j!=null&&j.key.equals(key(game,source,target))?j.sourceSkips():null;}
 static void toggle(Game game,String source,String target){Job j=active;if(j!=null&&j.key.equals(key(game,source,target)))j.toggle();}
 static void stop(Game game,String source,String target){Job j=active;if(j!=null&&j.key.equals(key(game,source,target)))j.stop();}
 static void stopGame(Game game){Job j=active;if(j!=null&&j.game.id.equals(game.id))j.stop();}
 static synchronized Closeable reserveDeletion(Game game)throws IOException{
  if(runningGame(game)||!deletingGames.add(game.id))throw new IOException("Game đang có tác vụ dịch. Hãy dừng trước khi xóa.");
  return ()->{synchronized(AutoTranslationService.class){deletingGames.remove(game.id);}};
 }
 static synchronized void launch(Context context,Game game,String source,String target,String provider,String indexModel,int batch,Map<String,String> catalog,int scanErrors,boolean privacy)throws Exception{
  if(deletingGames.contains(game.id))throw new IOException("Game đang được xóa. Không bắt đầu dịch.");
  if(active!=null)throw new IOException("Đang có tác vụ tự động; hãy dừng trước khi bắt đầu tác vụ khác.");
  // A help-panel Save may occur while the workshop is still preparing
  // its catalog in a background thread. Never start a now-stale language job.
  if(!source.equals(AssistConfig.source(context,game))||!target.equals(AssistConfig.target(context,game)))throw new IOException("Cặp ngôn ngữ đã đổi; mở lại Xưởng Việt hóa trước khi dịch.");
  if(catalog==null||catalog.isEmpty())throw new IOException("Chưa trích xuất được văn bản");
  Context app=context.getApplicationContext();Job job=new Job(app,game,source,target,provider,indexModel,batch,catalog,scanErrors,privacy);
  active=job;AutoTranslationRegistry.gameId=game.id;AutoTranslationRegistry.source=source;AutoTranslationRegistry.target=target;AutoTranslationRegistry.paused=false;job.persist();
  try{app.startForegroundService(new Intent(app,AutoTranslationService.class).setAction(START));app.getSharedPreferences("translation",0).edit().putBoolean(game.id,true).apply();try{AssistConfig.syncRgssConfig(app,game);}catch(Exception ignored){}}
  catch(Exception e){active=null;AutoTranslationRegistry.gameId="";job.finish("interrupted","Không thể bắt đầu dịch nền: "+ProviderFailure.reason(e));throw e;}
 }
 NotificationManager manager(){return (NotificationManager)getSystemService(NOTIFICATION_SERVICE);}
 void channel(){manager().createNotificationChannel(new NotificationChannel(CHANNEL,"Dịch tự động Yuri",NotificationManager.IMPORTANCE_LOW));}
 Notification notification(Job job){
  Snapshot s=job.snapshot;
  Intent open=new Intent(this,TranslatorActivity.class).putExtra("game",job.gameJson).putExtra("privacy",job.privacy).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent content=PendingIntent.getActivity(this,NOTIFICATION,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  PendingIntent toggle=PendingIntent.getService(this,NOTIFICATION+1,new Intent(this,AutoTranslationService.class).setAction(TOGGLE),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  PendingIntent stop=PendingIntent.getService(this,NOTIFICATION+2,new Intent(this,AutoTranslationService.class).setAction(STOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle(job.privacy?"Yuri • Dịch tự động":job.game.title).setContentText(s.done+" / "+s.total+" • "+s.label()).setStyle(new Notification.BigTextStyle().bigText(s.text())).setContentIntent(content).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setOngoing(s.running()).setShowWhen(false);
  if(s.running())b.setProgress(Math.max(1,s.total),s.done,s.state.equals("preparing")).addAction(new Notification.Action.Builder(null,s.state.equals("paused")?"Tiếp tục":"Tạm dừng",toggle).build()).addAction(new Notification.Action.Builder(null,"Dừng",stop).build());
  else b.setAutoCancel(true);
  return b.build();
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  Job job=active;if(job==null){stopSelf(startId);return START_NOT_STICKY;}String action=intent==null?"":intent.getAction();
  if(TOGGLE.equals(action)){new Thread(job::toggle,"yuri-auto-toggle").start();return START_NOT_STICKY;}if(STOP.equals(action)){new Thread(job::stop,"yuri-auto-stop").start();return START_NOT_STICKY;}
  if(START.equals(action)&&job.worker==null){
   channel();startForeground(NOTIFICATION,notification(job));job.owner=this;job.worker=new Thread(job::run,"yuri-auto-translation");job.worker.start();
  }return START_NOT_STICKY;
 }
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onDestroy(){Job job=active;if(job!=null&&job.owner==this&&!job.finished)job.stop();super.onDestroy();}
 static final class Job {
  final Context c;final Game game;final String gameJson,key,source,target,provider,indexModel;final int size,scanErrors;
  final boolean privacy;volatile Map<String,String> catalog;
  final File file;final LinkedHashMap<String,String> dictionary=new LinkedHashMap<>(),pending=new LinkedHashMap<>();
  volatile Map<String,String> visibleDictionary=Collections.emptyMap();
  volatile Snapshot snapshot;volatile AutoTranslationService owner;volatile Thread worker;volatile LiveTranslationSession session;
  volatile boolean stopped=false,paused=false,finished=false;volatile long revision=0;long lastSave=0,lastCheck=0,lastNotification=0,lastNativeMerge=0,diskStamp=-1,diskLength=-1;int retries=0,failed=0,doneCount=0,unchangedCount=0;
  long runtimeCheck=0,lastRgssExport=0;boolean rgssExportPending=false;int runtimeAdded=0;final Set<String> prioritySeen=new HashSet<>(),excludedLanguage=new HashSet<>();
  PowerManager.WakeLock wake;
  Job(Context c,Game game,String source,String target,String provider,String indexModel,int batch,Map<String,String> catalog,int scanErrors,boolean privacy)throws Exception{
   this.c=c;this.game=game;gameJson=game.json().toString();key=key(game,source,target);this.source=source;this.target=target;this.provider=provider;this.indexModel=indexModel;this.scanErrors=scanErrors;this.privacy=privacy;
   this.catalog=Collections.unmodifiableMap(new LinkedHashMap<>(catalog));
   size=provider.equals("index")?Math.min(indexModel.equals(IndexTranslate.MODELS[2])?3:indexModel.equals(IndexTranslate.MODELS[1])?10:20,Math.max(1,batch)):yuri.vnsvault.shared.LiveChoices.ai(provider)?Math.max(1,Math.min(100,batch)):1;
   file=TranslationLanguage.dictionary(c.getFilesDir(),game.id,source,target);
   snapshot=new Snapshot(key,"preparing","",0,this.catalog.size(),0,0,scanErrors,0,0,0);
  }
  void persist(){try{c.getSharedPreferences("auto_translation_jobs",0).edit().putString(key,snapshot.json().toString()).apply();}catch(Exception ignored){}
   AutoTranslationService service=owner;if(service!=null){long now=System.currentTimeMillis();if(finished||now-lastNotification>=1000){lastNotification=now;try{service.manager().notify(NOTIFICATION,service.notification(this));}catch(Exception ignored){}}}
  }
  synchronized Set<String> sourceSkips(){return new HashSet<>(excludedLanguage);}
  synchronized void recount(){excludedLanguage.removeIf(dictionary::containsKey);int done=0,same=0;for(String s:catalog.keySet()){String v=dictionary.get(s);if(v!=null){done++;if(s.equals(v))same++;}}doneCount=done;unchangedCount=same;}
  synchronized void update(String state,String reason){snapshot=new Snapshot(key,state,reason,doneCount,Math.max(0,catalog.size()-excludedLanguage.size()),retries,failed,scanErrors,unchangedCount,excludedLanguage.size(),revision);persist();}
  synchronized void toggle(){if(stopped||finished)return;paused=!paused;AutoTranslationRegistry.paused=paused;try{AssistConfig.syncRgssConfig(c,game);}catch(Exception ignored){}update(paused?"paused":"running","");notifyAll();}
  void stop(){if(stopped||finished)return;stopped=true;paused=false;AutoTranslationRegistry.paused=true;
   LiveTranslationSession s=session;if(s!=null)s.close();Thread t=worker;if(t!=null)t.interrupt();
   // Do not block the stop signal behind dictionary merges or config writes.
   // The worker owns the final durable checkpoint and registry cleanup.
  }
  synchronized void await()throws InterruptedException{while(paused&&!stopped){checkpoint(true);update("paused","");wait(500);}if(stopped||Thread.currentThread().isInterrupted())throw new InterruptedException("Đã dừng");}
  synchronized void reload()throws Exception{
   if(game.engine.equals("Ren'Py")&&source.equals(AssistConfig.source(c,game))&&target.equals(AssistConfig.target(c,game))&&System.currentTimeMillis()-lastNativeMerge>=15000){lastNativeMerge=System.currentTimeMillis();RenpyNative.mergeCached(c,game);}
   LinkedHashMap<String,String> disk=ManualDictionary.read(file);
   dictionary.clear();dictionary.putAll(disk);
   pending.forEach(dictionary::putIfAbsent);diskStamp=file.lastModified();diskLength=file.length();lastCheck=System.currentTimeMillis();recount();visibleDictionary=Collections.unmodifiableMap(new LinkedHashMap<>(dictionary));revision++;
  }
  synchronized boolean has(String text)throws Exception{if(excludedLanguage.contains(text))return true;long now=System.currentTimeMillis();if(now-lastCheck>=2000){if(file.lastModified()!=diskStamp||file.length()!=diskLength||game.engine.equals("Ren'Py")&&now-lastNativeMerge>=15000)reload();else lastCheck=now;}return dictionary.containsKey(text);}
  synchronized void accept(Map<String,String> values)throws Exception{
   for(Map.Entry<String,String> e:values.entrySet())if(!dictionary.containsKey(e.getKey())){dictionary.put(e.getKey(),e.getValue());pending.put(e.getKey(),e.getValue());if(catalog.containsKey(e.getKey())){doneCount++;if(e.getKey().equals(e.getValue()))unchangedCount++;}}
   if(Game.rgss(game.engine))RgssTranslationProvider.publishAuto(c,game,source,target,dictionary,values);
   checkpoint(false);
  }
  synchronized void checkpoint(boolean force){
   long now=System.currentTimeMillis();if(!force&&now-lastSave<RgssLivePoll.checkpointInterval(Game.rgss(game.engine))&&pending.size()<24)return;
   if(!pending.isEmpty())try{
    synchronized(ManualDictionary.class){
     LinkedHashMap<String,String> merged=ManualDictionary.mergeMissing(file,pending);TranslationReservation.committed(file,pending.keySet(),this);pending.clear();dictionary.clear();dictionary.putAll(merged);
     // Automatic job is pinned to source/target. Only update visible mirrors/patches for that same current pair.
     if(source.equals(AssistConfig.source(c,game))&&target.equals(AssistConfig.target(c,game))){
      if(Game.rgss(game.engine))rgssExportPending=true;
      else{try{AssistConfig.mirrorDictionary(c,game);}catch(Exception ignored){}AssistConfig.scheduleMv(c,game,dictionary);}
      if(game.engine.equals("Ren'Py")&&"vi".equals(target))RenpyLocalization.schedule(c,game,dictionary,source);

     }
    }
    diskStamp=file.lastModified();diskLength=file.length();recount();visibleDictionary=Collections.unmodifiableMap(new LinkedHashMap<>(dictionary));revision++;lastSave=now;
   }catch(Exception e){throw new IllegalStateException("Không lưu được tiến độ: "+ProviderFailure.reason(e),e);}
   // Native Data export and full runtime mirror are expensive on a phone.
   // Keep 3-second durable checkpoints, but combine these secondary writes.
   // The pair-pinned fast response above serves each new row immediately.
   if(rgssExportPending&&(force||now-lastRgssExport>=15000)&&source.equals(AssistConfig.source(c,game))&&target.equals(AssistConfig.target(c,game))){
    try{AssistConfig.mirrorDictionary(c,game);AssistConfig.scheduleRgss(c,game,dictionary);rgssExportPending=false;lastRgssExport=now;}catch(Exception ignored){}
   }
  }
  void backoff(long millis,String reason)throws InterruptedException{
   long end=System.currentTimeMillis()+millis;while(!stopped){await();long left=end-System.currentTimeMillis();if(left<=0)return;update("retry",reason+" • thử lại sau "+((left+999)/1000)+" giây");Thread.sleep(Math.min(1000,left));}throw new InterruptedException();
  }
  Collection<String> runtimePriorities()throws Exception{
   if((!Game.rgss(game.engine)&&!game.engine.startsWith("Ren'Py"))||stopped||paused)return Collections.emptyList();
   long now=android.os.SystemClock.elapsedRealtime();if(now-runtimeCheck<1000)return Collections.emptyList();runtimeCheck=now;
   LinkedHashSet<String> visible=new LinkedHashSet<>();
   if(game.engine.startsWith("Ren'Py")){try{visible.addAll(RenpyRuntimeCapture.read(c.getFilesDir(),game.id,source).keySet());}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){}}else try{visible.addAll(RgssTranslationProvider.captured(c,game,"current.json",32));visible.addAll(RgssTranslationProvider.captured(c,game,"prefetch.json",48));visible.addAll(RgssTranslationProvider.captured(c,game,"recent.json",15));visible.addAll(RgssTranslationProvider.captured(c,game,"missing.json",5000));}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){}
   ArrayList<String> priority=new ArrayList<>();LinkedHashMap<String,String> expanded=null;
   for(String text:visible){
    if(prioritySeen.contains(text)||!(Game.rgss(game.engine)?RgssTranslationProvider.accepts(game,source,text):TranslationCore.safeSource(text,"RenPy runtime")&&(!"en".equals(source)||RenpySourceFilter.englishScript(text)))||has(text))continue;
    if(!catalog.containsKey(text)){
     if(runtimeAdded>=2000)continue;
     if(expanded==null)expanded=new LinkedHashMap<>(catalog);
     expanded.put(text,(Game.rgss(game.engine)?"RGSS":"RenPy")+" • Văn bản đang hiển thị");runtimeAdded++;
    }
    prioritySeen.add(text);priority.add(text);if(priority.size()>=16)break;
   }
   if(expanded!=null){catalog=Collections.unmodifiableMap(expanded);revision++;}
   return priority;
  }
  // Save deterministic, validated stock messages before preparing any
  // selected provider. A rejected API key must not block those rows.
  void resolveLocalBeforeProvider()throws Exception{
   Map<String,String> local=ProtectedTranslation.missingStock(catalog.keySet(),dictionary,source,target);
   if(local.isEmpty())return;
   Set<String> claimed=new LinkedHashSet<>(local.keySet());
   while(!TranslationReservation.claim(file,claimed,this,500))await();
   try{
    await();reload();
    local.keySet().removeIf(dictionary::containsKey);
    if(!local.isEmpty()){TranslationReservation.stage(file,local,this);accept(local);checkpoint(true);}
   }finally{TranslationReservation.release(file,claimed,this);}
  }
  void prepareProvider()throws Exception{
   SharedPreferences p=c.getSharedPreferences("translate_settings",0);
   session=new LiveTranslationSession(null,source,target,provider,indexModel,TranslationPrompt.combine(c,p.getString(game.id+"-prompt","")),p.getString(game.id+"-glossary",""));
   await();session.configureOffline(c);if(yuri.vnsvault.shared.LiveChoices.configuredService(provider))session.configurePaid(ModelSettings.get(c,provider));
   if(provider.equals("mlkit")){
    if(TranslationLanguage.AUTO.equals(source)){
     // Auto means mixed languages. Check only the target at job startup;
     // each actual source is recognized and checked separately.
     session.offerCatalogSource(catalog.keySet());update("preparing","Đang kiểm tra ngôn ngữ đích ML Kit");
     MlKitBridge.requireModels("auto",TranslationLanguage.mlKitCode(target));
    }else{
     if(!TranslationLanguage.mlKitCompatible(source,target))throw new ProviderFailure("ML Kit không hỗ trợ cặp ngôn ngữ",true);
     session.effectiveSource=source;update("preparing","Đang kiểm tra gói ngôn ngữ ML Kit đã tải");
     MlKitBridge.prepareWithProgress(TranslationLanguage.mlKitCode(source),TranslationLanguage.mlKitCode(target),true,modelProgress->update("preparing",MlKitBridge.phaseName(modelProgress.phase)+" • "+modelProgress.code+" • "+modelProgress.verified+"/"+modelProgress.total+" model"));
    }
   }
  }
  List<String> translate(List<String> batch)throws Exception{
   while(!TranslationReservation.claim(file,batch,this,500))await();
   try{
    await();
    // Another live job may have completed a source while the auto worker waited.
    if(file.lastModified()!=diskStamp||file.length()!=diskLength)reload();
    ArrayList<String> missing=new ArrayList<>();LinkedHashMap<String,String> resolved=new LinkedHashMap<>();
    for(String original:batch){
     String value=dictionary.get(original);if(value==null)value=TranslationReservation.value(file,original);
     if(TranslationCore.valid(original,value))resolved.put(original,value);
     else if(!(value=ProtectedTranslation.stockTranslation(original,source,target)).isEmpty())resolved.put(original,value);
     else if(session.acceptsExplicitSource(original,catalog.get(original)))missing.add(original);
     else synchronized(this){if(excludedLanguage.add(original))revision++;}
    }
    LiveTranslationSession s=session;List<String> out=Collections.emptyList();
    if(!missing.isEmpty()){
     if(provider.equals("index"))out=s.translateIndex(missing);
     else if(yuri.vnsvault.shared.LiveChoices.ai(provider))out=s.translateAi(missing,catalog);
     else out=Collections.singletonList(s.translateGameText(missing.get(0)));
    }
    await();if(out.size()!=missing.size())throw new IOException("API trả sai số câu");
    for(int i=0;i<missing.size();i++)resolved.put(missing.get(i),out.get(i));
    LinkedHashMap<String,String> accepted=new LinkedHashMap<>();for(String text:batch)if(TranslationCore.valid(text,resolved.get(text)))accepted.put(text,resolved.get(text));
    // Share valid uncheckpointed lines with live requests so they never rebill the same text.
    LinkedHashMap<String,String> newValues=new LinkedHashMap<>();for(String text:missing)if(accepted.containsKey(text))newValues.put(text,accepted.get(text));TranslationReservation.stage(file,newValues,this);accept(accepted);
    ArrayList<String> ordered=new ArrayList<>();for(String text:batch)ordered.add(resolved.get(text));return ordered;
   }finally{TranslationReservation.release(file,batch,this);}
  }

  void run(){
   String state="incomplete",reason="";
   try{
    PowerManager pm=(PowerManager)c.getSystemService(Context.POWER_SERVICE);wake=pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Yuri:AutomaticTranslation");wake.acquire(6*60*60*1000L);
    reload();update("preparing","");
    resolveLocalBeforeProvider();
    if(doneCount<catalog.size()||!runtimePriorities().isEmpty()){
     prepareProvider();await();update("running","");
     AutoTranslationQueue.Result result=AutoTranslationQueue.run(catalog.keySet(),size,this::translate,new AutoTranslationQueue.Store(){public boolean has(String s)throws Exception{return Job.this.has(s);}public void accept(Map<String,String> values)throws Exception{Job.this.accept(values);}},new AutoTranslationQueue.Control(){
      public void await()throws InterruptedException{Job.this.await();}
      public void backoff(long millis,String reason)throws InterruptedException{Job.this.backoff(millis,reason);}
      public void report(int retried,int invalid,String issue){retries=retried;failed=invalid;update(paused?"paused":"running",issue);}
      public Collection<String> priorities()throws Exception{return Job.this.runtimePriorities();}
     });
     retries=result.retries;reason=result.error;state=result.remaining==0?"complete":"incomplete";
    }else state="complete";
   }catch(InterruptedException e){state="stopped";}
   catch(Exception e){state=stopped?"stopped":"incomplete";reason=ProviderFailure.reason(e);}
   finally{
    if(stopped)state="stopped";
    Thread.interrupted(); // checkpoint completed rows even when cancellation interrupted the worker
    try{checkpoint(true);reload();}catch(Exception e){state="incomplete";reason=ProviderFailure.reason(e);pending.clear();try{reload();}catch(Exception ignored){}}
    if(doneCount==catalog.size()-excludedLanguage.size()&&!state.equals("stopped")&&pending.isEmpty()){state="complete";reason=scanErrors>0?"Đã xử lý văn bản trích xuất được; vẫn có tệp chưa đọc được.":"";}
    else if(state.equals("complete"))state="incomplete";
    try{WorkshopPage.saveSourceSkips(file,sourceSkips());}catch(Exception e){state="incomplete";reason="Không lưu được danh sách ngôn ngữ: "+ProviderFailure.reason(e);}
    failed=Math.max(0,catalog.size()-excludedLanguage.size()-doneCount);
    if(session!=null)session.close();TranslationReservation.clear(this);if(wake!=null&&wake.isHeld())wake.release();finish(state,reason);
    synchronized(AutoTranslationService.class){if(active==this){active=null;AutoTranslationRegistry.gameId="";}}try{AssistConfig.syncRgssConfig(c,game);}catch(Exception ignored){}
    AutoTranslationService service=owner;if(service!=null){service.stopForeground(Service.STOP_FOREGROUND_DETACH);service.stopSelf();}
   }
  }
  synchronized void finish(String state,String reason){finished=true;update(state,reason);}
 }
}
