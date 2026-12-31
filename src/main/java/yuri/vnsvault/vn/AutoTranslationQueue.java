package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;

/** Bounded full-catalog worker. Retry only still-missing entries; never mark failures translated. */
final class AutoTranslationQueue {
 interface Request { List<String> translate(List<String> source)throws Exception; }
 interface Store {
  boolean has(String source)throws Exception;
  void accept(Map<String,String> result)throws Exception;
 }
 interface Control {
  void await()throws InterruptedException;
  void backoff(long milliseconds,String reason)throws InterruptedException;
  void report(int retries,int failed,String reason);
  default Collection<String> priorities()throws Exception{return Collections.emptyList();}
 }
 static final int MAX_ATTEMPTS=4;
 static final long[] DELAYS={0,3000,12000,45000};
 static final class Result {
  final int remaining,retries;final String error;final boolean stopped;
  Result(int n,int retries,String error,boolean stop){remaining=n;this.retries=retries;this.error=error;stopped=stop;}
 }
 static Throwable unwrap(Throwable e){while(e instanceof java.lang.reflect.InvocationTargetException&&e.getCause()!=null)e=e.getCause();return e;}
 static boolean rate(Throwable e){e=unwrap(e);return e instanceof ProviderFailure&&!((ProviderFailure)e).quota&&String.valueOf(e.getMessage()).contains("HTTP 429");}
 static boolean hard(Throwable e){e=unwrap(e);return e instanceof ProviderFailure&&((ProviderFailure)e).stop&&!rate(e);}
 static boolean transientFailure(Throwable e){
  e=unwrap(e);
  return rate(e)||e instanceof ProviderFailure&&!((ProviderFailure)e).stop||e instanceof java.net.SocketTimeoutException||e instanceof java.net.UnknownHostException||e instanceof java.net.ConnectException||e instanceof javax.net.ssl.SSLException;
 }
 static int remaining(Collection<String> all,Store store)throws Exception{int n=0;for(String s:all)if(!store.has(s))n++;return n;}
 static Result run(Collection<String> catalog,int batchSize,Request request,Store store,Control control)throws Exception{return run(catalog,batchSize,request,store,control,0);}
 /** Manual workers may already have made one attempt per row before invoking this serial retry phase. */
 static Result run(Collection<String> catalog,int batchSize,Request request,Store store,Control control,int previousAttempts)throws Exception{
  LinkedHashSet<String> all=new LinkedHashSet<>(catalog);ArrayDeque<String> queue=new ArrayDeque<>();Map<String,Integer> attempts=new HashMap<>();Set<String> prioritized=new HashSet<>();
  for(String s:all)if(!store.has(s)){queue.add(s);if(previousAttempts>0)attempts.put(s,Math.min(previousAttempts,MAX_ATTEMPTS-1));}
  int retries=0,failed=0,networkStreak=0,noProgress=0;String lastError="";
  while(true){
   control.await();
   // Visible game text can jump ahead of the static backlog, but only once
   // per key; retries and provider backoff remain in this single worker.
   ArrayList<String> priority=new ArrayList<>();
   for(String s:control.priorities())if(s!=null&&prioritized.add(s)&&attempts.getOrDefault(s,0)<MAX_ATTEMPTS){all.add(s);if(!store.has(s)){queue.remove(s);priority.add(s);}}
   for(int i=priority.size()-1;i>=0;i--)queue.addFirst(priority.get(i));
   if(queue.isEmpty())break;
   ArrayList<String> batch=new ArrayList<>();int cap=Math.max(1,Math.min(100,batchSize));boolean retry=false;
   while(!queue.isEmpty()&&batch.size()<cap){
    String s=queue.remove();if(store.has(s))continue;int attempt=attempts.getOrDefault(s,0);
    if(attempt>=MAX_ATTEMPTS){failed++;continue;}
    // Retry rejected strings one at a time, not the original possibly-malformed batch.
    if(attempt>0){if(!batch.isEmpty()){queue.addFirst(s);break;}retry=true;}
    batch.add(s);if(retry)break;
   }
   if(batch.isEmpty())continue;
   for(String s:batch){int n=attempts.getOrDefault(s,0);if(n>0)retries++;attempts.put(s,n+1);}
   LinkedHashMap<String,String> valid=new LinkedHashMap<>();Throwable fault=null;
   try{
    List<String> out=request.translate(batch);
    if(out==null||out.size()!=batch.size())throw new IOException("API trả sai số câu");
    for(int i=0;i<batch.size();i++)if(TranslationCore.valid(batch.get(i),out.get(i)))valid.put(batch.get(i),out.get(i));
    networkStreak=0;
   }catch(InterruptedException e){throw e;}catch(Exception e){fault=unwrap(e);lastError=ProviderFailure.reason(fault);}
   control.await();
   if(!valid.isEmpty()){store.accept(valid);noProgress=0;}
   else if(!retry&&!(fault instanceof ProviderFailure.RowDeferred)&&!(fault instanceof yuri.vnsvault.shared.LiveRowFailure)){
    boolean unresolved=false;for(String s:batch)if(!store.has(s)&&!ProtectedTranslation.protectedText(s)){unresolved=true;break;}
    if(unresolved)noProgress++;
   }
   if(fault!=null&&hard(fault))return new Result(remaining(all,store),retries,lastError,true);
   if(fault!=null&&transientFailure(fault)){
    networkStreak++;
    if(networkStreak>=MAX_ATTEMPTS){control.report(retries,failed,lastError);return new Result(remaining(all,store),retries,lastError,true);}
    // Keep the same unresolved batch at the front and apply a global backoff.
    for(int i=batch.size()-1;i>=0;i--)if(!store.has(batch.get(i)))queue.addFirst(batch.get(i));
    control.report(retries,failed,lastError);
    control.backoff(rate(fault)?Math.max(fault instanceof ProviderFailure&&((ProviderFailure)fault).busy?60000:15000,DELAYS[networkStreak]):DELAYS[networkStreak],lastError);
    continue;
   }
   if(fault!=null||valid.size()<batch.size()){
    if(fault instanceof ProviderFailure.RowDeferred&&!((ProviderFailure.RowDeferred)fault).retry||fault instanceof yuri.vnsvault.shared.LiveRowFailure&&yuri.vnsvault.shared.LiveRowFailure.SKIP.equals(((yuri.vnsvault.shared.LiveRowFailure)fault).kind))
     for(String s:batch)attempts.put(s,MAX_ATTEMPTS);
    if(fault==null){boolean unresolved=false;for(String s:batch)if(!store.has(s)){unresolved=true;break;}if(unresolved)lastError="Model trả câu chưa dịch hoặc sai mã game/xuống dòng";}
    for(String s:batch)if(!store.has(s)){
     if(attempts.get(s)>=MAX_ATTEMPTS)failed++;
     else queue.addLast(s);
    }
    // Malformed output is retried individually after first full traversal, but do not flood an obviously broken service.
    // Invalid protected markers are sentence failures, not network errors.
    // Only fresh batches with ordinary text contribute to the systematic
    // malformed-response guard. Failed retries cannot block later retries.
    networkStreak=0;
    if(noProgress>=8)return new Result(remaining(all,store),retries,lastError,true);
   }
   control.report(retries,failed,lastError);
  }
  int left=remaining(all,store);return new Result(left,retries,left==0?"":lastError,false);
 }
 private AutoTranslationQueue(){}
}
