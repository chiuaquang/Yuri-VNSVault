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
 public void close()throws IOException{try{lock.release();}finally{file.close();}}
}
