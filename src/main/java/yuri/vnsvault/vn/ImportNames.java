package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** Allocate readable import directories atomically without overwriting existing games. */
final class ImportNames {
 static String base(String input,boolean archive){
  String s=input==null?"":input;
  if(archive)s=s.replaceFirst("(?i)\\.(zip|7z|rar|apk|cbz)$","");
  else{int slash=Math.max(s.lastIndexOf('/'),s.lastIndexOf('\\'));if(slash>=0)s=s.substring(slash+1);int colon=s.lastIndexOf(':');if(colon>=0)s=s.substring(colon+1);}
  s=FilesUtil.clean(s).replaceAll("[\\p{Cntrl}]","_").replaceFirst("[. ]+$","");
  if(s.trim().isEmpty())s="Game";
  // Keep room for collision suffixes on Android filesystems (255 UTF-8 bytes per component).
  while(s.getBytes(StandardCharsets.UTF_8).length>230)s=s.substring(0,s.offsetByCodePoints(s.length(),-1));
  return s;
 }
 static File reserve(File parent,String base)throws IOException{
  File root=parent.getCanonicalFile();
  if(!root.isDirectory()||!root.canWrite())throw new IOException("Không ghi được thư mục nhập game");
  String name;
  // The supplied name is already extension-free; do not strip a second extension.
  name=FilesUtil.clean(base==null?"Game":base).replaceAll("[\\p{Cntrl}]","_").replaceFirst("[. ]+$","");
  if(name.trim().isEmpty())name="Game";
  while(name.getBytes(StandardCharsets.UTF_8).length>230)name=name.substring(0,name.offsetByCodePoints(name.length(),-1));
  for(int i=1;i<=10000;i++){
   File dest=new File(root,i==1?name:name+" ("+i+")");
   if(dest.mkdir())return dest;
   if(!dest.exists()&&!java.nio.file.Files.isSymbolicLink(dest.toPath()))throw new IOException("Không tạo được thư mục "+dest.getName());
  }
  throw new IOException("Quá nhiều thư mục trùng tên");
 }
}
