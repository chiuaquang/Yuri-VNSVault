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
  // Regression: real game archived with an old compatibility marker (7.4.5)
  // but with a newer packaged engine (8.2.3.24061702).
  File renpy=new File(temp,"renpy");renpy.mkdirs();
  File vc=new File(renpy,"vc_version.py"),init=new File(renpy,"__init__.py"),ver=new File(renpy,"version.py");
  Files.write(v.toPath(),"(7, 4, 5)".getBytes(StandardCharsets.UTF_8));
  Files.write(vc.toPath(),"# Runtime version\nversion = '8.2.3.24061702'\n".getBytes(StandardCharsets.UTF_8));
  check("7.4.5".equals(EnginePack.scriptVersion(temp))&&"8.2.3".equals(EnginePack.engineVersion(temp))&&"8.2.3".equals(EnginePack.select(EnginePack.detect(temp))),"Exact real 7.4.5 marker / 8.2.3 executable conflict selects 8.2.3");
  check("8.2.3".equals(yuri.vnsvault.shared.RenpyRuntimeVersion.resolve(temp,"")),"Main and plugin agree on automatic runtime");
  check("7.4.11".equals(yuri.vnsvault.shared.RenpyRuntimeVersion.resolve(temp,"7.4.11")),"Explicit matching installed runtime is honored");
  check("8.2.3".equals(yuri.vnsvault.shared.RenpyRuntimeVersion.resolve(temp,"8.6.999")),"Invalid runtime override cannot change detected engine");

  Files.write(vc.toPath(),"# arbitrary tuple (7, 4, 5)\nversion = '8.6.2.1234'".getBytes(StandardCharsets.UTF_8));
  check("8.6.2".equals(EnginePack.detect(temp))&&EnginePack.select(EnginePack.detect(temp))==null,"Unknown executable branch never silently falls back to old script marker");
  Files.write(vc.toPath(),"# generated build only\nversion = 1234".getBytes(StandardCharsets.UTF_8));
  Files.write(ver.toPath(),"version_tuple = (8, 3, 4, 123)".getBytes(StandardCharsets.UTF_8));
  check("8.3.4".equals(EnginePack.detect(temp)),"Explicit version.py tuple used when vc_version has only build metadata");
  Files.delete(ver.toPath());
  Files.write(init.toPath(),"import os\nminimum_python = (7, 4, 9)\n# example 8.3.4\nversion = version_dict['version']".getBytes(StandardCharsets.UTF_8));
  check("7.4.5".equals(EnginePack.detect(temp)),"Unrelated tuples/comments in engine modules are not treated as version");
  Files.write(init.toPath(),"version_tuple = (7, 7, 1)".getBytes(StandardCharsets.UTF_8));
  check("7.7.1".equals(EnginePack.detect(temp)),"Literal version_tuple in engine __init__ recognized");
  Files.delete(vc.toPath());Files.delete(init.toPath());
  Files.write(v.toPath(),("\uFEFF"+"8.2.3\n").getBytes(StandardCharsets.UTF_8));
  check("8.2.3".equals(EnginePack.detect(temp)),"Script fallback supports BOM and dotted version when no engine metadata");
  check(EnginePack.select("6.99.1")==null&&EnginePack.select("8.6.2")==null,"Unbundled versions not misclassified as compatible");
  check(EnginePack.VERSIONS.length==14,"Fourteen native runtimes declared");
  for(String exact:new String[]{"7.3.5","7.5.3","7.7.1","8.3.3","8.3.4","8.3.7","8.5.0","8.5.3"})
   check(exact.equals(EnginePack.select(exact)),"Exact runtime "+exact+" preferred");
  check("8.3.7".equals(EnginePack.select("8.3.5"))&&"8.5.3".equals(EnginePack.select("8.5.1")),"Unknown patch uses newest bundled patch of same minor");
  check(EnginePack.select("7.1.3")==null&&EnginePack.splitLegacy("7.3.5")&&!EnginePack.splitLegacy("7.4.11"),"7.3.5 uses split ARM64; unsupported 7.1.3 is not mislabeled");
  File legacy=new File(temp,"7.3.5");new File(legacy,"lib").mkdirs();
  for(String name:new String[]{"private.mp3","plugin.zip"})Files.write(new File(legacy,name).toPath(),new byte[2048]);
  new File(legacy,"native-arm64-yuri-9-history-capture").createNewFile();
  for(String lib:EnginePack.SPLIT_LIBRARIES)Files.write(new File(legacy,"lib/lib"+lib+".so").toPath(),new byte[2048]);
  check(!EnginePack.ready(legacy),"Previous runtime marker forces re-extraction for live font update");
  new File(legacy,"native-arm64-yuri-10-live-font").createNewFile();
  check(EnginePack.ready(legacy),"Split 7.3.5 runtime verifies all nine libraries");
  Files.delete(new File(legacy,"lib/libmain.so").toPath());
  check(!EnginePack.ready(legacy),"Split runtime cannot start with missing native library");
  check(!yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(true,true,"mlkit"),"Live ML Kit never gates game launch");
  check(!yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(true,true,"zhiyi")&&!yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(true,true,"lingva"),"Live GGUF models never gate game launch");
  check(!yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(false,true,"mlkit")&&!yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(true,false,"mlkit")&&!yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(true,true,"index9"),"Translation disabled, saved-only, and online providers are not blocked by local model downloads");
  File outside=Files.createTempDirectory("yuri-original-game").toFile();File marker=new File(outside,"save.dat");Files.write(marker.toPath(),new byte[]{1});File link=new File(temp,"link");Files.createSymbolicLink(link.toPath(),outside.toPath());EnginePack.delete(temp);check(marker.isFile(),"Runtime cleanup never follows game symlinks");EnginePack.delete(outside);System.out.println("TOTAL NATIVE PASS: "+n);
 }
}
