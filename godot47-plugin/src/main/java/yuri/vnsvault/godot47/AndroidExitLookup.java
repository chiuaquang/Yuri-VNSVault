package yuri.vnsvault.godot47;
import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import java.util.*;

/** ApplicationExitInfo is queried inside the companion UID, never by guessing another package's exit. */
final class AndroidExitLookup {
 static LaunchHistory.Exit lookup(Context context,int pid,long started){
  ActivityManager am=context.getSystemService(ActivityManager.class);if(am==null)return LaunchHistory.Exit.unknown();
  String expected=context.getPackageName()+":game";
  if(Build.VERSION.SDK_INT>=30)try{
   ApplicationExitInfo best=null;
   for(ApplicationExitInfo e:am.getHistoricalProcessExitReasons(context.getPackageName(),pid,16)){
    if(e.getPid()==pid&&expected.equals(e.getProcessName())&&e.getTimestamp()>=started&&e.getTimestamp()<=System.currentTimeMillis()+60000L
       &&(best==null||e.getTimestamp()<best.getTimestamp()))best=e;
   }
   if(best!=null)return new LaunchHistory.Exit(false,label(best.getReason()),best.getReason(),best.getStatus(),best.getTimestamp());
  }catch(RuntimeException ignored){}
  try{
   List<ActivityManager.RunningAppProcessInfo> list=am.getRunningAppProcesses();
   if(list!=null)for(ActivityManager.RunningAppProcessInfo p:list)
    if(p.pid==pid&&expected.equals(p.processName))return LaunchHistory.Exit.running();
  }catch(RuntimeException ignored){}
  return LaunchHistory.Exit.unknown();
 }
 private static String label(int reason){
  switch(reason){
   case ApplicationExitInfo.REASON_EXIT_SELF:return "EXIT_SELF";
   case ApplicationExitInfo.REASON_SIGNALED:return "SIGNALED";
   case ApplicationExitInfo.REASON_LOW_MEMORY:return "LOW_MEMORY";
   case ApplicationExitInfo.REASON_CRASH:return "CRASH";
   case ApplicationExitInfo.REASON_CRASH_NATIVE:return "NATIVE_CRASH";
   case ApplicationExitInfo.REASON_ANR:return "ANR";
   case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:return "INITIALIZATION_FAILURE";
   case ApplicationExitInfo.REASON_USER_REQUESTED:return "USER_REQUESTED";
   case ApplicationExitInfo.REASON_DEPENDENCY_DIED:return "DEPENDENCY_DIED";
   case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:return "EXCESSIVE_RESOURCE_USAGE";
   case ApplicationExitInfo.REASON_PERMISSION_CHANGE:return "PERMISSION_CHANGE";
   case ApplicationExitInfo.REASON_OTHER:return "OTHER";
   default:return "UNKNOWN";
  }
 }
 private AndroidExitLookup(){}
}
