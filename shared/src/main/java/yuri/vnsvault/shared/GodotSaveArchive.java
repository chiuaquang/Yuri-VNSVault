package yuri.vnsvault.shared;

import java.io.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Save-only ZIP for a single Godot private user:// directory. The play process
 * and transfer provider take the same OS lease, released even on process death. */
public final class GodotSaveArchive {
 public static final long MAX_BYTES=512L*1024*1024, MAX_ARCHIVE=MAX_BYTES+16*1024*1024L;
 private static final long MAX_LOCAL=2L*1024*1024*1024;
 private static final int MAX_FILES=2048,MAX_LOCAL_ENTRIES=20000,MAX_DEPTH=16;
 public static final class Result {public final int files; public final long bytes;Result(int f,long b){files=f;bytes=b;}}
 public static boolean validId(String id){try{return id!=null&&UUID.fromString(id).toString().equals(id);}catch(IllegalArgumentException e){return false;}}
 private static File child(File base,String name)throws IOException{
  File f=new File(base,name);if(!base.equals(f.getParentFile())||Files.isSymbolicLink(f.toPath())||!f.getCanonicalFile().equals(f))throw new IOException("UNSAFE_PATH");return f;
 }
 private static File folder(File f,boolean create)throws IOException{if(create&&!f.exists()&&!f.mkdir())throw new IOException("STORAGE");if(!f.isDirectory())throw new IOException("NO_GAME");return f;}
 private static File game(File files,String id)throws IOException{if(!validId(id))throw new IOException("INVALID_GAME");return child(child(files.getCanonicalFile(),"games"),id);}
 public static final class Lease implements AutoCloseable {
  private final RandomAccessFile file;private final FileLock lock;
  Lease(RandomAccessFile f,FileLock l){file=f;lock=l;}
  @Override public void close()throws IOException{try{lock.release();}finally{file.close();}}
 }
 public static Lease acquire(File files,String id)throws IOException{
  if(!validId(id))throw new IOException("INVALID_GAME");File dir=folder(child(files.getCanonicalFile(),"godot-save-locks"),true);
  RandomAccessFile f=new RandomAccessFile(child(dir,id+".lock"),"rw");
  try{FileLock lock=f.getChannel().tryLock();if(lock==null)throw new IOException("GAME_ACTIVE");return new Lease(f,lock);}
  catch(IOException|RuntimeException e){f.close();throw new IOException("GAME_ACTIVE",e);}
 }
 private static boolean portable(String p){
  if(p==null||p.isEmpty()||p.length()>768||p.startsWith("/")||p.contains("\\")||p.contains(":"))return false;
  String[] parts=p.split("/",-1);if(parts.length>MAX_DEPTH)return false;
  for(String part:parts){if(part.isEmpty()||part.equals(".")||part.equals("..")||part.startsWith("."))return false;for(int i=0;i<part.length();i++)if(Character.isISOControl(part.charAt(i)))return false;}
  return true;
 }
 /** Godot has no standard save naming convention. Include recognizable game
 * state, reject ambiguous data and credentials/cache/download/log directories. */
 public static boolean savePath(String path){
  if(!portable(path))return false;String s=path.toLowerCase(Locale.ROOT);String[] p=s.split("/");
  for(String part:p)if(part.matches(".*(?:credential|password|oauth|auth[_ .-]|token|secret|cookie|session|account|login|keychain|certificate|private[_ .-]?key|api[_ .-]?key|access[_ .-]?key).*" )||part.matches("(?:cache|caches|logs?|downloads?|temp|tmp|crash(?:es)?|shader_cache|network|http|settings|config|preferences)(?:[._ -].*)?"))return false;
  String n=p[p.length-1];if(n.matches(".*\\.(?:sav|save|savegame|gamesave|slot)(?:\\.bak)?"))return true;
  if(n.matches("(?:save|slot|autosave|quicksave|checkpoint|progress|persistent|game[_ -]?state)[0-9_-]*"))return true;
  boolean named=s.matches(".*(?:^|[/ _.-])(?:save(?:s|game)?|autosave|quicksave|slot(?:s)?|checkpoint(?:s)?|progress|persistent|game[_ -]?state)(?:[0-9_ ./-]|$).*")||n.matches("(?:save|autosave|quicksave|slot|checkpoint|progress|persistent|gamestate)[0-9_ .-].*");
  return named&&n.matches(".+\\.(?:dat|bin|json|cfg|res|tres|xml|txt|db|sqlite|sqlite3|data)(?:\\.bak)?");
 }
 private static File descend(File base,String rel,boolean mkdirs)throws IOException{File cur=base;String[] p=rel.split("/");for(int i=0;i<p.length;i++){
   if(mkdirs&&cur.isDirectory()){File[] existing=cur.listFiles();if(existing==null)throw new IOException("STORAGE");for(File f:existing)if(f.getName().equalsIgnoreCase(p[i])&&!f.getName().equals(p[i]))throw new IOException("INVALID_SAVE_ZIP");}
   cur=child(cur,p[i]);if(mkdirs&&i<p.length-1)folder(cur,true);
  }return cur;}
 private static void delete(File f)throws IOException{if(!f.exists()&&!Files.isSymbolicLink(f.toPath()))return;if(!Files.isSymbolicLink(f.toPath())&&f.isDirectory()){File[] a=f.listFiles();if(a==null)throw new IOException("STORAGE");for(File c:a)delete(c);}if(!f.delete())throw new IOException("STORAGE");}
 private static void rename(File from,File to)throws IOException{Files.move(from.toPath(),to.toPath(),StandardCopyOption.ATOMIC_MOVE);}
 /** Must be called under the game lease before launch or save operations.
 * Recovery preserves the old tree if the process died between renames. */
 public static File recover(File files,String id)throws IOException{
  File g=folder(game(files,id),false),u=child(g,"userdata"),old=child(g,"userdata-yuri-rollback"),stage=child(g,"userdata-yuri-stage");
  if(old.exists()){if(!u.exists())rename(old,u);else delete(old);}if(stage.exists())delete(stage);return u;
 }
 public static void recoverIfPresent(File files,String id)throws IOException{if(game(files,id).exists())recover(files,id);}
 /** Import stages PCKs separately but must not recreate userdata during recovery. */
 public static void prepareUser(File files,String id)throws IOException{try(Lease lease=acquire(files,id)){folder(recover(files,id),true);}}
 private static final class Budget {long bytes;int entries;void entry()throws IOException{if(++entries>MAX_LOCAL_ENTRIES)throw new IOException("TOO_MANY_FILES");}}
 private static long copy(InputStream in,OutputStream out,long max)throws IOException{long total=0;byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(n>max-total)throw new IOException("SAVE_LIMIT");out.write(b,0,n);total+=n;}return total;}
 private static void copyTree(File src,File dst,int depth,Budget b)throws IOException{
  if(depth>MAX_DEPTH||Files.isSymbolicLink(src.toPath()))throw new IOException("UNSAFE_PATH");b.entry();
  if(src.isDirectory()){folder(dst,true);File[] a=src.listFiles();if(a==null)throw new IOException("STORAGE");for(File f:a)copyTree(child(src,f.getName()),child(dst,f.getName()),depth+1,b);}
  else if(src.isFile()){try(InputStream in=Files.newInputStream(src.toPath(),LinkOption.NOFOLLOW_LINKS);FileOutputStream out=new FileOutputStream(dst)){b.bytes+=copy(in,out,MAX_LOCAL-b.bytes);out.getFD().sync();}}
  else throw new IOException("UNSAFE_PATH");
 }
 private static void collect(File base,File cur,String rel,int depth,List<String> out,Budget b,Set<String> names)throws IOException{
  if(depth>MAX_DEPTH)return;if(Files.isSymbolicLink(cur.toPath()))return;b.entry();
  if(!rel.isEmpty()&&!portable(rel))return;
  if(cur.isDirectory()){File[] a=cur.listFiles();if(a==null)throw new IOException("STORAGE");Arrays.sort(a,Comparator.comparing(File::getName));for(File f:a){if(Files.isSymbolicLink(f.toPath()))continue;collect(base,child(cur,f.getName()),rel.isEmpty()?f.getName():rel+"/"+f.getName(),depth+1,out,b,names);}}
  else if(cur.isFile()&&savePath(rel)){if(out.size()>=MAX_FILES||!names.add(rel.toLowerCase(Locale.ROOT)))throw new IOException("TOO_MANY_OR_DUPLICATE");out.add(rel);}
 }
 public static Result exportZip(File files,String id,File zipFile)throws IOException{
  try(Lease lease=acquire(files,id)){File u=recover(files,id);if(!u.isDirectory())throw new IOException("NO_SAVES");List<String> rows=new ArrayList<>();collect(u,u,"",0,rows,new Budget(),new HashSet<>());if(rows.isEmpty())throw new IOException("NO_SAVES");long total=0;boolean ok=false;
   try{try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zipFile)))){for(String p:rows){File f=descend(u,p,false);if(!f.isFile())throw new IOException("SAVE_CHANGED");long length=f.length(),modified=f.lastModified();ZipEntry e=new ZipEntry(p);e.setTime(modified);zip.putNextEntry(e);try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){long n=copy(in,zip,MAX_BYTES-total);if(n!=length||f.length()!=length||f.lastModified()!=modified)throw new IOException("SAVE_CHANGED");total+=n;}zip.closeEntry();}}ok=true;return new Result(rows.size(),total);}finally{if(!ok)zipFile.delete();}
  }
 }
 /** Input is staged locally before taking the lease; ZipFile requires the real
 * central directory, all accepted entries are regular files written by us. */
 public static Result restoreZip(File files,String id,File archive)throws IOException{
  if(!archive.isFile()||archive.length()>MAX_ARCHIVE)throw new IOException("SAVE_LIMIT");
  try(Lease lease=acquire(files,id);ZipFile zip=new ZipFile(archive)){
   File u=recover(files,id),g=u.getParentFile(),old=child(g,"userdata-yuri-rollback"),stage=child(g,"userdata-yuri-stage");
   if(zip.size()<1||zip.size()>MAX_FILES)throw new IOException("SAVE_LIMIT");
   List<ZipEntry> all=new ArrayList<>();Set<String> names=new HashSet<>();long claimed=0;
   for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){ZipEntry e=it.nextElement();String n=e.getName();if(e.isDirectory()||!savePath(n)||!names.add(n.toLowerCase(Locale.ROOT))||e.getSize()<0||e.getSize()>MAX_BYTES-claimed)throw new IOException("INVALID_SAVE_ZIP");claimed+=e.getSize();all.add(e);}
   boolean swapped=false;
   try{
    if(u.exists())copyTree(u,stage,0,new Budget());else folder(stage,true);
    long total=0;for(ZipEntry e:all){File dst=descend(stage,e.getName(),true);if(dst.exists()&&!dst.isFile())throw new IOException("INVALID_SAVE_ZIP");CRC32 crc=new CRC32();long n;
     try(InputStream in=new java.util.zip.CheckedInputStream(zip.getInputStream(e),crc);FileOutputStream out=new FileOutputStream(dst)){n=copy(in,out,MAX_BYTES-total);out.getFD().sync();}
     if(n!=e.getSize()||crc.getValue()!=e.getCrc())throw new IOException("INVALID_SAVE_ZIP");total+=n;
    }
    if(u.exists())rename(u,old);try{rename(stage,u);swapped=true;}catch(IOException e){if(old.exists()&&!u.exists())rename(old,u);throw e;}
    // Restore is already committed. Cleanup failure must not report a false rollback.
    if(old.exists())try{delete(old);}catch(IOException ignored){}return new Result(all.size(),total);
   }finally{if(!swapped&&stage.exists())try{delete(stage);}catch(IOException ignored){}}
  }
 }
 public static void stageInput(InputStream in,File f)throws IOException{try(FileOutputStream out=new FileOutputStream(f)){copy(in,out,MAX_ARCHIVE);out.getFD().sync();}}
 private GodotSaveArchive(){}
}
