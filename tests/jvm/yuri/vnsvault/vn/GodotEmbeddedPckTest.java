package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;
import yuri.vnsvault.shared.GodotEmbeddedPck;

/** Benign generated PE + Godot PCK; no executable code or game assets. */
public final class GodotEmbeddedPckTest {
 static final long START=1536;
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);System.out.println("PASS "+label);}
 static void u16(RandomAccessFile r,int n)throws IOException{r.writeShort(Short.reverseBytes((short)n));}
 static void u32(RandomAccessFile r,long n)throws IOException{r.writeInt(Integer.reverseBytes((int)n));}
 static void u64(RandomAccessFile r,long n)throws IOException{r.writeLong(Long.reverseBytes(n));}
 static void name(RandomAccessFile r,String value)throws IOException{byte[] b=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);u32(r,b.length);r.write(b);}
 static long fixture(File f,int format,int minor,int patch,long dir,long flags,String entry)throws IOException{
  try(RandomAccessFile r=new RandomAccessFile(f,"rw")){
   r.setLength(0);r.seek(START);u32(r,0x43504447L);u32(r,format);u32(r,4);u32(r,minor);u32(r,patch);u32(r,flags);u64(r,112);u64(r,dir);
   r.seek(START+112);r.write(new byte[]{11,22,33,44});
   r.seek(START+dir);u32(r,1);name(r,entry);u64(r,0);u64(r,4);r.write(new byte[16]);u32(r,0);
   long length=r.getFilePointer()-START;u64(r,length);u32(r,0x43504447L);
   // PE32+ header, a small non-executable placeholder and exact pck section.
   r.seek(0);u16(r,0x5a4d);r.seek(60);u32(r,128);
   r.seek(128);u32(r,0x4550);u16(r,0x8664);u16(r,2);r.write(new byte[12]);u16(r,240);u16(r,0);u16(r,0x20b);
   r.seek(128+24+240);r.write(new byte[]{'.','t','e','x','t',0,0,0});u32(r,512);u32(r,4096);u32(r,512);u32(r,1024);r.write(new byte[16]);
   r.write(new byte[]{'p','c','k',0,0,0,0,0});u32(r,8);u32(r,8192);u32(r,length+12);u32(r,START);r.write(new byte[16]);
   return length;
  }
 }
 static boolean rejects(File f){try{GodotEmbeddedPck.inspect(f);return false;}catch(IOException ok){return true;}}
 static byte[] packBytes(File f,long n)throws IOException{try(RandomAccessFile r=new RandomAccessFile(f,"r")){r.seek(START);byte[] out=new byte[(int)n];r.readFully(out);return out;}}
 public static void main(String[] args)throws Exception{
  Path tmp=Files.createTempDirectory("godot-pe-fixture");
  try{
   File exe=tmp.resolve("demo.exe").toFile();long length=fixture(exe,4,7,2,128,2,"project.binary");
   byte[] before=Files.readAllBytes(exe.toPath());File dest=tmp.resolve("imported").toFile();check(dest.mkdir(),"Create isolated import destination");
   check(".exe".equals(FilesUtil.archiveSuffix(exe.getName()))&&"demo".equals(ImportNames.base(exe.getName(),true)),"Standalone EXE enters existing archive import path");
   ImportProgress progress=new ImportProgress(message->{});ImportProgress.CURRENT.set(progress);
   try{FilesUtil.decodeFile(exe,".exe",dest,null);}finally{ImportProgress.CURRENT.remove();}
   File pck=new File(dest,"game.pck");check(pck.length()==length&&Arrays.equals(packBytes(exe,length),Files.readAllBytes(pck.toPath())),"EXE importer extracts exactly PCK bytes without executable or footer");
   check(Arrays.equals(before,Files.readAllBytes(exe.toPath())),"Source EXE unchanged");
   check(progress.bytes==length&&progress.finished&&progress.percent()==100,"Long byte-count progress completes after validated copy");
   Game game=Game.detect(dest);
   check(game!=null&&Game.GODOT47.equals(game.engine)&&"game.pck".equals(game.entry)&&GodotNative.PKG47.equals(GodotNative.packageFor(game.engine)),"Actual game scanner routes 4.7.2 PCK to distinct companion");
   check(GodotPck.discover47(dest)!=null,"Standalone v4 scanner recognizes extracted game");
   try{GodotPck.inspect(pck);throw new AssertionError("Wrong runtime accepted");}catch(IOException ok){System.out.println("PASS Existing 4.6.3 validator still rejects v4");}
   File old=tmp.resolve("old.exe").toFile();fixture(old,3,6,3,128,2,"project.binary");File older=tmp.resolve("old").toFile();check(older.mkdir(),"Create previous runtime fixture");
   FilesUtil.decodeFile(old,".exe",older,null);check(Game.GODOT.equals(Game.detect(older).engine),"4.6.3 embedded v3 still uses existing companion");
   File cancelled=tmp.resolve("cancelled.pck").toFile();
   try{GodotEmbeddedPck.extract(exe,cancelled,n->{throw new InterruptedIOException("fixture cancel");});throw new AssertionError("cancel ignored");}catch(InterruptedIOException ok){}
   check(!cancelled.exists(),"Cancelled extraction removes only its incomplete destination");
   File bad=tmp.resolve("bad.exe").toFile();fixture(bad,4,7,2,128,2,"../project.binary");check(rejects(bad),"Reject traversal index");
   fixture(bad,4,7,2,128,3,"project.binary");check(rejects(bad),"Reject encrypted pack");
   fixture(bad,4,7,2,128,2,"bin/native.dll");check(rejects(bad),"Reject native executable member");
   fixture(bad,4,7,2,128,2,"project.binary");try(RandomAccessFile r=new RandomAccessFile(bad,"rw")){r.setLength(r.length()-1);}check(rejects(bad),"Reject truncated PE footer");
   fixture(bad,4,8,1,128,2,"project.binary");check(rejects(bad),"Reject unverified embedded engine version");
   fixture(bad,4,7,2,128,2,"misc.txt");check(rejects(bad),"Reject a non-project pack");
   fixture(bad,4,7,2,128,2,"project.binary");try(RandomAccessFile r=new RandomAccessFile(bad,"rw")){r.seek(128+24+240+20);u32(r,START);}check(rejects(bad),"Reject overlapping PE sections");
   // Match the reported >2GB PE raw size, large directory offset, unsigned section length.
   File large=tmp.resolve("large.exe").toFile();long huge=fixture(large,4,7,2,0x8329bc16L,2,"project.binary");
   GodotEmbeddedPck.Pack meta=GodotEmbeddedPck.inspect(large);
   check(meta.length==huge&&huge>Integer.MAX_VALUE&&meta.offset==START,"Recognize >2GB PCK with 64-bit lengths");
   final long[] streamed={0},progressBytes={0};
   try(RandomAccessFile r=new RandomAccessFile(large,"r")){
    GodotEmbeddedPck.copyPack(r,meta,new OutputStream(){
     @Override public void write(int b){streamed[0]++;}
     @Override public void write(byte[] b,int o,int n){streamed[0]+=n;}
    },n->progressBytes[0]+=n);
   }
   check(streamed[0]==huge&&progressBytes[0]==huge,"Stream >2GB with bounded buffers, no signed-int overflow");
   System.out.println("PASS Godot embedded PE import regressions");
  }finally{try(java.util.stream.Stream<Path> p=Files.walk(tmp)){for(Path f:(Iterable<Path>)p.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(f);}}
 }
}
