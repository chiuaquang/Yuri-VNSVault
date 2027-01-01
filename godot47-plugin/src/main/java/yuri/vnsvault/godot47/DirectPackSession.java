package yuri.vnsvault.godot47;
import android.content.Context;
import android.net.Uri;
import android.os.*;
import android.os.storage.StorageManager;
import android.system.ErrnoException;
import android.system.OsConstants;
import java.io.*;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicBoolean;
import yuri.vnsvault.shared.GodotEmbeddedPck;
import yuri.vnsvault.shared.GodotPck;

/** One in-process lease owns the original descriptor. Every proxy handle has an independent cursor. */
final class DirectPackSession implements Closeable {
 static final long LAUNCH_LEASE_MS=120000L;
 private static DirectPackSession current;
 final Uri alias;
 final String name;
 private final DirectPackReader reader;
 private final int originalFd;
 private final HandlerThread thread;
 private final Handler handler;
 private final long created=SystemClock.elapsedRealtime();
 private boolean opened,closed;
 private int handles;
 private DirectPackSession(Uri alias,String name,DirectPackReader reader,int originalFd){
  this.alias=alias;this.name=name;this.reader=reader;this.originalFd=originalFd;
  thread=new HandlerThread("godot-exe-pread");thread.start();handler=new Handler(thread.getLooper());
 }
 static Uri newAlias(String name){return new Uri.Builder().scheme("content").authority(DirectPackProvider.AUTHORITY)
   .appendPath(java.util.UUID.randomUUID().toString()).appendPath(name).build();}
 static DirectPackSession open(Context context,DirectLaunchInput input,Uri alias,java.util.function.Consumer<String> milestone)throws IOException {
  ParcelFileDescriptor fd=null;ParcelFileDescriptor.AutoCloseInputStream stream=null;DirectPackReader reader=null;DirectPackSession session=null;
  try{
   fd=context.getContentResolver().openFileDescriptor(input.sourceUri(),"r");
   if(fd==null)throw new IOException("DIRECT_SOURCE_UNAVAILABLE");
   long stat=fd.getStatSize();if(stat>=0&&stat!=input.wholeSize)throw new IOException("DIRECT_SOURCE_CHANGED");
   final int ownedFd=fd.getFd();
   stream=new ParcelFileDescriptor.AutoCloseInputStream(fd);fd=null;
   reader=new DirectPackReader(stream.getChannel(),stream,input.wholeSize);stream=null;
   milestone.accept("DIRECT_DESCRIPTOR_READY");
   GodotEmbeddedPck.Pack pack=GodotEmbeddedPck.inspect(reader.validationChannel());
   if(!GodotPck.ENGINE47.equals(pack.engine)||pack.offset!=input.offset||pack.length!=input.length
      ||pack.length!=input.wholeSize-12-pack.offset)throw new IOException("DIRECT_PACK_CHANGED");
   milestone.accept("DIRECT_PACK_VALIDATED");
   session=new DirectPackSession(alias,input.name,reader,ownedFd);reader=null;
   synchronized(DirectPackSession.class){if(current!=null&&!current.closed)throw new IOException("DIRECT_SESSION_ACTIVE");current=session;}
   // Verify a seekable local proxy exists before starting the engine. No duplicate/game copy.
   milestone.accept("DIRECT_PROXY_OPEN");
   ParcelFileDescriptor proxy=context.getContentResolver().openFileDescriptor(alias,"r");
   if(proxy==null)throw new IOException("DIRECT_PROXY_UNAVAILABLE");
   try(ParcelFileDescriptor.AutoCloseInputStream in=new ParcelFileDescriptor.AutoCloseInputStream(proxy)){
    if(in.getChannel().size()!=input.wholeSize||in.getChannel().read(ByteBuffer.allocate(1),input.wholeSize-1)!=1)
     throw new IOException("DIRECT_PROXY_NOT_SEEKABLE");
   }
   return session;
  }catch(Exception e){
   if(session!=null)try{session.close();}catch(IOException ignored){}
   if(reader!=null)try{reader.close();}catch(IOException ignored){}
   if(stream!=null)try{stream.close();}catch(IOException ignored){}
   if(fd!=null)try{fd.close();}catch(IOException ignored){}
   throw new IOException("DIRECT_SOURCE_OR_PROXY_UNAVAILABLE",e);
  }
 }
 static synchronized DirectPackSession find(Uri uri){
  DirectPackSession s=current;
  if(s==null||!s.alias.equals(uri)||!s.live())return null;
  return s;
 }
 private synchronized boolean live(){return !closed&&(opened||SystemClock.elapsedRealtime()-created<=LAUNCH_LEASE_MS);}
 synchronized int nativeFd()throws IOException{if(!live()||reader.isClosed())throw new IOException("DIRECT_LEASE_CLOSED");return originalFd;}
 synchronized long size()throws IOException{if(!live())throw new IOException("DIRECT_LEASE_CLOSED");return reader.size();}
 ParcelFileDescriptor proxy(Context context)throws IOException{
  synchronized(this){if(!live()||handles>=512)throw new IOException("DIRECT_LEASE_CLOSED_OR_LIMIT");opened=true;handles++;}
  final AtomicBoolean released=new AtomicBoolean();
  ProxyFileDescriptorCallback callback=new ProxyFileDescriptorCallback(){
   private void requireLive()throws ErrnoException{if(released.get()||!live())throw new ErrnoException("read",OsConstants.EBADF);}
   @Override public long onGetSize()throws ErrnoException{
    requireLive();try{return reader.size();}catch(IOException e){throw new ErrnoException("size",OsConstants.EIO);}
   }
   @Override public int onRead(long offset,int size,byte[] buffer)throws ErrnoException{
    requireLive();try{return reader.readAt(offset,size,buffer);}catch(IOException|RuntimeException e){throw new ErrnoException("read",OsConstants.EIO);}
   }
   @Override public int onWrite(long offset,int size,byte[] buffer)throws ErrnoException{throw new ErrnoException("write",OsConstants.EACCES);}
   @Override public void onFsync()throws ErrnoException{throw new ErrnoException("fsync",OsConstants.EACCES);}
   @Override public void onRelease(){if(released.compareAndSet(false,true)){synchronized(DirectPackSession.this){handles--;}}}
  };
  try{
   StorageManager manager=context.getSystemService(StorageManager.class);
   if(manager==null)throw new IOException("DIRECT_PROXY_UNAVAILABLE");
   return manager.openProxyFileDescriptor(ParcelFileDescriptor.MODE_READ_ONLY,callback,handler);
  }catch(IOException|RuntimeException e){callback.onRelease();throw new IOException("DIRECT_PROXY_UNAVAILABLE",e);}
 }
 @Override public void close()throws IOException{
  synchronized(DirectPackSession.class){if(current==this)current=null;}
  synchronized(this){if(closed)return;closed=true;}
  try{reader.close();}finally{thread.quitSafely();}
 }
}
