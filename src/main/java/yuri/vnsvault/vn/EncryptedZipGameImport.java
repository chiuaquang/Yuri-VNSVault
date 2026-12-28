package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;
import net.lingala.zip4j.ZipFile;
import net.lingala.zip4j.model.FileHeader;
import net.lingala.zip4j.exception.ZipException;
/** Zip4j handles standard ZipCrypto and AES only with the supplied password. */
final class EncryptedZipGameImport {
 static boolean protectedArchive(File archive)throws IOException{try(ZipFile z=new ZipFile(archive)){return z.isEncrypted();}}
 static void extract(File archive,File dest,char[] password)throws IOException{
  if(password==null||password.length==0)throw new ArchivePasswordRequired(false);
  try(ZipFile z=new ZipFile(archive,password)){
   if(z.isSplitArchive())throw new IOException("ZIP chia nhiều phần chưa hỗ trợ nhập trực tiếp");
   List<FileHeader> headers=z.getFileHeaders();if(headers.size()>ArchivePath.MAX_ENTRIES)throw new IOException("ZIP quá nhiều tệp");
   long total=0;Set<String> names=new HashSet<>();
   for(FileHeader h:headers){
    ImportProgress.check();String raw=h.getFileName();if(h.isDirectory()&&("./".equals(raw)||".".equals(raw)))continue;
    String n=ArchivePath.checked(raw,false);if(!names.add(n))throw new IOException("ZIP có đường dẫn trùng");
    byte[] attr=h.getExternalFileAttributes();
    int mode=attr!=null&&attr.length>=4?(((attr[3]&255)<<8)|(attr[2]&255))&0170000:0;
    if(mode!=0&&mode!=0100000&&mode!=0040000)throw new IOException("ZIP chứa liên kết hoặc loại tệp không hỗ trợ");
    if(!h.isDirectory()){long size=h.getUncompressedSize();if(size<0||size>ArchivePath.MAX_BYTES-total)throw new IOException("ZIP quá lớn");total+=size;}
   }
   ImportProgress.expect(total);byte[] bytes=new byte[FastZipGameImport.BUFFER];
   for(FileHeader h:headers){
    ImportProgress.check();String raw=h.getFileName();if(h.isDirectory()&&("./".equals(raw)||".".equals(raw)))continue;
    String n=ArchivePath.checked(raw,false);
    if(h.isDirectory()){ArchivePath.ensureDirectory(ArchivePath.destination(dest,n));continue;}
    File f=ArchivePath.newOutput(dest,n);ImportProgress.file(n);long count=0;
    try(InputStream in=z.getInputStream(h);OutputStream out=new FileOutputStream(f)){
     for(int k;(k=in.read(bytes))!=-1;){ImportProgress.check();count+=k;if(count>h.getUncompressedSize())throw new IOException("ZIP vượt kích thước khai báo");out.write(bytes,0,k);ImportProgress.bytes(k);}
    }
    if(count!=h.getUncompressedSize())throw new IOException("ZIP dữ liệu không đầy đủ");
   }
   ImportProgress.finish();
  }catch(ZipException e){
   if(e.getType()==ZipException.Type.WRONG_PASSWORD||e.getType()==ZipException.Type.CHECKSUM_MISMATCH)throw new ArchivePasswordRequired(true);
   if(e.getType()==ZipException.Type.UNSUPPORTED_ENCRYPTION)throw new IOException("Kiểu mã hóa ZIP này chưa được hỗ trợ");
   if(ArchivePasswordRequired.detected(e))throw new ArchivePasswordRequired(true);
   throw new IOException("Không thể đọc ZIP có mật khẩu. Tệp có thể bị hỏng.");
  }
 }
}
