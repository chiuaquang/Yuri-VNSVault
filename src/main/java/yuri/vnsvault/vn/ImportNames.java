package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.LinkOption;

/** Allocate readable import directories atomically without overwriting existing games. */
final class ImportNames {
 static String base(String input,boolean archive){
  String s=input==null?"":input;
  if(archive)s=s.replaceFirst("(?i)\\.(zip|7z|rar|apk|cbz|asar|exe)$","");
  else{int slash=Math.max(s.lastIndexOf('/'),s.lastIndexOf('\\'));if(slash>=0)s=s.substring(slash+1);int colon=s.lastIndexOf(':');if(colon>=0)s=s.substring(colon+1);}
  s=FilesUtil.clean(s).replaceAll("[\\p{Cntrl}]","_").replaceFirst("[. ]+$","");
  if(s.trim().isEmpty())s="Game";
  // Keep room for collision suffixes on Android filesystems (255 UTF-8 bytes per component).
  while(s.getBytes(StandardCharsets.UTF_8).length>230)s=s.substring(0,s.offsetByCodePoints(s.length(),-1));
  return s;
 }
 /** Rename only the newly allocated, fully extracted folder owned by this
  * import. Never touch linked games or existing destination data. */
 static File renameNew(File owned,String title)throws IOException{
  File source=owned.getCanonicalFile(),root=source.getParentFile();
  if(root==null||!source.isDirectory()||Files.isSymbolicLink(owned.toPath()))throw new IOException("Thư mục nhập không an toàn");
  String name=FilesUtil.clean(title==null?"Game":title).replaceAll("[\\p{Cntrl}]","_").replaceFirst("[. ]+$","");
  if(name.trim().isEmpty())name="Game";
  while(name.getBytes(StandardCharsets.UTF_8).length>230)name=name.substring(0,name.offsetByCodePoints(name.length(),-1));
  for(int i=1;i<=10000;i++){
   File dest=new File(root,i==1?name:name+" ("+i+")");
   if(source.equals(dest.getCanonicalFile()))return source;
   if(Files.exists(dest.toPath(),LinkOption.NOFOLLOW_LINKS))continue;
   try{return Files.move(source.toPath(),dest.toPath()).toFile();}
   catch(FileAlreadyExistsException ignored){}
  }
  throw new IOException("Quá nhiều thư mục trùng tên");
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
