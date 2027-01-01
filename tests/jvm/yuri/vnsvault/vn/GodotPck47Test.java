package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;
public final class GodotPck47Test {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);System.out.println("PASS "+m);}
 static void i32(RandomAccessFile f,int v)throws IOException{f.writeInt(Integer.reverseBytes(v));}
 static void i64(RandomAccessFile f,long v)throws IOException{f.writeLong(Long.reverseBytes(v));}
 static void pack(File f,String path,int patch,int flags,int entryFlags,long size)throws IOException{
  try(RandomAccessFile r=new RandomAccessFile(f,"rw")){
   r.setLength(0);i32(r,0x43504447);i32(r,4);i32(r,4);i32(r,7);i32(r,patch);i32(r,flags);i64(r,112);i64(r,116);
   r.seek(112);r.write(new byte[]{'E','C','F','G'});i32(r,1);
   byte[] p=path.getBytes(java.nio.charset.StandardCharsets.UTF_8);int padded=(p.length+3)&~3;i32(r,padded);r.write(p);r.write(new byte[padded-p.length]);
   i64(r,0);i64(r,size);r.write(new byte[16]);i32(r,entryFlags);
  }
 }
 static boolean rejected(File f){try{GodotPck.inspect47(f);return false;}catch(IOException ex){return true;}}
 public static void main(String[] a)throws Exception{
  if(a.length>0){GodotPck.GamePack actual=GodotPck.discover47(new File(a[0]));check(actual!=null&&actual.main.getName().equals("sample.pck")&&actual.files.size()==4,"Official Godot-generated main PCK and three siblings accepted");return;}
  File dir=Files.createTempDirectory("godot-beta").toFile().getCanonicalFile();
  try{
   File main=new File(dir,"Fixture.pck"),core=new File(dir,"core.pck");
   pack(main,"project.binary",2,2,0,4);pack(core,"project.binary",2,2,0,4);
   Files.write(new File(dir,"Fixture.exe").toPath(),new byte[]{'M','Z'});
   File addon=new File(dir,"vi.pck");pack(addon,"data.txt",2,2,0,4);
   GodotPck.GamePack g=GodotPck.discover47(dir);
   check(g!=null&&g.main.equals(main)&&g.files.size()==3&&g.bytes==main.length()+core.length()+addon.length(),"Select executable-matched PCK rather than core pack, copy PCK only");
   check(GodotPck.inspect47(core).project&&!GodotPck.inspect47(addon).project,"Read project index, not script/assets");
   File bad=new File(dir,"bad.pck");
   pack(bad,"../x",2,2,0,4);check(rejected(bad),"Reject traversal");
   pack(bad,"res://plugin.gdextension",2,2,0,4);check(rejected(bad),"Reject native extension");
   pack(bad,"project.binary",3,2,0,4);check(rejected(bad),"Reject mismatched Godot patch version");
   pack(bad,"project.binary",2,3,0,4);check(rejected(bad),"Reject encrypted directory");
   pack(bad,"project.binary",2,2,1,4);check(rejected(bad),"Reject encrypted/delta flags");
   pack(bad,"project.binary",2,2,0,99);check(rejected(bad),"Reject truncated data");
   check(bad.delete(),"Test fixture clean");
   // Sparse >2 GiB fixture: directory and data offsets exceed signed int but
   // the file has only a few written sectors. No need to allocate game-sized data.
   File large=new File(dir,"large.pck");
   try(RandomAccessFile r=new RandomAccessFile(large,"rw")){
    long base=112, data=(1L<<31)+4096, index=data+4;
    i32(r,0x43504447);i32(r,4);i32(r,4);i32(r,7);i32(r,2);i32(r,2);i64(r,base);i64(r,index);
    r.seek(data);r.write(new byte[]{'E','C','F','G'});
    i32(r,1);byte[] p="project.binary".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    i32(r,16);r.write(p);r.write(new byte[16-p.length]);
    i64(r,data-base);i64(r,4);r.write(new byte[16]);i32(r,0);
   }
   check(large.length()>Integer.MAX_VALUE&&GodotPck.inspect47(large).project,"PCK format4 data/index offsets beyond 2GiB stay 64-bit");
   try(RandomAccessFile r=new RandomAccessFile(large,"rw")){r.setLength(r.length()-1);}
   check(rejected(large),"Reject truncated format4 directory beyond 2GiB");
   Files.delete(large.toPath());
   pack(bad,"project.binary",2,2,0,4);
   try(RandomAccessFile r=new RandomAccessFile(bad,"rw")){r.seek(4);i32(r,3);}
   check(rejected(bad),"Reject format3 in 4.7.2 lane; no downgrade routing");
   Files.delete(bad.toPath());
   File old=new File(dir,"Old.pck");try(RandomAccessFile r=new RandomAccessFile(old,"rw")){i32(r,0x43504447);i32(r,1);i32(r,3);i32(r,5);i32(r,3);r.setLength(100);}
   Files.write(new File(dir,"Old.exe").toPath(),new byte[]{'M','Z'});
   check(GodotPck.legacyMain(dir).equals(old)&&rejected(old),"Recognize Godot 3 separately; never accept in 4.7.2 validator");
   old.delete();new File(dir,"Old.exe").delete();
   check(!GodotPck.validName("../file.pck")&&!GodotPck.validName("x.exe")&&!GodotPck.validName("x\\y.pck"),"Reject unsafe external filenames");
   Files.delete(new File(dir,"Fixture.exe").toPath());
   try{GodotPck.discover47(dir);throw new AssertionError("Ambiguous main accepted");}catch(IOException ok){System.out.println("PASS ambiguous project rejected");}
  }finally{File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();}
 }
}