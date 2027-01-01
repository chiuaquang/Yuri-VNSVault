package yuri.vnsvault.vn;
import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import yuri.vnsvault.shared.*;
public final class Godot47DirectExeTest {
 public static void main(String[] args)throws Exception{
  File f=new File(args[0]).getCanonicalFile();
  GodotEmbeddedPck.Pack p=GodotEmbeddedPck.inspect(f);
  if(!GodotPck.ENGINE47.equals(p.engine)||p.offset<=Integer.MAX_VALUE||p.length!=f.length()-p.offset-12)
   throw new AssertionError("Expected original format4 PE footer above 2GiB");
  try(FileChannel c=FileChannel.open(f.toPath(),StandardOpenOption.READ)){
   GodotEmbeddedPck.Pack q=GodotEmbeddedPck.inspect(c);
   if(q.offset!=p.offset||q.length!=p.length||q.count!=p.count||!q.engine.equals(p.engine))
    throw new AssertionError("Seekable descriptor metadata differs");
  }
  if(f.getParentFile().listFiles((dir,name)->name.toLowerCase(java.util.Locale.ROOT).endsWith(".pck")).length!=0)
   throw new AssertionError("Unexpected extracted pack");
  System.out.println("PASS whole original EXE, >2GiB footer, seekable channel validation, no PCK copy");
 }
}
