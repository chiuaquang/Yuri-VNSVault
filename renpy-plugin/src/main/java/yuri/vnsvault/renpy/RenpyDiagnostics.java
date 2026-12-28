package yuri.vnsvault.renpy;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import android.util.Log;
import java.io.File;
import yuri.vnsvault.shared.RenpySessionReport;

/** Runs in the dedicated game process. Startup checkpoints are persisted
 * before entering native code, and the launcher process reads them after death. */
public final class RenpyDiagnostics {
 private static Context context;
 private static String gameId="", session="";
 private RenpyDiagnostics(){}
 public static synchronized void begin(Context c,String id,String path,String runtime,boolean legacy){
  context=c.getApplicationContext();gameId=id;session="";
  if(!RenpySessionReport.validId(id)||path==null||!java.util.Arrays.asList(EnginePack.VERSIONS).contains(runtime))return;
  try{
   String version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;
   String process=Build.VERSION.SDK_INT>=28?Application.getProcessName():c.getPackageName()+(legacy?":game_engine_legacy":":game_engine");
   session=RenpySessionReport.begin(context.getFilesDir(),id,new File(path),runtime,version,Build.VERSION.SDK_INT,android.os.Process.myPid(),process,System.currentTimeMillis());
   if(Build.VERSION.SDK_INT>=30)try{
    ActivityManager mgr=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
    if(mgr!=null)mgr.setProcessStateSummary(("yuri-renpy:"+session).getBytes(java.nio.charset.StandardCharsets.UTF_8));
   }catch(Exception ignored){}
   checkpoint("SDL activity starting");
  }catch(Exception e){Log.w("YuriRenpy","Unable to initialize diagnostics");}
 }
 public static synchronized void checkpoint(String stage){
  if(context==null||session.isEmpty())return;
  try{RenpySessionReport.checkpoint(context.getFilesDir(),gameId,session,stage,System.currentTimeMillis());}catch(Exception ignored){}
 }
 private static synchronized void mark(String event,Integer status){
  if(context==null||session.isEmpty())return;
  try{RenpySessionReport.mark(context.getFilesDir(),gameId,session,event,System.currentTimeMillis(),status);}catch(Exception ignored){}
 }
 public static void requestedExit(){mark("requested",null);}
 public static void nativeReturned(int status){mark("returned",status);}
 public static void activityClosed(){mark("closed",null);}
 static String report(Context c,String id)throws Exception{
  RenpySessionReport.Snapshot s=RenpySessionReport.snapshot(c.getFilesDir(),id);
  if(s.empty())return "";
  RenpySessionReport.Exit found=null;boolean supported=Build.VERSION.SDK_INT>=30;
  if(supported)try{
   ActivityManager mgr=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
   String pkg=c.getPackageName();
   if(mgr!=null&&(s.process().equals(pkg+":game_engine")||s.process().equals(pkg+":game_engine_legacy")))
    for(ApplicationExitInfo record:mgr.getHistoricalProcessExitReasons(pkg,s.pid(),8)){
     if(record.getRealUid()!=android.os.Process.myUid())continue;
     RenpySessionReport.Exit e=new RenpySessionReport.Exit(record.getPid(),record.getProcessName(),record.getTimestamp(),reason(record.getReason()),record.getStatus(),record.getRss(),record.getProcessStateSummary()==null?null:new String(record.getProcessStateSummary(),java.nio.charset.StandardCharsets.UTF_8));
     if(e.matches(s)&&(found==null||e.at<found.at))found=e;
    }
  }catch(Exception ignored){}
  return RenpySessionReport.format(s,found,supported);
 }
 private static String reason(int code){
  switch(code){
   case ApplicationExitInfo.REASON_EXIT_SELF:return "EXIT_SELF";
   case ApplicationExitInfo.REASON_SIGNALED:return "SIGNALED";
   case ApplicationExitInfo.REASON_LOW_MEMORY:return "LOW_MEMORY";
   case ApplicationExitInfo.REASON_CRASH:return "JAVA_CRASH";
   case ApplicationExitInfo.REASON_CRASH_NATIVE:return "NATIVE_CRASH";
   case ApplicationExitInfo.REASON_ANR:return "ANR";
   case ApplicationExitInfo.REASON_PACKAGE_UPDATED:return "PACKAGE_UPDATED";
   case ApplicationExitInfo.REASON_USER_REQUESTED:return "USER_REQUESTED";
   default:return "Android reason "+code;
  }
 }
}
