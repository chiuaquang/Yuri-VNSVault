package yuri.vnsvault.vn;
import android.content.Context;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions;
import com.google.mlkit.common.MlKitException;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Consumer;

/** On-device translation with bounded verified model management and no lock held during downloads. */
public final class MlKitBridge {
 private static volatile Context app;
 private static final Object modelRequests=new Object();
 private static final Map<String,Task<Void>> downloads=new HashMap<>();
 private static final Set<String> deleting=new HashSet<>();
 private static final MlKitReadiness readiness=new MlKitReadiness();
 private static final Map<String,ModelCheck> checks=new HashMap<>();
 private static final class ModelCheck {final long generation;final Task<Boolean> task;ModelCheck(long generation,Task<Boolean> task){this.generation=generation;this.task=task;}}
 private static final ReentrantLock clientLock=new ReentrantLock(true);
 private static Translator client;private static String source="",target="";
 private static volatile MlKitModelWorkflow.Progress pairStatus;
 private MlKitBridge(){}
 public static synchronized void initialize(Context c){if(c!=null&&app==null){app=c.getApplicationContext();try{com.google.mlkit.common.MlKit.initialize(app);}catch(IllegalStateException alreadyInitialized){/* Main-process provider may have initialized the SDK already. */}}}
 static String networkHint(){
  Context c=app;if(c==null)return "Không xác định kết nối";
  try{
   ConnectivityManager cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);
   NetworkCapabilities active=cm.getNetworkCapabilities(cm.getActiveNetwork());
   if(active==null||!active.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))return "Chưa có kết nối Internet";
   if(active.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))return "Wi-Fi";
   if(active.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR))return "Mạng di động";
   if(active.hasTransport(NetworkCapabilities.TRANSPORT_VPN))return "VPN (kiểm tra kết nối nền)";
   return "Kết nối khác";
  }catch(Exception e){return "Không xác định kết nối";}
 }
 private static void checkNetwork(boolean wifiOnly)throws IOException{
  Context c=app;if(c==null)return; // SDK timeout remains a safety net when no Context is available.
  ConnectivityManager cm;try{cm=(ConnectivityManager)c.getSystemService(Context.CONNECTIVITY_SERVICE);}catch(Exception e){return;}
  if(cm==null)return;
  try{
   NetworkCapabilities caps=cm.getNetworkCapabilities(cm.getActiveNetwork());
   if(caps==null||!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))throw new IOException("Chưa có kết nối Internet để tải model");
   if(wifiOnly&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)){
    boolean wifi=false;for(Network net:cm.getAllNetworks()){NetworkCapabilities n=cm.getNetworkCapabilities(net);if(n!=null&&n.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&n.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)){wifi=true;break;}}
    if(!wifi&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN))throw new IOException("Chưa thấy mạng Wi-Fi. Hãy kết nối Wi-Fi hoặc chọn cho phép mạng di động.");
   }
   // Validation may be temporarily missing on working networks; report status in the UI rather than falsely rejecting.
  }catch(SecurityException ignored){}
 }
 private static TranslateRemoteModel model(String code){String lang=TranslateLanguage.fromLanguageTag(code);if(lang==null)throw new IllegalArgumentException("ML Kit không hỗ trợ model "+code);return new TranslateRemoteModel.Builder(lang).build();}
 private static RemoteModelManager manager(){return RemoteModelManager.getInstance();}
 private static <T> T waitTask(Task<T> task,long ms)throws Exception{
  try{return Tasks.await(task,ms,TimeUnit.MILLISECONDS);}
  catch(ExecutionException e){Throwable cause=e.getCause();if(cause instanceof MlKitException){MlKitException kit=(MlKitException)cause;throw new IOException("ML Kit mã "+kit.getErrorCode()+": "+ProviderFailure.safe(String.valueOf(kit.getMessage())),kit);}if(cause instanceof Exception)throw (Exception)cause;throw e;}
 }
 private static boolean verified(String code,long timeout)throws Exception{return verified(code,timeout,false);}
 private static boolean verified(String code,long timeout,boolean useRecent)throws Exception{
  ModelCheck check;
  synchronized(modelRequests){
   if(deleting.contains(code))throw ProviderFailure.busy("ML Kit đang xóa model; thử lại sau");
   if(useRecent&&readiness.ready(code))return true;
   long generation=readiness.epoch(code);check=checks.get(code);
   if(check==null||check.generation!=generation){
    check=new ModelCheck(generation,manager().isModelDownloaded(model(code)));checks.put(code,check);
   }
  }
  try{
   boolean ready=Boolean.TRUE.equals(waitTask(check.task,timeout));
   synchronized(modelRequests){return !deleting.contains(code)&&readiness.record(code,check.generation,ready);}
  }finally{
   if(check.task.isComplete())synchronized(modelRequests){if(checks.get(code)==check)checks.remove(code);}
  }
 }
 private static void invalidate(String code){synchronized(modelRequests){readiness.invalidate(code);checks.remove(code);}}
 public static String[] supportedModels(){TreeSet<String> codes=new TreeSet<>(TranslateLanguage.getAllLanguages());return codes.toArray(new String[0]);}
 public static String[] models()throws Exception{
  Set<TranslateRemoteModel> models=waitTask(manager().getDownloadedModels(TranslateRemoteModel.class),MlKitModelWorkflow.CHECK_MS);
  TreeSet<String> result=new TreeSet<>();for(TranslateRemoteModel m:models)result.add(m.getLanguage());
  // Some SDK versions report the built-in English model only via isModelDownloaded.
  if(!result.contains(TranslateLanguage.ENGLISH))try{if(verified(TranslateLanguage.ENGLISH,MlKitModelWorkflow.CHECK_MS))result.add(TranslateLanguage.ENGLISH);}catch(InterruptedException e){throw e;}catch(Exception ignored){/* Keep verified downloaded languages; English remains unconfirmed. */}
  return result.toArray(new String[0]);
 }
 private static boolean recentlyVerified(String code){return readiness.ready(code);}
 private static final MlKitModelWorkflow.Backend BACKEND=new MlKitModelWorkflow.Backend(){
  public boolean installed(String code,long timeout)throws Exception{return verified(code,timeout);}
  public void download(String code,boolean wifiOnly,long timeout)throws Exception{
   checkNetwork(wifiOnly);
   String key=code+"|"+wifiOnly;Task<Void> task;
   synchronized(modelRequests){
    if(deleting.contains(code))throw new IOException("Model đang được xóa; thử lại sau");
    task=downloads.get(key);
    if(task==null||task.isComplete()){
     DownloadConditions.Builder conditions=new DownloadConditions.Builder();if(wifiOnly)conditions.requireWifi();
     task=manager().download(model(code),conditions.build());downloads.put(key,task);
    }
   }
   // The SDK Task has no cancellation or byte progress API. Interrupting only ends this wait.
   try{waitTask(task,timeout);}finally{if(task.isComplete())synchronized(modelRequests){if(downloads.get(key)==task)downloads.remove(key);}}
  }
  public void delete(String code,long timeout)throws Exception{
   if(TranslateLanguage.ENGLISH.equals(code))throw new IOException("Model tiếng Anh có thể được ML Kit tích hợp sẵn; không xóa.");
   synchronized(modelRequests){
    if(deleting.contains(code))throw new IOException("Model đang được xóa");
    for(Map.Entry<String,Task<Void>> entry:downloads.entrySet())if(entry.getKey().startsWith(code+"|")&&!entry.getValue().isComplete())throw new IOException("SDK vẫn đang tải model này; kiểm tra lại sau");
    deleting.add(code);invalidate(code);
   }
   boolean locked=false;
   try{
    locked=clientLock.tryLock(5000,TimeUnit.MILLISECONDS);if(!locked)throw new IOException("Model đang được dùng để dịch; hãy tạm dừng dịch trước khi xóa");
    if(client!=null&&(code.equals(source)||code.equals(target))){client.close();client=null;source="";target="";}
    // No lock held during the remote manager Task: other languages can continue.
    clientLock.unlock();locked=false;
    waitTask(manager().deleteDownloadedModel(model(code)),timeout);
   }finally{if(locked)clientLock.unlock();synchronized(modelRequests){deleting.remove(code);invalidate(code);}}
  }
 };
 public static String phaseName(MlKitModelWorkflow.Phase phase){switch(phase){
  case CHECKING:return "Đang kiểm tra model";case DOWNLOADING:return "SDK đang tải / chờ điều kiện mạng";case VERIFYING:return "Đang xác nhận model cục bộ";case READY:return "Đã xác nhận sẵn sàng";case DELETING:return "Đang xóa model";case DELETED:return "Đã xác nhận xóa";case TIMEOUT:return "Quá thời gian chờ";case CANCELED:return "Đã ngừng chờ";default:return "Không hoàn tất";
 }}
 public static void downloadModels(String[] codes,boolean wifiOnly,Consumer<MlKitModelWorkflow.Progress> progress)throws Exception{
  ArrayList<String> supported=new ArrayList<>();for(String code:codes){String lang=TranslateLanguage.fromLanguageTag(code);if(lang==null)throw new IllegalArgumentException("ML Kit không hỗ trợ "+code);supported.add(lang);}
  MlKitModelWorkflow.install(supported,wifiOnly,BACKEND,progress==null?null:progress::accept);
 }
 public static void deleteModel(String code,Consumer<MlKitModelWorkflow.Progress> progress)throws Exception{MlKitModelWorkflow.remove(code,BACKEND,progress==null?null:progress::accept);}
 public static void manageModel(String code,boolean remove)throws Exception{if(remove)deleteModel(code,null);else downloadModels(new String[]{code},true,null);}
 private static void validatePair(String lang,String dest){
  if(TranslateLanguage.fromLanguageTag(lang)==null||TranslateLanguage.fromLanguageTag(dest)==null)throw new IllegalArgumentException("ML Kit không hỗ trợ cặp ngôn ngữ");
  if(lang.equals(dest))throw new IllegalArgumentException("Ngôn ngữ gốc và đích phải khác nhau");
 }
 /** Read-only SDK readiness check; source "auto" checks the destination now and
  * is checked again against the detected language before the first translation. */
 public static String[] missingModels(String lang,String dest)throws Exception{
  if(!"auto".equals(lang))validatePair(lang,dest);
  else if(TranslateLanguage.fromLanguageTag(dest)==null)throw new IllegalArgumentException("ML Kit không hỗ trợ ngôn ngữ đích");
  LinkedHashSet<String> requested=new LinkedHashSet<>();
  if(!"auto".equals(lang))requested.add(lang);requested.add(dest);
  try{
   return MlKitModelWorkflow.missing(requested,3000,(code,timeout)->verified(code,timeout,true)).toArray(new String[0]);
  }catch(TimeoutException e){throw new ProviderFailure("ML Kit: quá thời gian kiểm tra model. Mở Cài đặt → Models để kiểm tra và thử lại.",true);}
 }
 public static void requireModels(String lang,String dest)throws Exception{
  String[] missing=missingModels(lang,dest);
  if(missing.length==0)return;
  ArrayList<String> labels=new ArrayList<>();for(String code:missing)labels.add(TranslationLanguage.label("zh".equals(code)?"zh-CN":code)+" ("+code+")");
  throw new ProviderFailure("ML Kit chưa tải: "+String.join(", ",labels)+". Tải ngôn ngữ ở Cài đặt → Models trước khi dịch.",true);
 }
 public static String preparationStatus(){MlKitModelWorkflow.Progress p=pairStatus;return p==null?"":phaseName(p.phase)+" • "+p.code+" • "+p.verified+"/"+p.total+" model";}
 private static final java.util.concurrent.locks.ReentrantLock LANGUAGE_ID_LOCK=new java.util.concurrent.locks.ReentrantLock();
 private static LanguageIdentifier liveLanguageIdentifier;
 private static String detectLocked(String text,int timeout)throws Exception{
  if(liveLanguageIdentifier==null)liveLanguageIdentifier=LanguageIdentification.getClient();
  try{return waitTask(liveLanguageIdentifier.identifyLanguage(text),timeout);}
  catch(Exception e){try{liveLanguageIdentifier.close();}catch(Exception ignored){}liveLanguageIdentifier=null;throw e;}
 }
 public static String detect(String text)throws Exception{
  LANGUAGE_ID_LOCK.lockInterruptibly();try{return detectLocked(text,10000);}finally{LANGUAGE_ID_LOCK.unlock();}
 }
 public static String detectQuick(String text)throws Exception{
  if(!LANGUAGE_ID_LOCK.tryLock(200,java.util.concurrent.TimeUnit.MILLISECONDS))return "und";
  try{return detectLocked(text,1500);}finally{LANGUAGE_ID_LOCK.unlock();}
 }
 public static ArrayList<String> englishLines(List<String> lines)throws Exception{
  ArrayList<String> accepted=new ArrayList<>();LanguageIdentifier identifier=LanguageIdentification.getClient(new LanguageIdentificationOptions.Builder().setConfidenceThreshold(.60f).build());
  try{for(String line:lines){if(Thread.currentThread().isInterrupted())throw new InterruptedException();if(RenpySourceFilter.acceptEnglish(line,text->waitTask(identifier.identifyLanguage(text),4000)))accepted.add(line);}}finally{identifier.close();}return accepted;
 }
 public static void prepare(String lang,String dest,boolean wifiOnly)throws Exception{pairStatus=null;requireModels(lang,dest);}
 public static void prepareWithProgress(String lang,String dest,boolean wifiOnly,Consumer<MlKitModelWorkflow.Progress> progress)throws Exception{
  pairStatus=null;validatePair(lang,dest);requireModels(lang,dest);
  MlKitModelWorkflow.Progress ready=new MlKitModelWorkflow.Progress(MlKitModelWorkflow.Phase.READY,dest,2,2,0,"Model đã tải và được xác nhận");pairStatus=ready;if(progress!=null)progress.accept(ready);
 }
 // The only code allowed to download weights is the explicit Model management UI.
 public static String translate(String text,String lang,String dest,boolean wifiOnly)throws Exception{return translateInternal(text,lang,dest,wifiOnly,true);}
 public static String translateReady(String text,String lang,String dest,boolean wifiOnly)throws Exception{return translateInternal(text,lang,dest,wifiOnly,false);}
 private static String translateInternal(String text,String lang,String dest,boolean wifiOnly,boolean batch)throws Exception{
  validatePair(lang,dest);requireModels(lang,dest);
  if(!clientLock.tryLock(batch?10000:2000,TimeUnit.MILLISECONDS))throw ProviderFailure.busy("ML Kit đang xử lý câu khác; sẽ thử lại");
  try{
   synchronized(modelRequests){if(deleting.contains(lang)||deleting.contains(dest))throw ProviderFailure.busy("ML Kit đang xóa model; thử lại sau");}
   boolean cold=client==null||!lang.equals(source)||!dest.equals(target);
   if(cold){
    if(client!=null)client.close();client=null;
    client=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(lang).setTargetLanguage(dest).build());source=lang;target=dest;
   }
   try{return waitTask(client.translate(text),batch?60000:cold?15000:8000);}
   catch(Exception e){if(!(e instanceof InterruptedException)){invalidate(lang);invalidate(dest);}if(client!=null){client.close();client=null;source="";target="";}
    if(e instanceof TimeoutException)throw new ProviderFailure(cold?"ML Kit nạp model vào RAM quá lâu; thử lại sau":"ML Kit xử lý câu quá thời gian; thử lại sau",false);
    throw e;
   }
  }finally{clientLock.unlock();}
 }
}
