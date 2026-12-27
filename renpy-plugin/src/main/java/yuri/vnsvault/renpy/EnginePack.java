package yuri.vnsvault.renpy;

import android.content.Context;
import java.io.*;
import java.util.*;
import java.util.regex.*;
import java.util.zip.*;

/** Native ARM64 engines bundled with this plugin. Extract the selected engine only once. */
public final class EnginePack {
 public static final String[] VERSIONS={"7.4.11","7.5.3","7.7.1","7.8.4","8.0.3","8.1.3","8.2.3","8.3.3","8.3.4","8.3.7","8.4.1","8.5.0","8.5.3"};
 private static final String FORMAT="native-arm64-yuri-9-history-capture";
 private static final Pattern TUPLE=Pattern.compile("(?:\\(|\\[)\\s*(\\d+)\\s*,\\s*(\\d+)\\s*,\\s*(\\d+)"),DOTS=Pattern.compile("\\b([678])\\.(\\d+)\\.(\\d+)\\b");
 static String detect(File root){
  for(String rel:new String[]{"game/script_version.txt","renpy/vc_version.py","renpy/__init__.py","renpy/version.py"}){
   File f=new File(root,rel);if(!f.isFile()||f.length()>256*1024)continue;
   try(FileInputStream in=new FileInputStream(f)){byte[] b=new byte[(int)f.length()];int pos=0,n;while(pos<b.length&&(n=in.read(b,pos,b.length-pos))>0)pos+=n;String s=new String(b,0,pos,java.nio.charset.StandardCharsets.UTF_8);Matcher m=TUPLE.matcher(s);if(m.find()){String v=m.group(1)+"."+m.group(2)+"."+m.group(3);if(Arrays.asList("6","7","8").contains(m.group(1)))return v;}m=DOTS.matcher(s);if(m.find())return m.group(1)+"."+m.group(2)+"."+m.group(3);}catch(IOException ignored){}
  }return "";
 }
 public static boolean official(String version){return Arrays.asList("7.5.3","7.7.1","8.3.3","8.3.4","8.5.0").contains(version);}
 public static boolean legacy(String version){return "7.4.11".equals(version)||"7.8.4".equals(version)||"8.0.3".equals(version);}
 static String select(String wanted){
  if(wanted==null||wanted.isEmpty())return "8.5.3";
  if(Arrays.asList(VERSIONS).contains(wanted))return wanted;
  String[] p=wanted.split("\\.");if(p.length<2)return null;
  String best=null;int latest=-1;for(String v:VERSIONS)if(v.startsWith(p[0]+"."+p[1]+".")){
   int patch=Integer.parseInt(v.substring(v.lastIndexOf('.')+1));if(patch>latest){latest=patch;best=v;}
  }
  return best;
 }
 static File dir(Context c,String version){return new File(new File(c.getFilesDir(),"engines"),version);}
 static boolean ready(File d){return new File(d,"private.mp3").length()>1024&&new File(d,"plugin.zip").length()>1024&&new File(d,"lib/librenpython.so").length()>1024&&new File(d,FORMAT).isFile();}
 static synchronized File prepare(Context c,String version)throws IOException{
  if(!Arrays.asList(VERSIONS).contains(version))throw new IOException("Engine không hợp lệ");
  File dest=dir(c,version);if(ready(dest))return dest;
  File base=dest.getParentFile();base.mkdirs();File stage=new File(base,".stage-"+UUID.randomUUID());stage.mkdirs();
  Set<String> expected=new HashSet<>(Arrays.asList("private.mp3","plugin.zip","lib/librenpython.so","version.txt","yuri-live-v1"));if("7.8.4".equals(version))expected.add("lib/librencompat.so");
  try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(c.getAssets().open("engines/"+version+".zip")))){
   ZipEntry e;byte[] buf=new byte[131072];long total=0;
   while((e=z.getNextEntry())!=null){String n=e.getName();if(e.isDirectory()||!expected.remove(n))throw new IOException("Gói runtime không hợp lệ");File f=new File(stage,n);f.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(f)){int count;while((count=z.read(buf))!=-1){total+=count;if(total>150L*1024*1024)throw new IOException("Gói runtime quá lớn");out.write(buf,0,count);}}z.closeEntry();}
   if(!expected.isEmpty())throw new IOException("Gói runtime thiếu tệp");new File(stage,FORMAT).createNewFile();if(!ready(stage))throw new IOException("Runtime chưa hoàn chỉnh");
   File lib=new File(stage,"lib/librenpython.so");lib.setReadable(true,true);lib.setExecutable(true,true);lib.setReadOnly();File compat=new File(stage,"lib/librencompat.so");if(compat.isFile()){compat.setExecutable(true,true);compat.setReadOnly();}
   if(dest.exists())delete(dest);if(!stage.renameTo(dest))throw new IOException("Không thể lưu engine");
   return dest;
  }finally{if(stage.exists())delete(stage);}
 }
 static void delete(File f){if(java.nio.file.Files.isSymbolicLink(f.toPath())){f.delete();return;}if(f.isDirectory()){File[] all=f.listFiles();if(all!=null)for(File x:all)delete(x);}f.delete();}
}
