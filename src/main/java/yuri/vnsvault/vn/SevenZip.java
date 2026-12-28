package yuri.vnsvault.vn;
import java.io.*;import java.util.*;import org.apache.commons.compress.archivers.sevenz.*;
final class SevenZip {
 static void extract(File archive,File dest)throws IOException{extract(archive,dest,null);}
 static void extract(File archive,File dest,char[] password)throws IOException{
  dest.mkdirs();
  try(SevenZFile z=SevenZFile.builder().setFile(archive).setPassword(password).setMaxMemoryLimitKb(384*1024).get()){
   // SevenZFile already parsed these entries from the metadata/header. This
   // sums uncompressed output lengths without opening a payload stream,
   // decompressing a solid block or seeking through the data a second time.
   long expected=0;int headerCount=0;
   for(SevenZArchiveEntry header:z.getEntries()){
    ImportProgress.check();if(++headerCount>ArchivePath.MAX_ENTRIES)throw new IOException("Quá nhiều tệp");
    if(header.isDirectory())continue;
    if(header.isAntiItem())throw new IOException("7z chứa mục xóa không được hỗ trợ");
    long size=header.getSize();if(size<0||size>ArchivePath.MAX_BYTES-expected)throw new IOException("7z quá lớn");
    expected+=size;
   }
   ImportProgress.expect(expected);
   SevenZArchiveEntry e;int count=0;long total=0;byte[] buf=new byte[FastZipGameImport.BUFFER];Set<String> names=new HashSet<>();
   while((e=z.getNextEntry())!=null){
    ImportProgress.check();if(++count>ArchivePath.MAX_ENTRIES)throw new IOException("Quá nhiều tệp");
    if(e.isDirectory()&&("./".equals(e.getName())||".".equals(e.getName())))continue;String name=ArchivePath.checked(e.getName(),false);if(!names.add(name))throw new IOException("7z chứa đường dẫn trùng");
    if(e.isDirectory()){ArchivePath.ensureDirectory(ArchivePath.destination(dest,name));continue;}
    if(e.isAntiItem())throw new IOException("7z chứa mục xóa không được hỗ trợ");
    long size=e.getSize();if(size<0||size>ArchivePath.MAX_BYTES-total)throw new IOException("7z quá lớn");
    File f=ArchivePath.newOutput(dest,name);ImportProgress.file(name);long written=0;
    try(OutputStream o=new FileOutputStream(f)){int n;while((n=z.read(buf))>0){ImportProgress.check();written+=n;total+=n;if(written>size||total>ArchivePath.MAX_BYTES)throw new IOException("7z quá lớn");o.write(buf,0,n);ImportProgress.bytes(n);}}
    if(written!=size)throw new IOException("7z dữ liệu không đầy đủ");
   }
   if(total!=expected)throw new IOException("7z dữ liệu không đầy đủ");
   ImportProgress.finish();
  }catch(InterruptedIOException e){throw e;}catch(IOException e){
   if(ArchivePasswordRequired.detected(e)||(password!=null&&String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT).matches(".*(?:crc|checksum).*")))throw new ArchivePasswordRequired(password!=null);
   throw e;
  }
 }
}
