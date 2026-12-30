package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** WOLF's independent runtime stores WCS slots and game-created overlay files.
 * Do not treat its WCS slots as Windows .sav files or touch original game data. */
final class WolfSave {
 private static final long MAX_SLOT=16L*1024*1024,MAX_OVERLAY=1024L*1024,MAX_TOTAL=512L*1024*1024;
 private static final int MAX_FILES=2048;
 static boolean slotName(String p){return p.matches("[0-9]{1,20}\\.wcs");}
 static boolean overlayName(String p){
  if(!p.startsWith("files/")||p.length()>768||p.contains("\\")||p.contains(":"))return false;
  String[] parts=p.split("/",-1);if(parts.length>9)return false;
  for(String part:parts){if(part.isEmpty()||part.startsWith("."))return false;for(int i=0;i<part.length();i++)if(Character.isISOControl(part.charAt(i)))return false;}
  return true;
 }
 static boolean validSlot(File f)throws IOException {
  long length=f.length();if(length<16||length>MAX_SLOT||!slotName(f.getName()))return false;
  try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(f)))){
   if(in.readInt()!=0x57435301)return false; // WCS version one, little-endian checksum follows
   int checksum=Integer.reverseBytes(in.readInt());
   long hash=0xcbf29ce484222325L,keyHash=hash;
   byte[] sizeBytes=new byte[4];in.readFully(sizeBytes);
   long keySize=0;for(int i=0;i<4;i++){keySize|=(long)(sizeBytes[i]&255)<<(8*i);hash=(hash^(sizeBytes[i]&255))*0x100000001b3L;}
   if(keySize<1||keySize>1024||keySize>length-12)return false;
   for(long i=0;i<keySize;i++){int b=in.read();if(b<0)return false;hash=(hash^b)*0x100000001b3L;keyHash=(keyHash^b)*0x100000001b3L;}
   if(!f.getName().equals(Long.toUnsignedString(keyHash)+".wcs"))return false;
   byte[] block=new byte[16384];long read=12+keySize;int n;while((n=in.read(block))!=-1){read+=n;if(read>length)return false;for(int i=0;i<n;i++)hash=(hash^(block[i]&255))*0x100000001b3L;}
   return read==length&&(int)hash==checksum;
  }catch(EOFException e){return false;}
 }
 static boolean accept(String path,File f)throws IOException{
  if(Files.isSymbolicLink(f.toPath())||!f.isFile())return false;
  if(slotName(path)){if(!validSlot(f))throw new IOException("Save WOLF sai định dạng hoặc checksum. Không xuất bản sao thiếu slot.");return true;}
  if(overlayName(path)){if(f.length()>MAX_OVERLAY)throw new IOException("Tệp lưu WOLF vượt giới hạn; không xuất bản sao thiếu dữ liệu.");return true;}
  return false;
 }
 /** Same-private-volume transactional restore. Caller must hold the game lock. */
 static void restore(InputStream input,File saveDir,File stage)throws IOException {
  if(!stage.mkdirs())throw new IOException("Không tạo được thư mục tạm WOLF");
  if(Files.isSymbolicLink(saveDir.toPath())||!stage.getCanonicalFile().getParentFile().equals(saveDir.getCanonicalFile().getParentFile()))throw new IOException("Thư mục save WOLF không an toàn");
  long total=0;int count=0,entries=0;Set<String> names=new HashSet<>();
  try(ZipInputStream zip=new ZipInputStream(input)){
   ZipEntry e;byte[] buf=new byte[65536];
   while((e=zip.getNextEntry())!=null){
    String name=e.getName();if(++entries>4096)throw new IOException("ZIP WOLF có quá nhiều tệp");
    if(e.isDirectory()){if(!name.endsWith("/")||!(name.equals("files/")||overlayName(name.substring(0,name.length()-1))))throw new IOException("Thư mục ZIP WOLF không hợp lệ");if(zip.read()!=-1)throw new IOException("Thư mục ZIP WOLF chứa dữ liệu");zip.closeEntry();continue;}
    final boolean slot=slotName(name);if(!slot&&!overlayName(name)||!names.add(name.toLowerCase(Locale.ROOT))||++count>MAX_FILES)throw new IOException("ZIP không phải bản save WOLF của Yuri");
    long max=slot?MAX_SLOT:MAX_OVERLAY,size=0;File target=new File(stage,name);if(!target.getCanonicalPath().startsWith(stage.getCanonicalPath()+File.separator))throw new IOException("Đường dẫn ZIP WOLF không hợp lệ");
    if(!target.getParentFile().mkdirs()&&!target.getParentFile().isDirectory())throw new IOException("Không tạo được thư mục tạm");
    try(OutputStream out=Files.newOutputStream(target.toPath(),StandardOpenOption.CREATE_NEW)){
     int n;while((n=zip.read(buf))!=-1){size+=n;total+=n;if(size>max||total>MAX_TOTAL)throw new IOException("ZIP save WOLF quá lớn");out.write(buf,0,n);}
    }
    if(!accept(name,target))throw new IOException("Save WOLF sai định dạng hoặc checksum");
    zip.closeEntry();
   }
  }
  if(count==0)throw new IOException("ZIP không chứa save WOLF của Yuri");
  File backup=new File(saveDir.getParentFile(),saveDir.getName()+".wolf-bak-"+UUID.randomUUID());
  boolean old=saveDir.exists();if(old&&!saveDir.isDirectory())throw new IOException("Thư mục save WOLF không hợp lệ");
  if(old)Files.move(saveDir.toPath(),backup.toPath(),StandardCopyOption.ATOMIC_MOVE);
  try { Files.move(stage.toPath(),saveDir.toPath(),StandardCopyOption.ATOMIC_MOVE); }
  catch(IOException err){if(old)try{Files.move(backup.toPath(),saveDir.toPath(),StandardCopyOption.ATOMIC_MOVE);}catch(IOException rollback){err.addSuppressed(rollback);}throw err;}
 }
}
