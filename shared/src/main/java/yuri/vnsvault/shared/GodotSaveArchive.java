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
 public static final class Result {public final int files; public final long bytes; public final String scope;Result(int f,long b){this(f,b,"USERDATA");}Result(int f,long b,String s){files=f;bytes=b;scope=s;}}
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
  for(String part:parts){if(part.isEmpty()||part.equals(".")||part.equals("..")||(part.startsWith(".")&&!hiddenSaveName(part)))return false;for(int i=0;i<part.length();i++)if(Character.isISOControl(part.charAt(i)))return false;}
  return true;
 }
 /** Godot has no standard save naming convention. Recognize both individual
 * native slots and save-only directories (including numbered plural names).
 * Never walk outside user://, or export executable/assets/network/secret files. */
 private static final String SAVESTEM="(?:save(?:s|games?|data|files?|states?)?|quick[ _.-]?saves?|auto[ _.-]?saves?|slots?|checkpoints?|progress|persistent|game[ _.-]?state)";
 private static boolean hiddenSaveName(String n){return n.toLowerCase(Locale.ROOT).matches("\\.(?:save|saves|savegame|savegames|savedata|quicksaves?|autosaves?)(?:[ _-]?[0-9]{1,12})?");}
 private static boolean saveStem(String n){if(hiddenSaveName(n))n=n.substring(1);return n.matches(SAVESTEM+"(?:[0-9]{1,12}|[ _.-][a-z0-9_-]{1,48})?");}
 private static boolean slotStem(String n){if(hiddenSaveName(n))n=n.substring(1);return n.matches(SAVESTEM+"(?:[ _.-]?[0-9]{1,12}|[ _.-](?:slot|save)[ _.-]?[0-9]{1,12})");}
 private static boolean safePath(String path){
  if(!portable(path))return false;
  for(String part:path.toLowerCase(Locale.ROOT).split("/"))if(part.matches(".*(?:credential|password|oauth|auth[_ .-]|token|secret|cookie|session|account|login|keychain|certificate|private[_ .-]?key|api[_ .-]?key|access[_ .-]?key).*")||part.matches("(?:cache|caches|logs?|downloads?|temp|tmp|crash(?:es)?|shader_cache|network|https?|settings|config|preferences|browser|certs?|keys?)(?:[._ -].*)?"))return false;
  return true;
 }
 private static String basename(String p){return p.substring(p.lastIndexOf('/')+1);}
 private static String parent(String p){int i=p.lastIndexOf('/');return i<0?"":p.substring(0,i);}
 private static String stem(String n){int dot=n.lastIndexOf('.');return dot>0?n.substring(0,dot):n;}
 private static boolean inSaveGroup(String path){String p=parent(path);if(p.isEmpty())return false;for(String part:p.split("/"))if(saveStem(part))return true;return false;}
 private static boolean inSlotGroup(String path){String p=parent(path);if(p.isEmpty())return false;for(String part:p.split("/"))if(slotStem(part))return true;return false;}
 private static boolean previewPath(String path){
  if(!safePath(path))return false;String s=path.toLowerCase(Locale.ROOT),n=basename(s);
  return n.matches(".+\\.(?:png|jpe?g|webp)")&&(inSaveGroup(s)||saveStem(stem(n)));
 }
 /** Individual native state path; previews require a paired state entry. */
 public static boolean savePath(String path){
  if(!safePath(path))return false;String s=path.toLowerCase(Locale.ROOT),n=basename(s),name=stem(n);
  if(n.matches(".*\\.(?:apk|xapk|aab|exe|msi|dll|so|dylib|jar|dex|sh|bash|bat|cmd|ps1|py|pyc|js|mjs|html?|wasm|gd|gdc|gdextension|pck|zip|rar|7z|tar|gz|pem|key|crt|cer|p12|pfx|mp[34]|wav|ogg|opus|flac|webm|avi|mkv|mov|svg|png|jpe?g|gif|webp|bmp|ttf|otf|woff2?)(?:\\.bak)?"))return false;
  if(n.matches(".*\\.(?:sav|save|savegame|gamesave|slot)(?:\\.bak)?"))return true;
  if(hiddenSaveName(n)||(n.indexOf('.')<0&&saveStem(n)))return true; // Includes native extensionless Saves1, QuickSaves2, AutoSaves3.
  boolean knownData=n.matches(".+\\.(?:dat|bin|json|cfg|res|tres|xml|txt|db|sqlite|sqlite3|data)(?:\\.bak)?");
  if(knownData&&(saveStem(name)||inSaveGroup(s)))return true;
  if(slotStem(name)&&n.matches(".+\\.[a-z0-9_]{1,16}"))return true;
  // A nested save-only directory can contain an extensionless state payload.
  // A numbered slot can also have a game-specific extension; exclude known
  // executable/media/credential paths above, require a short portable extension.
  return inSaveGroup(s)&&(n.indexOf('.')<0||((saveStem(name)||inSlotGroup(s))&&n.matches(".+\\.[a-z0-9_]{1,16}")));
 }
 private static boolean pairedPreview(String preview,Collection<String> data){
  if(!previewPath(preview))return false;
  String p=preview.toLowerCase(Locale.ROOT),dir=parent(p),name=stem(basename(p));
  String composite=dir.isEmpty()?name:dir+"/"+name;
  for(String actual:data){
   String a=actual.toLowerCase(Locale.ROOT),ad=parent(a),an=basename(a);
   if(ad.equals(dir)&&(name.equals(an)||name.equals(stem(an))))return true;
   if(saveStem(name)&&a.startsWith(composite+"/"))return true;
   if(ad.equals(dir)&&slotStem(basename(dir))&&name.matches("(?:preview|thumb(?:nail)?|screenshot|cover|icon)(?:[ _.-]?[0-9]{1,6})?"))return true;
  }
  return false;
 }
 private static boolean validPreview(File f)throws IOException{
  if(!f.isFile()||f.length()<12||f.length()>32L*1024*1024)return false;
  byte[] h=new byte[12];int pos=0;
  try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){while(pos<h.length){int n=in.read(h,pos,h.length-pos);if(n<0)return false;pos+=n;}}
  String name=f.getName().toLowerCase(Locale.ROOT);
  if(name.endsWith(".png"))return (h[0]&255)==137&&h[1]==80&&h[2]==78&&h[3]==71&&h[4]==13&&h[5]==10&&h[6]==26&&h[7]==10;
  if(name.endsWith(".jpg")||name.endsWith(".jpeg"))return (h[0]&255)==255&&(h[1]&255)==216&&(h[2]&255)==255;
  return name.endsWith(".webp")&&h[0]=='R'&&h[1]=='I'&&h[2]=='F'&&h[3]=='F'&&h[8]=='W'&&h[9]=='E'&&h[10]=='B'&&h[11]=='P';
 }
 public static final class NoSaves extends IOException{
  private static final long serialVersionUID=1L;
  public final int files,groups,ignored,previews,cacheCandidates,cacheRoots,cacheGroups,cacheFiles;
  NoSaves(int files,int groups,int ignored,int previews,int cacheCandidates,int cacheRoots,int cacheGroups,int cacheFiles){super("NO_SAVES");this.files=files;this.groups=groups;this.ignored=ignored;this.previews=previews;this.cacheCandidates=cacheCandidates;this.cacheRoots=cacheRoots;this.cacheGroups=cacheGroups;this.cacheFiles=cacheFiles;}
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
 private static final class Scan {
  int files,groups,ignored;final List<String> rows=new ArrayList<>(),previews=new ArrayList<>();final Set<String> names=new HashSet<>();
  void add(List<String> list,String rel)throws IOException{if(rows.size()+previews.size()>=MAX_FILES||!names.add(rel.toLowerCase(Locale.ROOT)))throw new IOException("TOO_MANY_OR_DUPLICATE");list.add(rel);}
 }
 private static void collect(File cur,String rel,int depth,Scan scan,Budget b)throws IOException{
  if(depth>MAX_DEPTH||Files.isSymbolicLink(cur.toPath()))return;b.entry();
  if(!rel.isEmpty()&&!safePath(rel)){scan.ignored++;return;}
  if(cur.isDirectory()){
   if(!rel.isEmpty()&&saveStem(basename(rel).toLowerCase(Locale.ROOT)))scan.groups++;
   File[] a=cur.listFiles();if(a==null)throw new IOException("STORAGE");Arrays.sort(a,Comparator.comparing(File::getName));
   for(File f:a){if(Files.isSymbolicLink(f.toPath()))continue;collect(child(cur,f.getName()),rel.isEmpty()?f.getName():rel+"/"+f.getName(),depth+1,scan,b);}
  }else if(cur.isFile()){scan.files++;if(savePath(rel))scan.add(scan.rows,rel);else if(previewPath(rel))scan.add(scan.previews,rel);else scan.ignored++;}
 }

 // Only our game-scoped private cache may be considered. Existing code8 caches
 // are discoverable by exact fingerprint directory + real PCK header; new
 // launches also write a small verified source marker (no source paths).
 private static final String SCOPE_ENTRY="__yuri_godot_save_scope_v1.txt";
 private static final String SOURCE_FILE="yuri-save-origin-v1";
 private static boolean fingerprint(String fp){return fp!=null&&fp.matches("[0-9a-f]{64}");}
 public static boolean cacheHasOnlyExpectedPacks(File cache,Collection<String> expected)throws IOException{
  if(!cache.exists())return true;
  if(!cache.isDirectory()||Files.isSymbolicLink(cache.toPath()))return false;
  File[] files=cache.listFiles();if(files==null)return false;
  for(File f:files)if(!expected.contains(f.getName())||Files.isSymbolicLink(f.toPath())||!f.isFile()||!child(cache,f.getName()).equals(f))return false;
  return true;
 }
 /** Publish only an importer-owned, validated pack stage. A target with
  * any additional file/dir (including unknown saves) is never removed or
  * renamed. PCK-only repair is atomic with rollback; no recursive deletion. */
 public static void publishPackCache(File stage,File target,Collection<String> expected)throws IOException{
  if(stage==null||target==null||!stage.getParentFile().equals(target.getParentFile())||!stage.getName().startsWith("stage-")||!fingerprint(target.getName())||expected.isEmpty()||!cacheHasOnlyExpectedPacks(stage,expected))throw new IOException("INVALID_CACHE");
  File parent=target.getParentFile();if(!child(parent,stage.getName()).equals(stage)||!child(parent,target.getName()).equals(target))throw new IOException("UNSAFE_PATH");
  for(String name:expected)if(!name.toLowerCase(Locale.ROOT).endsWith(".pck")||!child(stage,name).isFile())throw new IOException("INVALID_CACHE");
  if(!target.exists()){rename(stage,target);return;}
  if(!cacheHasOnlyExpectedPacks(target,expected))throw new IOException("CACHE_HAS_GAME_DATA");
  File old=child(parent,"repair-old-"+UUID.randomUUID());
  rename(target,old);
  try{rename(stage,target);}catch(IOException e){if(!target.exists())rename(old,target);throw e;}
  // Old directory is known to have only expected PCK files. Never touch a
  // surprising entry; if cleanup cannot complete, leave the directory intact.
  try{if(cacheHasOnlyExpectedPacks(old,expected)){
   for(String name:expected){File p=child(old,name);if(p.isFile())p.delete();}
   old.delete();
  }}catch(IOException ignored){}
 }
 public interface PackVerifier{boolean valid(File pack)throws IOException;}
 private static boolean pckRoot(File dir,PackVerifier verifier)throws IOException{
  if(!dir.isDirectory()||Files.isSymbolicLink(dir.toPath()))return false;
  File[] files=dir.listFiles();if(files==null)return false;
  int visited=0;for(File f:files){if(++visited>MAX_LOCAL_ENTRIES)return false;
   if(!f.getName().toLowerCase(Locale.ROOT).endsWith(".pck")||f.length()<116||Files.isSymbolicLink(f.toPath())||!f.isFile())continue;
   try(InputStream in=Files.newInputStream(child(dir,f.getName()).toPath(),LinkOption.NOFOLLOW_LINKS)){
    if(in.read()=='G'&&in.read()=='D'&&in.read()=='P'&&in.read()=='C'&&(verifier==null||verifier.valid(f)))return true;
   }catch(IOException ignored){/* A stale or corrupt cache is not a verified source. */}
  }return false;
 }
 /** Called only after the launch plan verifies the original PCK/direct input,
  * while the exact game lease is held. Never records an absolute path. */
 public static void rememberLaunchRoot(File files,String id,String kind,String fp)throws IOException{
  if(!fingerprint(fp)||!("PACK".equals(kind)||"DIRECT".equals(kind)))throw new IOException("INVALID_GAME");
  File g=folder(game(files,id),false),root=child(child(g,"PACK".equals(kind)?"packs":"direct"),fp);
  if(!root.isDirectory()||("PACK".equals(kind)&&!pckRoot(root,null)))throw new IOException("NO_GAME");
  File marker=child(g,SOURCE_FILE),tmp=File.createTempFile("save-origin-",".tmp",g);
  try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write((kind+"\n"+fp+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));out.getFD().sync();}
   Files.move(tmp.toPath(),marker.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
  }finally{tmp.delete();}
 }
 private static String[] launchRoot(File g)throws IOException{
  File marker=child(g,SOURCE_FILE);if(!marker.isFile()||marker.length()>80)return null;
  byte[] bytes=new byte[(int)marker.length()];try(DataInputStream in=new DataInputStream(Files.newInputStream(marker.toPath(),LinkOption.NOFOLLOW_LINKS))){in.readFully(bytes);if(in.read()!=-1)return null;}
  String[] parts=new String(bytes,java.nio.charset.StandardCharsets.US_ASCII).split("\n");
  return parts.length==2&&("PACK".equals(parts[0])||"DIRECT".equals(parts[0]))&&fingerprint(parts[1])?parts:null;
 }
 private static final class Adjacent {
  final File dir;final String scope;final Scan scan;
  Adjacent(File d,String s,Scan c){dir=d;scope=s;scan=c;}
 }
 private static final class CacheScan {
  int candidates,roots,groups,files;final List<Adjacent> found=new ArrayList<>();
 }
 /** Only inspect save-shaped top-level slots or recognized save-only groups
  * within two container levels. No recursive scan of arbitrary asset trees. */
 private static void collectAdjacent(File cur,String rel,int depth,Scan scan,Budget b)throws IOException{
  if(depth>2||Files.isSymbolicLink(cur.toPath()))return;b.entry();
  if(!rel.isEmpty()&&!safePath(rel)){scan.ignored++;return;}
  if(cur.isDirectory()){
   if(!rel.isEmpty()&&saveStem(basename(rel).toLowerCase(Locale.ROOT))){collect(cur,rel,depth,scan,b);return;}
   File[] a=cur.listFiles();if(a==null)throw new IOException("STORAGE");if(a.length>MAX_LOCAL_ENTRIES)throw new IOException("TOO_MANY_FILES");Arrays.sort(a,Comparator.comparing(File::getName));
   for(File f:a){b.entry();if(Files.isSymbolicLink(f.toPath()))continue;String next=rel.isEmpty()?f.getName():rel+"/"+f.getName();
    if(f.isDirectory()&&depth<2)collectAdjacent(child(cur,f.getName()),next,depth+1,scan,b);
    else if(f.isFile()&&(savePath(next)||previewPath(next)))collect(child(cur,f.getName()),next,depth+1,scan,b);
   }
  }
 }
 private static CacheScan adjacent(File g,PackVerifier verifier)throws IOException{
  CacheScan result=new CacheScan();Budget budget=new Budget();String[] marker=launchRoot(g);
  for(String kind:new String[]{"PACK","DIRECT"}){
   File parent=child(g,"PACK".equals(kind)?"packs":"direct");if(!parent.isDirectory())continue;
   File[] a=parent.listFiles();if(a==null)throw new IOException("STORAGE");if(a.length>MAX_LOCAL_ENTRIES)throw new IOException("TOO_MANY_FILES");Arrays.sort(a,Comparator.comparing(File::getName));
   int count=0;for(File f:a){
    if(!fingerprint(f.getName())||Files.isSymbolicLink(f.toPath())||!f.isDirectory())continue;
    if(++count>32)throw new IOException("TOO_MANY_FILES");result.candidates++;
    File root=child(parent,f.getName());
    // Historical pack roots must have an actual PCK magic. Direct cache roots
    // have no PCK copy, so require a verified launch marker (no legacy guesses).
    boolean claimed=marker!=null&&kind.equals(marker[0])&&f.getName().equals(marker[1]);boolean verified="PACK".equals(kind)?claimed||pckRoot(root,verifier):claimed;
    if(!verified)continue;
    result.roots++;Scan scan=new Scan();collectAdjacent(root,"",0,scan,budget);
    result.groups+=scan.groups;result.files+=scan.rows.size();
    if(!scan.rows.isEmpty())result.found.add(new Adjacent(root,"PACK".equals(kind)?"PACK_ADJACENT":"DIRECT_ADJACENT",scan));
   }
  }return result;
 }
 /** Read-only recognized native state rows for the game-process close watcher.
  * Preview files stay in the explicit ZIP workflow; no arbitrary file list. */
 public static List<String> mirrorRows(File root,boolean adjacent)throws IOException{
  File canonical=root.getCanonicalFile();if(!canonical.equals(root)||!root.isDirectory()||Files.isSymbolicLink(root.toPath()))throw new IOException("UNSAFE_PATH");
  Scan scan=new Scan();if(adjacent)collectAdjacent(root,"",0,scan,new Budget());else collect(root,"",0,scan,new Budget());return new ArrayList<>(scan.rows);
 }
 public static File mirrorFile(File root,String rel)throws IOException{
  if(!savePath(rel)||!root.getCanonicalFile().equals(root))throw new IOException("UNSAFE_PATH");
  File f=descend(root,rel,false);if(!f.isFile())throw new IOException("NO_SAVES");return f;
 }
 public static boolean mirrorDirectory(String rel){return safePath(rel);}
 public static Result exportZip(File files,String id,File zipFile)throws IOException{return exportZip(files,id,zipFile,null);}
 public static Result exportZip(File files,String id,File zipFile,PackVerifier verifier)throws IOException{
  try(Lease lease=acquire(files,id)){
   File u=recover(files,id),source=u;String scope="USERDATA";Scan scan=new Scan();if(u.isDirectory())collect(u,"",0,scan,new Budget());
   if(scan.rows.isEmpty()){
    CacheScan cache=adjacent(u.getParentFile(),verifier);
    if(cache.found.size()>1)throw new IOException("AMBIGUOUS_SAVE_ROOTS");
    if(cache.found.isEmpty())throw new NoSaves(scan.files,scan.groups,scan.ignored,scan.previews.size(),cache.candidates,cache.roots,cache.groups,cache.files);
    Adjacent match=cache.found.get(0);source=match.dir;scope=match.scope;scan=match.scan;
   }
   List<String> rows=new ArrayList<>(scan.rows);for(String p:scan.previews)if(pairedPreview(p,scan.rows)&&validPreview(descend(source,p,false)))rows.add(p);long total=0;boolean ok=false;
   try{try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zipFile)))){if(!"USERDATA".equals(scope)){zip.putNextEntry(new ZipEntry(SCOPE_ENTRY));zip.write(("YURI_GODOT_ADJACENT_V1\n"+scope+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));zip.closeEntry();}for(String p:rows){File f=descend(source,p,false);if(!f.isFile())throw new IOException("SAVE_CHANGED");long length=f.length(),modified=f.lastModified();ZipEntry e=new ZipEntry(p);e.setTime(modified);zip.putNextEntry(e);try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){long n=copy(in,zip,MAX_BYTES-total);if(n!=length||f.length()!=length||f.lastModified()!=modified)throw new IOException("SAVE_CHANGED");total+=n;}zip.closeEntry();}}ok=true;return new Result(rows.size(),total,scope);}finally{if(!ok)zipFile.delete();}
  }
 }
 /** Input is staged locally before taking the lease; ZipFile requires the real
 * central directory, all accepted entries are regular files written by us. */
 public static Result restoreZip(File files,String id,File archive)throws IOException{
  if(!archive.isFile()||archive.length()>MAX_ARCHIVE)throw new IOException("SAVE_LIMIT");
  try(Lease lease=acquire(files,id);ZipFile zip=new ZipFile(archive)){
   // Adjacent cache export has explicit provenance. Never silently restore
   // these entries into user:// or replace the PCK directory.
   if(zip.getEntry(SCOPE_ENTRY)!=null)throw new IOException("ADJACENT_RESTORE_UNSUPPORTED");
   File u=recover(files,id),g=u.getParentFile(),old=child(g,"userdata-yuri-rollback"),stage=child(g,"userdata-yuri-stage");
   if(zip.size()<1||zip.size()>MAX_FILES)throw new IOException("SAVE_LIMIT");
   List<ZipEntry> all=new ArrayList<>();Set<String> names=new HashSet<>();List<String> data=new ArrayList<>(),previews=new ArrayList<>();long claimed=0;
   for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){ZipEntry e=it.nextElement();String n=e.getName();if(e.isDirectory()||!names.add(n.toLowerCase(Locale.ROOT))||e.getSize()<0||e.getSize()>MAX_BYTES-claimed)throw new IOException("INVALID_SAVE_ZIP");if(savePath(n))data.add(n);else if(previewPath(n))previews.add(n);else throw new IOException("INVALID_SAVE_ZIP");claimed+=e.getSize();all.add(e);}
   if(data.isEmpty())throw new IOException("INVALID_SAVE_ZIP");for(String p:previews)if(!pairedPreview(p,data))throw new IOException("INVALID_SAVE_ZIP");
   boolean swapped=false;
   try{
    if(u.exists())copyTree(u,stage,0,new Budget());else folder(stage,true);
    long total=0;for(ZipEntry e:all){File dst=descend(stage,e.getName(),true);if(dst.exists()&&!dst.isFile())throw new IOException("INVALID_SAVE_ZIP");CRC32 crc=new CRC32();long n;
     try(InputStream in=new java.util.zip.CheckedInputStream(zip.getInputStream(e),crc);FileOutputStream out=new FileOutputStream(dst)){n=copy(in,out,MAX_BYTES-total);out.getFD().sync();}
     if(n!=e.getSize()||crc.getValue()!=e.getCrc()||(previewPath(e.getName())&&!validPreview(dst)))throw new IOException("INVALID_SAVE_ZIP");total+=n;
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
