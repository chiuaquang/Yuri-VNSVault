package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;
import java.util.zip.*;

/** Seekable ZIP extraction: use the native platform inflater and central directory,
 * validate declared size and CRC, avoid copying the compressed archive first. */
final class FastZipGameImport {
 static final int BUFFER=512*1024;
 static void extract(File archive,File dest)throws IOException{
  try(ZipFile zip=new ZipFile(archive)){
   ArrayList<ZipEntry> files=new ArrayList<>();Set<String> names=new HashSet<>();long total=0;int count=0;
   Enumeration<? extends ZipEntry> entries=zip.entries();
   while(entries.hasMoreElements()){
    ImportProgress.check();ZipEntry e=entries.nextElement();
    if(++count>ArchivePath.MAX_ENTRIES)throw new IOException("ZIP có quá nhiều tệp");
    String raw=e.getName();
    if(e.isDirectory()&&(".".equals(raw)||"./".equals(raw)))continue;
    String name=ArchivePath.checked(raw,false);
    if(!names.add(name))throw new IOException("ZIP chứa đường dẫn trùng: "+name);
    File target=ArchivePath.destination(dest,name);
    if(e.isDirectory()){ArchivePath.ensureDirectory(target);continue;}
    long size=e.getSize();if(size<0||size>ArchivePath.MAX_BYTES-total)throw new IOException("ZIP quá lớn hoặc không có kích thước hợp lệ");
    total+=size;files.add(e);
   }
   if(files.isEmpty())throw new IOException("ZIP không chứa game");
   ImportProgress.expect(total);
   byte[] b=new byte[BUFFER];
   for(ZipEntry e:files){
    ImportProgress.check();String name=ArchivePath.checked(e.getName(),false);
    File target=ArchivePath.newOutput(dest,name);ImportProgress.file(name);
    CRC32 crc=new CRC32();long written=0;
    try(InputStream in=zip.getInputStream(e);OutputStream out=new FileOutputStream(target)){
     for(int n;(n=in.read(b))!=-1;){
      ImportProgress.check();written+=n;
      if(written>e.getSize())throw new IOException("ZIP vượt kích thước khai báo");
      crc.update(b,0,n);out.write(b,0,n);ImportProgress.bytes(n);
     }
    }
    if(written!=e.getSize()||e.getCrc()!=crc.getValue())throw new IOException("ZIP hỏng hoặc sai CRC: "+name);
   }
   ImportProgress.finish();
  }catch(ZipException e){if(ArchivePasswordRequired.detected(e))throw new ArchivePasswordRequired(false);throw e;}
 }
}
