package yuri.vnsvault.godot3;
import yuri.vnsvault.shared.GodotSessionStore;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;

/** Signature-protected, read-only previous session report. Never exposes
 * the underlying diagnostic file, game folder, or raw Android trace. */
public final class GodotLastLogProvider extends ContentProvider {
 private static final String MAIN="yuri.vnsvault.vn",PERMISSION="yuri.vnsvault.permission.GODOT_BRIDGE";
 @Override public boolean onCreate(){return true;}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  Context c=getContext();if(c==null)throw new FileNotFoundException();
  String pkg=c.getPackageName();
  if(!MAIN.equals(getCallingPackage())||c.checkCallingPermission(PERMISSION)!=PackageManager.PERMISSION_GRANTED||
      c.getPackageManager().checkSignatures(pkg,MAIN)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("Yuri launcher required");
  List<String> parts=uri.getPathSegments();
  if(!"r".equals(mode)||!(pkg+".lastlog").equals(uri.getAuthority())||uri.getQuery()!=null||uri.getFragment()!=null||
     parts.size()!=1||!GodotSessionStore.validId(parts.get(0))||!("/"+parts.get(0)).equals(uri.getEncodedPath()))throw new FileNotFoundException("Invalid report request");
  String version=pkg.equals("yuri.vnsvault.godot")?"4.6.3":pkg.equals("yuri.vnsvault.godot3")?"3.6.3":null;
  if(version==null)throw new FileNotFoundException();
  try{
   String id=parts.get(0);ActivityManager manager=(ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
   GodotSessionStore.Record record=GodotSessionStore.last(c.getFilesDir(),id,pid->running(manager,pid,pkg+":game"));
   byte[] bytes=GodotSessionStore.report(c.getFilesDir(),id,record,version,exit(manager,pkg,record));
   if(bytes==null||bytes.length>GodotSessionStore.MAX_REPORT)throw new FileNotFoundException("No previous Godot report");
   ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
   new Thread(()->{try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])){out.write(bytes);}catch(IOException ignored){}},"godot-lastlog").start();
   return pipe[0];
  }catch(IOException|RuntimeException e){throw new FileNotFoundException("No readable Godot report");}
 }
 private static boolean running(ActivityManager manager,int pid,String process){
  if(manager==null)return false;
  try{List<ActivityManager.RunningAppProcessInfo> list=manager.getRunningAppProcesses();if(list!=null)for(ActivityManager.RunningAppProcessInfo p:list)if(p.pid==pid&&process.equals(p.processName)&&p.uid==android.os.Process.myUid())return true;}catch(RuntimeException ignored){}
  return false;
 }
 private static String exit(ActivityManager manager,String pkg,GodotSessionStore.Record record){
  if(Build.VERSION.SDK_INT<30||manager==null||record==null)return "EXIT UNKNOWN";
  try{
   if(record.end==0&&running(manager,record.pid,pkg+":game"))return "EXIT UNKNOWN";
   ApplicationExitInfo found=null;
   for(ApplicationExitInfo info:manager.getHistoricalProcessExitReasons(pkg,record.pid,32)){
    long stamp=info.getTimestamp();if(info.getPid()!=record.pid||!(pkg+":game").equals(info.getProcessName())||stamp<record.start||(record.end>0&&stamp>record.end))continue;
    if(found==null||stamp<found.getTimestamp())found=info;
   }
   if(found!=null)return "EXIT "+reason(found.getReason())+" status="+found.getStatus()+" timestamp="+found.getTimestamp();
  }catch(RuntimeException ignored){}
  return "EXIT UNKNOWN";
 }
 private static String reason(int r){
  switch(r){
   case ApplicationExitInfo.REASON_EXIT_SELF:return "EXIT_SELF";
   case ApplicationExitInfo.REASON_SIGNALED:return "SIGNALED";
   case ApplicationExitInfo.REASON_LOW_MEMORY:return "LOW_MEMORY";
   case ApplicationExitInfo.REASON_CRASH:return "CRASH";
   case ApplicationExitInfo.REASON_CRASH_NATIVE:return "CRASH_NATIVE";
   case ApplicationExitInfo.REASON_ANR:return "ANR";
   case ApplicationExitInfo.REASON_INITIALIZATION_FAILURE:return "INITIALIZATION_FAILURE";
   case ApplicationExitInfo.REASON_PERMISSION_CHANGE:return "PERMISSION_CHANGE";
   case ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE:return "EXCESSIVE_RESOURCE_USAGE";
   case ApplicationExitInfo.REASON_USER_REQUESTED:return "USER_REQUESTED";
   case ApplicationExitInfo.REASON_USER_STOPPED:return "USER_STOPPED";
   case ApplicationExitInfo.REASON_DEPENDENCY_DIED:return "DEPENDENCY_DIED";
   case ApplicationExitInfo.REASON_OTHER:return "OTHER";
   default:return "UNKNOWN";
  }
 }
 @Override public String getType(Uri uri){return "text/plain";}
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){throw new UnsupportedOperationException("Read-only report stream");}
 @Override public Uri insert(Uri uri,ContentValues values){throw new UnsupportedOperationException("Read-only report");}
 @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new UnsupportedOperationException("Read-only report");}
 @Override public int delete(Uri uri,String selection,String[] args){throw new UnsupportedOperationException("Read-only report");}
}
