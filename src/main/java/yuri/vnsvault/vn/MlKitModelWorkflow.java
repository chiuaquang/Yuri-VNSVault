package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Model-level progress only: the Google SDK doesn't expose download bytes. */
final class MlKitModelWorkflow {
 static final long CHECK_MS=15000L,DOWNLOAD_MS=120000L,DELETE_MS=45000L;
 enum Phase { CHECKING,DOWNLOADING,VERIFYING,READY,DELETING,DELETED,FAILED,TIMEOUT,CANCELED }
 static final class Progress {
  final Phase phase;final String code,detail;final int verified,total;final long elapsedMs;
  Progress(Phase phase,String code,int verified,int total,long elapsedMs,String detail){this.phase=phase;this.code=code;this.verified=verified;this.total=total;this.elapsedMs=elapsedMs;this.detail=detail;}
 }
 interface Listener { void update(Progress p); }
 interface Backend {
  boolean installed(String code,long timeout)throws Exception;
  void download(String code,boolean wifiOnly,long timeout)throws Exception;
  void delete(String code,long timeout)throws Exception;
 }
 interface Clock {long millis();}
 private static final Clock CLOCK=()->TimeUnit.NANOSECONDS.toMillis(System.nanoTime());
 /** Readiness checks are deliberately read-only; only install() performs downloads.
  * UI can require consent based on the exact deduplicated missing language list. */
 interface Installed {boolean check(String code,long timeout)throws Exception;}
 static List<String> missing(Collection<String> requested,long timeout,Installed installed)throws Exception{
  List<String> result=new ArrayList<>();
  for(String code:new LinkedHashSet<>(requested)){interrupted();if(!installed.check(code,timeout))result.add(code);}
  return result;
 }
 static void install(Collection<String> requested,boolean wifiOnly,Backend backend,Listener listener)throws Exception{
  install(requested,wifiOnly,backend,listener,CLOCK);
 }
 static void install(Collection<String> requested,boolean wifiOnly,Backend backend,Listener listener,Clock clock)throws Exception{
  LinkedHashSet<String> unique=new LinkedHashSet<>(requested);if(unique.isEmpty())throw new IllegalArgumentException("Chưa chọn model");
  long started=clock.millis();int verified=0,total=unique.size();String code="";
  try{
   for(String model:unique){
    interrupted();code=model;emit(listener,Phase.CHECKING,code,verified,total,started,clock,"");
    if(!backend.installed(code,CHECK_MS)){
     interrupted();emit(listener,Phase.DOWNLOADING,code,verified,total,started,clock,"");
     backend.download(code,wifiOnly,DOWNLOAD_MS);
     interrupted();emit(listener,Phase.VERIFYING,code,verified,total,started,clock,"");
     // A completed Task alone doesn't prove the model is locally usable.
     if(!backend.installed(code,CHECK_MS))throw new IOException("SDK báo hoàn tất nhưng chưa xác nhận model cục bộ");
    }
    verified++;emit(listener,Phase.READY,code,verified,total,started,clock,"");
   }
  }catch(InterruptedException e){emit(listener,Phase.CANCELED,code,verified,total,started,clock,"Đã ngừng chờ; SDK có thể tiếp tục tải nền.");throw e;}
   catch(TimeoutException e){emit(listener,Phase.TIMEOUT,code,verified,total,started,clock,"Quá thời gian chờ; kiểm tra kết nối và thử lại.");throw e;}
   catch(Exception e){emit(listener,Phase.FAILED,code,verified,total,started,clock,ProviderFailure.reason(e));throw e;}
 }
 static void remove(String code,Backend backend,Listener listener)throws Exception{
  long start=CLOCK.millis();try{
   interrupted();emit(listener,Phase.CHECKING,code,0,1,start,CLOCK,"");
   if(backend.installed(code,CHECK_MS)){
    interrupted();emit(listener,Phase.DELETING,code,0,1,start,CLOCK,"");backend.delete(code,DELETE_MS);
    interrupted();emit(listener,Phase.VERIFYING,code,0,1,start,CLOCK,"");if(backend.installed(code,CHECK_MS))throw new IOException("SDK chưa xác nhận model đã xóa; model có thể đang được sử dụng.");
   }
   emit(listener,Phase.DELETED,code,1,1,start,CLOCK,"");
  }catch(InterruptedException e){emit(listener,Phase.CANCELED,code,0,1,start,CLOCK,"Đã ngừng chờ.");throw e;}
   catch(TimeoutException e){emit(listener,Phase.TIMEOUT,code,0,1,start,CLOCK,"Quá thời gian chờ SDK.");throw e;}
   catch(Exception e){emit(listener,Phase.FAILED,code,0,1,start,CLOCK,ProviderFailure.reason(e));throw e;}
 }
 static int remaining(Collection<String> requested,Collection<String> confirmed){LinkedHashSet<String> unique=new LinkedHashSet<>(requested);unique.removeAll(confirmed);return unique.size();}
 static long estimatedMegabytes(Collection<String> requested,Collection<String> confirmed){return 30L*remaining(requested,confirmed);}
 static void interrupted()throws InterruptedException{if(Thread.currentThread().isInterrupted())throw new InterruptedException("Đã ngừng chờ");}
 static void emit(Listener l,Phase phase,String code,int done,int total,long start,Clock c,String detail){if(l!=null)l.update(new Progress(phase,code,done,total,Math.max(0,c.millis()-start),detail));}
 private MlKitModelWorkflow(){}
}
