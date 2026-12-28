package yuri.vnsvault.renpy;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Native ARM64 engines bundled with this plugin. Extract the selected engine only once. */
public final class EnginePack {
 public static final String[] VERSIONS=yuri.vnsvault.shared.RenpyRuntimeVersion.VERSIONS.clone();
 private static final String FORMAT="native-arm64-yuri-13-live2d-atlas-performance";
 static String engineVersion(File root){return yuri.vnsvault.shared.RenpyRuntimeVersion.engineVersion(root);}
 static String scriptVersion(File root){return yuri.vnsvault.shared.RenpyRuntimeVersion.scriptVersion(root);}
 static String detect(File root){return yuri.vnsvault.shared.RenpyRuntimeVersion.detect(root);}
 public static boolean official(String version){return Arrays.asList("7.5.3","7.6.3","7.7.1","7.7.3","7.8.7","8.3.3","8.3.4","8.5.0").contains(version);}
 public static boolean splitLegacy(String version){return yuri.vnsvault.shared.RenpyRuntimeVersion.splitLegacy(version);}
 public static final String[] SPLIT_LIBRARIES={"png16","SDL2","SDL2_image","SDL2_ttf","SDL2_gfx","SDL2_mixer","python2.7","pymodules","main"};
 public static boolean legacy(String version){return splitLegacy(version)||"7.4.11".equals(version)||"7.8.4".equals(version)||"8.0.3".equals(version);}
 static String select(String wanted){return yuri.vnsvault.shared.RenpyRuntimeVersion.select(wanted);}
 static File dir(Context c,String version){return new File(new File(c.getFilesDir(),"engines"),version);}
 static boolean ready(File d){
  if(new File(d,"private.mp3").length()<=1024||new File(d,"plugin.zip").length()<=1024||!new File(d,FORMAT).isFile())return false;
  if(splitLegacy(d.getName())){for(String lib:SPLIT_LIBRARIES)if(new File(d,"lib/lib"+lib+".so").length()<=1024)return false;return true;}
  return new File(d,"lib/librenpython.so").length()>1024;
 }
 static synchronized File prepare(Context c,String version)throws IOException{
  if(!Arrays.asList(VERSIONS).contains(version))throw new IOException("Engine không hợp lệ");
  File dest=dir(c,version);if(ready(dest))return dest;
  File base=dest.getParentFile();base.mkdirs();File stage=new File(base,".stage-"+UUID.randomUUID());stage.mkdirs();
  Set<String> expected=new HashSet<>(Arrays.asList("private.mp3","plugin.zip","lib/librenpython.so","version.txt","yuri-live-v1"));if("7.8.4".equals(version))expected.add("lib/librencompat.so");
  if(splitLegacy(version)){expected.remove("lib/librenpython.so");for(String lib:SPLIT_LIBRARIES)expected.add("lib/lib"+lib+".so");}
  try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(c.getAssets().open("engines/"+version+".zip")))){
   ZipEntry e;byte[] buf=new byte[131072];long total=0;
   while((e=z.getNextEntry())!=null){String n=e.getName();if(e.isDirectory()||!expected.remove(n))throw new IOException("Gói runtime không hợp lệ");File f=new File(stage,n);f.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(f)){int count;while((count=z.read(buf))!=-1){total+=count;if(total>150L*1024*1024)throw new IOException("Gói runtime quá lớn");out.write(buf,0,count);}}z.closeEntry();}
   if(!expected.isEmpty())throw new IOException("Gói runtime thiếu tệp");new File(stage,FORMAT).createNewFile();if(!new File(stage,"private.mp3").isFile()||!new File(stage,"plugin.zip").isFile())throw new IOException("Runtime chưa hoàn chỉnh");
   File[] libs=new File(stage,"lib").listFiles();if(libs==null)throw new IOException("Runtime thiếu thư viện");
   for(File lib:libs){if(lib.length()<=1024)throw new IOException("Thư viện không hợp lệ: "+lib.getName());lib.setReadable(true,true);lib.setExecutable(true,true);lib.setReadOnly();}
   if(dest.exists())delete(dest);if(!stage.renameTo(dest))throw new IOException("Không thể lưu engine");
   if(!ready(dest))throw new IOException("Runtime chưa hoàn chỉnh");return dest;
  }finally{if(stage.exists())delete(stage);}
 }
 static void delete(File f){if(java.nio.file.Files.isSymbolicLink(f.toPath())){f.delete();return;}if(f.isDirectory()){File[] all=f.listFiles();if(all!=null)for(File x:all)delete(x);}f.delete();}
}
