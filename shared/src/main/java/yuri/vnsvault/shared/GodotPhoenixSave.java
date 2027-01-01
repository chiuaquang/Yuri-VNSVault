package yuri.vnsvault.shared;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
import java.nio.charset.StandardCharsets;
/** Phoenixes' verified Android save convention (not a general external-storage scan).
 * Only this companion's own Documents/Phonexies and exactly one registered
 * Phoenixes.pck project UUID. Scope-specific ZIPs never restore into user://. */
public final class GodotPhoenixSave {
 public static final String SCOPE="EXTERNAL_PHOENIXES";
 private static final String ENTRY="__yuri_godot_save_scope_v1.txt",MARKER="YURI_GODOT_ADJACENT_V1\n"+SCOPE+"\n",JOURNAL="phoenix-restore-v1";
 private static final long MAX=512L*1024*1024,ONE=128L*1024*1024,PREVIEW=4L*1024*1024;
 private static final int MAX_ROWS=2048,MAX_GAMES=4096;
 private static final String GROUP="(?i)(?:Saves|QuickSaves|AutoSaves)",SLOT="(?i)(?:Saves?|QuickSaves?|AutoSaves?)[ _-]?[0-9]{1,12}";
 private static File child(File base,String n)throws IOException{
  if(n==null||n.isEmpty()||n.equals(".")||n.equals("..")||n.contains("/")||n.contains("\\")||n.contains(":")||n.indexOf('\n')>=0||n.indexOf('\r')>=0)throw new IOException("UNSAFE_PATH");
  File f=new File(base,n);if(!f.getCanonicalFile().equals(f)||Files.isSymbolicLink(f.toPath()))throw new IOException("UNSAFE_PATH");return f;
 }
 private static File game(File files,String id)throws IOException{
  if(!GodotSaveArchive.validId(id))throw new IOException("INVALID_GAME");return child(child(files.getCanonicalFile(),"games"),id);
 }
 private static boolean currentProject(File g)throws IOException{
  File marker=child(g,"yuri-save-origin-v1");if(!marker.isFile()||marker.length()>100)return false;
  String s=new String(Files.readAllBytes(marker.toPath()),StandardCharsets.US_ASCII);if(!s.matches("PACK\n[0-9a-f]{64}\n"))return false;
  File p=child(child(child(g,"packs"),s.substring(5,69)),"Phoenixes.pck");
  if(!p.isFile())return false;try{return GodotPck.inspect(p).project;}catch(IOException invalid){return false;}
 }
 private static File bind(File files,String id,File documents)throws IOException{
  File g=game(files,id);if(!g.isDirectory()||!currentProject(g)||documents==null)return null;
  File[] games=g.getParentFile().listFiles();if(games==null||games.length>MAX_GAMES)throw new IOException("AMBIGUOUS_SAVE_ROOTS");
  int n=0;for(File candidate:games){if(!GodotSaveArchive.validId(candidate.getName())||!candidate.isDirectory())continue;
   if(Files.isSymbolicLink(candidate.toPath()))throw new IOException("AMBIGUOUS_SAVE_ROOTS");if(currentProject(candidate)&&++n>1)throw new IOException("AMBIGUOUS_SAVE_ROOTS");
  }
  if(n!=1)return null;File root=child(documents.getCanonicalFile(),"Phonexies");return root.isDirectory()?root:null;
 }
 private static boolean row(String p,boolean preview){
  if(p==null||p.length()>128)return false;String[] a=p.split("/",-1);return a.length==2&&a[0].matches(GROUP)&&a[1].matches(SLOT+(preview?"\\.(?i:png|jpe?g|webp)":"\\.(?i:phxsav)"));
 }
 private static String stem(String p){return p.substring(0,p.lastIndexOf('.')).toLowerCase(Locale.ROOT);}
 private static File path(File root,String rel,boolean create)throws IOException{
  if(!row(rel,false)&&!row(rel,true))throw new IOException("INVALID_SAVE_ZIP");String[] p=rel.split("/",-1);File group=child(root,p[0]);
  if(create&&!group.isDirectory()&&!group.mkdir())throw new IOException("STORAGE");return child(group,p[1]);
 }
 private static boolean previewValid(File f)throws IOException{
  if(!f.isFile()||f.length()<8||f.length()>PREVIEW)return false;byte[] b=new byte[12];int n;try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){n=in.read(b);}
  String s=f.getName().toLowerCase(Locale.ROOT);
  return s.endsWith(".png")&&n>=8&&b[0]==(byte)137&&b[1]==80&&b[2]==78&&b[3]==71&&b[4]==13&&b[5]==10&&b[6]==26&&b[7]==10||
    (s.endsWith(".jpg")||s.endsWith(".jpeg"))&&n>=3&&b[0]==(byte)255&&b[1]==(byte)216&&b[2]==(byte)255||
    s.endsWith(".webp")&&n>=12&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'&&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P';
 }
 private static List<String> rows(File root)throws IOException{
  List<String> data=new ArrayList<>(),previews=new ArrayList<>();Set<String> names=new HashSet<>(),stems=new HashSet<>();
  File[] groups=root.listFiles();if(groups==null||groups.length>MAX_ROWS)throw new IOException("SAVE_LIMIT");
  for(File group:groups){if(!group.getName().matches(GROUP)||!group.isDirectory())continue;group=child(root,group.getName());File[] fs=group.listFiles();if(fs==null||fs.length>MAX_ROWS)throw new IOException("SAVE_LIMIT");
   for(File f:fs){String rel=group.getName()+"/"+f.getName();if(!row(rel,false)&&!row(rel,true))continue;
    f=child(group,f.getName());if(!f.isFile())continue;if(data.size()+previews.size()>=MAX_ROWS||!names.add(rel.toLowerCase(Locale.ROOT)))throw new IOException("INVALID_SAVE_ZIP");
    if(row(rel,false)){data.add(rel);stems.add(stem(rel));}else if(previewValid(f))previews.add(rel);
   }
  }
  for(String p:previews)if(stems.contains(stem(p)))data.add(p);Collections.sort(data);return data;
 }
 private static long copy(InputStream in,OutputStream out,long max)throws IOException{
  long total=0;byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(n>max-total)throw new IOException("SAVE_LIMIT");out.write(b,0,n);total+=n;}return total;
 }
 private static String hash(File file)throws IOException{
  if(!file.isFile()||file.length()>ONE)throw new IOException("SAVE_LIMIT");try{
   MessageDigest md=MessageDigest.getInstance("SHA-256");long size=file.length(),mtime=file.lastModified(),n=0;byte[] b=new byte[65536];int r;
   try(InputStream in=Files.newInputStream(file.toPath(),LinkOption.NOFOLLOW_LINKS)){while((r=in.read(b))!=-1){if(r>ONE-n)throw new IOException("SAVE_LIMIT");md.update(b,0,r);n+=r;}}
   if(n!=size||file.length()!=size||file.lastModified()!=mtime)throw new IOException("SAVE_CHANGED");StringBuilder s=new StringBuilder();for(byte x:md.digest())s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();
  }catch(NoSuchAlgorithmException impossible){throw new IOException("STORAGE");}
 }
 private static void synced(InputStream in,File out,long expected,long limit)throws IOException{
  try(FileOutputStream dst=new FileOutputStream(out)){if(copy(in,dst,limit)!=expected)throw new IOException("SAVE_CHANGED");dst.getFD().sync();}
 }
 private static void copyFile(File from,File to)throws IOException{
  try(InputStream in=Files.newInputStream(from.toPath(),LinkOption.NOFOLLOW_LINKS)){synced(in,to,from.length(),ONE);}
 }
 private static void atomic(File from,File to)throws IOException{Files.move(from.toPath(),to.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
 private static void cleanup(File f)throws IOException{
  if(Files.isSymbolicLink(f.toPath()))throw new IOException("UNSAFE_PATH");if(f.isDirectory()){File[] a=f.listFiles();if(a==null)throw new IOException("STORAGE");for(File c:a)cleanup(c);}if(f.exists()&&!f.delete())throw new IOException("STORAGE");
 }
 public static GodotSaveArchive.Result export(File files,String id,File documents,File zip)throws IOException{
  try(GodotSaveArchive.Lease lease=GodotSaveArchive.acquire(files,id)){
   recoverLocked(files,id,documents);File root=bind(files,id,documents);if(root==null)return null;List<String> paths=rows(root);if(paths.isEmpty())return null;long total=0;boolean ok=false;
   try{try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(zip)))){
    out.putNextEntry(new ZipEntry(ENTRY));out.write(MARKER.getBytes(StandardCharsets.US_ASCII));out.closeEntry();
    for(String p:paths){File f=path(root,p,false);long size=f.length(),modified=f.lastModified();if(size>ONE||size>MAX-total)throw new IOException("SAVE_LIMIT");
     ZipEntry e=new ZipEntry(p);e.setTime(modified);out.putNextEntry(e);try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){long n=copy(in,out,MAX-total);if(n!=size||f.length()!=size||f.lastModified()!=modified)throw new IOException("SAVE_CHANGED");total+=n;}out.closeEntry();
    }
   }ok=true;return new GodotSaveArchive.Result(paths.size(),total,SCOPE);}finally{if(!ok)zip.delete();}
  }
 }
 private static boolean scoped(ZipFile zip)throws IOException{
  ZipEntry e=zip.getEntry(ENTRY);if(e==null||e.getSize()!=MARKER.length())return false;try(InputStream in=zip.getInputStream(e)){ByteArrayOutputStream b=new ByteArrayOutputStream();copy(in,b,MARKER.length());return MARKER.equals(new String(b.toByteArray(),StandardCharsets.US_ASCII));}
 }
 private static final class Item {
  final String rel,oldHash,newHash;Item(String r,String o,String n){rel=r;oldHash=o;newHash=n;}
 }
 private static File stageFile(File stage,String kind,String rel,boolean create)throws IOException{
  File sub=child(stage,kind);if(create&&!sub.isDirectory()&&!sub.mkdir())throw new IOException("STORAGE");return path(sub,rel,create);
 }
 private static void journal(File j,String stage,List<Item> items)throws IOException{
  File temp=child(j.getParentFile(),JOURNAL+".tmp");if(temp.exists())throw new IOException("RESTORE_ROLLBACK_REQUIRED");StringBuilder s=new StringBuilder(stage).append('\n');for(Item i:items)s.append(i.rel).append('\t').append(i.oldHash).append('\t').append(i.newHash).append('\n');
  try(FileOutputStream out=new FileOutputStream(temp)){out.write(s.toString().getBytes(StandardCharsets.US_ASCII));out.getFD().sync();}atomic(temp,j);
 }
 private static String digestOrAbsent(File f)throws IOException{return f.exists()?hash(f):"-";}
 private static void rollback(File root,File stage,List<Item> items)throws IOException{
  // Validate all current targets before touching any: an external edit is
  // never overwritten. Each old copy stays in stage until the journal is gone.
  for(Item i:items){File target=path(root,i.rel,false);String current=digestOrAbsent(target);if(!current.equals(i.oldHash)&&!current.equals(i.newHash))throw new IOException("RESTORE_ROLLBACK_REQUIRED");if(!i.oldHash.equals("-")&&!hash(stageFile(stage,"old",i.rel,false)).equals(i.oldHash))throw new IOException("RESTORE_ROLLBACK_REQUIRED");}
  for(Item i:items){File target=path(root,i.rel,true);if(digestOrAbsent(target).equals(i.oldHash))continue;if(i.oldHash.equals("-")){if(!target.delete())throw new IOException("RESTORE_ROLLBACK_REQUIRED");}else{File tmp=stageFile(stage,"rollback",i.rel,true);copyFile(stageFile(stage,"old",i.rel,false),tmp);atomic(tmp,target);}}
 }
 /** Call only while holding the per-game save lease, before gameplay or export. */
 public static void recoverLocked(File files,String id,File documents)throws IOException{
  File g=game(files,id),j=child(g,JOURNAL);if(!j.exists()){File temp=child(g,JOURNAL+".tmp");if(temp.exists()&&(!temp.isFile()||!temp.delete()))throw new IOException("RESTORE_ROLLBACK_REQUIRED");return;}if(!j.isFile()||j.length()>1024*1024)throw new IOException("RESTORE_ROLLBACK_REQUIRED");File root=bind(files,id,documents);if(root==null)throw new IOException("RESTORE_ROLLBACK_REQUIRED");
  List<String> lines=Files.readAllLines(j.toPath(),StandardCharsets.US_ASCII);if(lines.size()<2||lines.size()>MAX_ROWS+1||!lines.get(0).matches("\\.yuri-phx-restore-[0-9]+"))throw new IOException("RESTORE_ROLLBACK_REQUIRED");File stage=child(root,lines.get(0));if(!stage.isDirectory())throw new IOException("RESTORE_ROLLBACK_REQUIRED");List<Item> items=new ArrayList<>();Set<String> seen=new HashSet<>();
  for(String l:lines.subList(1,lines.size())){String[] a=l.split("\t",-1);if(a.length!=3||(!row(a[0],false)&&!row(a[0],true))||!seen.add(a[0].toLowerCase(Locale.ROOT))||!a[1].matches("-|[0-9a-f]{64}")||!a[2].matches("[0-9a-f]{64}"))throw new IOException("RESTORE_ROLLBACK_REQUIRED");items.add(new Item(a[0],a[1],a[2]));}
  rollback(root,stage,items);if(!j.delete())throw new IOException("RESTORE_ROLLBACK_REQUIRED");try{cleanup(stage);}catch(IOException ignored){}
 }
 /** Returns null for a regular user:// archive; external restore is explicit. */
 public static GodotSaveArchive.Result restore(File files,String id,File documents,File archive)throws IOException{
  try(ZipFile zip=new ZipFile(archive)){if(!scoped(zip))return null;
   try(GodotSaveArchive.Lease lease=GodotSaveArchive.acquire(files,id)){
    recoverLocked(files,id,documents);File root=bind(files,id,documents);if(root==null)throw new IOException("EXTERNAL_SAVE_UNAVAILABLE");
    if(zip.size()<2||zip.size()>MAX_ROWS+1)throw new IOException("INVALID_SAVE_ZIP");
    List<ZipEntry> entries=new ArrayList<>();Set<String> names=new HashSet<>(),stems=new HashSet<>();long total=0;
    for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){ZipEntry e=it.nextElement();String p=e.getName();if(!names.add(p.toLowerCase(Locale.ROOT))||e.isDirectory())throw new IOException("INVALID_SAVE_ZIP");if(ENTRY.equals(p))continue;
     boolean preview=row(p,true);if(!row(p,false)&&!preview||e.getSize()<0||e.getSize()>(preview?PREVIEW:ONE)||e.getSize()>MAX-total)throw new IOException("INVALID_SAVE_ZIP");if(!preview)stems.add(stem(p));entries.add(e);total+=e.getSize();
    }
    if(stems.isEmpty())throw new IOException("INVALID_SAVE_ZIP");for(ZipEntry e:entries)if(row(e.getName(),true)&&!stems.contains(stem(e.getName())))throw new IOException("INVALID_SAVE_ZIP");
    File stage=Files.createTempDirectory(root.toPath(),".yuri-phx-restore-").toFile(),j=child(game(files,id),JOURNAL);List<Item> items=new ArrayList<>();boolean journaled=false,finished=false;
    try{
     long oldBytes=0;
     for(ZipEntry e:entries){String rel=e.getName();File fresh=stageFile(stage,"new",rel,true);try(InputStream in=zip.getInputStream(e)){synced(in,fresh,e.getSize(),ONE);}if(row(rel,true)&&!previewValid(fresh))throw new IOException("INVALID_SAVE_ZIP");
      File original=path(root,rel,false);String old="-";if(original.exists()){if(original.length()>MAX-oldBytes)throw new IOException("SAVE_LIMIT");oldBytes+=original.length();old=hash(original);File backup=stageFile(stage,"old",rel,true);copyFile(original,backup);if(!old.equals(hash(backup)))throw new IOException("SAVE_CHANGED");}items.add(new Item(rel,old,hash(fresh)));
     }
     for(Item i:items)if(!digestOrAbsent(path(root,i.rel,false)).equals(i.oldHash))throw new IOException("SAVE_CHANGED");
     journal(j,stage.getName(),items);journaled=true;
     for(Item i:items)atomic(stageFile(stage,"new",i.rel,false),path(root,i.rel,true));
     if(!j.delete())throw new IOException("RESTORE_ROLLBACK_REQUIRED");finished=true;return new GodotSaveArchive.Result(items.size(),total,SCOPE);
    }catch(IOException|RuntimeException e){if(journaled){rollback(root,stage,items);if(!j.delete())throw new IOException("RESTORE_ROLLBACK_REQUIRED");finished=true;}throw e;}
    finally{if(!journaled||finished)try{cleanup(stage);}catch(IOException ignored){}}
   }
  }
 }
 private GodotPhoenixSave(){}
}
