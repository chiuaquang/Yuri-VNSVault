package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.zip.*;

/** Native ONS/NS scripts, generated from untouched sources into a separate
 * pair directory. A script that cannot represent a translation in its
 * original encoding fails explicitly; no lossy conversion. */
final class OnsPatchWriter {
 private OnsPatchWriter(){}
 private static final Object WRITE=new Object();
 private static final ScheduledExecutorService WORK=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"yuri-ons-script-export");t.setDaemon(true);return t;});
 private static final Map<String,Job> JOBS=new HashMap<>();
 private static final LinkedHashMap<String,String> STATUS=new LinkedHashMap<>();
 private static String key(Game g,String from,String to){return g.id+"|"+NativePatchOutput.pair(from,to);}
 private static synchronized void status(Game g,String from,String to,String msg){STATUS.put(key(g,from,to),msg);while(STATUS.size()>64)STATUS.remove(STATUS.keySet().iterator().next());}
 static synchronized String status(Game g,String from,String to){return STATUS.getOrDefault(key(g,from,to),"");}
 private static final class Job {
  final Game game;final File dictionary,downloads;final String from,to,key;boolean dirty=true;
  Job(Game g,File d,String f,String t,File dl){game=g;dictionary=d;from=f;to=t;downloads=dl;key=key(g,f,t)+"|"+d.getAbsolutePath();}
 }
 static void request(Game g,File dict,String from,String to,File downloads){
  if(!g.engine.equals("NScripter")||dict==null||!dict.isFile())return;
  Job j=new Job(g,dict,from,to,downloads);synchronized(JOBS){Job old=JOBS.get(j.key);if(old!=null){old.dirty=true;return;}JOBS.put(j.key,j);schedule(j);}
 }
 private static void schedule(Job j){WORK.schedule(()->drain(j),5,TimeUnit.SECONDS);}
 private static void drain(Job j){
  synchronized(JOBS){j.dirty=false;}
  try{writeNow(j.game,j.dictionary,j.from,j.to,j.downloads);}catch(Exception ignored){}
  finally{synchronized(JOBS){if(j.dirty)schedule(j);else JOBS.remove(j.key);}}
 }
 private static List<String> generate(Game g,Map<String,String> dict,File scratch)throws Exception{
  if(!g.engine.equals("NScripter"))throw new IOException("Không phải NScripter");
  List<File> sources=OnsScript.files(g);if(sources.isEmpty())throw new IOException("Định dạng script NScripter chưa hỗ trợ xuất");
  List<String> names=new ArrayList<>();Set<String> unique=new HashSet<>();long total=0;
  for(File f:sources){
   TranslationCore.checkInterrupted();
   String n=ArchivePath.checked(f.getName(),false);
   if(!unique.add(n.toLowerCase(Locale.ROOT))||Files.isSymbolicLink(f.toPath()))throw new IOException("Script NScripter không an toàn: "+n);
   if((total+=f.length())>4L*OnsScript.MAX_FILE)throw new IOException("Script NScripter quá lớn");
   try{
    OnsScript.Result patched=OnsScript.transform(f,(t,p)->TranslationCore.valid(t,dict.get(t))?dict.get(t):t,null);
    if(patched.bytes.length>OnsScript.MAX_FILE)throw new IOException("Script đã dịch quá lớn");
    Files.write(new File(scratch,n).toPath(),patched.bytes);names.add(n);
   }catch(IOException e){throw new IOException(n+": "+e.getMessage(),e);}
  }
  return names;
 }
 private static void cleanup(File dir){File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();}
 private static File publish(File dir,File scratch,List<String> names)throws IOException{
  // Preflight every file before any write; ownership journals never claim
  // a user-modified patch. Staging happens outside the game directory.
  for(String n:names)NativePatchMetadata.prepare(dir,n,NativePatchMetadata.ONS,NativePatchMetadata.hash(new File(scratch,n)),OnsScript.MAX_FILE);
  for(String n:names){
   TranslationCore.checkInterrupted();File src=new File(scratch,n);
   NativePatchMetadata.Entry e=NativePatchMetadata.prepare(dir,n,NativePatchMetadata.ONS,NativePatchMetadata.hash(src),OnsScript.MAX_FILE);
   if(e.changed()){e.begin();e.writeOutput(Files.readAllBytes(src.toPath()));e.finish();}
  }
  return dir;
 }
 static File writeNow(Game g,File dictionary,String from,String to,File downloads)throws Exception{
  try{synchronized(WRITE){
   Map<String,String> rows=NativeExportSnapshot.read(g,dictionary,from);
   File scratch=Files.createTempDirectory(dictionary.getCanonicalFile().getParentFile().toPath(),".ons-patch-").toFile();
   try{List<String> names=generate(g,rows,scratch);File dir;
    try{dir=publish(NativePatchOutput.local(g,from,to),scratch,names);}
    catch(IOException|SecurityException e){if(downloads==null)throw e;dir=publish(NativePatchOutput.fallback(g,from,to,downloads),scratch,names);}
    status(g,from,to,names.size()+" file script • "+dir.getAbsolutePath());return dir;
   }finally{cleanup(scratch);}
  }}catch(Exception e){status(g,from,to,"Chưa xuất script: "+ProviderFailure.reason(e));throw e;}
 }
 static void writeZip(Game g,Map<String,String> rows,File dest)throws Exception{
  File parent=dest.getCanonicalFile().getParentFile(),scratch=Files.createTempDirectory(parent.toPath(),".ons-zip-").toFile();
  File tmp=null;
  try{List<String> names=generate(g,rows,scratch);tmp=File.createTempFile(".ons-",".zip",parent);
   try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(tmp))){
    for(String n:names){TranslationCore.checkInterrupted();zip.putNextEntry(new ZipEntry(n));try(InputStream in=new FileInputStream(new File(scratch,n))){TranslationCore.readChecked(in,zip);}zip.closeEntry();}
   }
   if(!tmp.renameTo(dest))throw new IOException("Không lưu được ZIP NScripter");
  }finally{if(tmp!=null)tmp.delete();cleanup(scratch);}
 }
}
