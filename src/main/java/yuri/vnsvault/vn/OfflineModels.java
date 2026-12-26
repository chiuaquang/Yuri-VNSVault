package yuri.vnsvault.vn;

import android.content.Context;
import android.os.Environment;
import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.function.BooleanSupplier;

/** Author-published quantized weights, validated before use. Never download implicitly. */
final class OfflineModels {
 static final class Spec {
  final String id,label,repo,revision,name,sha; final long bytes;
  Spec(String id,String label,String repo,String revision,String name,String sha,long bytes){this.id=id;this.label=label;this.repo=repo;this.revision=revision;this.name=name;this.sha=sha;this.bytes=bytes;}
  String url(){return "https://huggingface.co/"+repo+"/resolve/"+revision+"/"+name;}
  String page(){return "https://huggingface.co/"+repo;}
 }
 static final Spec ZHIYI=new Spec("zhiyi","Zhiyi Translator 0.5B Q4_K_M","zhiyi-ime/zhiyi-ime-translator-0.5B","53ff7739f2a7fe42e1c9edbcbd99328a7d01cabc","zhiyi-mt-v5-1209-Q4_K_M.gguf","01878421f9511514ef3ef0c5bf523bf1e5f643e580d7d444580cd6f2c8c915dd",321517856L);
 static final Spec LINGVA=new Spec("lingva","Lingva Buslik 0.8B Q4_0","alekringtonnn-ai/lingva-buslik-0.8b","508bcdac4523f1a95b6d84a972999884b5e5aa11","lingva-buslik-0.8b.Q4_0.gguf","33deed2822f799de4d15bb03bea1ac40efa7d663d9239ee54cc7f65f5ab92917",547543232L);
 static Spec get(String id){return ZHIYI.id.equals(id)?ZHIYI:LINGVA.id.equals(id)?LINGVA:null;}
 static File directory(){return new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),"Yuri VNSVault/Offline Models");}
 static File file(Spec s){return new File(directory(),s.name);}
 static boolean supported(Spec s,String source,String target){
  if(s==null||source.equals(target)||"auto".equals(source))return false;
  Set<String> allowed=s==ZHIYI?new HashSet<>(Arrays.asList("en","vi","ja","ko","zh-CN","zh-TW","fr","de","es","ru")):new HashSet<>(Arrays.asList("vi","en","ja","zh-CN","zh-TW","ko","th","id","fr","de","es","ru","it","ar","hi","ms","nl","pl"));
  return allowed.contains(source)&&allowed.contains(target)&&!(s==LINGVA&&"zh-TW".equals(target));
 }
 static void checkPair(Spec s,String source,String target)throws ProviderFailure{
  if(!supported(s,source,target))throw new ProviderFailure("Chọn cặp ngôn ngữ cụ thể được model hỗ trợ (ví dụ Anh → Việt); không tự nhận diện với model ngoại tuyến.",true);
 }
 interface Progress {void update(String phase,long done,long total);}
 private static final Map<String,String> verified=new HashMap<>();
 private static String stamp(File f)throws IOException{return f.getCanonicalPath()+":"+f.lastModified()+":"+f.length();}
 static boolean hasFile(Spec s){return file(s).isFile();}
 static synchronized void delete(Spec s)throws IOException{
  File f=file(s);deleteFile(directory(),f);verified.remove(s.id);
 }
 static void deleteFile(File directory,File file)throws IOException{
  if(!directory.getCanonicalFile().equals(file.getCanonicalFile().getParentFile())||java.nio.file.Files.isSymbolicLink(file.toPath()))throw new IOException("Đường dẫn model không hợp lệ");
  if(file.exists()&&(!file.isFile()||!file.delete()))throw new IOException("Không thể xóa file model");
 }
 static boolean present(Spec s){return file(s).isFile()&&file(s).length()==s.bytes;}
 static synchronized void verify(Spec s,BooleanSupplier stop,Progress p)throws Exception{
  File f=file(s);if(!f.isFile()||f.length()!=s.bytes)throw new ProviderFailure("Thiếu hoặc sai kích thước "+s.name+". Tải/kiểm tra trong Cài đặt → Models.",true);
  String before=stamp(f);if(before.equals(verified.get(s.id)))return;
  MessageDigest digest=MessageDigest.getInstance("SHA-256");long n=0;
  try(InputStream in=new BufferedInputStream(new FileInputStream(f))){byte[] b=new byte[128*1024];int r;while((r=in.read(b))!=-1){cancel(stop);digest.update(b,0,r);n+=r;if(p!=null)p.update("Kiểm tra SHA-256",n,s.bytes);}}
  if(!before.equals(stamp(f))||!hex(digest.digest()).equals(s.sha))throw new ProviderFailure("Model không khớp SHA-256 của tác giả. Thay file chính xác trong Offline Models.",true);
  verified.put(s.id,before);
 }
 static void cancel(BooleanSupplier stop)throws InterruptedIOException{if(Thread.currentThread().isInterrupted()||stop.getAsBoolean())throw new InterruptedIOException("Đã hủy");}
 static String hex(byte[] b){StringBuilder x=new StringBuilder();for(byte v:b)x.append(String.format(Locale.ROOT,"%02x",v&255));return x.toString();}
 /** Cancellable bounded streaming download. Existing good file is not replaced until full checksum passes. */
 static synchronized void download(Spec s,BooleanSupplier stop,Progress p)throws Exception{
  File dir=directory();GameFolders.prepare(dir);File dest=file(s);
  if(dest.isFile()&&dest.length()==s.bytes)try{verify(s,stop,p);return;}catch(ProviderFailure ignored){}
  if(dir.getUsableSpace()<s.bytes+20*1024*1024L)throw new IOException("Không đủ dung lượng trống");
  File part=new File(dir,s.name+".part");MessageDigest digest=MessageDigest.getInstance("SHA-256");
  HttpURLConnection h=null;boolean success=false;try{
   URL url=new URL(s.url());
   for(int i=0;i<8;i++){
    cancel(stop);if(!"https".equals(url.getProtocol()))throw new IOException("Liên kết tải không phải HTTPS");
    h=(HttpURLConnection)url.openConnection();h.setConnectTimeout(15000);h.setReadTimeout(15000);h.setInstanceFollowRedirects(false);h.setRequestProperty("Accept-Encoding","identity");
    int status=h.getResponseCode();if(status>=300&&status<400){String next=h.getHeaderField("Location");h.disconnect();h=null;if(next==null)throw new IOException("Thiếu địa chỉ chuyển hướng");url=new URL(url,next);continue;}
    if(status!=200)throw new IOException("Tải model HTTP "+status);break;
   }
   if(h==null||h.getResponseCode()!=200)throw new IOException("Quá nhiều chuyển hướng");
   long length=h.getContentLengthLong();if(length>=0&&length!=s.bytes)throw new IOException("Sai kích thước model");
   long done=0;try(InputStream in=h.getInputStream();FileOutputStream out=new FileOutputStream(part)){byte[] b=new byte[128*1024];int n;while((n=in.read(b))!=-1){cancel(stop);done+=n;if(done>s.bytes)throw new IOException("Model lớn hơn dự kiến");out.write(b,0,n);digest.update(b,0,n);p.update("Đang tải",done,s.bytes);}out.getFD().sync();}
   cancel(stop);if(done!=s.bytes||!hex(digest.digest()).equals(s.sha))throw new IOException("Sai SHA-256/kích thước; file tải chưa được sử dụng");
   java.nio.file.Files.move(part.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING,java.nio.file.StandardCopyOption.ATOMIC_MOVE);
   verified.put(s.id,stamp(dest));success=true;
  }finally{if(h!=null)h.disconnect();if(!success)part.delete();}
 }
}
