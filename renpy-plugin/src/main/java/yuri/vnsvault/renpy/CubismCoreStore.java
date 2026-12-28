package yuri.vnsvault.renpy;

import android.content.Context;
import android.net.Uri;
import android.system.Os;
import android.system.OsConstants;
import java.io.*;
import java.nio.file.*;
import yuri.vnsvault.shared.CubismCoreFile;
import yuri.vnsvault.shared.CubismSdkDiscovery;

/** User-selected official SDK only, local private slots. No native code loaded
 * during installation; no game or save files touched. */
public final class CubismCoreStore {
 private CubismCoreStore(){}
 private static File slot(Context c,String name)throws IOException{
  if(!CubismCoreFile.LEGACY.equals(name)&&!CubismCoreFile.MODERN.equals(name))throw new IOException("Nhóm Core không hợp lệ");
  File base=new File(c.getFilesDir(),"live2d-core").getCanonicalFile(),dir=new File(base,name).getCanonicalFile();
  if(!base.equals(dir.getParentFile()))throw new IOException("Thư mục Core không hợp lệ");
  File f=new File(dir,CubismCoreFile.NAME).getCanonicalFile();
  if(!dir.equals(f.getParentFile()))throw new IOException("Đường dẫn Core không hợp lệ");
  return f;
 }
 private static long pageSize(){try{return Os.sysconf(OsConstants._SC_PAGESIZE);}catch(Exception e){return 4096;}}
 public static CubismCoreFile.Info installed(Context c,String name){
  try{File f=slot(c,name);if(!f.isFile())return null;CubismCoreFile.Info i=CubismCoreFile.inspect(f);return i.supports(name)?i:null;}catch(Exception e){return null;}
 }
 public static String pathFor(Context c,String runtime){
  if("7.3.5".equals(runtime))return "";
  String name=CubismCoreFile.slot(runtime);
  try{File f=slot(c,name);if(!f.isFile())return "";CubismCoreFile.Info i=CubismCoreFile.inspect(f);
   if(!i.supports(name)||pageSize()>4096&&!i.page16)return "";
   return f.getAbsolutePath();
  }catch(Exception e){return "";}
 }
 public static String missingReason(Context c,String runtime){
  if("7.3.5".equals(runtime))return "Runtime 7.3.5 không tích hợp Live2D";
  String name=CubismCoreFile.slot(runtime);CubismCoreFile.Info info=installed(c,name);
  if(info!=null&&pageSize()>4096&&!info.page16)return "Cubism Core không hỗ trợ trang nhớ 16 KB của thiết bị. Hãy nhập bản tương thích chính thức.";
  return CubismCoreFile.MODERN.equals(name)?"Thiếu Core mới (Cubism 5.3 trở lên). Mở Plugin Renpy → Live2D Core, nhập SDK Native chính thức.":"Thiếu Core cũ (Cubism 4 Native R6_2 hoặc bản có API cũ). Mở Plugin Renpy → Live2D Core, nhập SDK Native chính thức.";
 }
 private static void commit(Context c,String name,File checked,CubismCoreFile.Info expected)throws Exception{
  CubismCoreFile.Info previous=installed(c,name);if(previous!=null&&previous.sha256.equals(expected.sha256))return;
  File dest=slot(c,name),dir=dest.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục Core");
  File temp=File.createTempFile("cubism-",".tmp",dir);
  try{
   CubismCoreFile.copyBounded(new FileInputStream(checked),temp,CubismCoreFile.MAX_CORE);
   CubismCoreFile.Info info=CubismCoreFile.inspect(temp);
   if(!expected.sha256.equals(info.sha256)||!info.supports(name))throw new IOException("Core thay đổi trong khi nhập");
   if(!temp.setReadable(true,true)||!temp.setExecutable(true,true)||!temp.setReadOnly())throw new IOException("Không đặt được quyền Core chỉ đọc");
   try{Files.move(temp.toPath(),dest.toPath(),StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);}
   catch(AtomicMoveNotSupportedException e){throw new IOException("Không thể cập nhật Core an toàn",e);}
  }finally{temp.delete();}
 }
 public static synchronized CubismCoreFile.Info importSdk(Context c,Uri uri)throws Exception{
  return importStream(c,c.getContentResolver().openInputStream(uri),null);
 }
 public static synchronized CubismCoreFile.Info importDownloaded(Context c,File download,CubismSdkDiscovery.Candidate candidate,String requiredSlot)throws Exception{
  return importStream(c,candidate.open(download),requiredSlot);
 }
 private static CubismCoreFile.Info importStream(Context c,InputStream in,String requiredSlot)throws Exception{
  File base=c.getCacheDir(),zip=null,core=null;
  try(InputStream selected=in){
   zip=File.createTempFile("cubism-sdk-",".zip",base);
   core=File.createTempFile("cubism-core-",".so",base);
   CubismCoreFile.copyBounded(selected,zip,CubismCoreFile.MAX_ARCHIVE);
   CubismCoreFile.Info info=CubismCoreFile.extract(zip,core);
   if(requiredSlot!=null&&!info.supports(requiredSlot))throw new IOException("SDK không có API "+(CubismCoreFile.MODERN.equals(requiredSlot)?"mới":"cũ")+" cần cho runtime này. Chọn bản SDK phù hợp.");
   if(pageSize()>4096&&!info.page16)throw new IOException("Core này không hỗ trợ trang nhớ 16 KB; không thay thế Core cũ");
   if(info.legacy)commit(c,CubismCoreFile.LEGACY,core,info);
   if(info.modern)commit(c,CubismCoreFile.MODERN,core,info);
   return info;
  }finally{if(zip!=null)zip.delete();if(core!=null)core.delete();}
 }
}
