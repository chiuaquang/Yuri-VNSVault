package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Conservative RGSS saves: only known save file types/names; never serialize or run Ruby. */
final class RgssSaveBackup {
 private static final long LIMIT=512L*1024*1024;
 private static final int MAX=2048;
 private static final Set<String> SAVE_FOLDERS=new HashSet<>(Arrays.asList("save","saves","savedata","save_data"));
 static boolean allowed(String path){
  if(path==null||path.length()>512||path.contains("\\")||path.startsWith("/")||path.contains(":"))return false;
  String[] parts=path.toLowerCase(Locale.ROOT).split("/",-1);
  if(parts.length<1||parts.length>5)return false;
  if(parts.length>1&&!SAVE_FOLDERS.contains(parts[0]))return false;
  for(String p:parts)if(p.isEmpty()||p.equals(".")||p.equals("..")||p.startsWith("."))return false;
  String name=parts[parts.length-1];
  if(!name.matches(".+\\.(?:rxdata|rvdata|rvdata2|sav|cdat)"))return false;
  if(parts.length==1)return name.matches("(?:save|autosave|quicksave)[ _-]?[0-9]*\\.(?:rxdata|rvdata|rvdata2|sav|cdat)");
  return !name.matches("(?:scripts|actors|animations|armors|classes|commonevents|enemies|items|map[0-9]*|mapinfos|skills|states|system|tilesets|troops|weapons)\\.(?:rxdata|rvdata|rvdata2|cdat)");
 }
 private static String relative(File root,File f)throws IOException {
  return root.getCanonicalFile().toPath().relativize(f.getAbsoluteFile().toPath().normalize()).toString().replace(File.separatorChar,'/');
 }
 private static File checked(File root,String path)throws IOException {
  if(!allowed(path))throw new IOException("ZIP chứa tệp ngoài phạm vi save RGSS");
  File r=root.getCanonicalFile(),f=r;
  for(String part:path.split("/")){
   f=new File(f,part);
   if(Files.isSymbolicLink(f.toPath()))throw new IOException("Không hỗ trợ liên kết tượng trưng");
  }
  if(!f.getCanonicalPath().startsWith(r.getPath()+File.separator))throw new IOException("Đường dẫn save không hợp lệ");
  return f;
 }
 private static void collect(File root,File f,List<String> out,int depth)throws IOException {
  if(depth>4||Files.isSymbolicLink(f.toPath()))return;
  if(f.isDirectory()){
   if(depth==1&&!SAVE_FOLDERS.contains(f.getName().toLowerCase(Locale.ROOT)))return;
   File[] children=f.listFiles();if(children==null)throw new IOException("Không đọc được thư mục save");
   for(File child:children)collect(root,child,out,depth+1);
  }else if(f.isFile()){
   String rel=relative(root,f);if(allowed(rel)){if(out.size()>=MAX)throw new IOException("Quá nhiều save");out.add(rel);}
  }
 }
 static List<String> list(File root)throws IOException{ArrayList<String> saves=new ArrayList<>();collect(root.getCanonicalFile(),root.getCanonicalFile(),saves,0);Collections.sort(saves,String.CASE_INSENSITIVE_ORDER);return saves;}
 static void backup(File root,File zip)throws IOException {
  List<String> saves=list(root);if(saves.isEmpty())throw new IOException("Chưa tìm thấy save RGSS chuẩn. Hãy lưu game trước.");
  long size=0;
  try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zip)))){
   for(String file:saves){File f=checked(root,file);size+=f.length();if(size>LIMIT)throw new IOException("Save vượt giới hạn 512 MB");out.putNextEntry(new ZipEntry(file));try(InputStream in=new FileInputStream(f)){FilesUtil.copy(in,out);}out.closeEntry();}
  }
 }
 static void stage(InputStream raw,File stage)throws IOException{
  if(!stage.isDirectory()&&!stage.mkdirs())throw new IOException("Không tạo được thư mục tạm");
  Set<String> seen=new HashSet<>();long bytes=0;int count=0;byte[] buf=new byte[65536];
  try(ZipInputStream zip=new ZipInputStream(new BufferedInputStream(raw))){ZipEntry e;while((e=zip.getNextEntry())!=null){if(++count>MAX*2)throw new IOException("Quá nhiều mục trong ZIP");if(e.isDirectory()){zip.closeEntry();continue;}
    String name=e.getName();if(seen.size()>=MAX||!seen.add(name.toLowerCase(Locale.ROOT)))throw new IOException("Save trùng hoặc quá nhiều");
    File f=checked(stage,name);if(!f.getParentFile().isDirectory()&&!f.getParentFile().mkdirs())throw new IOException("Không tạo được thư mục save");
    try(OutputStream out=new FileOutputStream(f)){int n;while((n=zip.read(buf))!=-1){bytes+=n;if(bytes>LIMIT)throw new IOException("Save vượt giới hạn 512 MB");out.write(buf,0,n);}}zip.closeEntry();
  }}
  if(seen.isEmpty())throw new IOException("ZIP không chứa save RGSS");
 }
 private static void atomicCopy(File from,File to)throws IOException {
  if(!to.getParentFile().isDirectory()&&!to.getParentFile().mkdirs())throw new IOException("Không tạo được thư mục save");
  Path tmp=Files.createTempFile(to.getParentFile().toPath(),".yuri-save-",".tmp");
  try{Files.copy(from.toPath(),tmp,StandardCopyOption.REPLACE_EXISTING);Files.move(tmp,to.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
  finally{Files.deleteIfExists(tmp);}
 }
 static void restore(File stage,File root,File backup)throws IOException {
  List<String> entries=list(stage);if(entries.isEmpty())throw new IOException("ZIP không chứa save RGSS");
  Set<String> existed=new HashSet<>();ArrayList<String> changes=new ArrayList<>();
  // Validate and back up every existing target before touching the game.
  for(String rel:entries){File target=checked(root,rel);if(target.exists()){if(!target.isFile())throw new IOException("Tên save trùng thư mục");atomicCopy(target,checked(backup,rel));existed.add(rel);}}
  try{
   for(String rel:entries){File target=checked(root,rel);atomicCopy(checked(stage,rel),target);changes.add(rel);}
  }catch(IOException e){
   for(String rel:changes)try{File target=checked(root,rel);if(existed.contains(rel))atomicCopy(checked(backup,rel),target);else Files.deleteIfExists(target.toPath());}catch(IOException rollback){e.addSuppressed(rollback);}
   throw e;
  }
 }
}
