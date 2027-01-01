package yuri.vnsvault.vn;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import org.json.*;
import yuri.vnsvault.shared.LiveRowFailure;

/** Explicitly enabled per game, one bounded provider request at a time. */
final class LiveTranslationSession implements Closeable {
 // Injectable transport boundary enables deterministic dispatch tests without contacting paid vendors.
 interface Transport {String http(String url,String body,String auth)throws Exception;String mlkit(String text,String from,String to)throws Exception;String offline(String provider,String text,String from,String to)throws Exception;default String detect(String sample)throws Exception{return "und";}default String bing(String text,String from,String to)throws Exception{throw new IOException("Bing test transport not configured");}}
 private final Transport transport;
 private final BingWeb bing=new BingWeb();
 android.content.Context offlineContext;final File file;File backupFile,patchDirectory;Game patchGame,nativePatchGame;File nativePatchDownloads;final String source,target,provider,model,style,glossary;
 final ReentrantLock lock=new ReentrantLock();
 volatile boolean enabled=true;volatile String error="";volatile HttpURLConnection connection;volatile String effectiveSource="";
 private final LiveAutoLanguage automaticLanguage=new LiveAutoLanguage();
 private final LinkedHashMap<String,Long> deferredRows=new LinkedHashMap<>();
 private final Map<String,Long> unavailableUntil=new HashMap<>();
 private final Map<String,String> unavailableReason=new HashMap<>();
 synchronized boolean canTry(String raw){Long next=deferredRows.get(raw);return next==null||next<=System.currentTimeMillis();}
 private synchronized void defer(String raw,long millis){
  deferredRows.put(raw,millis==Long.MAX_VALUE?millis:System.currentTimeMillis()+millis);
  while(deferredRows.size()>1024)deferredRows.remove(deferredRows.keySet().iterator().next());
 }

 final LinkedHashMap<String,String> cache=new LinkedHashMap<>();
 final HashSet<String> translatedValues=new HashSet<>();
 // Bound isolated invalid-row retries without disabling unrelated live text.
 final LinkedHashMap<String,Integer> invalidRows=new LinkedHashMap<>();
 void rememberInvalid(String text){invalidRows.put(text,invalidRows.getOrDefault(text,0)+1);while(invalidRows.size()>512)invalidRows.remove(invalidRows.keySet().iterator().next());}

 long diskStamp=-1,diskSize=-1;int consecutiveFailures=0;String configuredEndpoint="",configuredModel="";KeyPool keyPool=new KeyPool(Collections.emptyList());
 LiveTranslationSession(File file,String source,String target,String provider,String model,String style,String glossary)throws Exception{
  this(file,source,target,provider,model,style,glossary,null);
 }
 LiveTranslationSession(File file,String source,String target,String provider,String model,String style,String glossary,Transport transport)throws Exception{
  this.file=file;this.source=source;this.target=target;this.provider=provider;this.model=model;this.style=style;this.glossary=glossary;this.transport=transport;
  refreshShared();
 }
 void observeSourceContext(Iterable<String> lines){if(provider.equals("mlkit")&&TranslationLanguage.AUTO.equals(source))automaticLanguage.observe(lines);}
 void offerCatalogSource(Iterable<String> lines){if(provider.equals("mlkit")&&TranslationLanguage.AUTO.equals(source))automaticLanguage.hints(lines);}
 private String detectSource(String sample)throws Exception{
  if(transport!=null)return transport.detect(sample);
  return (String)Class.forName("yuri.vnsvault.vn.MlKitBridge").getMethod("detect",String.class).invoke(null,sample);
 }
 private String detectExplicitSource(String sample)throws Exception{
  if(transport!=null)return transport.detect(sample);
  return (String)Class.forName("yuri.vnsvault.vn.MlKitBridge").getMethod("detectQuick",String.class).invoke(null,sample);
 }
 private void resolveAutoSource(String original)throws Exception{
  if(!provider.equals("mlkit")||!TranslationLanguage.AUTO.equals(source))return;
  String chosen=automaticLanguage.choose(original,this::detectSource);
  if(chosen.isEmpty())throw new ProviderFailure.RowDeferred(LiveAutoLanguage.WAITING,true);
  effectiveSource=chosen;
  Long until=unavailableUntil.get(chosen);
  if(until!=null&&until>System.currentTimeMillis())throw new ProviderFailure.RowDeferred(unavailableReason.get(chosen),false);
 }
 boolean acceptsExplicitSource(String original,String context)throws Exception{
  // A validated, explicitly selected localized folder is stronger evidence
  // than a per-line detector guessing the language of short labels/sounds.
  // Keep foreign-script text excluded; unqualified or live text still uses
  // the previous strict detector.
  if(!TranslationLanguage.AUTO.equals(source)&&source.equals(TranslationCore.localizedContextLanguage(context))){
   String reliable=LiveAutoLanguage.explicitScript(original);
   if(reliable.isEmpty())return true;
   return reliable.equals(source)||("zh".equals(reliable)&&(source.startsWith("zh-")||"ja".equals(source)))||("cyrillic".equals(reliable)&&("ru".equals(source)||"uk".equals(source)));
  }
  return acceptsExplicitSource(original);
 }
 boolean acceptsExplicitSource(String original)throws Exception{
  if(TranslationLanguage.AUTO.equals(source))return true;
  String certain;
  try{certain=automaticLanguage.certain(original,this::detectExplicitSource);}
  catch(Exception unavailable){if(Thread.currentThread().isInterrupted())throw unavailable;return true;} // honor the explicitly chosen source if detection is inconclusive
  return certain.isEmpty()||certain.equals(source)||("zh".equals(certain)&&source.startsWith("zh-"));
 }
 void refreshShared()throws Exception{
  if(file==null||!file.isFile())return;
  long stamp=file.lastModified(),size=file.length();if(stamp==diskStamp&&size==diskSize)return;
  Map<String,String> fresh=WorkshopCache.readDictionary(file);cache.clear();cache.putAll(fresh);translatedValues.clear();translatedValues.addAll(fresh.values());
  diskStamp=stamp;diskSize=size;
 }
 JSONObject result(JSONObject found,String reason,boolean working)throws JSONException{return new JSONObject().put("translations",found).put("error",reason).put("enabled",enabled).put("busy",working);}
 interface CurrentResult {void ready(Map<String,String> values);}
 JSONObject translate(JSONArray lines)throws Exception{return translate(lines,null);}
 JSONObject translate(JSONArray lines,CurrentResult current)throws Exception{return translate(lines,current,()->false);}
 JSONObject translate(JSONArray lines,CurrentResult current,java.util.function.BooleanSupplier foregroundChanged)throws Exception{
  JSONObject found=new JSONObject();if(!enabled)return result(found,error.isEmpty()?"Dịch trực tiếp đang tắt":error,false);if(!lock.tryLock())return result(found,"",true);
  ArrayList<String> claimed=new ArrayList<>();
  try{
   if(!enabled)return result(found,error,false);
   refreshShared();ArrayList<String> missing=new ArrayList<>();HashSet<String> seen=new HashSet<>();
   for(int i=0;i<Math.min(12,lines.length());i++){String t=lines.optString(i);if(t.length()>4096||!seen.add(t))continue;
    if(cache.containsKey(t)){found.put(t,cache.get(t));continue;}String staged=file==null?null:TranslationReservation.value(file,t);if(staged!=null){found.put(t,staged);continue;}if(!translatedValues.contains(t)&&TranslationCore.useful(t)&&invalidRows.getOrDefault(t,0)<3&&canTry(t)){if(acceptsExplicitSource(t))missing.add(t);else defer(t,Long.MAX_VALUE);}
   }
   if(missing.isEmpty())return result(found,"",false);
   if(file!=null){
    if(current==null){
     if(!TranslationReservation.claim(file,missing,this,0))return result(found,"",true);
     claimed.addAll(missing);
    }else{
     // Auto can already own one visible line; don't stall all other lines.
     for(Iterator<String> pending=missing.iterator();pending.hasNext();){String t=pending.next();if(TranslationReservation.claim(file,Collections.singleton(t),this,0))claimed.add(t);else pending.remove();}
     if(missing.isEmpty())return result(found,"",true);
    }
    refreshShared();
    Iterator<String> it=missing.iterator();while(it.hasNext()){String t=it.next();String value=cache.get(t);if(value==null)value=TranslationReservation.value(file,t);if(value!=null){found.put(t,value);it.remove();}}
    if(missing.isEmpty())return result(found,"",false);
   }
   observeSourceContext(missing);
   LinkedHashMap<String,String> accepted=new LinkedHashMap<>();HashSet<String> deferred=new HashSet<>();HashSet<String> attempted=new HashSet<>();String rowError="";
   if(provider.equals("index")||yuri.vnsvault.shared.LiveChoices.ai(provider)){
    attempted.addAll(missing);List<String> translations=provider.equals("index")?translateIndex(missing):translateAi(missing);
    if(!enabled)return result(found,"",false);
    for(int i=0;i<Math.min(missing.size(),translations.size());i++){String raw=missing.get(i),tr=translations.get(i);if(TranslationCore.valid(raw,tr))accepted.put(raw,tr);}
   }else{
    // Some providers perform a bounded single-sentence request. Keep earlier
    // valid results even when the next sentence must wait or fails.
    try{
     for(String raw:missing){if(!enabled||(!attempted.isEmpty()&&foregroundChanged.getAsBoolean()))break;attempted.add(raw);String tr;try{tr=translateGameText(raw);}
      catch(ProviderFailure.RowDeferred e){deferred.add(raw);rowError=e.getMessage();defer(raw,e.retry?1000:15000);continue;}
      catch(Exception malformed){if(!(ProviderFailure.unwrap(malformed) instanceof LiveRowFailure)&&!ProtectedTranslation.invalid(malformed))throw malformed;continue;}if(TranslationCore.valid(raw,tr)){accepted.put(raw,tr);if(current!=null&&enabled)current.ready(Collections.unmodifiableMap(new LinkedHashMap<>(accepted)));}}
    }catch(Exception e){if(enabled&&!accepted.isEmpty())commitAccepted(found,accepted);throw e;}
   }
   if(!enabled)return result(found,"",false);
   for(String raw:attempted)if(!accepted.containsKey(raw)&&!deferred.contains(raw))rememberInvalid(raw);
   if(!accepted.isEmpty()){if(current!=null&&(provider.equals("index")||yuri.vnsvault.shared.LiveChoices.ai(provider)))current.ready(Collections.unmodifiableMap(accepted));commitAccepted(found,accepted);}
   else if(!deferred.isEmpty()){error=rowError;return result(found,error,true);}
   else if(attempted.isEmpty())return result(found,"",true);
   else{
    error="Một số câu chưa dịch hoặc sai mã game; câu khác vẫn được dịch";
    // Invalid content is row-scoped, even for plain text. Explicit service
    // rejection and transport failures still reach the outer network guard.
   }
   if(!deferred.isEmpty()&&error.isEmpty())error=rowError;
   return result(found,error,false);
  }catch(Exception e){if(!enabled)return result(found,"",false);Throwable cause=ProviderFailure.unwrap(e);error=ProviderFailure.reason(cause);
   if(cause instanceof ProviderFailure&&((ProviderFailure)cause).busy)return result(found,error,true);
   if((cause instanceof ProviderFailure&&((ProviderFailure)cause).stop)||++consecutiveFailures>=3)enabled=false;
   return result(found,error,false);
  }finally{if(file!=null)TranslationReservation.release(file,claimed,this);lock.unlock();}
 }
 private void commitAccepted(JSONObject found,Map<String,String> accepted)throws Exception{
  save(accepted);
  for(Map.Entry<String,String> entry:accepted.entrySet()){
   String key=entry.getKey(),value=entry.getValue();
   // A concurrent reviewed/auto result can have won the durable dictionary merge.
   if(file==null){cache.put(key,value);translatedValues.add(value);}
   if(cache.containsKey(key))found.put(key,cache.get(key));
  }
  consecutiveFailures=0;for(String key:accepted.keySet())invalidRows.remove(key);error="";
 }
 /** Manual edits serialize with provider writes and overwrite one original key, even if live translation stopped. */
 LinkedHashMap<String,String> edit(String original,String translated)throws Exception{
  lock.lock();try{
   LinkedHashMap<String,String> dict=ManualDictionary.update(file,original,translated);
   cache.clear();cache.putAll(dict);translatedValues.clear();translatedValues.addAll(dict.values());
   if(backupFile!=null)try{yuri.vnsvault.shared.TranslationStorage.write(backupFile,new JSONObject(dict).toString());}catch(Exception ignored){}
   if(patchGame!=null&&patchDirectory!=null)MvPatchWriter.request(patchGame,patchDirectory,dict,source);requestNativePatch();
   return dict;
  }finally{lock.unlock();}
 }
 void configurePaid(ModelSettings.Profile profile)throws Exception{
  configuredEndpoint=profile.endpoint;configuredModel=profile.model;keyPool=ModelSettings.pool(provider,profile);
  if(!ModelSettings.validEndpoint(configuredEndpoint))throw new ProviderFailure("Cấu hình endpoint trong Cài đặt → Models",true);
  if((provider.equals("cloud")||provider.equals("deepl")||provider.equals("yuri-free")&&profile.endpoint.startsWith("https://api.meoai.top/"))&&profile.keys.isEmpty())throw new ProviderFailure("Nhập API key trong Cài đặt → Models",true);
  if(yuri.vnsvault.shared.LiveChoices.ai(provider)&&configuredModel.trim().isEmpty())throw new ProviderFailure("Nhập tên model trong Cài đặt → Models",true);
 }
 List<String> translateIndex(List<String> lines)throws Exception{
  return UntranslatedText.filter(lines,IndexTranslate.translate(lines,this::requestIndex,source,target),source,target);
 }
 List<String> requestIndex(List<String> inputs)throws Exception{
  String raw=http(IndexTranslate.ENDPOINT,IndexTranslate.request(inputs,source,target,model,style,glossary).toString());
  return IndexTranslate.parse(raw,inputs.size());
 }
 static String languageContext(String raw){
  String c=raw==null?"":raw.toLowerCase(Locale.ROOT);
  if(c.contains("choice")||c.contains("event 102")||c.contains("event 402"))return "Player choice";
  if(c.contains("event 401")||c.contains("event 405")||c.contains("event 101"))return "Dialogue";
  if(c.endsWith("description")||c.endsWith("profile"))return "Description";
  if(c.endsWith("name")||c.endsWith("nickname"))return "Displayed name";
  return "Game text";
 }
 List<String> translateAi(List<String> lines)throws Exception{return translateAi(lines,Collections.emptyMap());}
 List<String> translateAi(List<String> lines,Map<String,String> contexts)throws Exception{
  return UntranslatedText.filter(lines,ProtectedTranslation.batch(lines,inputs->requestAi(inputs,inputs.size()==lines.size()?lines:inputs,contexts),source,target),source,target);
 }
 List<String> requestAi(List<String> inputs,List<String> originals,Map<String,String> contexts)throws Exception{
  JSONArray input=new JSONArray();for(int i=0;i<inputs.size();i++)input.put(new JSONObject().put("id",i).put("text",inputs.get(i)).put("context",languageContext(contexts.get(originals.get(i)))));
  JSONArray messages=new JSONArray().put(new JSONObject().put("role","system").put("content",TranslationPrompt.system(source,target,style,glossary))).put(new JSONObject().put("role","user").put("content",input.toString()));
  String url=configuredEndpoint.replaceAll("/+$","");if(!url.endsWith("/chat/completions"))url+="/chat/completions";final String targetUrl=url;String payload=new JSONObject().put("model",configuredModel).put("messages",messages).put("temperature",0.1).toString();
  if(publicFreeRelay())keyPool.requireFreeReady();
  String raw=keyPool.run(key->http(targetUrl,payload,key.isEmpty()?"":"Bearer "+key));return TranslationPrompt.parseAi(raw,inputs.size());
 }
 void configureOffline(android.content.Context c)throws Exception{if(yuri.vnsvault.shared.LiveChoices.localModel(provider)){offlineContext=c.getApplicationContext();OfflineModels.Spec spec=OfflineModels.get(provider);OfflineModels.checkPair(spec,source,target);if(android.os.Build.VERSION.SDK_INT<28)throw new ProviderFailure("Model GGUF cần Android 9 trở lên.",true);if(!OfflineModels.present(spec))throw new ProviderFailure("Tải model trong Cài đặt → Models trước khi dịch.",true);}}
 /** Typed row outcome for the signed native broker. No game-code
  * validation failure is counted as a transport failure in the companion. */
 static String nativeRow(String original,java.util.concurrent.Callable<String> request)throws Exception{
  if(!TranslationCore.useful(original))throw LiveRowFailure.skip();
  try{
   String translated=request.call();
   if(!TranslationCore.valid(original,translated))throw LiveRowFailure.invalid();
   return translated;
  }catch(ProviderFailure.RowDeferred deferred){
   throw new LiveRowFailure(LiveRowFailure.DEFERRED,deferred.getMessage());
  }catch(Exception e){
   if(e instanceof LiveRowFailure)throw e;
   if(ProtectedTranslation.invalid(e))throw LiveRowFailure.invalid();
   throw e;
  }
 }
 String translateGameText(String text)throws Exception{
  if(!enabled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã dừng");
  String local=ProtectedTranslation.stockTranslation(text,source,target);if(!local.isEmpty())return local;
  if(yuri.vnsvault.shared.LiveChoices.ai(provider))return translateAi(Collections.singletonList(text)).get(0);
  if("index".equals(provider))return translateIndex(Collections.singletonList(text)).get(0);
  if(provider.equals("mlkit")&&TranslationLanguage.AUTO.equals(source)){
   resolveAutoSource(text);
   if(TranslationLanguage.mlKitCode(effectiveSource).equals(TranslationLanguage.mlKitCode(target)))return text;
  }
  if(yuri.vnsvault.shared.LiveChoices.localModel(provider)&&transport==null)return OfflineTranslator.gameText(offlineContext,provider,source,target,text,()->!enabled,file!=null);
  try{String result=ProtectedTranslation.translate(text,this::translateOne);return UntranslatedText.suspect(source,target,text,result)?"":result;}
  catch(ProtectedTranslation.InvalidResponse bad){return "";}
 }
 String translateOne(String text)throws Exception{
  if(yuri.vnsvault.shared.LiveChoices.localModel(provider)){if(transport!=null)return transport.offline(provider,text,source,target);if(offlineContext==null)throw new ProviderFailure("Thiếu cấu hình model offline",true);return OfflineTranslator.request(offlineContext,provider,source,target,text,()->!enabled);}
  if(provider.equals("mlkit")){
   if(effectiveSource.isEmpty()){if(TranslationLanguage.AUTO.equals(source))resolveAutoSource(text);else effectiveSource=source;}
   if(!TranslationLanguage.mlKitCompatible(effectiveSource,target))throw new ProviderFailure("ML Kit: cặp ngôn ngữ không hỗ trợ",true);
   String from=TranslationLanguage.mlKitCode(effectiveSource),to=TranslationLanguage.mlKitCode(target);
   try{
    if(transport!=null)return transport.mlkit(text,from,to);
    return (String)Class.forName("yuri.vnsvault.vn.MlKitBridge").getMethod("translateReady",String.class,String.class,String.class,boolean.class).invoke(null,text,from,to,true);
   }
   catch(Exception e){Throwable cause=ProviderFailure.unwrap(e);
    if(TranslationLanguage.AUTO.equals(source)&&cause instanceof ProviderFailure&&ProviderFailure.reason(cause).startsWith("ML Kit chưa tải:")){
     String reason=ProviderFailure.reason(cause);unavailableUntil.put(effectiveSource,System.currentTimeMillis()+15000);unavailableReason.put(effectiveSource,reason);
     throw new ProviderFailure.RowDeferred(reason,false);
    }
    if(cause instanceof Exception)throw (Exception)cause;throw e;}
  }
  if(provider.equals("cloud")){JSONObject req=new JSONObject().put("q",new JSONArray().put(text)).put("target",target).put("format","text");if(!TranslationLanguage.AUTO.equals(source))req.put("source",source);String raw=keyPool.run(key->http(configuredEndpoint+(configuredEndpoint.contains("?")?"&":"?")+"key="+URLEncoder.encode(key,"UTF-8"),req.toString(),null));return new JSONObject(raw).getJSONObject("data").getJSONArray("translations").getJSONObject(0).getString("translatedText");}
  if(provider.equals("deepl")){JSONObject req=new JSONObject().put("text",new JSONArray().put(text)).put("target_lang",TranslationLanguage.deeplCode(target,false));if(!TranslationLanguage.AUTO.equals(source))req.put("source_lang",TranslationLanguage.deeplCode(source,true));String raw=keyPool.run(key->http(configuredEndpoint,req.toString(),"DeepL-Auth-Key "+key));return new JSONObject(raw).getJSONArray("translations").getJSONObject(0).getString("text");}
  if(provider.equals("deeplx")){String request=new JSONObject().put("text",text).put("source_lang",TranslationLanguage.deeplCode(source,true)).put("target_lang",TranslationLanguage.deeplCode(target,false)).toString();String raw=keyPool.run(key->http(configuredEndpoint,request,key.isEmpty()?null:"Bearer "+key));return new JSONObject(raw).getString("data");}
  if(provider.equals("bing"))return transport!=null?transport.bing(text,source,target):bing.translate(text,source,target,()->!enabled);
  if(provider.equals("google"))return GoogleFree.translate(text,source,target,url->http(url,null),()->!enabled,file!=null);
  throw new ProviderFailure("Dịch vụ dịch không hỗ trợ: "+provider,true);
 }
 String http(String url,String body)throws Exception{return http(url,body,null);}
 boolean publicFreeRelay(){return "yuri-free".equals(provider)&&ModelSettings.sameOrigin(configuredEndpoint,ModelSettings.defaultEndpoint("yuri-free"));}
 String http(String url,String body,String auth)throws Exception{
  if(!enabled)throw new InterruptedIOException("Đã dừng");
  URL endpoint=new URL(url);if(!"https".equals(endpoint.getProtocol())&&!("http".equals(endpoint.getProtocol())&&(endpoint.getHost().equals("127.0.0.1")||endpoint.getHost().equals("localhost"))))throw new ProviderFailure("Chỉ HTTPS hoặc localhost",true);
  if(transport!=null){if(!enabled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã dừng");String response=transport.http(url,body,auth);if(!enabled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã dừng");return response;}
  HttpURLConnection h=(HttpURLConnection)endpoint.openConnection();connection=h;
  try{if(!enabled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã dừng");h.setInstanceFollowRedirects(false);h.setConnectTimeout(8000);h.setReadTimeout(yuri.vnsvault.shared.LiveChoices.ai(provider)?60000:25000);h.setRequestProperty("Accept","application/json");if(auth!=null&&!auth.isEmpty())h.setRequestProperty("Authorization",auth);
   if(body!=null){h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("User-Agent","Index-Translate-Client/1.0");h.setRequestProperty("Content-Type","application/json; charset=utf-8");try(OutputStream out=h.getOutputStream()){out.write(body.getBytes(StandardCharsets.UTF_8));}}
   int status=h.getResponseCode();if(status<200||status>=300){String error="";try(InputStream in=h.getErrorStream()){if(in!=null){ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] block=new byte[4096];int n;while((n=in.read(block))!=-1&&b.size()<16384)b.write(block,0,n);error=b.toString("UTF-8");}}catch(Exception ignored){}if(status==401&&"yuri-free".equals(provider))throw ProviderFailure.yuriFreeAuth(publicFreeRelay());if(status==429&&publicFreeRelay()){long delay=60000;try{delay=Math.max(delay,Math.min(86400,Long.parseLong(h.getHeaderField("Retry-After")))*1000);}catch(Exception ignored){}keyPool.freeBackoff(delay);throw ProviderFailure.busy("Yuri DeepSeek Free giới hạn lượt dịch (HTTP 429). Sẽ thử lại sau.");}throw provider.equals("google")?GoogleFree.httpError(status,h.getHeaderField("Location"),error):ProviderFailure.http(status,h.getHeaderField("Location"),error);}
   try(InputStream in=h.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] block=new byte[8192];int n,total=0;while((n=in.read(block))!=-1){if(!enabled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã dừng");total+=n;if(total>2*1024*1024)throw new IOException("Dữ liệu dịch vụ quá lớn");b.write(block,0,n);}return b.toString("UTF-8");}
  }finally{connection=null;h.disconnect();}
 }
 private static final java.util.concurrent.ScheduledExecutorService MIRROR=java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"yuri-live-mirror");t.setDaemon(true);return t;});
 private final java.util.concurrent.atomic.AtomicBoolean mirrorQueued=new java.util.concurrent.atomic.AtomicBoolean();
 private void scheduleMirror(){
  File dest=backupFile;if(dest==null||!mirrorQueued.compareAndSet(false,true))return;
  MIRROR.schedule(()->{mirrorQueued.set(false);try{synchronized(ManualDictionary.class){
   // The private dictionary is durable before any response. Coalesce the
   // optional game-local copy, reading the latest authoritative contents.
   Map<String,String> latest=ManualDictionary.read(file);yuri.vnsvault.shared.TranslationStorage.write(dest,new JSONObject(latest).toString());
  }}catch(Exception ignored){}},1500,java.util.concurrent.TimeUnit.MILLISECONDS);
 }
 void configureNativePatch(Game game,File downloads){
  nativePatchGame=game;nativePatchDownloads=downloads;requestNativePatch();
 }
 private void requestNativePatch(){if(nativePatchGame!=null&&file!=null)AssistConfig.requestNativePatch(nativePatchGame,file,source,target,nativePatchDownloads);}
 void save(Map<String,String> incoming)throws Exception{
  if(!enabled||file==null)return;
  synchronized(ManualDictionary.class){
   LinkedHashMap<String,String> merged=ManualDictionary.mergeMissing(file,incoming);
   // The atomic merge already read and validated the durable dictionary. Reuse
   // its result rather than parsing the whole JSON a second time for every line.
   cache.clear();cache.putAll(merged);translatedValues.clear();translatedValues.addAll(merged.values());diskStamp=file.lastModified();diskSize=file.length();
   if(patchGame!=null&&patchDirectory!=null)MvPatchWriter.request(patchGame,patchDirectory,cache,source);requestNativePatch();
  }
  scheduleMirror();
 }
 public void close(){enabled=false;if(provider.equals("bing"))new Thread(bing::close,"stop-bing").start();HttpURLConnection h=connection;if(h!=null)new Thread(()->{try{h.disconnect();}catch(Exception ignored){}},"stop-live").start();}
}
