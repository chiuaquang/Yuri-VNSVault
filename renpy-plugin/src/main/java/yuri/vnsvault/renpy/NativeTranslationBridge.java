package yuri.vnsvault.renpy;
import android.content.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.nl.languageid.*;
import java.io.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.AtomicLong;import org.json.*;

/** Java bridge called by engine text hooks. Never waits for a model or translation on SDL thread. */
public final class NativeTranslationBridge {
 private static final String[] CODES={"auto","en","ja","zh-CN","zh-TW","ko","vi","th","id","fr","de","es","pt","ru","it","ar","hi","ms","nl","pl","tr","uk"};
 private static final String[] LABELS={"Tự nhận diện","Tiếng Anh","Tiếng Nhật","Trung giản thể","Trung phồn thể","Tiếng Hàn","Tiếng Việt","Tiếng Thái","Tiếng Indonesia","Tiếng Pháp","Tiếng Đức","Tiếng Tây Ban Nha","Tiếng Bồ Đào Nha","Tiếng Nga","Tiếng Ý","Tiếng Ả Rập","Tiếng Hindi","Tiếng Mã Lai","Tiếng Hà Lan","Tiếng Ba Lan","Tiếng Thổ Nhĩ Kỳ","Tiếng Ukraina"};
 private static final Set<String> pending=ConcurrentHashMap.newKeySet();
 private static final Map<String,Long> retries=new ConcurrentHashMap<>();
 private static final AtomicLong generation=new AtomicLong();
 private static final ExecutorService worker=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"native-mlkit");t.setDaemon(true);return t;});
 private static volatile Context context;
 private static volatile boolean enabled;
 private static volatile String gameId="",source="en",target="vi",status="Đã tắt";
 private static volatile int epoch=0,dirty=0;private static volatile long cooldown=0,lastFlush=0;
 private static volatile Map<String,String> cache=new ConcurrentHashMap<>();
 private static Translator client;private static String clientPair="",latinAuto="";private static boolean mlkitReady=false;
 private NativeTranslationBridge(){}
 public static String[] languages(boolean from){return from?LABELS.clone():Arrays.copyOfRange(LABELS,1,LABELS.length);}
 public static String codeAt(int index,boolean from){return CODES[from?index:index+1];}
 public static int indexOf(String code,boolean from){int i=Arrays.asList(CODES).indexOf(code);return from?Math.max(0,i):Math.max(0,i-1);}
 public static String label(String code){int i=Arrays.asList(CODES).indexOf(code);return i<0?code:LABELS[i];}
 private static String valid(String s,boolean from){return Arrays.asList(CODES).contains(s)&&(from||!"auto".equals(s))?s:from?"en":"vi";}
 private static String modelCode(String code){return code.startsWith("zh-")?"zh":code;}
 static boolean validId(String id){return id!=null&&id.matches("[a-fA-F0-9-]{36}");}
 public static synchronized void configure(Context c,Intent i){
  context=c.getApplicationContext();String id=i.getStringExtra("GAME_ID");gameId=validId(id)?id:"00000000-0000-0000-0000-"+String.format(Locale.ROOT,"%012x",Math.abs((long)String.valueOf(i.getStringExtra("GAME_PATH")).hashCode()));
  SharedPreferences p=context.getSharedPreferences("native_translate",0);
  String mainS=valid(i.getStringExtra("SOURCE_LANG"),true),mainT=valid(i.getStringExtra("TARGET_LANG"),false);
  String lastMain=p.getString(gameId+".mainpair","");
  if(lastMain.equals(mainS+">"+mainT)){source=valid(p.getString(gameId+".source",mainS),true);target=valid(p.getString(gameId+".target",mainT),false);}
  else{source=mainS;target=mainT;}
  p.edit().putString(gameId+".mainpair",mainS+">"+mainT).apply();
  boolean appEnabled=i.getBooleanExtra("USE_TRANSLATION",false);boolean hasApp=i.getBooleanExtra("HAS_TRANSLATION_PREF",false);
  if(hasApp&&(!p.contains(gameId+".mainEnabled")||p.getBoolean(gameId+".mainEnabled",false)!=appEnabled))enabled=appEnabled;else enabled=p.getBoolean(gameId+".enabled",appEnabled);
  p.edit().putBoolean(gameId+".mainEnabled",appEnabled).putBoolean(gameId+".enabled",enabled).apply();
  epoch++;pending.clear();retries.clear();cooldown=0;latinAuto="";cache=new ConcurrentHashMap<>();
  load(cacheFile(gameId,source,target),cache,false);
  if(i.getBooleanExtra("USE_DICTIONARY",false)&&source.equals(mainS)&&target.equals(mainT))load(new File(context.getFilesDir(),"active-dictionary.json"),cache,true);
  status=enabled?"Sẵn sàng • ML Kit ngoại tuyến":"Đã tắt";dirty=0;generation.incrementAndGet();
 }
 static File cacheFile(String id,String s,String t){return new File(new File(context.getFilesDir(),"native-cache/"+id),s+"--"+t+".json");}
 static File cacheFile(Context c,String id,String s,String t){return new File(new File(c.getFilesDir(),"native-cache/"+id),s+"--"+t+".json");}
 static boolean allowedPair(String s,String t){return valid(s,true).equals(s)&&valid(t,false).equals(t);}
 private static void load(File f,Map<String,String> into,boolean replace){
  if(f==null||!f.isFile()||f.length()>32L*1024*1024)return;
  try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);JSONObject j=new JSONObject(out.toString("UTF-8"));Iterator<String> it=j.keys();while(it.hasNext()&&into.size()<60000){String k=it.next(),v=j.optString(k,"");if(!k.isEmpty()&&!v.isEmpty()&&NativeText.compatible(k,v)){if(replace)into.put(k,v);else into.putIfAbsent(k,v);}}}catch(Exception ignored){}
 }
 public static synchronized void setEnabled(boolean value){if(!value)flush();epoch++;pending.clear();enabled=value;if(context!=null)context.getSharedPreferences("native_translate",0).edit().putBoolean(gameId+".enabled",value).apply();status=value?"Sẵn sàng • ML Kit ngoại tuyến":"Đã tắt";cooldown=0;generation.incrementAndGet();}
 public static synchronized void setLanguages(String s,String t){
  if(!allowedPair(s,t)||modelCode(s).equals(modelCode(t))||"zh-TW".equals(t)){status="Cặp ngôn ngữ ML Kit không hỗ trợ";return;}
  flush();epoch++;pending.clear();retries.clear();cooldown=0;source=s;target=t;latinAuto="";cache=new ConcurrentHashMap<>();load(cacheFile(gameId,s,t),cache,false);dirty=0;
  context.getSharedPreferences("native_translate",0).edit().putString(gameId+".source",s).putString(gameId+".target",t).apply();status=enabled?"Sẵn sàng • ngôn ngữ đã đổi":"Đã tắt";generation.incrementAndGet();
 }
 public static boolean isEnabled(){return enabled;}
 public static String source(){return source;} public static String target(){return target;}
 public static String status(){long translated=0;for(Map.Entry<String,String> e:cache.entrySet())if(!e.getKey().equals(e.getValue()))translated++;return status+" • "+translated+" bản dịch lưu • "+pending.size()+" hàng chờ";}
 public static long generation(){return generation.get();}
 public static void retry(){cooldown=0;retries.clear();status="Sẵn sàng";generation.incrementAndGet();}
 public static String translateText(String original){
  if(!enabled||!NativeText.useful(original))return original;
  String existing=cache.get(original);if(existing!=null)return existing;
  if(System.currentTimeMillis()<cooldown||pending.size()>=120)return original;
  Long next=retries.get(original);if(next!=null&&next>System.currentTimeMillis())return original;
  if(!pending.add(original))return original;
  final int run=epoch;final String s=source,t=target;
  worker.execute(()->{
   try{
    if(run!=epoch||!enabled)return;
    // The game lives in :game_engine, separate from the manifest ML Kit provider.
    if(!mlkitReady){com.google.mlkit.common.MlKit.initialize(context);mlkitReady=true;}
    String from="auto".equals(s)?detect(original):s;
    if(modelCode(from).equals(modelCode(t))){if(run==epoch){cache.putIfAbsent(original,original);dirty++;generation.incrementAndGet();}return;}
    Translator translator=clientFor(from,t);
    String translated=NativeText.translate(original,text->Tasks.await(translator.translate(text),40,TimeUnit.SECONDS));
    if(run==epoch&&NativeText.compatible(original,translated)&&cache.size()<60000){cache.putIfAbsent(original,translated);dirty++;status="Đang dịch ngoại tuyến • "+label(from)+" → "+label(t);generation.incrementAndGet();if(dirty>=8||System.currentTimeMillis()-lastFlush>2500)flush();}
   }catch(Exception e){if(run==epoch){String error=e.getMessage();if(error==null)error=e.getClass().getSimpleName();status="ML Kit: "+error;cooldown=System.currentTimeMillis()+12000;retries.put(original,cooldown);generation.incrementAndGet();}}
   finally{if(run==epoch)pending.remove(original);}
  });
  return original;
 }
 private static String detect(String text)throws Exception{
  if(text.matches("(?s).*[\\u3040-\\u30ff].*"))return "ja";
  if(text.matches("(?s).*[\\uac00-\\ud7af].*"))return "ko";
  if(text.matches("(?s).*[\\u3400-\\u9fff].*"))return "zh-CN";
  if(!latinAuto.isEmpty())return latinAuto;
  LanguageIdentifier detector=LanguageIdentification.getClient();
  try{String lang=Tasks.await(detector.identifyLanguage(text),12,TimeUnit.SECONDS);if(lang!=null&&!"und".equals(lang)){String base=lang.split("-")[0];if(TranslateLanguage.fromLanguageTag(modelCode(base))!=null){latinAuto=base;return base;}}}finally{detector.close();}
  return "en";
 }
 private static Translator clientFor(String s,String t)throws Exception{
  String a=TranslateLanguage.fromLanguageTag(modelCode(s)),b=TranslateLanguage.fromLanguageTag(modelCode(t));
  if(a==null||b==null)throw new IOException("Ngôn ngữ không được ML Kit hỗ trợ");
  String pair=a+">"+b;if(client!=null&&pair.equals(clientPair))return client;
  if(client!=null){client.close();client=null;clientPair="";}
  Translator fresh=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(a).setTargetLanguage(b).build());
  try{status="Đang kiểm tra/tải model ML Kit lần đầu…";Tasks.await(fresh.downloadModelIfNeeded(new DownloadConditions.Builder().build()),120,TimeUnit.SECONDS);client=fresh;clientPair=pair;status="Model sẵn sàng • dịch trên máy";return client;}catch(Exception e){fresh.close();throw e;}
 }
 public static synchronized void flush(){
  if(context==null||dirty==0)return;
  File f=cacheFile(gameId,source,target);f.getParentFile().mkdirs();File tmp=new File(f.getPath()+".tmp");
  try{JSONObject j=new JSONObject();for(Map.Entry<String,String> e:cache.entrySet())j.put(e.getKey(),e.getValue());byte[] bytes=j.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);if(bytes.length>32L*1024*1024)return;try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}if(!tmp.renameTo(f))throw new IOException("Không lưu được từ điển");dirty=0;lastFlush=System.currentTimeMillis();}catch(Exception e){tmp.delete();}
 }
}
