package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;

/** Ownership journals for native exports belong only in patch folder/Yuri.
 * Existing generated sidecars are migrated only when their digest matches
 * the current output. No arbitrary files or edited outputs are replaced. */
final class NativePatchMetadata {
 private NativePatchMetadata(){}
 static final String FOLDER="Yuri";
 static final String KS=".yuri-ks-",LCF=".yuri-easy-lcf-",ONS=".yuri-ons-";
 private static final String HASH="[0-9a-f]{64}";
 static final class Entry{
  final File output,marker;final String old,next;final boolean ambiguous;
  Entry(File o,File m,String old,String next,boolean ambiguous){output=o;marker=m;this.old=old;this.next=next;this.ambiguous=ambiguous;}
  boolean changed(){return !old.equals(next);}
  void begin()throws IOException{
   if(changed())write(marker,old+"\n"+next+"\n",false);
  }
  void verifyCurrent()throws IOException{
   if(!old.equals(current(output)))throw new IOException("Tệp bản dịch vừa thay đổi; giữ nguyên: "+output.getName());
  }
  void writeOutput(byte[] bytes)throws IOException{
   File parent=output.getParentFile();
   if(!parent.isDirectory()&&!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Không tạo được thư mục bản dịch");
   if(!output.getAbsoluteFile().equals(output.getCanonicalFile())||Files.isSymbolicLink(output.toPath()))throw new IOException("Đường dẫn bản dịch không an toàn");
   // Both journals and interrupted-write temporary files stay inside Yuri.
   // The staged file and destination are on the same patch filesystem.
   File tmp=File.createTempFile(".yuri-output-",".tmp",marker.getParentFile());
   try{
    try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}
    TranslationCore.checkInterrupted();verifyCurrent();
    if(!tmp.renameTo(output))throw new IOException("Không lưu được "+output.getName());
   }finally{tmp.delete();}
  }
  void finish()throws IOException{
   if(!next.equals(current(output)))throw new IOException("Không xác minh được tệp đã dịch: "+output.getName());
   write(marker,next+"\n",false);
  }
 }
 private static final class Marker{
  final byte[] bytes;final Set<String> digests;
  Marker(byte[] b,Set<String> d){bytes=b;digests=d;}
  boolean owns(String hash){return !hash.isEmpty()&&digests.contains(hash);}
 }
 private static Marker read(File f)throws IOException{
  if(!Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS)||f.length()>150)return null;
  byte[] bytes;try(InputStream in=Files.newInputStream(f.toPath(),StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS);ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buffer=new byte[151];int n;while((n=in.read(buffer,0,Math.min(buffer.length,151-b.size())))>0){b.write(buffer,0,n);if(b.size()>150)return null;}bytes=b.toByteArray();}String raw=new String(bytes,StandardCharsets.US_ASCII);
  if(!raw.matches(HASH+"\\r?\\n")&&!raw.matches("(?:"+HASH+")?\\r?\\n"+HASH+"\\r?\\n"))return null;
  Set<String> digests=new HashSet<>();for(String line:raw.split("\\r?\\n"))if(line.matches(HASH))digests.add(line);
  return new Marker(bytes,digests);
 }
 static File marker(File root,String relative,String prefix)throws IOException{
  String rel=ArchivePath.checked(relative,false);int slash=rel.lastIndexOf('/');
  String path=FOLDER+"/"+(slash<0?"":rel.substring(0,slash+1))+prefix+rel.substring(slash+1);
  return NativePatchOutput.destination(root,path);
 }
 static Entry prepare(File root,String relative,String prefix,String next,long max)throws IOException{
  if(!next.matches(HASH)||(!KS.equals(prefix)&&!LCF.equals(prefix)&&!ONS.equals(prefix)))throw new IOException("Dấu bản dịch không hợp lệ");
  File out=NativePatchOutput.destination(root,relative),mark=marker(root,relative,prefix);
  File legacy=new File(out.getParentFile(),prefix+out.getName());
  if(out.exists()&&(!out.isFile()||out.length()>max))throw new IOException("Tệp bản dịch hiện có không an toàn: "+out.getName());
  String old=current(out);
  Marker modern=read(mark),previous=read(legacy);
  boolean modernExists=Files.exists(mark.toPath(),LinkOption.NOFOLLOW_LINKS),legacyExists=Files.exists(legacy.toPath(),LinkOption.NOFOLLOW_LINKS);
  // The legacy name/digest is not enough on its own. Verify the actual
  // complete translated file and never replace a conflicting new journal.
  if(previous!=null&&previous.owns(old)){
   if(!modernExists){
    write(mark,new String(previous.bytes,StandardCharsets.US_ASCII),true);
    modern=read(mark);
   }
   if(modern!=null&&modern.owns(old)){
    Marker check=read(legacy);
    Marker verified=read(mark);if(check!=null&&verified!=null&&Arrays.equals(check.bytes,previous.bytes)&&old.equals(current(out))&&verified.owns(old)){
     try{Files.deleteIfExists(legacy.toPath());}catch(IOException ignored){} // keep old marker if removal fails
    }
   }
  }
  boolean ambiguous=(legacyExists&&Files.exists(legacy.toPath(),LinkOption.NOFOLLOW_LINKS))||(modernExists&&modern==null);
  if(old.equals(next))return new Entry(out,mark,old,next,ambiguous); // no claiming unmarked files
  if(modernExists&&modern==null)throw new IOException("Giữ nguyên dấu bản dịch không xác minh được: "+mark.getName());
  if(!old.isEmpty()&&(modern==null||!modern.owns(old)))throw new IOException("Giữ nguyên bản dịch đã chỉnh sửa: "+out.getName());
  return new Entry(out,mark,old,next,ambiguous);
 }
 static String current(File f)throws IOException{return f.exists()?hash(f):"";}
 static String hash(File f)throws IOException{
  if(!Files.isRegularFile(f.toPath(),LinkOption.NOFOLLOW_LINKS))throw new IOException("Tệp bản dịch không an toàn");
  try(InputStream in=new FileInputStream(f)){
   MessageDigest md=MessageDigest.getInstance("SHA-256");byte[] buf=new byte[65536];int n;
   while((n=in.read(buf))!=-1)md.update(buf,0,n);return hex(md.digest());
  }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
 }
 static String hash(String text)throws IOException{
  try{return hex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));}
  catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
 }
 private static String hex(byte[] data){StringBuilder b=new StringBuilder(64);for(byte n:data)b.append(String.format(Locale.ROOT,"%02x",n&255));return b.toString();}
 private static void write(File mark,String value,boolean createOnly)throws IOException{
  File parent=mark.getParentFile();
  if(!parent.isDirectory()&&!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Không tạo được thư mục Yuri");
  // The path was checked relative to the patch root; reject changed symlinks
  // before each journal write, and verify bytes after the durable rename.
  if(!mark.getAbsoluteFile().equals(mark.getCanonicalFile())||Files.isSymbolicLink(mark.toPath()))throw new IOException("Dấu bản dịch không an toàn");
  File temp=File.createTempFile(".yuri-journal-",".tmp",parent);
  try{
   byte[] bytes=value.getBytes(StandardCharsets.US_ASCII);
   try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);out.getFD().sync();}
   if(createOnly)Files.move(temp.toPath(),mark.toPath());
   else if(!temp.renameTo(mark))throw new IOException("Không lưu được dấu bản dịch");
   if(!Arrays.equals(bytes,Files.readAllBytes(mark.toPath())))throw new IOException("Không xác minh được dấu bản dịch");
  }finally{temp.delete();}
 }
}
