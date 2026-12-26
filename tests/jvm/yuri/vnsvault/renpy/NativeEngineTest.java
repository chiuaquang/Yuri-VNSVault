package yuri.vnsvault.renpy;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;
public final class NativeEngineTest {
 private static int n;static void check(boolean ok,String desc){if(!ok)throw new AssertionError(desc);System.out.println("PASS "+desc);n++;}
 public static void main(String[] args)throws Exception{
  File temp=Files.createTempDirectory("yuri-ren-native").toFile(),game=new File(temp,"game");game.mkdirs();
  File v=new File(game,"script_version.txt");Files.write(v.toPath(),"version=(7, 4, 2, 123)".getBytes(StandardCharsets.UTF_8));check("7.4.2".equals(EnginePack.detect(temp))&&"7.4.11".equals(EnginePack.select(EnginePack.detect(temp))),"Legacy Ren'Py 7.4 detection chooses matching minor runtime");
  Files.write(v.toPath(),"script_version = (7, 8, 1, 1)".getBytes(StandardCharsets.UTF_8));check("7.8.4".equals(EnginePack.select(EnginePack.detect(temp))),"Ren'Py 7.8 native runtime selection");
  Files.write(v.toPath(),"script_version = (8, 0, 1, 1)".getBytes(StandardCharsets.UTF_8));check("8.0.3".equals(EnginePack.select(EnginePack.detect(temp))),"Ren'Py 8.0 native runtime selection");
  Files.write(v.toPath(),"script_version = (8, 5, 2, 1)".getBytes(StandardCharsets.UTF_8));check("8.5.3".equals(EnginePack.select(EnginePack.detect(temp))),"Ren'Py 8.5 native runtime selection");
  check(EnginePack.select("6.99.1")==null&&EnginePack.select("8.6.2")==null,"Unbundled versions not misclassified as compatible");
  check(EnginePack.VERSIONS.length==8,"Eight native runtimes declared");
  File outside=Files.createTempDirectory("yuri-original-game").toFile();File marker=new File(outside,"save.dat");Files.write(marker.toPath(),new byte[]{1});File link=new File(temp,"link");Files.createSymbolicLink(link.toPath(),outside.toPath());EnginePack.delete(temp);check(marker.isFile(),"Runtime cleanup never follows game symlinks");EnginePack.delete(outside);System.out.println("TOTAL NATIVE PASS: "+n);
 }
}
