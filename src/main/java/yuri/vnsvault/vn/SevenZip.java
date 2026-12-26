package yuri.vnsvault.vn;
import java.io.*;import org.apache.commons.compress.archivers.sevenz.*;
final class SevenZip {
 static void extract(File archive,File dest)throws IOException{dest.mkdirs();try(SevenZFile z=new SevenZFile(archive)){SevenZArchiveEntry e;int count=0;long total=0;byte[] buf=new byte[131072];while((e=z.getNextEntry())!=null){ImportProgress.check();if(++count>250000)throw new IOException("Quá nhiều tệp");if(e.getName()==null||e.getName().startsWith("/")||e.getName().contains("\\"))throw new IOException("Đường dẫn 7z không an toàn");File f=FilesUtil.safe(dest,e.getName());if(e.isDirectory()){f.mkdirs();continue;}ImportProgress.file(e.getName());f.getParentFile().mkdirs();try(OutputStream o=new FileOutputStream(f)){int n;while((n=z.read(buf))>0){ImportProgress.bytes(n);total+=n;if(total>64L*1024*1024*1024)throw new IOException("7z quá lớn");o.write(buf,0,n);}}}}}
}
