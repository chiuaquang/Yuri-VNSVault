package yuri.vnsvault.vn;

import android.app.ActivityManager;
import android.app.Application;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import java.io.File;

/** Android adapter. Reads only own application's historical exit metadata. */
public final class OnsSessionLog {
 private final File files;private final String id,token;
 private final java.util.Set<String> stages=java.util.concurrent.ConcurrentHashMap.newKeySet();
 private OnsSessionLog(File files,String id,String token){this.files=files;this.id=id;this.token=token;}
 static OnsSessionLog begin(Context c,Game g){
  if(g==null||!"NScripter".equals(g.engine)||!OnsSessionRecord.validId(g.id))return null;
  try{
   String version="";try{version=c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ignored){}
   String process=c.getPackageName()+":ons";
   // Application.getProcessName exists on API 28+. On older Android the
   // Activity's manifest fixes this process and exit history is unavailable.
   if(Build.VERSION.SDK_INT>=28&&!process.equals(Application.getProcessName()))return null;
   File files=c.getFilesDir();
   String token=OnsSessionRecord.begin(files,g.id,version,Build.VERSION.SDK_INT,android.os.Process.myPid(),android.os.Process.myUid(),process,System.currentTimeMillis(),(s,upper)->findExit(c,s,upper));
   return new OnsSessionLog(files,g.id,token);
  }catch(Exception ignored){return null;}
 }
 void stage(String stage){if(!OnsSessionRecord.known(stage,OnsSessionRecord.STAGES)||!stages.add(stage))return;try{OnsSessionRecord.checkpoint(files,id,token,stage,System.currentTimeMillis());}catch(Exception ignored){}}
 void mark(String event){try{OnsSessionRecord.mark(files,id,token,event,System.currentTimeMillis());}catch(Exception ignored){}}
 void error(String kind,String actualMessage){try{OnsSessionRecord.error(files,id,token,kind,actualMessage,System.currentTimeMillis());}catch(Exception ignored){}}
 private static OnsSessionRecord.Exit findExit(Context c,OnsSessionRecord.Session s,long upper){
  if(Build.VERSION.SDK_INT<30||!s.valid()||s.terminal()||!s.process().equals(c.getPackageName()+":ons")||s.uid()!=c.getApplicationInfo().uid)return null;
  try{
   ActivityManager manager=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);if(manager==null)return null;
   for(ApplicationExitInfo x:manager.getHistoricalProcessExitReasons(c.getPackageName(),s.pid(),16)){
    if(x.getRealUid()!=s.uid()||x.getPackageUid()!=s.uid())continue;
    OnsSessionRecord.Exit e=new OnsSessionRecord.Exit(x.getPid(),x.getRealUid(),x.getProcessName(),x.getTimestamp(),x.getReason(),x.getStatus(),x.getRss());
    if(e.matches(s,upper))return e;
   }
  }catch(Exception ignored){}
  return null;
 }
 /** Returns only bounded report text; no game data, raw script or trace. */
 public static String report(Context c,Game game){
  if(game==null||!"NScripter".equals(game.engine)||!OnsSessionRecord.validId(game.id))return "Chưa có nhật ký ONScripter.";
  try{
   File files=c.getFilesDir();OnsSessionRecord.Session s=OnsSessionRecord.load(files,game.id,false);
   if(!s.valid())return "Chưa có nhật ký ONScripter. Hãy chạy game ít nhất một lần.";
   OnsSessionRecord.Exit exit=OnsSessionRecord.isActive(files,s)?findExit(c,s,0):null;
   String current=OnsSessionRecord.format(s,exit,Build.VERSION.SDK_INT>=30);
   OnsSessionRecord.Session previous=OnsSessionRecord.load(files,game.id,true);
   return current+(previous.valid()?"\n\nPhiên trước đó:\n"+OnsSessionRecord.format(previous,null,Build.VERSION.SDK_INT>=30):"");
  }catch(Exception ignored){return "Không đọc được nhật ký ONScripter.";}
 }
}
