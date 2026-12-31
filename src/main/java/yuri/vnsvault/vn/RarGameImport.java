package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;
import com.github.junrar.Archive;
import com.github.junrar.ArchiveOptions;
import com.github.junrar.exception.*;
import com.github.junrar.rarfile.FileHeader;
import com.github.junrar.rarfile.HostSystem;
import com.github.junrar.rarfile.rar5.Rar5HostOS;
import com.github.junrar.volume.FileVolume;
/** Single read-only Junrar decoder for ordinary and password-protected RAR. Never follows volumes or archive links. */
final class RarGameImport {
 // Junrar rebuilds the complete header list for each extracted entry and
 // searches it twice. A single-volume game can contain tens of thousands of
 // small files. Cache the immutable list and its identity index once.
 private static final class HeaderList extends AbstractList<FileHeader> implements RandomAccess {
  private final List<FileHeader> rows;private final IdentityHashMap<FileHeader,Integer> positions=new IdentityHashMap<>();
  HeaderList(List<FileHeader> rows){this.rows=new ArrayList<>(rows);for(int i=0;i<rows.size();i++)positions.put(rows.get(i),i);}
  @Override public FileHeader get(int i){return rows.get(i);}
  @Override public int size(){return rows.size();}
  @Override public int indexOf(Object header){Integer i=positions.get(header);return i==null?rows.indexOf(header):i;}
 }
 private static final class IndexedArchive extends Archive {
  private HeaderList cached;
  IndexedArchive(File rar,ArchiveOptions options)throws IOException,RarException{
   super((a,last)->last==null?new FileVolume(a,rar):null,options);cached=new HeaderList(super.getFileHeaders());
  }
  @Override public List<FileHeader> getFileHeaders(){return cached==null?super.getFileHeaders():cached;}
 }
 static void extract(File rar,File dest,char[] password)throws IOException{
  ArchiveOptions options=ArchiveOptions.builder().password(password).maxDictionarySize(256L*1024*1024).build();
  boolean writing=false;String currentFile="";
  try(Archive archive=new IndexedArchive(rar,options)){
   if((password==null||password.length==0)&&archive.isPasswordProtected())throw new ArchivePasswordRequired(false);
   List<FileHeader> files=archive.getFileHeaders();if(files.isEmpty()){if(password!=null&&archive.isPasswordProtected())throw new ArchivePasswordRequired(true);throw new IOException("RAR không có tệp hợp lệ");}if(files.size()>ArchivePath.MAX_ENTRIES)throw new IOException("RAR quá nhiều tệp");
   long total=0;Set<String> names=new HashSet<>();
   for(FileHeader h:files){
    ImportProgress.check();if(h.isDirectory()&&("./".equals(h.getFileName())||".".equals(h.getFileName())))continue;String name=ArchivePath.checked(h.getFileName(),true);
    if(!names.add(name))throw new IOException("RAR có đường dẫn trùng");
    // Junrar can defer a broken FILE header CRC to extraction. Reject in preflight
    // so a provider-stream retry can never overwrite partially extracted files.
    if(h.isBrokenHeader())throw new CorruptHeaderException("RAR file header CRC mismatch");
    if(h.isSplitBefore()||h.isSplitAfter())throw new IOException("RAR chia nhiều phần chưa hỗ trợ nhập trực tiếp");
    boolean unix=h.getHostOS()==HostSystem.unix||h.getRar5HostOS()==Rar5HostOS.UNIX;
    int mode=h.getFileAttr()&0170000;
    if(h.getRedirection()!=null||(unix&&mode!=0&&mode!=0100000&&mode!=0040000))throw new IOException("RAR chứa liên kết hoặc loại tệp không hỗ trợ");
    if(!h.isDirectory()){
     long size=h.getFullUnpackSize();
     if(h.isUnpSizeUnknown()||size<0||size>ArchivePath.MAX_BYTES-total)throw new IOException("RAR quá lớn hoặc không khai báo kích thước");
     total+=size;
    }
   }
   ArchivePath.requireSpace(dest.getUsableSpace(),total,"giải nén RAR");
   ImportProgress.expect(total);
   writing=true;
   for(FileHeader h:files){
    ImportProgress.check();if(h.isDirectory()&&("./".equals(h.getFileName())||".".equals(h.getFileName())))continue;String name=ArchivePath.checked(h.getFileName(),true);
    if(h.isDirectory()){ArchivePath.ensureDirectory(ArchivePath.destination(dest,name));continue;}
    currentFile=name;File f=ArchivePath.newOutput(dest,name);ImportProgress.file(name);long size=h.getFullUnpackSize();final long[] written={0};
    try(OutputStream raw=new BufferedOutputStream(new FileOutputStream(f),FastZipGameImport.BUFFER)){
     OutputStream bound=new OutputStream(){
      @Override public void write(int b)throws IOException{ImportProgress.check();if(++written[0]>size)throw new IOException("RAR vượt kích thước khai báo");raw.write(b);ImportProgress.bytes(1);}
      @Override public void write(byte[] b,int offset,int length)throws IOException{ImportProgress.check();if(length>size-written[0])throw new IOException("RAR vượt kích thước khai báo");raw.write(b,offset,length);written[0]+=length;ImportProgress.bytes(length);}
     };
     archive.extractFile(h,bound);
    }
    if(written[0]!=size||f.length()!=size)throw new ArchiveDataFailure("RAR dữ liệu không đầy đủ: "+name+" ("+written[0]+"/"+size+" byte)",null);
   }
   ImportProgress.finish();
  }catch(WrongPasswordException|InitDeciphererFailedException e){throw new ArchivePasswordRequired(password!=null);}
  catch(CorruptHeaderException e){if(password!=null)throw new ArchivePasswordRequired(true);if(!writing)throw new ArchiveHeaderFailure("RAR bị lỗi header",e);throw new IOException("RAR bị lỗi header",e);}
  catch(CrcErrorException e){if(password!=null)throw new ArchivePasswordRequired(true);throw new ArchiveDataFailure("RAR bị lỗi CRC tại "+currentFile+". Dữ liệu không khớp mã kiểm tra; hãy kiểm tra tệp nén.",e);}
  catch(UnsupportedDictionarySizeException e){throw new IOException("RAR dùng từ điển nén quá lớn (giới hạn 256 MB) cho bộ nhớ Android.");}
  catch(UnsupportedRarEncryptedException e){throw new IOException("Kiểu mã hóa RAR này chưa được hỗ trợ");}
  catch(RarException e){
   for(Throwable cause=e.getCause();cause!=null;cause=cause.getCause())if(cause instanceof InterruptedIOException)throw (InterruptedIOException)cause;
   if(ArchivePasswordRequired.detected(e))throw new ArchivePasswordRequired(password!=null);
   throw new IOException("Không giải nén được RAR: tệp hỏng, chia phần hoặc vượt giới hạn bộ nhớ.");
  }
 }
}
