package com.hatkid.mkxpz;

import android.content.Context;
import java.io.*;
import java.nio.channels.*;

/** Cross-process lock so the launcher cannot restore saves into a running game. */
public final class RgssGameLock implements Closeable {
 private final RandomAccessFile file;
 private final FileLock lock;
 private RgssGameLock(RandomAccessFile f,FileLock l){file=f;lock=l;}
 public static RgssGameLock acquire(Context context,String id)throws IOException {
  if(id==null||!id.matches("[A-Za-z0-9_-]{1,100}"))throw new IOException("ID game không hợp lệ");
  File dir=new File(context.getFilesDir(),"rgss-locks");
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được khóa game");
  RandomAccessFile f=new RandomAccessFile(new File(dir,id+".lock"),"rw");
  try{
   FileLock l=f.getChannel().tryLock();
   if(l==null)throw new IOException("Game đang chạy. Hãy thoát game trước.");
   return new RgssGameLock(f,l);
  }catch(OverlappingFileLockException e){f.close();throw new IOException("Game đang chạy. Hãy thoát game trước.");}
  catch(IOException|RuntimeException e){f.close();throw e;}
 }
 /** Ruby/SDL is process-global. A new launch must not race the old
  * Activity's System.exit(0), especially when the user quickly reopens. */
 public static void awaitPreviousProcessExit(Context context)throws IOException {
  android.app.ActivityManager manager=(android.app.ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
  if(manager==null)return;
  String name=context.getPackageName()+":rgss";
  long until=android.os.SystemClock.elapsedRealtime()+4000L;
  do {
   java.util.List<android.app.ActivityManager.RunningAppProcessInfo> processes=manager.getRunningAppProcesses();
   boolean running=false;
   if(processes!=null)for(android.app.ActivityManager.RunningAppProcessInfo process:processes){
    if(name.equals(process.processName)&&process.uid==android.os.Process.myUid()){running=true;break;}
   }
   if(!running)return;
   android.os.SystemClock.sleep(100L);
  }while(android.os.SystemClock.elapsedRealtime()<until);
  throw new IOException("Phiên RGSS trước vẫn đang đóng hoặc đang chạy. Hãy thoát game rồi mở lại.");
 }
 public void close()throws IOException{try{lock.release();}finally{file.close();}}
}
