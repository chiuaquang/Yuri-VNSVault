package yuri.vnsvault.vn;
import java.io.*;import java.util.*;import java.util.zip.*;import android.content.*;import android.database.Cursor;import android.net.Uri;import android.provider.DocumentsContract;import android.provider.OpenableColumns;
final class FilesUtil {
 static void copy(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[131072];int n;while((n=in.read(b))!=-1){ImportProgress.bytes(n);out.write(b,0,n);}}
 static File safe(File root,String rel)throws IOException{File r=root.getCanonicalFile(),f=new File(r,rel).getCanonicalFile();if(!f.getPath().startsWith(r.getPath()+File.separator)&&!f.equals(r))throw new IOException("Đường dẫn không an toàn");return f;}
 static String name(Context c,Uri u){try(Cursor cur=c.getContentResolver().query(u,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(cur!=null&&cur.moveToFirst())return cur.getString(0);}catch(Exception ignored){}return "Game";}
 static String clean(String s){return s.replaceAll("[\\\\/:*?\"<>|]","_").replaceAll("^\\.+", "_");}
 static void folder(Context c,Uri tree,File dest)throws Exception{String id=DocumentsContract.getTreeDocumentId(tree);folder(c,tree,id,dest,0);}
 static void folder(Context c,Uri tree,String id,File dest,int depth)throws Exception{if(depth>50)throw new IOException("Cấu trúc thư mục quá sâu");dest.mkdirs();Uri list=DocumentsContract.buildChildDocumentsUriUsingTree(tree,id);try(Cursor cur=c.getContentResolver().query(list,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE},null,null,null)){if(cur==null)throw new IOException("Không đọc được thư mục");while(cur.moveToNext()){ImportProgress.check();String childId=cur.getString(0),name=cur.getString(1),mime=cur.getString(2);File f=safe(dest,name);if(DocumentsContract.Document.MIME_TYPE_DIR.equals(mime))folder(c,tree,childId,f,depth+1);else{ImportProgress.file(name);try(InputStream in=c.getContentResolver().openInputStream(DocumentsContract.buildDocumentUriUsingTree(tree,childId));OutputStream out=new FileOutputStream(f)){if(in==null)throw new IOException("Không đọc được "+name);copyFolderFile(in,out,cur.isNull(3)?-1:cur.getLong(3));}}}}}
 static void copyFolderFile(InputStream in,OutputStream out,long expected)throws IOException{
  byte[] buffer=new byte[131072];long total=0;int count;
  while((count=in.read(buffer))!=-1){ImportProgress.check();total+=count;
   if(total>ArchivePath.MAX_BYTES||(expected>=0&&total>expected))throw new IOException("Tệp game vượt kích thước khai báo");
   out.write(buffer,0,count);ImportProgress.bytes(count);}
  if(expected>=0&&total!=expected)throw new IOException("Tệp game chưa đủ dữ liệu: "+total+" / "+expected+" byte");
 }
 static boolean apkName(String name){return name!=null&&name.toLowerCase(Locale.ROOT).endsWith(".apk");}
 static String archiveSuffix(String filename)throws IOException{
  String n=filename.toLowerCase(Locale.ROOT);
  if(n.endsWith(".zip")||n.endsWith(".cbz"))return ".zip";
  if(n.endsWith(".7z"))return ".7z";if(n.endsWith(".rar"))return ".rar";if(n.endsWith(".apk"))return ".apk";if(n.endsWith(".asar"))return ".asar";if(n.endsWith(".exe"))return ".exe";
  throw new IOException("Chỉ hỗ trợ ZIP, 7z, RAR, APK, ASAR hoặc EXE Godot nhúng");
 }
 // A user-selected SAF descriptor often represents a regular, seekable file.
 // Read it directly rather than copying multi-gigabyte archives into cache.
 static File extractArchive(Context c,Uri uri,File dest,char[] password)throws Exception {
  String suffix=archiveSuffix(name(c,uri));android.os.ParcelFileDescriptor descriptor=null;long expectedCopySize=-1;
  if(suffix.equals(".rar")){
   File source=DirectFolder.resolve(c,uri);
   if(source!=null&&source.isFile()&&source.canRead()){
    long size=source.length();if(size>ArchivePath.MAX_BYTES)throw new IOException("Tệp nhập quá lớn");
    if(size>0){if(trySeekableRar(source,dest,password))return null;expectedCopySize=size;}
   }
  }
  if(suffix.equals(".asar")){
   File source=DirectFolder.resolve(c,uri);
   if(source!=null&&source.isFile()&&source.canRead()){return Asar.copyContainer(source,Asar.companion(source),dest);}
  }
  try{
   try{descriptor=c.getContentResolver().openFileDescriptor(uri,"r");}catch(Exception unavailable){}
   if(descriptor!=null){
    long size=descriptor.getStatSize();
    File fd=new File("/proc/self/fd/"+descriptor.getFd());
    boolean seekable=false;
    if(size>0){
     if(size>ArchivePath.MAX_BYTES)throw new IOException("Tệp nhập quá lớn");
     try(FileInputStream probe=new FileInputStream(fd)){seekable=probe.getChannel().size()==size;}catch(Exception unavailable){}
    }
    if(seekable&&expectedCopySize<0){
     if(!suffix.equals(".rar"))return decodeFile(fd,suffix,dest,password);
     if(trySeekableRar(fd,dest,password))return null;
     expectedCopySize=size;
    }
   }
  }finally{if(descriptor!=null)try{descriptor.close();}catch(IOException ignored){}}
  if(expectedCopySize<0)try(Cursor cur=c.getContentResolver().query(uri,new String[]{OpenableColumns.SIZE},null,null,null)){
   if(cur!=null&&cur.moveToFirst()&&!cur.isNull(0)){long size=cur.getLong(0);if(size>0)expectedCopySize=size;}
  }catch(Exception ignored){}
  try(InputStream in=c.getContentResolver().openInputStream(uri)){
   if(in==null)throw new IOException("Không đọc được tệp game");
   // Stream ordinary ZIPs from cloud providers; only seek-only formats or
   // password-protected ZIP require a temporary copy.
   if(suffix.equals(".zip")&&password==null){phase("Đang giải nén ZIP trực tiếp");unzip(in,dest);return null;}
   ArchivePath.requireSpace(c.getCacheDir().getUsableSpace(),expectedCopySize,"sao chép tệp nén");
   File archive=File.createTempFile("game-",suffix,c.getCacheDir());
   try{
    phase("Đang đọc tệp nén từ nguồn không hỗ trợ truy cập trực tiếp");
    copyArchive(in,archive,expectedCopySize);
    phase("Đang giải nén");return decodeFile(archive,suffix,dest,password);
   }finally{archive.delete();}
  }
 }
 // Some SAF providers advertise a seekable descriptor but cannot deliver all
 // RAR metadata or payload correctly through /proc/self/fd. Retry once via a
 // newly opened stream after a header or data integrity failure.
 static boolean trySeekableRar(File archive,File dest,char[] password)throws Exception{
  String[] existing=dest.list();
  if(existing==null||existing.length!=0){decodeFile(archive,".rar",dest,password);return true;}
  // Attempt in a private subdirectory of the empty import stage. CRC can fail
  // after many valid outputs; never publish or overwrite a partial attempt.
  File attempt=java.nio.file.Files.createTempDirectory(dest.toPath(),".rar-attempt-").toFile();
  try{
   try{decodeFile(archive,".rar",attempt,password);}
   catch(ArchiveHeaderFailure|ArchiveDataFailure badSource){return false;}
   File[] output=attempt.listFiles();if(output==null)throw new IOException("Không đọc được thư mục RAR tạm");
   for(File f:output)java.nio.file.Files.move(f.toPath(),new File(dest,f.getName()).toPath());
   return true;
  }finally{removeAttempt(attempt);}
 }
 private static void removeAttempt(File attempt)throws IOException{
  java.nio.file.Files.walkFileTree(attempt.toPath(),new java.nio.file.SimpleFileVisitor<java.nio.file.Path>(){
   @Override public java.nio.file.FileVisitResult visitFile(java.nio.file.Path file,java.nio.file.attribute.BasicFileAttributes attrs)throws IOException{
    java.nio.file.Files.delete(file);return java.nio.file.FileVisitResult.CONTINUE;}
   @Override public java.nio.file.FileVisitResult postVisitDirectory(java.nio.file.Path dir,IOException error)throws IOException{
    if(error!=null)throw error;java.nio.file.Files.delete(dir);return java.nio.file.FileVisitResult.CONTINUE;}
  });
 }
 static void copyArchive(InputStream in,File archive,long expected)throws IOException{
  byte[] b=new byte[FastZipGameImport.BUFFER];long total=0;int count;
  if(expected>0)ImportProgress.expect(expected);
  try(OutputStream out=new FileOutputStream(archive)){
   while((count=in.read(b))!=-1){
    ImportProgress.bytes(count);total+=count;
    if(total>ArchivePath.MAX_BYTES)throw new IOException("Tệp nhập quá lớn");
    if(expected>0&&total>expected)throw new IOException("Nguồn RAR thay đổi kích thước trong lúc đọc; hãy chọn lại tệp.");
    out.write(b,0,count);
   }
  }
  if(expected>0&&total!=expected)throw new IOException("RAR chưa tải đầy đủ: đã đọc "+total+" / "+expected+" byte. Hãy tải lại tệp.");
  if(expected>0)ImportProgress.finish();
 }
 static void phase(String text){ImportProgress p=ImportProgress.CURRENT.get();if(p!=null)p.phase(text);}
 static void decoder(String name,File archive,File dest,char[] password,boolean acceptsPassword)throws Exception{
  try{Class<?> cls=Class.forName("yuri.vnsvault.vn."+name);
   if(acceptsPassword)cls.getDeclaredMethod("extract",File.class,File.class,char[].class).invoke(null,archive,dest,password);
   else cls.getDeclaredMethod("extract",File.class,File.class).invoke(null,archive,dest);
  }catch(java.lang.reflect.InvocationTargetException e){Throwable cause=e.getCause();if(cause instanceof Exception)throw (Exception)cause;throw new IOException("Không thể giải nén",cause);}
 }
 static boolean protectedZip(File file){try{return Boolean.TRUE.equals(Class.forName("yuri.vnsvault.vn.EncryptedZipGameImport").getDeclaredMethod("protectedArchive",File.class).invoke(null,file));}catch(Exception ignored){return false;}}
 static File decodeFile(File archive,String suffix,File dest,char[] password)throws Exception{
  phase("Đang giải nén tệp");
  if(suffix.equals(".zip")){
   if(password!=null){decoder("EncryptedZipGameImport",archive,dest,password,true);return null;}
   try{FastZipGameImport.extract(archive,dest);}catch(ArchivePasswordRequired e){throw e;}catch(ZipException e){if(protectedZip(archive))throw new ArchivePasswordRequired(false);throw e;}
  }else if(suffix.equals(".apk"))ApkGameImport.extract(archive,dest);
  else if(suffix.equals(".7z"))decoder("SevenZip",archive,dest,password,true);
  else if(suffix.equals(".asar"))return Asar.copyContainer(archive,null,dest);
  else if(suffix.equals(".rar"))decoder("RarGameImport",archive,dest,password,true);
  else if(suffix.equals(".exe")){
   phase("Đang kiểm tra PCK nhúng trong EXE Godot");
   yuri.vnsvault.shared.GodotEmbeddedPck.Pack info=yuri.vnsvault.shared.GodotEmbeddedPck.inspect(archive);
   ImportProgress.check();phase("Đang trích PCK Godot • không chạy EXE");ImportProgress.expect(info.length);
   yuri.vnsvault.shared.GodotEmbeddedPck.extract(archive,safe(dest,"game.pck"),n->{ImportProgress.check();ImportProgress.bytes(n);});
   ImportProgress.finish();
  }
  else throw new IOException("Định dạng tệp nén chưa hỗ trợ");
  return null;
 }
 static void unzip(InputStream raw,File dest)throws IOException{
  dest.mkdirs();
  try(ZipInputStream z=new ZipInputStream(new BufferedInputStream(raw,FastZipGameImport.BUFFER))){
   ZipEntry e;int count=0;long total=0;byte[] b=new byte[FastZipGameImport.BUFFER];Set<String> seen=new HashSet<>();
   while((e=z.getNextEntry())!=null){ImportProgress.check();if(++count>ArchivePath.MAX_ENTRIES)throw new IOException("Quá nhiều tệp");
    String rawName=e.getName();if(e.isDirectory()&&("./".equals(rawName)||".".equals(rawName)))continue;
    String name=ArchivePath.checked(rawName,false);if(!seen.add(name))throw new IOException("ZIP chứa đường dẫn trùng");
    if(e.isDirectory())ArchivePath.ensureDirectory(ArchivePath.destination(dest,name));
    else{ImportProgress.file(name);File f=ArchivePath.newOutput(dest,name);try(OutputStream o=new FileOutputStream(f)){int n;while((n=z.read(b))!=-1){ImportProgress.check();total+=n;if(total>ArchivePath.MAX_BYTES)throw new IOException("ZIP quá lớn");o.write(b,0,n);ImportProgress.bytes(n);}}}
    z.closeEntry();
   }
   ImportProgress.finish();
  }catch(ZipException e){if(ArchivePasswordRequired.detected(e))throw new ArchivePasswordRequired(false);throw e;}
 }
 static void zipDir(File root,File file,String prefix)throws IOException{try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(file)))){z.setLevel(0);zipVisit(root,root,z,prefix);}}
 static void zipVisit(File root,File f,ZipOutputStream z,String prefix)throws IOException{if(f.isDirectory()){File[] all=f.listFiles();if(all!=null)for(File x:all)zipVisit(root,x,z,prefix);}else{String rel=root.toURI().relativize(f.toURI()).getPath();z.putNextEntry(new ZipEntry(prefix+rel));try(InputStream in=new FileInputStream(f)){copy(in,z);}z.closeEntry();}}
 static boolean nativeSave(File f){String n=f.getName().toLowerCase(Locale.ROOT);return n.matches("save[0-9]+\\.(dat|rxdata|rvdata|rvdata2)")||n.equals("global.sav")||n.equals("gloval.sav")||n.equals("envdata")||n.equals("kidoku.dat")||n.equals("labellog.dat")||n.equals("filelog.dat");}
 static void zipNativeSaves(File root,File zip)throws IOException{try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zip)))){nativeZipVisit(root,root,z,0);}}
 static void nativeZipVisit(File root,File f,ZipOutputStream z,int depth)throws IOException{if(depth>8)return;if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)nativeZipVisit(root,x,z,depth+1);}else if(nativeSave(f)){z.putNextEntry(new ZipEntry(root.toURI().relativize(f.toURI()).getPath()));try(InputStream in=new FileInputStream(f)){copy(in,z);}z.closeEntry();}}
 static void restoreNativeSaves(File stage,File dest,File bak)throws IOException{ArrayList<File> list=new ArrayList<>();nativeCollect(stage,stage,list);for(File f:list){String rel=stage.toURI().relativize(f.toURI()).getPath();File target=safe(dest,rel);if(target.exists()){File b=safe(bak,rel);b.getParentFile().mkdirs();try(InputStream i=new FileInputStream(target);OutputStream o=new FileOutputStream(b)){copy(i,o);}}}for(File f:list){File target=safe(dest,stage.toURI().relativize(f.toURI()).getPath());target.getParentFile().mkdirs();try(InputStream i=new FileInputStream(f);OutputStream o=new FileOutputStream(target)){copy(i,o);}}}
 static void nativeCollect(File root,File f,List<File> list)throws IOException{if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)nativeCollect(root,x,list);}else if(nativeSave(f))list.add(f);else throw new IOException("ZIP chứa tệp không phải save NScripter");}
 static void remove(File f){if(f.isDirectory()){File[] a=f.listFiles();if(a!=null)for(File x:a)remove(x);}f.delete();}
}
