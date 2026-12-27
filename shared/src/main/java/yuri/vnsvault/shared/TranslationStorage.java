package yuri.vnsvault.shared;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Locale;
/** User-visible copies; app-private dictionaries remain the authoritative fallback. */
public final class TranslationStorage {
 private TranslationStorage(){}
 private static String code(String s){if(s==null||!s.matches("[A-Za-z]{2,8}(?:-[A-Za-z]{2,8})?"))throw new IllegalArgumentException("Invalid language");return s;}
 private static String filename(String from,String to){return "yuri-"+code(from)+"-"+code(to)+".json";}
 private static File beneath(File root,File f)throws IOException{File canonical=root.getCanonicalFile(),x=f.getCanonicalFile();if(!x.getPath().startsWith(canonical.getPath()+File.separator))throw new IOException("Thư mục bản dịch nằm ngoài phạm vi game");return x;}
 public static File renpy(File root,String from,String to)throws IOException{
  File game=beneath(root,new File(root,"game"));if(!game.isDirectory())throw new IOException("Không tìm thấy thư mục game Ren’Py");
  String target=code(to);File dir=beneath(game,new File(game,"tl/"+("vi".equals(target)?"vietnamese":"yuri-"+target.toLowerCase(Locale.ROOT))));
  return beneath(dir,new File(dir,filename(from,to)));
 }
 /** Keep RPG Maker dictionaries and exported patch data beside the user's
  * actual game, independent of which volume/folder it lives in. */
 public static File rpg(File gameRoot,String from,String to)throws IOException{
  if(gameRoot==null||!gameRoot.isDirectory())throw new IOException("Không tìm thấy thư mục game RPG Maker");
  File dir=beneath(gameRoot,new File(gameRoot,"Translations"));
  return beneath(dir,new File(dir,filename(from,to)));
 }
 private static final String OWNER=".yuri-game-id";
 private static void checkId(String id)throws IOException{if(id==null||!id.matches("[A-Za-z0-9-]{1,56}"))throw new IOException("Game ID không hợp lệ");}
 private static String legacyTitle(String title){
  String safe=title==null?"Game":title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").replaceAll("^\\.+","_").trim();
  if(safe.isEmpty())safe="Game";return safe.length()>80?safe.substring(0,80):safe;
 }
 private static String cleanTitle(String title){
  String safe=title==null?"Game":title.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").replaceAll("^\\.+","_").trim().replaceFirst("[. ]+$","");
  if(safe.isEmpty())safe="Game";
  // Android shared-storage names have a 255-byte limit. Allow room for
  // a human-readable collision suffix, never the game's internal ID.
  while(safe.getBytes(StandardCharsets.UTF_8).length>230)safe=safe.substring(0,safe.offsetByCodePoints(safe.length(),-1));
  return safe;
 }
 private static File translationsRoot(File base)throws IOException{return beneath(base,new File(base,"Yuri VNSVault/Translations"));}
 private static boolean owns(File dir,String id){
  try{
   if(!dir.isDirectory()||Files.isSymbolicLink(dir.toPath()))return false;
   File mark=new File(dir,OWNER);
   if(!mark.isFile()||Files.isSymbolicLink(mark.toPath())||mark.length()>56)return false;
   return id.equals(new String(Files.readAllBytes(mark.toPath()),StandardCharsets.UTF_8));
  }catch(IOException|SecurityException ignored){return false;}
 }
 private static File ownedDirectory(File root,String title,String id,File excluded)throws IOException{
  // Find the existing owned directory even if a lower-numbered collision
  // was deleted or the user changed the game's title. Prefer current title.
  File exact=new File(root,title);
  if(!exact.equals(excluded)&&owns(exact,id))return beneath(root,exact);
  File[] entries=root.listFiles(File::isDirectory);
  if(entries==null)return null;
  Arrays.sort(entries,Comparator.comparing(File::getName));
  for(File entry:entries)if(!entry.equals(excluded)&&entry.getName().startsWith(title+" (")&&owns(entry,id))return beneath(root,entry);
  for(File entry:entries)if(!entry.equals(excluded)&&owns(entry,id))return beneath(root,entry);
  return null;
 }
 private static File oldDirectory(File root,String title,String id){return new File(root,legacyTitle(title)+"-"+id.substring(0,Math.min(8,id.length())));}
 private static boolean hasLegacyPayload(File dir){
  File[] entries=dir.listFiles();if(entries==null)return false;
  for(File f:entries){
   if(Files.isSymbolicLink(f.toPath()))continue;
   String n=f.getName();
   if(f.isFile()&&n.startsWith("yuri-")&&n.endsWith(".json"))return true;
   if(f.isDirectory()&&n.startsWith("patch-")&&(new File(f,"data").isDirectory()||new File(f,"www/data").isDirectory()))return true;
  }
  return false;
 }
 /** A title may have been edited after a previous export. Match a
  * unique recognized legacy ID suffix only inside the app export root. */
 private static File findLegacy(File root,String title,String id){
  File exact=oldDirectory(root,title,id);
  if(exact.exists()||Files.isSymbolicLink(exact.toPath()))return exact;
  String suffix="-"+id.substring(0,Math.min(8,id.length()));
  File found=null;File[] dirs=root.listFiles(File::isDirectory);
  if(dirs!=null)for(File candidate:dirs){
   if(!candidate.getName().endsWith(suffix)||Files.isSymbolicLink(candidate.toPath())||!hasLegacyPayload(candidate))continue;
   File mark=new File(candidate,OWNER);
   if(Files.exists(mark.toPath(),LinkOption.NOFOLLOW_LINKS)&&!owns(candidate,id))continue;
   if(found!=null)return exact; // ambiguous: leave both untouched
   found=candidate;
  }
  return found==null?exact:found;
 }
 /** Migrate only recognized old app exports, without replacing another
  * folder. Renaming within one parent keeps JSON, patch files and user
  * edits intact. The marker is written before the move for crash recovery. */
 public static synchronized boolean migrateLegacy(File base,String title,String id)throws IOException{
  checkId(id);File root=translationsRoot(base),old=findLegacy(root,title,id);
  if(!old.isDirectory()||Files.isSymbolicLink(old.toPath())||!hasLegacyPayload(old))return false;
  if(ownedDirectory(root,cleanTitle(title),id,old)!=null)return false; // both versions exist: preserve both
  File mark=new File(old,OWNER);
  if(Files.exists(mark.toPath(),LinkOption.NOFOLLOW_LINKS)&&!owns(old,id))return false;
  if(!owns(old,id))Files.write(mark.toPath(),id.getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
  String safe=cleanTitle(title);
  for(int i=1;i<=10000;i++){
   File dest=new File(root,i==1?safe:safe+" ("+i+")");
   if(Files.exists(dest.toPath(),LinkOption.NOFOLLOW_LINKS))continue;
   try{Files.move(old.toPath(),dest.toPath());return true;}
   catch(FileAlreadyExistsException ignored){}
  }
  throw new IOException("Quá nhiều thư mục bản dịch trùng tên");
 }
 /** Move a recognized app-owned old export tree as one directory when
  * the game is on the same filesystem. Never replace existing game-local
  * files or remove old data on a failed/cross-volume move. */
 public static synchronized boolean relocateRpgPublic(File base,File gameRoot,String title,String id)throws IOException{
  checkId(id);File target=rpg(gameRoot,"en","vi").getParentFile();
  if(Files.exists(target.toPath(),LinkOption.NOFOLLOW_LINKS)||!gameRoot.canWrite())return false;
  File root=translationsRoot(base);if(!root.isDirectory())return false;
  try{migrateLegacy(base,title,id);}catch(IOException|SecurityException ignored){}
  File source=ownedDirectory(root,cleanTitle(title),id,null);
  if(source==null||!hasLegacyPayload(source)||!owns(source,id))return false;
  if(!Files.getFileStore(source.toPath()).equals(Files.getFileStore(target.getParentFile().toPath())))return false;
  try{Files.move(source.toPath(),target.toPath());return true;}
  catch(FileAlreadyExistsException ignored){return false;}
 }
 public static synchronized boolean relocateRenpyPair(File base,File gameRoot,String title,String id,String from,String to)throws IOException{
  File target=renpy(gameRoot,from,to);
  if(Files.exists(target.toPath(),LinkOption.NOFOLLOW_LINKS)||!gameRoot.canWrite())return false;
  File old=downloadExisting(base,title,id,from,to);
  if(!old.isFile()||!owns(old.getParentFile(),id)||Files.isSymbolicLink(old.toPath()))return false;
  File parent=target.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs()&&!parent.isDirectory())return false;
  if(!Files.getFileStore(old.toPath()).equals(Files.getFileStore(parent.toPath())))return false;
  try{Files.move(old.toPath(),target.toPath());return true;}
  catch(FileAlreadyExistsException ignored){return false;}
 }
 /** Allocate only on exports. Existing unowned directories are never
  * claimed, renamed, or overwritten. The hidden marker separates games
  * with identical display titles and is not part of the public name. */
 public static synchronized File download(File base,String title,String id,String from,String to)throws IOException{
  checkId(id);String name=filename(from,to),safe=cleanTitle(title);
  File root=translationsRoot(base);
  if(!root.isDirectory()&&!root.mkdirs()&&!root.isDirectory())throw new IOException("Không tạo được thư mục Translations");
  File old=findLegacy(root,title,id);
  try{migrateLegacy(base,title,id);}catch(IOException|SecurityException ignored){}
  File dir=ownedDirectory(root,safe,id,old);
  if(dir==null){
   for(int i=1;i<=10000;i++){
    File candidate=new File(root,i==1?safe:safe+" ("+i+")");
    if(candidate.mkdir()){
     try{
      Files.write(new File(candidate,OWNER).toPath(),id.getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE);
      dir=beneath(root,candidate);break;
     }catch(IOException e){candidate.delete();throw e;}
    }
    if(owns(candidate,id)){dir=beneath(root,candidate);break;}
    if(!candidate.exists()&&!Files.isSymbolicLink(candidate.toPath()))throw new IOException("Không tạo được thư mục bản dịch");
   }
  }
  if(dir==null)throw new IOException("Quá nhiều game trùng tên");
  return beneath(dir,new File(dir,name));
 }
 /** Prefer the clean location. Migrate old app exports when safe;
  * otherwise keep the old copy available without overwriting it. */
 public static synchronized File downloadExisting(File base,String title,String id,String from,String to)throws IOException{
  checkId(id);String name=filename(from,to);File root=translationsRoot(base);
  File old=findLegacy(root,title,id);
  try{migrateLegacy(base,title,id);}catch(IOException|SecurityException ignored){}
  File dir=ownedDirectory(root,cleanTitle(title),id,old);
  File clean=dir==null?null:beneath(dir,new File(dir,name));
  if(clean!=null&&clean.isFile())return clean;
  if(!Files.isSymbolicLink(old.toPath())&&(!Files.exists(new File(old,OWNER).toPath(),LinkOption.NOFOLLOW_LINKS)||owns(old,id))){
   File legacy=beneath(beneath(root,old),new File(old,name));
   if(legacy.isFile()||clean==null)return legacy;
  }
  if(clean!=null)return clean;
  throw new IOException("Thư mục bản dịch cũ không an toàn");
 }
 public static void write(File dest,String json)throws IOException{
  if(dest==null)throw new IOException("Không có thư mục bản dịch");
  final long limit=32L*1024*1024;
  // UTF-8 is never shorter than the UTF-16 code-unit count, including
  // surrogate pairs. Reject obvious overflow without allocating byte arrays.
  if(json.length()>limit)throw new IOException("Bản dịch quá lớn (giới hạn từ điển 32 MB).");
  File parent=dest.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Không tạo được thư mục bản dịch");
  File temp=File.createTempFile(".yuri-",".tmp",parent);
  try{
   try(FileOutputStream out=new FileOutputStream(temp);
       Writer writer=new OutputStreamWriter(new FilterOutputStream(out){
        long count;
        private void limit(int n)throws IOException{if(n>limit-count)throw new IOException("Bản dịch quá lớn (giới hạn từ điển 32 MB).");count+=n;}
        public void write(int b)throws IOException{limit(1);out.write(b);}
        public void write(byte[] b,int offset,int n)throws IOException{limit(n);out.write(b,offset,n);}
       },StandardCharsets.UTF_8)){
    for(int offset=0;offset<json.length();){int n=Math.min(16384,json.length()-offset);writer.write(json,offset,n);offset+=n;}writer.flush();out.getFD().sync();
   }
   if(!temp.renameTo(dest))throw new IOException("Không ghi được JSON");
  }finally{temp.delete();}
 }
}
