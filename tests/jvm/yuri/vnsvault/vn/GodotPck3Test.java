package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import yuri.vnsvault.shared.GodotPck;
public final class GodotPck3Test {
 static void check(boolean b,String m){if(!b)throw new AssertionError(m);System.out.println("PASS "+m);}
 static void u32(RandomAccessFile f,int v)throws IOException{f.writeInt(Integer.reverseBytes(v));}
 static void u64(RandomAccessFile f,long v)throws IOException{f.writeLong(Long.reverseBytes(v));}
 static void pack(File f,String path,int major,int minor,int patch,long size)throws IOException{
  try(RandomAccessFile r=new RandomAccessFile(f,"rw")){
   r.setLength(0);u32(r,0x43504447);u32(r,1);u32(r,major);u32(r,minor);u32(r,patch);r.write(new byte[64]);u32(r,1);
   byte[] p=path.getBytes(java.nio.charset.StandardCharsets.UTF_8);int n=(p.length+3)&~3;u32(r,n);r.write(p);r.write(new byte[n-p.length]);u64(r,88+4+n+32);u64(r,size);r.write(new byte[16]);r.write(new byte[4]);
  }
 }
 static boolean rejected(File f){try{GodotPck.inspect3(f);return false;}catch(IOException ex){return true;}}
 public static void main(String[] a)throws Exception{
  if(a.length>0){GodotPck.GamePack g=GodotPck.discover3(new File(a[0]));check(g!=null&&g.main.getName().equals("sample.pck")&&g.files.size()==4,"Official Godot3 main + three sibling PCKs accepted");return;}
  File dir=Files.createTempDirectory("godot3-beta").toFile().getCanonicalFile();
  try{
   File main=new File(dir,"sample.pck"),addon=new File(dir,"addon.pck"),bad=new File(dir,"bad.pck");
   pack(main,"res://project.binary",3,6,3,4);pack(addon,"res://hello.txt",3,5,0,4);
   check(GodotPck.discover3(dir).main.equals(main),"Godot3 project and sibling independently validated");
   check(GodotPck.inspect3(main).project&&!GodotPck.inspect3(addon).project,"Project identified by metadata");
   pack(bad,"res://project.binary",4,6,3,4);check(rejected(bad),"Reject wrong major");
   pack(bad,"res://project.binary",3,7,0,4);check(rejected(bad),"Reject newer minor");
   pack(bad,"res://project.binary",3,6,4,4);check(rejected(bad),"Reject newer patch");
   pack(bad,"res://../secret",3,6,3,4);check(rejected(bad),"Reject traversal");
   pack(bad,"res://plugin.gdns",3,6,3,4);check(rejected(bad),"Reject GDNative metadata");
   pack(bad,"res://lib.dll",3,6,3,4);check(rejected(bad),"Reject native library");
   pack(bad,"res://hello.txt",3,6,3,99);check(rejected(bad),"Reject truncated payload");
   try{GodotPck.discover3(dir);throw new AssertionError("Bad sibling accepted");}catch(IOException ok){System.out.println("PASS invalid sibling rejects launch");}
   Files.delete(bad.toPath());pack(addon,"res://project.godot",3,6,3,4);
   try{GodotPck.discover3(dir);throw new AssertionError("Ambiguous main accepted");}catch(IOException ok){System.out.println("PASS ambiguous project rejected");}
   Files.write(new File(dir,"sample.x86_64").toPath(),new byte[]{1});
   check(GodotPck.discover3(dir).main.equals(main),"Executable basename disambiguates only; executable not run");
  }finally{for(File f:dir.listFiles())f.delete();dir.delete();}
 }
}
