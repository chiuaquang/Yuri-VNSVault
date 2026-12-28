package yuri.vnsvault.vn;

import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import android.content.SharedPreferences;
import yuri.vnsvault.shared.LiveChoices;

/** Native callbacks only perform bounded cached lookup and a one-slot observation.
 * One dedicated worker uses the existing translation provider/reservation/cache.
 * Never call a provider, parse JSON, read a file, or await a lock on the GL thread. */
final class OnsLiveTranslation implements Closeable {
 static boolean requested(SharedPreferences p,String id){return p.getBoolean(id+"-ons-live",false);}
 static boolean consent(SharedPreferences p,String id,String choice){return !LiveChoices.online(choice)||choice.equals(p.getString(id+"-ons-approved",""));}
 interface Backend extends Closeable {
  Map<String,String> translate(List<String> rows,java.util.function.BooleanSupplier changed)throws Exception;
  boolean enabled();
  String status();
  int ahead();
  default boolean busy(){return false;}
 }
 private final OnsScript.Catalog catalog;
 private final ConcurrentHashMap<String,String> renderCache=new ConcurrentHashMap<>();
 // Only the worker modifies known, except initialization before worker starts.
 private final HashMap<String,String> known=new HashMap<>();
 private final LinkedHashMap<String,Long> lastAttempt=new LinkedHashMap<>();
 private final Backend backend;
 private final AtomicReference<OnsScript.Token> current=new AtomicReference<>();
 private final Semaphore signal=new Semaphore(0);
 private final AtomicBoolean signalled=new AtomicBoolean(),closed=new AtomicBoolean();
 private volatile boolean paused;
 private final Thread worker;
 private volatile String error="";
 private volatile int count;
 OnsLiveTranslation(OnsScript.Catalog catalog,Map<String,String> saved,Backend backend){
  this.catalog=catalog;this.backend=backend;
  // Already translated text is available before the renderer can start.
  publish(saved);
  worker=new Thread(this::work,"yuri-ons-live");worker.setDaemon(true);worker.start();
 }
 private void wake(){
  if(!closed.get()&&signalled.compareAndSet(false,true))signal.release();
 }
 /** First few approved rows are prefetched before native game startup; no wait. */
 void prefetch(){if(!catalog.ordered.isEmpty())observe(catalog.ordered.get(0));}
 void observe(OnsScript.Token token){
  if(token==null||closed.get())return;
  if(current.getAndSet(token)!=token)wake();
 }
 /** JNI boundary: only map lookup and latest-token publication, no blocking. */
 String lookup(int kind,String raw){
  if(raw==null||raw.length()>OnsScript.MAX_TOKEN+8||(kind!='D'&&kind!='C'))return null;
  String key=(char)kind+raw;
  OnsScript.Token token=catalog.byKey.get(key);
  if(token==null)return null;
  String ready=renderCache.get(key); // provider-independent first-frame hit
  if(!paused)observe(token); // only a nonblocking prefetch signal
  return ready;
 }
 private void publish(Map<String,String> values){
  for(Map.Entry<String,String> row:values.entrySet()){
   List<OnsScript.Token> tokens=catalog.byBody.get(row.getKey());if(tokens==null)continue;
   String value=row.getValue();
   if(value==null||!TranslationCore.valid(row.getKey(),value))continue;
   known.put(row.getKey(),value);
   for(OnsScript.Token token:tokens){
    String render=token.render(value);
    if(render!=null)renderCache.put(token.key,render);
   }
  }
  count=renderCache.size();
 }
 private List<String> candidates(OnsScript.Token token){
  ArrayList<String> rows=new ArrayList<>();
  HashSet<String> added=new HashSet<>();
  long now=System.currentTimeMillis();
  int cap=Math.max(1,Math.min(6,backend.ahead()));
  for(int i=token.index;i<Math.min(token.index+12,catalog.ordered.size())&&rows.size()<cap;i++){
   String body=catalog.ordered.get(i).body;
   if(known.containsKey(body)||!added.add(body))continue;
   Long last=lastAttempt.get(body);if(last!=null&&now-last<15000)continue;
   rows.add(body);
  }
  for(String row:rows)lastAttempt.put(row,now);
  while(lastAttempt.size()>2048)lastAttempt.remove(lastAttempt.keySet().iterator().next());
  return rows;
 }
 private void work(){
  while(!closed.get()){
   try{
    signal.tryAcquire(1,TimeUnit.SECONDS);signalled.set(false);
    if(closed.get()||paused||!backend.enabled())continue;
    OnsScript.Token token=current.get();if(token==null)continue;
    List<String> rows=candidates(token);if(rows.isEmpty())continue;
    // On a visible cache miss, publish that one result before asking for
    // speculative neighboring rows. Serial providers cannot delay the
    // current line behind a batch of text the player has not seen yet.
    if(!rows.isEmpty()&&rows.get(0).equals(token.body)&&!known.containsKey(token.body)&&rows.size()>1){
     Map<String,String> first=backend.translate(Collections.singletonList(rows.get(0)),()->closed.get()||paused||current.get()!=token);
     if(!closed.get())publish(first);
     error=backend.status();
     rows=new ArrayList<>(rows.subList(1,rows.size()));
     if(closed.get()||paused||current.get()!=token||backend.busy()||!backend.enabled()){for(String row:rows)lastAttempt.remove(row);continue;}
    }
    Map<String,String> found=backend.translate(rows,()->closed.get()||paused||current.get()!=token);
    if(!closed.get()){publish(found);error=backend.status();if(current.get()!=token||backend.busy())for(String row:rows)if(!known.containsKey(row))lastAttempt.remove(row);}
   }catch(InterruptedException stop){Thread.currentThread().interrupt();return;}
   catch(Exception e){if(!closed.get())error=ProviderFailure.reason(ProviderFailure.unwrap(e));}
  }
 }
 int count(){return count;}
 String status(){if(!error.isEmpty())return error;return backend.enabled()?"Đang dịch đón trước các câu an toàn":"Dịch trực tiếp đã tạm dừng";}
 void pause(boolean value){paused=value;if(!value)wake();}
 @Override public void close(){
  if(closed.compareAndSet(false,true)){
   worker.interrupt();signal.release();
   // Provider cancellation is advisory; never join it from an Android UI/GL callback.
   new Thread(()->{try{backend.close();}catch(IOException ignored){}},"yuri-ons-live-stop").start();
  }
 }
}
