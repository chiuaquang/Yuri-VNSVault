package yuri.vnsvault.godot47;
import static org.junit.Assert.*;
import java.io.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.junit.Test;

public class DirectPackReaderTest {
 @Test public void independentConcurrentPositionalReadsPast2GiBAndClose()throws Exception{
  File dir=Files.createTempDirectory("direct-original").toFile();
  File source=new File(dir,"fixture.exe");
  long high=(1L<<31)+4096, size=high+16;
  ExecutorService workers=Executors.newFixedThreadPool(2);
  try(RandomAccessFile raf=new RandomAccessFile(source,"rw")){
   raf.setLength(size);raf.seek(0);raf.write(new byte[]{1,2,3,4});raf.seek(high);raf.write(new byte[]{9,8,7,6});raf.seek(size-3);raf.write(new byte[]{5,4,3});
  }
  try(FileChannel channel=FileChannel.open(source.toPath(),StandardOpenOption.READ)){
   channel.position(11);
   DirectPackReader reader=new DirectPackReader(channel,channel,size);
   Callable<Boolean> a=()->{for(int j=0;j<1000;j++){byte[] b=new byte[4];if(reader.readAt(0,4,b)!=4||!Arrays.equals(b,new byte[]{1,2,3,4}))return false;}return true;};
   Callable<Boolean> b=()->{for(int j=0;j<1000;j++){byte[] x=new byte[4];if(reader.readAt(high,4,x)!=4||!Arrays.equals(x,new byte[]{9,8,7,6}))return false;}return true;};
   Future<Boolean> fa=workers.submit(a),fb=workers.submit(b);
   assertTrue(fa.get(15,TimeUnit.SECONDS));assertTrue(fb.get(15,TimeUnit.SECONDS));
   assertEquals(11,channel.position());assertEquals(size,reader.size());
   byte[] tail=new byte[8];assertEquals(3,reader.readAt(size-3,8,tail));assertArrayEquals(new byte[]{5,4,3,0,0,0,0,0},tail);
   assertEquals(0,reader.readAt(size,8,tail));assertEquals(0,reader.readAt(high,0,tail));
   try{reader.readAt(-1,1,tail);fail();}catch(IOException expected){}
   try{reader.readAt(high,9,tail);fail();}catch(IOException expected){}
   assertArrayEquals(new String[]{"fixture.exe"},dir.list());reader.close();
   try{reader.readAt(0,1,tail);fail();}catch(IOException expected){}
  }finally{workers.shutdownNow();source.delete();dir.delete();}
 }
 @Test public void truncatedSourceNeverInventsBytes()throws Exception{
  File f=File.createTempFile("direct-truncated",".exe");
  try(RandomAccessFile out=new RandomAccessFile(f,"rw")){out.setLength(256);}
  try(FileChannel ch=FileChannel.open(f.toPath(),StandardOpenOption.READ)){
   DirectPackReader reader=new DirectPackReader(ch,ch,256);
   try(RandomAccessFile out=new RandomAccessFile(f,"rw")){out.setLength(128);}
   try{reader.readAt(200,4,new byte[4]);fail();}catch(IOException expected){}
   try{reader.size();fail();}catch(IOException expected){}
   reader.close();
  }finally{f.delete();}
 }
}
