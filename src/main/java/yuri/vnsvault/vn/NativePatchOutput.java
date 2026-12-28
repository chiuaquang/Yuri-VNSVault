package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.Files;
import yuri.vnsvault.shared.TranslationStorage;

/** Native file exports beside a game, with a collision-safe Downloads fallback. */
final class NativePatchOutput {
 private NativePatchOutput(){}
 static String pair(String from,String to){return "patch-"+TranslationLanguage.normalize(from,true)+"-"+TranslationLanguage.normalize(to,false);}
 static File local(Game g,String from,String to)throws IOException{
  File root=g.root().getCanonicalFile();
  if(!root.isDirectory())throw new IOException("Không tìm thấy thư mục game");
  return destination(root,"Translations/"+pair(from,to));
 }
 static File fallback(Game g,String from,String to,File downloads)throws IOException{
  if(downloads==null)throw new IOException("Không đọc được Download");
  // Allocate the public owner directory, not the old dictionary itself.
  File owner=TranslationStorage.download(downloads,g.title,g.id,from,to).getParentFile();
  return destination(owner,pair(from,to));
 }
 static File preferred(Game g,String from,String to,File downloads)throws IOException{
  try{File path=local(g,from,to);File p=path;while(!p.exists()&&p.getParentFile()!=null)p=p.getParentFile();if(p.isDirectory()&&p.canWrite())return path;}catch(IOException|SecurityException ignored){}
  return fallback(g,from,to,downloads);
 }
 static File destination(File root,String relative)throws IOException{
  String rel=ArchivePath.checked(relative,false);
  File canonical=root.getCanonicalFile();if(!canonical.equals(root.getAbsoluteFile()))throw new IOException("Thư mục bản dịch không an toàn");File f=new File(canonical,rel);
  File current=canonical;
  for(String part:rel.split("/")){current=new File(current,part);if(Files.isSymbolicLink(current.toPath()))throw new IOException("Đường dẫn bản dịch không an toàn");}
  if(!f.equals(f.getCanonicalFile())||!f.getPath().startsWith(canonical.getPath()+File.separator))throw new IOException("Đường dẫn bản dịch ngoài thư mục");
  return f;
 }
}
