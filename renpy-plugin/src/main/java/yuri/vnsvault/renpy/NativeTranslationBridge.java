package yuri.vnsvault.renpy;
import android.content.*;import android.os.Bundle;import android.net.Uri;import yuri.vnsvault.shared.LiveChoices;import yuri.vnsvault.shared.LiveRowFailure;import yuri.vnsvault.shared.GameTextSafety;import yuri.vnsvault.shared.AutoSourceHints;import yuri.vnsvault.shared.ManualTranslation;import yuri.vnsvault.shared.InGameEditor;import yuri.vnsvault.shared.TranslationStorage;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.nl.languageid.*;
import java.io.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicLong;import org.json.*;

/** Java bridge called by engine text hooks. Never waits for a model or translation on SDL thread. */
public final class NativeTranslationBridge {
 private static final String[] CODES={"auto","en","ja","zh-CN","zh-TW","ko","vi","th","id","fr","de","es","pt","ru","it","ar","hi","ms","nl","pl","tr","uk"};
 private static final String[] LABELS={"Tự nhận diện","Tiếng Anh","Tiếng Nhật","Trung giản thể","Trung phồn thể","Tiếng Hàn","Tiếng Việt","Tiếng Thái","Tiếng Indonesia","Tiếng Pháp","Tiếng Đức","Tiếng Tây Ban Nha","Tiếng Bồ Đào Nha","Tiếng Nga","Tiếng Ý","Tiếng Ả Rập","Tiếng Hindi","Tiếng Mã Lai","Tiếng Hà Lan","Tiếng Ba Lan","Tiếng Thổ Nhĩ Kỳ","Tiếng Ukraina"};
 private static final Set<String> pending=ConcurrentHashMap.newKeySet();
 private static final Map<String,Long> retries=new ConcurrentHashMap<>();
 private static final NativeRowRetry rowRetry=new NativeRowRetry();
 private static final AtomicLong generation=new AtomicLong(),reviewRevision=new AtomicLong(),reviewedPoll=new AtomicLong();
 private static final java.util.concurrent.atomic.AtomicBoolean reviewedBusy=new java.util.concurrent.atomic.AtomicBoolean(false);
 private static volatile String reviewedRevision="";
 private static final ScheduledExecutorService configWorker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"native-settings");t.setDaemon(true);return t;});
 private static final ScheduledExecutorService exportWorker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"native-rpy-export");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
 private static final ScheduledExecutorService storeWorker=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"native-translation-save");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
 private static final java.util.concurrent.atomic.AtomicBoolean flushScheduled=new java.util.concurrent.atomic.AtomicBoolean();
 /** Current dialogue gets ahead of queued UI labels, but every request
  * remains asynchronous and the number of queued rows stays bounded. */
 private static final AtomicLong workOrder=new AtomicLong();
 private static final class TranslationWork implements Runnable,Comparable<TranslationWork>{
  final boolean priority;final long order=workOrder.incrementAndGet();final Runnable action;final String key;final int session;
  TranslationWork(boolean priority,String key,int session,Runnable action){this.priority=priority;this.key=key;this.session=session;this.action=action;}
  public int compareTo(TranslationWork other){
   if(priority!=other.priority)return priority?-1:1;
   return priority?Long.compare(other.order,order):Long.compare(order,other.order);
  }
  public void run(){action.run();}
 }
 private static final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,new PriorityBlockingQueue<Runnable>(),r->{Thread t=new Thread(r,"native-mlkit");t.setDaemon(true);return t;});
 private static volatile Context context;
 private static volatile boolean enabled,networkPaused,dictionaryOnly;private static volatile int consecutiveFailures;
 private static volatile String gameId="",source="en",target="vi",choice="mlkit",status="Đã tắt",backupStatus="";private static volatile File gameRoot; private static volatile String gameTitle="Game";
 private static volatile int epoch=0,dirty=0;private static volatile long cooldown=0,lastFlush=0,lastRpyRequest=0;private static boolean rpyQueued=false,rpyAgain=false,rpyRunning=false,rpyForceAgain=false;private static ScheduledFuture<?> rpyFuture;private static long rpyTicket=0;private static int rpyEpoch=-1;private static volatile String rpyStatus="";
 private static final ManualTranslation.Recent recent = new ManualTranslation.Recent(40);
 private static volatile Map<String,String> cache=new ConcurrentHashMap<>();
 private static volatile NativeSavedText savedIndex=new NativeSavedText();
 private static volatile RuntimeCaptures captures;
 /** A session-scoped queue; only the worker writes to the signed companion broker. */
 private static final class RuntimeCaptures {
  final Context ctx;final String id,s,t;final LinkedHashSet<String> seen=new LinkedHashSet<>();final ArrayDeque<String> queue=new ArrayDeque<>();boolean scheduled;int failures;
  RuntimeCaptures(Context ctx,String id,String s,String t){this.ctx=ctx;this.id=id;this.s=s;this.t=t;}
  synchronized void add(String text){if(seen.size()>=10000||queue.size()>=1024||!seen.add(text))return;queue.add(text);schedule(500);}
  synchronized void schedule(long delay){if(scheduled||queue.isEmpty())return;scheduled=true;configWorker.schedule(this::send,delay,TimeUnit.MILLISECONDS);}
  void send(){ArrayList<String> lines=new ArrayList<>();int chars=0;synchronized(this){while(!queue.isEmpty()&&lines.size()<64&&chars+queue.peek().length()<96000){String text=queue.remove();lines.add(text);chars+=text.length();}}try{Bundle args=new Bundle();args.putString("source",s);args.putString("target",t);args.putString("choice","mlkit");args.putStringArrayList("lines",lines);Bundle reply=ctx.getContentResolver().call(BROKER,"capture",id,args);if(reply==null||!reply.getBoolean("ok"))throw new IOException("Capture unavailable");synchronized(this){failures=0;}}catch(Exception denied){synchronized(this){if(++failures<=3){for(int i=lines.size()-1;i>=0;i--)queue.addFirst(lines.get(i));}else for(String text:lines)seen.remove(text);}}finally{synchronized(this){scheduled=false;schedule(failures==0?0:2000);}}}
 }
 private static Translator client;private static String clientPair="",latinAuto="";private static LanguageIdentifier languageIdentifier;private static final LinkedHashMap<String,String> languageCache=new LinkedHashMap<>();private static boolean mlkitReady=false;private static volatile String missingSource="";
 public static String selectedFontPath(){return NativeFontSelection.path();}
 public static int selectedFontScale(){return NativeFontSelection.scale();}
 private NativeTranslationBridge(){}
 public static String[] languages(boolean from){return from?LABELS.clone():Arrays.copyOfRange(LABELS,1,LABELS.length);}
 public static String codeAt(int index,boolean from){return CODES[from?index:index+1];}
 public static int indexOf(String code,boolean from){int i=Arrays.asList(CODES).indexOf(code);return from?Math.max(0,i):Math.max(0,i-1);}
 public static String label(String code){int i=Arrays.asList(CODES).indexOf(code);return i<0?code:LABELS[i];}
 private static String valid(String s,boolean from){return Arrays.asList(CODES).contains(s)&&(from||!"auto".equals(s))?s:from?"en":"vi";}
 private static String modelCode(String code){return code.startsWith("zh-")?"zh":code;}
 static boolean validId(String id){return id!=null&&id.matches("[a-fA-F0-9-]{36}");}
 public static synchronized void configure(Context c,Intent i){
  if(captures!=null)captures.schedule(0);context=c.getApplicationContext();String id=i.getStringExtra("GAME_ID");gameId=validId(id)?id:"00000000-0000-0000-0000-"+String.format(Locale.ROOT,"%012x",Math.abs((long)String.valueOf(i.getStringExtra("GAME_PATH")).hashCode()));
  NativeFontSelection.configure(context,gameId,i);
  gameRoot=new File(String.valueOf(i.getStringExtra("GAME_PATH")));gameTitle=String.valueOf(i.getStringExtra("GAME_NAME"));
  SharedPreferences p=context.getSharedPreferences("native_translate",0);
  String mainChoice=i.getStringExtra("LIVE_CHOICE");String storedChoice=p.getString(gameId+".choice","mlkit");boolean retired=LiveChoices.retired(mainChoice)||(!LiveChoices.valid(mainChoice)&&LiveChoices.retired(storedChoice));choice=LiveChoices.valid(mainChoice)?mainChoice:LiveChoices.normalize(storedChoice);p.edit().putString(gameId+".choice",choice).apply();backupStatus="";rpyStatus="";lastRpyRequest=System.currentTimeMillis();if(rpyFuture!=null)rpyFuture.cancel(false);rpyTicket++;rpyQueued=false;rpyAgain=false;rpyRunning=false;rpyForceAgain=false;
  String mainS=valid(i.getStringExtra("SOURCE_LANG"),true),mainT=valid(i.getStringExtra("TARGET_LANG"),false);
  source=mainS;target=mainT;
  p.edit().putString(gameId+".mainpair",mainS+">"+mainT).putString(gameId+".source",source).putString(gameId+".target",target).apply();
  boolean appEnabled=i.getBooleanExtra("USE_TRANSLATION",false);boolean hasApp=i.getBooleanExtra("HAS_TRANSLATION_PREF",false);
  // Main app has already resolved the selected pair and saved dictionary.
  // Companion-only preferences remain a fallback for older local installs.
  enabled=hasApp?appEnabled:p.getBoolean(gameId+".enabled",appEnabled);
  dictionaryOnly=retired||i.getBooleanExtra("DICTIONARY_ONLY",false);
  p.edit().putBoolean(gameId+".mainEnabled",appEnabled).putBoolean(gameId+".enabled",enabled).apply();
  epoch++;missingSource="";reviewedRevision="";reviewedPoll.set(0);pending.clear();worker.getQueue().clear();retries.clear();rowRetry.clear();recent.clear();cooldown=0;latinAuto="";synchronized(languageCache){languageCache.clear();}networkPaused=false;consecutiveFailures=0;cache=new ConcurrentHashMap<>();
  load(cacheFile(gameId,source,target),cache,false);
  try{load(TranslationStorage.renpy(gameRoot,source,target),cache,true);}catch(Exception ignored){}try{load(TranslationStorage.downloadExisting(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),gameTitle,gameId,source,target),cache,false);}catch(Exception ignored){}
  if(i.getBooleanExtra("USE_DICTIONARY",false)&&source.equals(mainS)&&target.equals(mainT))load(new File(context.getFilesDir(),"active-dictionary.json"),cache,true);
  savedIndex=new NativeSavedText();savedIndex.reset(cache);captures=new RuntimeCaptures(context,gameId,source,target);
  status=enabled?"Sẵn sàng • "+choiceLabel():"Đã tắt";dirty=cache.isEmpty()?0:1;reviewRevision.incrementAndGet();generation.incrementAndGet();if(dirty>0)scheduleFlush();
 }
 static File cacheFile(String id,String s,String t){return new File(new File(context.getFilesDir(),"native-cache/"+id),s+"--"+t+".json");}
 static File cacheFile(Context c,String id,String s,String t){return new File(new File(c.getFilesDir(),"native-cache/"+id),s+"--"+t+".json");}
 static boolean allowedPair(String s,String t){return valid(s,true).equals(s)&&valid(t,false).equals(t);}
 private static void load(File f,Map<String,String> into,boolean replace){
  if(f==null||!f.isFile()||f.length()>32L*1024*1024)return;
  try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);JSONObject j=new JSONObject(out.toString("UTF-8"));Iterator<String> it=j.keys();while(it.hasNext()){String k=it.next();Object raw=j.opt(k);if(!(raw instanceof String))continue;String v=(String)raw;if(!k.isEmpty()&&!v.isEmpty()&&NativeText.compatible(k,v)&&(into.size()<200000||into.containsKey(k))){if(replace)into.put(k,v);else into.putIfAbsent(k,v);}}}catch(Exception ignored){}
 }
 private static final Uri BROKER=Uri.parse("content://yuri.vnsvault.renpy.dictionary");
 private static void pushSettings(){
  if(context==null||!validId(gameId))return;final String id=gameId,a=source,b=target,c=choice;final boolean on=enabled,only=dictionaryOnly;final Context ctx=context;
  configWorker.execute(()->{try{Bundle args=new Bundle();args.putString("source",a);args.putString("target",b);args.putString("choice",c);args.putBoolean("enabled",on);args.putBoolean("dictionaryOnly",only);ctx.getContentResolver().call(BROKER,"settings",id,args);}catch(Exception ignored){}});
 }
 /** Refresh reviewed app dictionary on foreground resume without sending text to a translation provider. */
 public static void reloadReviewedDictionary(){requestReviewedDictionary(true);}
 private static void requestReviewedDictionary(boolean force){
  final Context ctx=context;final String id=gameId,s=source,t=target,selected=choice;final int run=epoch;
  if(ctx==null||!validId(id)||!reviewedBusy.compareAndSet(false,true))return;
  configWorker.execute(()->{
   try{
    Bundle args=new Bundle();args.putString("source",s);args.putString("target",t);args.putString("choice",selected);
    Bundle state=ctx.getContentResolver().call(BROKER,"dictionaryState",id,args);
    if(state==null||!state.getBoolean("ok"))return;
    boolean only=state.getBoolean("dictionaryOnly",false),matches=state.getBoolean("pairMatches",false),auto=state.getBoolean("auto",false);
    if(!matches)return;
    final String revision=state.getString("revision","");
    boolean read=force||!revision.equals(reviewedRevision);
    LinkedHashMap<String,String> incoming=new LinkedHashMap<>();
    if(read){
     Uri uri=BROKER.buildUpon().appendPath(id).appendPath(s).appendPath(t).build();
     try(InputStream in=ctx.getContentResolver().openInputStream(uri);ByteArrayOutputStream out=new ByteArrayOutputStream()){
      if(in!=null){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(out.size()+n>32L*1024*1024)throw new IOException("Từ điển quá lớn");out.write(b,0,n);}
       JSONObject obj=new JSONObject(out.toString("UTF-8"));for(Iterator<String> it=obj.keys();it.hasNext()&&incoming.size()<200000;){String k=it.next();Object v=obj.opt(k);if(v instanceof String&&!k.isEmpty()&&!((String)v).isEmpty()&&NativeText.compatible(k,(String)v))incoming.put(k,(String)v);}
      }
     }catch(FileNotFoundException ignored){}
    }
    synchronized(NativeTranslationBridge.class){
     if(run!=epoch||!id.equals(gameId)||!s.equals(source)||!t.equals(target))return;
     boolean changed=false;
     if(only){if(!dictionaryOnly){dictionaryOnly=true;epoch++;pending.clear();worker.getQueue().clear();changed=true;}}
     boolean on=state.getBoolean("enabled",enabled);if(enabled!=on){enabled=on;epoch++;pending.clear();worker.getQueue().clear();changed=true;}
     for(Map.Entry<String,String> e:incoming.entrySet())if(cache.size()<200000||cache.containsKey(e.getKey()))if(!Objects.equals(cache.put(e.getKey(),e.getValue()),e.getValue())){savedIndex.add(e.getKey(),e.getValue());dirty++;changed=true;}
     if(read)reviewedRevision=revision;
     if(changed){status=enabled?"Sẵn sàng • "+choiceLabel():"Đã tắt";reviewRevision.incrementAndGet();generation.incrementAndGet();if(dirty>0)scheduleFlush();}
    }
   }catch(Exception ignored){}finally{reviewedBusy.set(false);}
  });
 }
 public static String choice(){return choice;}
 public static void ensureModel(android.app.Activity a,String selected,String s,String t,Runnable ready){
  String effective="mlkit".equals(selected)&&"auto".equals(s)&&!missingSource.isEmpty()?missingSource:s;
  RenpyModelGate.ensure(a,gameId,selected,effective,t,ready,null,null);
 }
 public static String choiceLabel(){return dictionaryOnly?"Bản dịch đã lưu (ngoại tuyến)":LiveChoices.label(choice);}
 public static boolean isDictionaryOnly(){return dictionaryOnly;}
 public static synchronized void setDictionaryOnly(){
  flush();epoch++;pending.clear();worker.getQueue().clear();retries.clear();rowRetry.clear();dictionaryOnly=true;enabled=true;cooldown=0;networkPaused=false;consecutiveFailures=0;
  if(context!=null)context.getSharedPreferences("native_translate",0).edit().putBoolean(gameId+".enabled",true).apply();
  status="Sẵn sàng • "+choiceLabel();reviewRevision.incrementAndGet();generation.incrementAndGet();pushSettings();reloadReviewedDictionary();
 }
 public static synchronized boolean setChoice(String selected){
  if(!LiveChoices.valid(selected))return false;
  if("mlkit".equals(selected)&&(modelCode(source).equals(modelCode(target))||"zh-TW".equals(target))){status="ML Kit không hỗ trợ cặp ngôn ngữ đã chọn";return false;}
  flush();missingSource="";choice=selected;dictionaryOnly=false;epoch++;pending.clear();worker.getQueue().clear();retries.clear();rowRetry.clear();cooldown=0;latinAuto="";synchronized(languageCache){languageCache.clear();}networkPaused=false;consecutiveFailures=0;
  if(context!=null)context.getSharedPreferences("native_translate",0).edit().putString(gameId+".choice",choice).apply();
  status=enabled?"Sẵn sàng • "+choiceLabel():"Đã tắt";reviewRevision.incrementAndGet();generation.incrementAndGet();pushSettings();return true;
 }
 private static final class AutoPending extends IOException{}
 private static final class RemoteFailure extends IOException {final boolean stop;RemoteFailure(String s,boolean stop){super(s);this.stop=stop;}}
 private static String brokerTranslate(String original,String s,String t,String selected)throws IOException{
  Bundle args=new Bundle();args.putString("source",s);args.putString("target",t);args.putString("choice",selected);args.putString("text",original);
  Bundle reply=context.getContentResolver().call(BROKER,"translate",gameId,args);
  if(reply==null)throw new IOException("Cần cập nhật ứng dụng Yuri VNSVault chính");
  if(reply.getBoolean("pending",false))throw new AutoPending();
  if(!reply.getBoolean("ok")){
   String error=reply.getString("error","Dịch vụ không phản hồi");
   String kind=reply.getString("rowFailure","");
   if(!reply.getBoolean("stop",false)){
    if(!LiveRowFailure.known(kind))kind=LiveRowFailure.legacyKind(error);
    if(LiveRowFailure.known(kind))throw new LiveRowFailure(kind,error);
   }
   throw new RemoteFailure(error,reply.getBoolean("stop",false));
  }
  String result=reply.getString("text","");if(result.trim().isEmpty())throw LiveRowFailure.invalid();return result;
 }
 public static synchronized void setEnabled(boolean value){if(!value)flush();epoch++;pending.clear();worker.getQueue().clear();retries.clear();rowRetry.clear();enabled=value;if(context!=null)context.getSharedPreferences("native_translate",0).edit().putBoolean(gameId+".enabled",value).apply();status=value?"Sẵn sàng • "+choiceLabel():"Đã tắt";cooldown=0;networkPaused=false;consecutiveFailures=0;reviewRevision.incrementAndGet();generation.incrementAndGet();pushSettings();}
 public static synchronized void setLanguages(String s,String t){
  if(!allowedPair(s,t)||s.equals(t)||("mlkit".equals(choice)&&(modelCode(s).equals(modelCode(t))||"zh-TW".equals(t)))){status="Dịch vụ không hỗ trợ cặp ngôn ngữ";return;}
  flush();epoch++;missingSource="";reviewedRevision="";reviewedPoll.set(0);pending.clear();worker.getQueue().clear();retries.clear();rowRetry.clear();recent.clear();cooldown=0;networkPaused=false;consecutiveFailures=0;source=s;target=t;latinAuto="";synchronized(languageCache){languageCache.clear();}cache=new ConcurrentHashMap<>();load(cacheFile(gameId,s,t),cache,false);try{load(TranslationStorage.renpy(gameRoot,s,t),cache,true);}catch(Exception ignored){}try{load(TranslationStorage.downloadExisting(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),gameTitle,gameId,s,t),cache,false);}catch(Exception ignored){}dirty=cache.isEmpty()?0:1;backupStatus="";savedIndex=new NativeSavedText();savedIndex.reset(cache);captures=new RuntimeCaptures(context,gameId,source,target);
  context.getSharedPreferences("native_translate",0).edit().putString(gameId+".source",s).putString(gameId+".target",t).apply();status=enabled?"Sẵn sàng • ngôn ngữ đã đổi":"Đã tắt";reviewRevision.incrementAndGet();generation.incrementAndGet();pushSettings();
 }
 public static boolean isEnabled(){return enabled;}
 public static String source(){return source;} public static String target(){return target;}
 public static String status(){long translated=0;for(Map.Entry<String,String> e:cache.entrySet())if(!e.getKey().equals(e.getValue()))translated++;return status+" • "+translated+" bản dịch lưu • "+pending.size()+" hàng chờ"+(backupStatus.isEmpty()?"":"\n"+backupStatus)+(rpyStatus.isEmpty()?"":"\n"+rpyStatus);}
 public static long reviewRevision(){return reviewRevision.get();}
 /** Cheap frame-time version: no IPC, model call or disk access. */
 public static long renderGeneration(){return generation.get();}
 public static long generation(){long now=android.os.SystemClock.elapsedRealtime(),before=reviewedPoll.get();if(now-before>=1200&&reviewedPoll.compareAndSet(before,now))requestReviewedDictionary(false);return generation.get();}
 public static void retry(){cooldown=0;networkPaused=false;consecutiveFailures=0;retries.clear();rowRetry.clear();status="Sẵn sàng";reviewRevision.incrementAndGet();generation.incrementAndGet();}
 /** Native hook records true source on Text.set_text, not asynchronous repaint. */
 public static void captureOriginal(String original){if(enabled&&NativeText.usefulSource(original,source)){String key=NativeText.requestSource(original);if(savedIndex.isTarget(key)&&!cache.containsKey(key))return;recent.add(key);RuntimeCaptures c=captures;if(c!=null)c.add(key);}}
 public static void openEditor(android.app.Activity activity){
  final String id=gameId,s=source,t=target;final int run=epoch;
  ArrayList<InGameEditor.Entry> entries=new ArrayList<>();
  for(String original:recent.newest())entries.add(new InGameEditor.Entry(original,Optional.ofNullable(lookupSaved(original)).orElse("")));
  InGameEditor.open(activity,entries,(original,translated,callback)->{
   if(!NativeText.compatible(original,translated)||!ManualTranslation.valid(original,translated)){callback.finish("Mã hoặc biến Ren’Py bị thay đổi.");return;}
   configWorker.execute(()->{
    try{
     if(run!=epoch||!id.equals(gameId)||!s.equals(source)||!t.equals(target))throw new IOException("Trò chơi hoặc cặp ngôn ngữ đã thay đổi.");
     Bundle args=new Bundle();args.putString("source",s);args.putString("target",t);args.putString("choice",choice);args.putString("text",original);args.putString("translation",translated);
     Bundle result=context.getContentResolver().call(BROKER,"manualEdit",id,args);
     if(result==null||!result.getBoolean("ok"))throw new IOException(result==null?"Cần cập nhật ứng dụng Yuri chính.":result.getString("error","Không lưu được bản dịch."));
     synchronized(NativeTranslationBridge.class){
      if(run!=epoch||!id.equals(gameId)||!s.equals(source)||!t.equals(target))throw new IOException("Đã lưu vào xưởng Việt hóa; mở lại game để áp dụng cặp ngôn ngữ cũ.");
      cache.put(original,translated);savedIndex.add(original,cache.get(original));dirty++;reviewRevision.incrementAndGet();generation.incrementAndGet();
      if(!enabled){enabled=true;context.getSharedPreferences("native_translate",0).edit().putBoolean(gameId+".enabled",true).apply();pushSettings();}
      status="Đã chỉnh sửa bản dịch";flush();requestRpy(true);
     }
     callback.finish(null);
    }catch(Exception e){callback.finish(e.getMessage()==null?"Không lưu được bản dịch.":e.getMessage());}
   });
  });
 }
 /** Exact, provider-free lookup for pre-substitution Ren'Py source templates. */
 public static String lookupSaved(String original){return enabled&&original!=null?NativeText.displayValue(original,key->{String value=savedIndex.lookup(cache,key);return value!=null?value:savedIndex.isTarget(key)?key:null;}):null;}
 /** No repeated scheduling for literal UI strings, disabled translation or
  * permanently ineligible source; reviewed/settings changes refresh them. */
 public static boolean shouldRetryText(String original){
  if(!enabled||dictionaryOnly||networkPaused||original==null)return false;
  String key=NativeText.requestSource(original);Long retry=retries.get(key);
  return rowRetry.shouldRetry(key)&&(retry==null||retry!=Long.MAX_VALUE)&&NativeText.usefulSource(original,source);
 }
 public static String translateText(String original){return translateText(original,false);}
 public static String translateTextPriority(String original){return translateText(original,true);}
 private static String translateText(String displayed,boolean priority){
  if(!enabled||displayed==null)return displayed;
  String existing=lookupSaved(displayed);if(existing!=null)return existing;if(!NativeText.usefulSource(displayed,source))return displayed;
  final String original=NativeText.requestSource(displayed);
  // Imported dictionary can be used without any API/model, even when it is partial.
  if(dictionaryOnly)return displayed;
  long now=System.currentTimeMillis();
  if(networkPaused||now<cooldown||(pending.size()>=(priority?120:96)&&!pending.contains(original))||!rowRetry.canTry(original,now))return displayed;
  Long next=retries.get(original);if(next!=null&&next>now)return displayed;
  final int run=epoch;
  if(!pending.add(original)){
   // Prefetch/capture may have queued this very line earlier as background.
   // Promote its existing task instead of waiting behind unrelated labels.
   if(priority)for(Runnable task:worker.getQueue())if(task instanceof TranslationWork){
    TranslationWork queued=(TranslationWork)task;
    if(queued.session==run&&!queued.priority&&original.equals(queued.key)&&worker.getQueue().remove(queued)){
     if(run==epoch)worker.execute(new TranslationWork(true,original,run,queued.action));break;
    }
   }
   return displayed;
  }
  final String s=source,t=target,service=choice;
  worker.execute(new TranslationWork(priority,original,run,()->{
   try{
    // Stop queued work too after an explicit provider denial/rate limit.
    // A network cooldown must not send the backlog to the same endpoint.
    if(run!=epoch||!enabled||networkPaused||System.currentTimeMillis()<cooldown||!rowRetry.canTry(original,System.currentTimeMillis())||lookupSaved(original)!=null)return;
    String from=s,translated;
    if(!"auto".equals(s)){
     String certain="";
     try{if(!mlkitReady){RenpyModelGate.initialize(context);mlkitReady=true;}certain=detectCertain(original);}catch(Exception ignored){}
     if(!certain.isEmpty()&&!s.equals(certain)){if(run==epoch)retries.put(original,Long.MAX_VALUE);return;}
    }
    if("mlkit".equals(service)){
     // The game lives in :game_engine, separate from the manifest ML Kit provider.
     if(!mlkitReady){RenpyModelGate.initialize(context);mlkitReady=true;}
     from="auto".equals(s)?detect(original):s;
     if(from.isEmpty())throw new PendingLanguage();
     if(modelCode(from).equals(modelCode(t))){synchronized(NativeTranslationBridge.class){if(run==epoch){cache.putIfAbsent(original,original);savedIndex.add(original,cache.get(original));dirty++;generation.incrementAndGet();scheduleFlush();}}return;}
     Translator translator=clientFor(from,t);
     translated=NativeText.translate(original,text->Tasks.await(translator.translate(text),40,TimeUnit.SECONDS));
    }else{
     // Index receives the full sentence/context and must preserve every Ren'Py token.
     translated=service.equals("google")?NativeText.translate(original,text->brokerTranslate(text,s,t,service)):brokerTranslate(original,s,t,service);
    }
    synchronized(NativeTranslationBridge.class){
     if(run==epoch&&enabled&&translated!=null&&GameTextSafety.valid(original,translated)&&NativeText.compatible(original,translated)&&!AutoSourceHints.unchangedKnownUi(original,translated,s,t)&&cache.size()<200000){cache.putIfAbsent(original,translated);savedIndex.add(original,cache.get(original));dirty++;rowRetry.success(original);consecutiveFailures=0;status="Đang dịch • "+LiveChoices.label(service)+" • "+label(from)+" → "+label(t);generation.incrementAndGet();scheduleFlush();}
     else if(run==epoch&&enabled)throw LiveRowFailure.invalid();
    }
   }catch(LiveRowFailure row){synchronized(NativeTranslationBridge.class){if(run==epoch){
    rowRetry.record(original,row.kind,System.currentTimeMillis());
    status=LiveChoices.label(service)+": "+row.getMessage()+" • Câu khác vẫn được dịch";
    generation.incrementAndGet();
   }}}
   catch(PendingLanguage unknown){if(run==epoch){status="ML Kit: đang chờ thêm câu thoại để nhận diện";retries.put(original,System.currentTimeMillis()+1500);generation.incrementAndGet();}}
   catch(RenpyModelGate.MissingLanguage missing){if(run==epoch&&"auto".equals(s)){missingSource=missing.source;status="ML Kit: "+missing.getMessage()+" • Các ngôn ngữ khác vẫn dịch";retries.put(original,System.currentTimeMillis()+15000);generation.incrementAndGet();}else if(run==epoch){missingSource=missing.source;networkPaused=true;status="ML Kit: "+missing.getMessage()+" • Đã tạm dừng dịch mới";generation.incrementAndGet();}}
   catch(AutoPending waiting){if(run==epoch){status="Câu đang được tự động dịch";retries.put(original,System.currentTimeMillis()+3500);generation.incrementAndGet();}}
   catch(Exception e){if(run==epoch){String error=e.getMessage();if(error==null)error=e.getClass().getSimpleName();status=LiveChoices.label(service)+": "+error;if(e instanceof RenpyModelGate.MissingLanguage)missingSource=((RenpyModelGate.MissingLanguage)e).source;if(e instanceof RenpyModelGate.MissingLanguage||(e instanceof RemoteFailure&&((RemoteFailure)e).stop)||++consecutiveFailures>=3){networkPaused=true;status+=" • Đã tạm dừng dịch mới; chọn dịch vụ khác hoặc thử lại";}cooldown=System.currentTimeMillis()+12000;retries.put(original,cooldown);generation.incrementAndGet();}}
   finally{if(run==epoch)pending.remove(original);}
  }));
  return displayed;
 }
 private static final class PendingLanguage extends IOException{}
 private static String natural(String value){return yuri.vnsvault.shared.GameTextSafety.PROTECTED.matcher(value).replaceAll(" ").trim();}
 private static String detectCertain(String text)throws Exception{
  String plain=natural(text);if(plain.isEmpty())return "";
  int latin=0,kana=0,han=0,hangul=0,thai=0;
  for(int i=0;i<plain.length();){int cp=plain.codePointAt(i);i+=Character.charCount(cp);Character.UnicodeScript sc=Character.UnicodeScript.of(cp);
   if(sc==Character.UnicodeScript.LATIN&&Character.isLetter(cp))latin++;
   else if(sc==Character.UnicodeScript.HIRAGANA||sc==Character.UnicodeScript.KATAKANA)kana++;
   else if(sc==Character.UnicodeScript.HAN)han++;
   else if(sc==Character.UnicodeScript.HANGUL)hangul++;
   else if(sc==Character.UnicodeScript.THAI&&Character.isLetter(cp))thai++;
  }
  if(kana>0&&kana+han>=Math.max(2,latin))return "ja";
  if(hangul>=Math.max(2,latin)||AutoSourceHints.onlyHangul(plain))return "ko";if(thai>=Math.max(2,latin))return "th";
  if(Arrays.asList("new game","load game","save game","exit game","start game","game over").contains(plain.toLowerCase(Locale.ROOT)))return "en";
  if(plain.codePoints().filter(Character::isLetter).count()< (han>0?3:9))return "";
  synchronized(languageCache){String saved=languageCache.get(plain);if(saved!=null)return saved;}
  if(languageIdentifier==null)languageIdentifier=LanguageIdentification.getClient();
  String lang=Tasks.await(languageIdentifier.identifyLanguage(plain),12,TimeUnit.SECONDS);
  String result="";
  if(lang!=null&&!lang.isEmpty()&&!"und".equals(lang)){
   if(lang.startsWith("zh"))result=lang.contains("Hant")||lang.endsWith("TW")?"zh-TW":"zh-CN";
   else{String base=lang.split("-")[0];if(TranslateLanguage.fromLanguageTag(modelCode(base))!=null)result=base;}
  }
  synchronized(languageCache){languageCache.put(plain,result);while(languageCache.size()>128)languageCache.remove(languageCache.keySet().iterator().next());}
  return result;
 }
 private static String detect(String text)throws Exception{
  if(AutoSourceHints.englishUi(text))return "en";
  String result=detectCertain(text);
  if(AutoSourceHints.compatibleContext(text,result)){latinAuto=result;return result;}
  // Only inconclusive short labels inherit the nearest language; never
  // assign English to arbitrary dialogue or permanently pin Latin text.
  if(natural(text).codePoints().filter(Character::isLetter).count()<18&&AutoSourceHints.compatibleContext(text,latinAuto))return latinAuto;
  return "";
 }
 private static Translator clientFor(String s,String t)throws Exception{
  String a=TranslateLanguage.fromLanguageTag(modelCode(s)),b=TranslateLanguage.fromLanguageTag(modelCode(t));
  if(a==null||b==null)throw new IOException("Ngôn ngữ không được ML Kit hỗ trợ");
  String pair=a+">"+b;if(client!=null&&pair.equals(clientPair))return client;
  if(client!=null){client.close();client=null;clientPair="";}
  RenpyModelGate.require(context,s,t);
  client=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(a).setTargetLanguage(b).build());clientPair=pair;missingSource="";status="Model sẵn sàng • dịch trên máy";return client;
 }
 public static synchronized void requestRpy(boolean force){
  if(context==null||!"vi".equals(target)||cache.isEmpty())return;
  if(rpyQueued){
   if((force||rpyEpoch!=epoch)&&!rpyRunning){if(rpyFuture!=null)rpyFuture.cancel(false);rpyQueued=false;}
   else{rpyAgain=true;rpyForceAgain|=force;return;}
  }
  long now=System.currentTimeMillis(),delay=force?0:Math.max(0,60000-(now-lastRpyRequest));rpyQueued=true;rpyStatus="Đang cập nhật file .rpy…";
  final String id=gameId,selected=choice,selectedSource=source;final int run=epoch;rpyEpoch=run;final long ticket=++rpyTicket;
  rpyFuture=exportWorker.schedule(()->{
   String result;
   synchronized(NativeTranslationBridge.class){
    if(ticket!=rpyTicket)return;
    if(!gameId.equals(id)||epoch!=run){rpyQueued=false;rpyRunning=false;rpyAgain=false;rpyForceAgain=false;return;}
    lastRpyRequest=System.currentTimeMillis();rpyRunning=true;rpyAgain=false;rpyForceAgain=false;
   }
   try{Bundle args=new Bundle();args.putString("source",selectedSource);args.putString("target","vi");args.putString("choice",selected);Bundle answer=context.getContentResolver().call(BROKER,"exportRpy",id,args);if(answer==null||!answer.getBoolean("ok"))throw new IOException(answer==null?"Cần cập nhật ứng dụng Yuri chính":answer.getString("error","Không xuất được .rpy"));result=answer.getString("status","Đã xuất .rpy");}
   catch(Exception e){result="RPY: "+(e.getMessage()==null?"Không xuất được":e.getMessage());}
   synchronized(NativeTranslationBridge.class){if(ticket!=rpyTicket)return;if(gameId.equals(id)&&epoch==run)rpyStatus=result;rpyQueued=false;rpyRunning=false;if(rpyAgain){boolean againForce=rpyForceAgain;rpyAgain=false;rpyForceAgain=false;requestRpy(againForce);}}
  },delay,TimeUnit.MILLISECONDS);
 }
 private static void scheduleFlush(){
  if(!flushScheduled.compareAndSet(false,true))return;
  storeWorker.schedule(()->{flushScheduled.set(false);flush();},5,TimeUnit.SECONDS);
 }
 public static void exportRpyNow(){storeWorker.execute(()->{flush();requestRpy(true);});}
 /** Copy an immutable session snapshot under the mutation lock. JSON encoding,
  * disk fsync and public export are performed without that lock, so model
  * completion can publish the next visible row while an old snapshot writes. */
 private static final Object FLUSH_IO=new Object();
 private static long flushTicket=0,completedTicket=0;
 private static final LinkedHashMap<String,Long> persistedTickets=new LinkedHashMap<>();
 private static final class SaveSnapshot {
  final long ticket,version;final int run;
  final File file,root;final String id,s,t,title;final Map<String,String> rows;
  SaveSnapshot(){
   ticket=++flushTicket;version=generation.get();run=epoch;
   id=gameId;s=source;t=target;title=gameTitle;root=gameRoot;file=cacheFile(id,s,t);
   rows=new LinkedHashMap<>(cache);
  }
 }
 private static synchronized SaveSnapshot snapshotForSave(){
  if(captures!=null)captures.schedule(0);
  return context==null||dirty==0?null:new SaveSnapshot();
 }
 public static void flush(){
  SaveSnapshot shot=snapshotForSave();if(shot==null)return;
  File f=shot.file,tmp=new File(f.getPath()+".tmp");String backup="";boolean wrote=false;
  synchronized(FLUSH_IO){
   // An explicit save/switch may overtake a background snapshot before IO.
   // Never allow the older snapshot to replace the newer on-disk dictionary.
   String key=f.getAbsolutePath();Long latest=persistedTickets.get(key);
   if(latest!=null&&latest>=shot.ticket)return;
   try{
    JSONObject j=new JSONObject(shot.rows);String json=j.toString();
    byte[] bytes=json.getBytes(java.nio.charset.StandardCharsets.UTF_8);
    if(bytes.length>32L*1024*1024)return;
    f.getParentFile().mkdirs();
    try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
    if(!tmp.renameTo(f))throw new IOException("Không lưu được từ điển");
    persistedTickets.put(key,shot.ticket);
    while(persistedTickets.size()>256)persistedTickets.remove(persistedTickets.keySet().iterator().next());
    wrote=true;
    try{File dest=TranslationStorage.renpy(shot.root,shot.s,shot.t);TranslationStorage.write(dest,json);backup="JSON: "+dest.getAbsolutePath();}
    catch(Exception e){try{File dest=TranslationStorage.download(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),shot.title,shot.id,shot.s,shot.t);TranslationStorage.write(dest,json);backup="JSON: "+dest.getAbsolutePath();}catch(Exception denied){backup="Đã lưu riêng; chưa ghi được thư mục game/Download.";}}
   }catch(Exception e){tmp.delete();}
  }
  // Release disk lock before reacquiring the state lock. This also avoids
  // deadlock with explicit game/pair changes that flush the previous session.
  synchronized(NativeTranslationBridge.class){
   if(wrote&&shot.run==epoch&&shot.id.equals(gameId)&&shot.s.equals(source)&&shot.t.equals(target)&&shot.ticket>completedTicket){
    completedTicket=shot.ticket;
    if(shot.version==generation.get())dirty=0; // new results remain dirty
    lastFlush=System.currentTimeMillis();backupStatus=backup;requestRpy(false);
   }
   if(dirty>0)scheduleFlush();
  }
 }
}
