package yuri.vnsvault.vn;
import java.io.*;import java.nio.file.*;import java.util.*;
public final class NativeSavePolicyTest {
 static int pass=0;static void check(boolean b){if(!b)throw new AssertionError("check "+pass);pass++;}
 static File save(Path dir,String name,int extra)throws Exception{
  byte[] data={11,'L','c','f','S','a','v','e','D','a','t','a',(byte)extra};Path out=dir.resolve(name);Files.write(out,data);return out.toFile();
 }
 public static void main(String[] args)throws Exception {
  Path dir=Files.createTempDirectory("easy-native-save-test");
  try{
   File first=save(dir,"Save01.lsd",1),second=save(dir,"Save02.LSD",2);
   check(EasyRpgNative.saveSlot(first.getName()));check(EasyRpgNative.saveSlot(second.getName()));check(!EasyRpgNative.saveSlot("../Save01.lsd"));check(!EasyRpgNative.saveSlot("Save01.exe"));
   check(EasyRpgNative.saveHeader(first));check(!EasyRpgNative.validNativeSave(first));
   File complete=dir.resolve("Complete.bin").toFile();Files.write(complete.toPath(),new byte[]{11,'L','c','f','S','a','v','e','D','a','t','a',101,1,0,104,1,0,109,1,0,111,1,0});check(EasyRpgNative.validNativeSave(complete));
   Files.write(complete.toPath(),Arrays.copyOf(Files.readAllBytes(complete.toPath()),23));check(!EasyRpgNative.validNativeSave(complete));
   File broken=dir.resolve("Save03.lsd").toFile();Files.write(broken.toPath(),new byte[13]);check(!EasyRpgNative.saveHeader(broken));
   Files.createSymbolicLink(dir.resolve("Save04.lsd"),first.toPath());
   Map<String,File> rows=EasyRpgNative.saveFiles(dir.toFile());check(rows.size()==2);check(rows.containsKey("save02.lsd"));
   File zip=dir.resolve("baseline.zip").toFile();EasyRpgNative.zipSaves(zip,rows.values());
   Map<String,String> baseline=EasyRpgNative.baseline(zip);check(baseline.size()==2);check(baseline.get("save01.lsd").equals(EasyRpgNative.digest(first)));
   save(dir,"Save01.lsd",3);check(!baseline.get("save01.lsd").equals(EasyRpgNative.digest(first)));check(baseline.get("save02.lsd").equals(EasyRpgNative.digest(second)));
   save(dir,"SAVE02.lsd",4);try{EasyRpgNative.saveFiles(dir.toFile());throw new AssertionError("duplicate accepted");}catch(IOException good){pass++;}
   try{EasyRpgNative.baseline(dir.resolve("missing.zip").toFile());throw new AssertionError("missing baseline accepted");}catch(IOException good){pass++;}
   System.out.println("EasyRPG native save policies: "+pass+" checks");
  }finally{try(java.util.stream.Stream<Path> walk=Files.walk(dir)){for(Path f:walk.sorted(Comparator.reverseOrder()).toList())Files.deleteIfExists(f);}}
 }
}
