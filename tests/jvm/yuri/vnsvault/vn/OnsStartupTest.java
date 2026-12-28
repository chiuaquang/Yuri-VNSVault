package yuri.vnsvault.vn;
import java.io.*;import java.nio.file.*;import java.nio.charset.*;import java.util.*;
public final class OnsStartupTest{
 static int n;
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);n++;System.out.println("PASS "+what);}
 static void size(String text,String name,int w,int h){byte[] b=text.getBytes(StandardCharsets.UTF_8);OnsScript.cipher(b,name);byte[] before=b.clone();check(Arrays.equals(OnsStartup.dimensions(b,name),new int[]{w,h})&&Arrays.equals(b,before),"Header "+name+" preserves bytes, estimates "+w+"x"+h);}
 public static void main(String[] a)throws Exception{
  size(";mode800\r\n*define\n", "0.txt",800,600);
  size(";mode400\n","00.txt",400,300);
  size(";$s1280,720\n", "nscript.dat",1280,720);
  size(";s1024 768\n","nscr_sec.dat",1024,768);
  size(";unknown mode800\n","0.txt",640,480);
  size(";s0000,99999\n","0.txt",640,480);
  size("*define\n","0.txt",640,480);
  File root=Files.createTempDirectory("ons-startup").toFile();File f=new File(root,"0.txt");
  try(RandomAccessFile out=new RandomAccessFile(f,"rw")){out.write(";mode800\n*define\n".getBytes(StandardCharsets.US_ASCII));out.setLength(200L*1024*1024);}
  check(Arrays.equals(OnsStartup.dimensions(Game.detect(root)),new int[]{800,600}),"Large script initial geometry reads bounded prefix only");
  System.out.println("OnsStartupTest: "+n+" checks passed");
 }
}
