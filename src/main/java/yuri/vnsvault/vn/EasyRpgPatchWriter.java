package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.*;
import java.util.zip.*;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;

/** Public native UTF-8 LCF binary exports. Original LCF/media/saves and the
 * private working dictionary are never changed. Yuri still mounts private PO
 * at runtime to avoid changing the encoding of the original game and saves. */
final class EasyRpgPatchWriter {
 private EasyRpgPatchWriter(){}
 private static final ExecutorService WORK=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"yuri-easy-po-export");t.setDaemon(true);return t;});
 private static final ScheduledExecutorService TIMER=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"yuri-easy-po-timer");t.setDaemon(true);return t;});
 private static final Object WRITE=new Object();
 private static final Map<String,Job> PENDING=new HashMap<>();
 private static final LinkedHashMap<String,String> STATUS=new LinkedHashMap<>();
 private static synchronized void setStatus(Game g,String from,String to,String value){STATUS.put(g.id+"|"+NativePatchOutput.pair(from,to),value);while(STATUS.size()>64)STATUS.remove(STATUS.keySet().iterator().next());}
 static String status(Game g,File dictionary,String from,String to,File downloads){return status(g,from,to);}
 static synchronized String status(Game g,String from,String to){return STATUS.getOrDefault(g.id+"|"+NativePatchOutput.pair(from,to),"");}
 private static final String MARK=".yuri-easy-lcf-";
 private static final class Job {
  final Game game;final File dictionary,downloads;final String from,to,key;
  boolean dirty=true;
  Job(Game g,File d,String from,String to,File downloads){game=g;dictionary=d;this.from=from;this.to=to;this.downloads=downloads;
   key=g.id+"|"+d.getAbsolutePath()+"|"+NativePatchOutput.pair(from,to);}
 }
 static boolean supports(Game g){return g!=null&&"RPG Maker 2000/2003".equals(g.engine);}
 // The live provider merely enqueues a small descriptor after the durable
 // dictionary merge. One worker reads the latest rows, not each old batch.
 static void request(Game g,File dictionary,String from,String to,File downloads){
  if(!supports(g)||dictionary==null||!dictionary.isFile())return;
  Job job=new Job(g,dictionary,from,to,downloads);
  synchronized(PENDING){Job existing=PENDING.get(job.key);if(existing!=null){existing.dirty=true;return;}
   PENDING.put(job.key,job);schedule(job);}
 }
 private static void schedule(Job job){TIMER.schedule(()->WORK.execute(()->drain(job)),5,TimeUnit.SECONDS);}
 private static void drain(Job job){synchronized(PENDING){job.dirty=false;}
  try{writeNow(job.game,job.dictionary,job.from,job.to,job.downloads);}catch(Exception e){android.util.Log.w("YuriEasyRPG","Cannot export native PO",e);}
  finally{synchronized(PENDING){if(job.dirty)schedule(job);else PENDING.remove(job.key);}}
 }
 static File writeNow(Game g,File dictionary,String from,String to,File downloads)throws Exception{
  try{File dir=write(g,dictionary,from,to,downloads);setStatus(g,from,to,"File game đã dịch: "+dir.getAbsolutePath());return dir;}catch(Exception e){setStatus(g,from,to,"Chưa xuất LCF: "+ProviderFailure.reason(e));throw e;}
 }
 private static File write(Game g,File dictionary,String from,String to,File downloads)throws Exception{
  if(!supports(g)||dictionary==null||!dictionary.isFile())throw new IOException("Không có từ điển EasyRPG để xuất");
  synchronized(WRITE){
   // Take the newest private snapshot only after acquiring the output lock.
   // Never hold ManualDictionary's lock while parsing games or writing files.
   Map<String,String> dict=ManualDictionary.read(dictionary);
   File scratch=Files.createTempDirectory(dictionary.getCanonicalFile().getParentFile().toPath(),".easy-lcf-").toFile();
   try{
    List<String> names=generate(g,dict,scratch);
    try{return publish(NativePatchOutput.local(g,from,to),scratch,names);}
    catch(IOException|SecurityException local){if(downloads==null)throw local;return publish(NativePatchOutput.fallback(g,from,to,downloads),scratch,names);}
   }finally{cleanup(scratch);}
  }
 }
 private static void cleanup(File scratch){File[] files=scratch.listFiles();if(files!=null)for(File f:files)f.delete();scratch.delete();}
 /** Independent public ZIP output; same native binary conversion as automatic
  * game-local exports. The runtime's Language/ PO ZIP remains private. */
 static void writeZip(Game g,Map<String,String> dict,File dest)throws Exception{
  if(!supports(g))throw new IOException("Không phải EasyRPG");
  File parent=dest.getCanonicalFile().getParentFile();File scratch=Files.createTempDirectory(parent.toPath(),".easy-lcf-").toFile();
  File tmp=null;
  try{List<String> names=generate(g,dict,scratch);tmp=File.createTempFile(".easy-lcf-",".zip",parent);
   try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(tmp))){for(String name:names){TranslationCore.checkInterrupted();out.putNextEntry(new ZipEntry(name));try(InputStream in=new FileInputStream(new File(scratch,name))){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){TranslationCore.checkInterrupted();out.write(b,0,n);}}out.closeEntry();}}
   if(!tmp.renameTo(dest))throw new IOException("Không lưu được ZIP LCF");
  }finally{if(tmp!=null)tmp.delete();cleanup(scratch);}
 }
 private static List<String> generate(Game g,Map<String,String> dict,File scratch)throws Exception{
  File root=g.root(),db=EasyRpgTranslation.db(root),lmt=null,ini=null;
  File[] children=root.listFiles();if(children==null||db==null)throw new IOException("Thiếu RPG_RT.ldb");
  for(File f:children){if(!f.isFile()||Files.isSymbolicLink(f.toPath()))continue;if(f.getName().equalsIgnoreCase("RPG_RT.lmt")){if(lmt!=null)throw new IOException("Trùng RPG_RT.lmt");lmt=f;}else if(f.getName().equalsIgnoreCase("RPG_RT.ini")){if(ini!=null)throw new IOException("Trùng RPG_RT.ini");ini=f;}}
  if(lmt==null)throw new IOException("Thiếu RPG_RT.lmt");
  List<File> sources=EasyRpgTranslation.files(root);sources.add(lmt);
  Charset charset=EasyRpgTranslation.iniCharset(root);
  if(charset==null){
   List<EasyRpgTranslation.Raw> sample=EasyRpgTranslation.read(db);
   boolean high=false;for(EasyRpgTranslation.Raw raw:sample)for(byte[] line:raw.lines)for(byte b:line)if(b<0){high=true;break;}
   if(!high)for(File f:sources){if(f.equals(db)||f.equals(lmt))continue;sample.addAll(EasyRpgTranslation.read(f));if(sample.size()>=1000)break;}
   charset=EasyRpgTranslation.guess(root,sample);
  }
  EasyLcfNative writer=new EasyLcfNative(charset,dict),verify=new EasyLcfNative(StandardCharsets.UTF_8,Collections.emptyMap());
  List<String> names=new ArrayList<>();Set<String> unique=new HashSet<>();
  for(File f:sources){
   TranslationCore.checkInterrupted();String n=f.getName(),header=f.equals(lmt)?"LcfMapTree":f.equals(db)?"LcfDataBase":"LcfMapUnit";
   if(!unique.add(n.toLowerCase(Locale.ROOT)))throw new IOException("Trùng tên dữ liệu EasyRPG: "+n);
   try{
    byte[] patched=writer.patch(EasyLcfNative.bytes(f),header);
    if(!Arrays.equals(patched,verify.patch(patched,header)))throw new IOException("LCF UTF-8 không round-trip");
    Files.write(new File(scratch,n).toPath(),patched);names.add(n);
   }catch(IOException e){throw new IOException(n+": "+e.getMessage(),e);}
  }
  String name=ini==null?"RPG_RT.ini":ini.getName();Files.write(new File(scratch,name).toPath(),EasyLcfNative.ini(ini,charset));names.add(name);
  return names;
 }
 private static File publish(File dir,File scratch,List<String> names)throws IOException{
  if(!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Không tạo được thư mục LCF");
  // Preflight every output before writing. An independently authored or
  // manually edited binary patch is not ours to replace, even in a generated folder.
  for(String name:names)validate(dir,name,new File(scratch,name));
  for(String name:names){TranslationCore.checkInterrupted();File src=new File(scratch,name);File dest=NativePatchOutput.destination(dir,name);File mark=NativePatchOutput.destination(dir,MARK+name);
   String next=hash(src);String old=validate(dir,name,src);
   if(next.equals(old))continue;
   // Persist both accepted digests before replacement. If Android stops the
   // process between the writes, the old or new complete file is still owned.
   atomic(mark,(old+"\n"+next+"\n").getBytes(StandardCharsets.UTF_8));atomic(dest,Files.readAllBytes(src.toPath()));
   atomic(mark,(next+"\n").getBytes(StandardCharsets.UTF_8));
  }
  return dir;
 }
 private static String validate(File dir,String name,File src)throws IOException{
  File dest=NativePatchOutput.destination(dir,name),mark=NativePatchOutput.destination(dir,MARK+name);
  String next=hash(src);
  if(!dest.exists())return "";
  if(!dest.isFile()||dest.length()>EasyLcfNative.MAX)throw new IOException("Tệp LCF hiện có không an toàn: "+name);
  String old=hash(dest);if(old.equals(next))return old;
  if(!mark.isFile()||mark.length()>200)throw new IOException("Giữ nguyên tệp bản dịch của người dùng: "+name);
  for(String allowed:new String(Files.readAllBytes(mark.toPath()),StandardCharsets.UTF_8).split("\\r?\\n"))if(old.equals(allowed))return old;
  throw new IOException("Giữ nguyên bản dịch đã chỉnh sửa: "+name);
 }
 private static String hash(File f)throws IOException{
  try{MessageDigest d=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
   StringBuilder out=new StringBuilder();for(byte x:d.digest())out.append(String.format(Locale.ROOT,"%02x",x&255));return out.toString();
  }catch(java.security.NoSuchAlgorithmException e){throw new IOException(e);}
 }
 private static void atomic(File dest,byte[] bytes)throws IOException{
  File tmp=File.createTempFile(".easy-write-",".tmp",dest.getParentFile());
  try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(bytes);out.getFD().sync();}TranslationCore.checkInterrupted();
   if(!tmp.renameTo(dest))throw new IOException("Không lưu được "+dest.getName());
  }finally{tmp.delete();}
 }
}
