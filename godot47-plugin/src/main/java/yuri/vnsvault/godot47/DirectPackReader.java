package yuri.vnsvault.godot47;
import java.io.*;
import java.nio.*;
import java.nio.channels.FileChannel;
import java.util.concurrent.atomic.AtomicBoolean;

/** One held, read-only, seekable original. All reads are positional, never seek on shared cursor. */
final class DirectPackReader implements Closeable {
 private final FileChannel channel;
 private final Closeable owner;
 private final long length;
 private final AtomicBoolean closed=new AtomicBoolean();
 DirectPackReader(FileChannel c,Closeable owner,long size)throws IOException{
  if(c==null||owner==null||size<128||!c.isOpen()||c.size()!=size)throw new IOException("DIRECT_NOT_SEEKABLE");
  // A positive stat size alone is not proof of seekability. Read one byte at EOF-1.
  if(c.read(ByteBuffer.allocate(1),size-1)!=1)throw new IOException("DIRECT_NOT_SEEKABLE");
  this.channel=c;this.owner=owner;this.length=size;
 }
 FileChannel validationChannel(){return channel;}
 long size()throws IOException{
  if(closed.get()||!channel.isOpen()||channel.size()!=length)throw new IOException("DIRECT_SOURCE_CHANGED");
  return length;
 }
 int readAt(long offset,int count,byte[] buffer)throws IOException{
  if(closed.get()||!channel.isOpen())throw new IOException("DIRECT_SOURCE_CLOSED");
  if(offset<0||count<0||buffer==null||count>buffer.length)throw new IOException("DIRECT_READ_INVALID");
  if(count==0||offset>=length)return 0;
  int requested=(int)Math.min((long)count,length-offset);
  ByteBuffer b=ByteBuffer.wrap(buffer,0,requested);
  int total=0;
  while(b.hasRemaining()){
   int n=channel.read(b,offset+total);
   if(n<=0)throw new EOFException("DIRECT_SHORT_READ");
   total+=n;
  }
  return total;
 }
 boolean isClosed(){return closed.get();}
 @Override public void close()throws IOException{if(closed.compareAndSet(false,true))owner.close();}
}
