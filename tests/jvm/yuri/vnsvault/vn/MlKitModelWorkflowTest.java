package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;
import java.util.concurrent.TimeoutException;

public final class MlKitModelWorkflowTest {
 static int count;
 static void ok(boolean condition,String name){if(!condition)throw new AssertionError(name);count++;System.out.println("PASS "+name);}
 static final class Fake implements MlKitModelWorkflow.Backend {
  final Set<String> ready=new HashSet<>();
  final List<String> calls=new ArrayList<>();
  boolean timeout,fail,unconfirmed,interrupt;long seenTimeout;Boolean wifi;
  public boolean installed(String code,long timeout){calls.add("check:"+code);seenTimeout=timeout;return ready.contains(code);}
  public void download(String code,boolean wifiOnly,long timeout)throws Exception{
   calls.add("download:"+code);wifi=wifiOnly;seenTimeout=timeout;
   if(interrupt)throw new InterruptedException();
   if(this.timeout)throw new TimeoutException();
   if(fail)throw new IOException("ML Kit mã 13: tải thất bại");
   if(!unconfirmed)ready.add(code);
  }
  public void delete(String code,long timeout){calls.add("delete:"+code);seenTimeout=timeout;ready.remove(code);}
 }
 static MlKitModelWorkflow.Progress last(List<MlKitModelWorkflow.Progress> p){return p.get(p.size()-1);}
 public static void main(String[] args)throws Exception{
  Fake f=new Fake();f.ready.add("en");List<MlKitModelWorkflow.Progress> states=new ArrayList<>();
  MlKitModelWorkflow.install(Arrays.asList("en","vi","en"),false,f,states::add);
  ok(f.calls.equals(Arrays.asList("check:en","check:vi","download:vi","check:vi")),"Existing English model verified; duplicate code and download skipped");
  ok(last(states).phase==MlKitModelWorkflow.Phase.READY&&last(states).verified==2&&last(states).total==2,"Pair completes only after both models verified");
  ok(Boolean.FALSE.equals(f.wifi)&&states.stream().anyMatch(p->p.phase==MlKitModelWorkflow.Phase.DOWNLOADING&&p.verified==1),"User-selected mobile permitted; model-level count remains 1/2 while downloading");
  f=new Fake();f.unconfirmed=true;states.clear();
  boolean rejected=false;try{MlKitModelWorkflow.install(Collections.singletonList("vi"),true,f,states::add);}catch(IOException expected){rejected=true;}
  ok(rejected&&last(states).phase==MlKitModelWorkflow.Phase.FAILED&&last(states).verified==0,"Task success without SDK verification is never counted");
  f=new Fake();f.ready.add("en");f.timeout=true;states.clear();
  boolean timed=false;try{MlKitModelWorkflow.install(Arrays.asList("en","vi"),true,f,states::add);}catch(TimeoutException expected){timed=true;}
  ok(timed&&last(states).phase==MlKitModelWorkflow.Phase.TIMEOUT&&last(states).verified==1&&f.seenTimeout==120000,"Timeout stops waiting and preserves one verified model");
  f.timeout=false;states.clear();f.calls.clear();
  MlKitModelWorkflow.install(Arrays.asList("en","vi"),true,f,states::add);
  ok(last(states).verified==2&&Boolean.TRUE.equals(f.wifi)&&!f.calls.contains("download:en"),"Retry retains chosen Wi-Fi policy and skips ready model");
  f=new Fake();f.fail=true;states.clear();
  rejected=false;try{MlKitModelWorkflow.install(Collections.singletonList("vi"),false,f,states::add);}catch(IOException expected){rejected=true;}
  ok(rejected&&last(states).phase==MlKitModelWorkflow.Phase.FAILED&&last(states).detail.contains("mã 13"),"SDK error code stays visible in failure detail");
  f=new Fake();f.interrupt=true;states.clear();
  boolean interrupted=false;try{MlKitModelWorkflow.install(Collections.singletonList("vi"),false,f,states::add);}catch(InterruptedException expected){interrupted=true;}
  ok(interrupted&&last(states).phase==MlKitModelWorkflow.Phase.CANCELED&&last(states).detail.contains("tiếp tục"),"Canceled wait honestly reports SDK may continue");
  f=new Fake();states.clear();Thread.currentThread().interrupt();
  interrupted=false;try{MlKitModelWorkflow.install(Collections.singletonList("vi"),false,f,states::add);}catch(InterruptedException expected){interrupted=true;}finally{Thread.interrupted();}
  ok(interrupted&&f.calls.isEmpty(),"Canceled before work issues no SDK request");
  f=new Fake();f.ready.add("vi");states.clear();MlKitModelWorkflow.remove("vi",f,states::add);
  ok(f.calls.equals(Arrays.asList("check:vi","delete:vi","check:vi"))&&last(states).phase==MlKitModelWorkflow.Phase.DELETED&&!f.ready.contains("vi"),"Deletion requires verified absence");
  ok(MlKitModelWorkflow.remaining(Arrays.asList("en","vi","ja","vi"),Collections.singleton("en"))==2&&MlKitModelWorkflow.estimatedMegabytes(Arrays.asList("en","vi","ja","vi"),Collections.singleton("en"))==60,"Bulk estimate counts distinct missing models only");
  f=new Fake();f.ready.add("en");states.clear();MlKitModelWorkflow.install(Arrays.asList("en","vi","ja","zh"),false,f,states::add);
  ok(last(states).verified==4&&f.calls.equals(Arrays.asList("check:en","check:vi","download:vi","check:vi","check:ja","download:ja","check:ja","check:zh","download:zh","check:zh")),"Bulk runs sequentially, preserves prior cache and verifies every model");
  f=new Fake();f.ready.add("en");f.interrupt=true;states.clear();try{MlKitModelWorkflow.install(Arrays.asList("en","vi","ja"),false,f,states::add);}catch(InterruptedException expected){}
  ok(f.ready.contains("en")&&!f.calls.contains("download:ja")&&last(states).verified==1,"Canceled bulk retains verified models and never starts remaining language");
  f=new Fake();f.ready.add("en");
  List<String> missing=MlKitModelWorkflow.missing(Arrays.asList("en","vi","ja","vi"),3000,f::installed);
  ok(missing.equals(Arrays.asList("vi","ja"))&&f.calls.equals(Arrays.asList("check:en","check:vi","check:ja")),"Readiness reports exact distinct missing languages without downloading");
  ok(f.seenTimeout==3000&&f.wifi==null,"Readiness uses bounded read-only SDK checks");
  f.ready.add("vi");f.calls.clear();
  ok(MlKitModelWorkflow.missing(Arrays.asList("en","vi"),3000,f::installed).isEmpty()&&f.calls.equals(Arrays.asList("check:en","check:vi")),"Installed source and target permit immediate translation without a download task");
  f.calls.clear();Thread.currentThread().interrupt();interrupted=false;
  try{MlKitModelWorkflow.missing(Arrays.asList("en","vi"),3000,f::installed);}catch(InterruptedException e){interrupted=true;}finally{Thread.interrupted();}
  ok(interrupted&&f.calls.isEmpty(),"Canceled readiness cannot touch SDK");
  System.out.println("TOTAL ML KIT MODEL PASS: "+count);
 }
}
