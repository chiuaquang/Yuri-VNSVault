package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;

/** Plans deletion of an exact recognized game, then deletes relative to open
 * directory descriptors. Never follows symlinks, broad storage roots, or
 * another library game's directory. No private save/dictionary cleanup. */
final class GameDeletion {
 private static final int MAX_DEPTH=128;
 private static final Set<String> CONTAINER_NAMES=new HashSet<>(Arrays.asList(
  "download","downloads","games","documents","yuri vnsvault","mkxp-z","android","dcim","pictures","movies","music","alarms","notifications","ringtones","recordings","audiobooks","podcasts","screenshots","rtp","translations","offline models","google ml kit","saves","dict"));
 private static final Set<String> IMPORT_RESERVED=new HashSet<>(Arrays.asList("rtp","translations","offline models","google ml kit","saves","dict","dictionaries","runtime","plugins","fonts","exports","mkxp-z"));
 static final class Policy {
  final List<Path> volumes,dedicated,containers,forbidden;final Path imports;
  final Map<Path,Path> trustedAliases=new LinkedHashMap<>();
  Policy(Collection<File> volumes,Collection<File> dedicated,Collection<File> containers,Collection<File> forbidden,File imports)throws IOException{
   this.volumes=paths(volumes);this.dedicated=paths(dedicated);this.containers=paths(containers);this.forbidden=paths(forbidden);this.imports=canon(imports);
   for(Collection<File> row:Arrays.asList(volumes,dedicated))for(File f:row)if(f!=null){Path c=canon(f);trustedAliases.put(f.toPath().toAbsolutePath().normalize(),c);trustedAliases.put(c,c);}
  }
  private static List<Path> paths(Collection<File> rows)throws IOException{List<Path> out=new ArrayList<>();for(File f:rows)if(f!=null)out.add(canon(f));return out;}
  /** Android's storage aliases (e.g. user-0 private path) are trusted only
   * above the explicitly provided storage anchor. No link below that anchor. */
  Path exactGame(File f)throws IOException {
   if(!f.isAbsolute())throw new IOException("Đường dẫn game không tuyệt đối.");
   for(Path segment:f.toPath())if(segment.toString().equals(".")||segment.toString().equals(".."))throw new IOException("Đường dẫn game không an toàn.");
   Path raw=f.toPath().toAbsolutePath().normalize(),canonical=canon(f);
   Map.Entry<Path,Path> anchor=null;
   for(Map.Entry<Path,Path> e:trustedAliases.entrySet())if(raw.startsWith(e.getKey())&&(anchor==null||e.getKey().getNameCount()>anchor.getKey().getNameCount()))anchor=e;
   if(anchor==null)throw new IOException("Đường dẫn không thuộc bộ nhớ game được phép xóa.");
   Path walk=anchor.getValue();
   for(Path part:anchor.getKey().relativize(raw)){walk=walk.resolve(part);if(Files.isSymbolicLink(walk))throw new IOException("Không xóa game qua đường dẫn liên kết tượng trưng.");}
   if(!walk.equals(canonical))throw new IOException("Đường dẫn game không an toàn.");
   return walk;
  }
  void check(Path target,boolean archive)throws IOException {
   boolean privateGame=false,shared=false;
   for(Path base:dedicated)if(strictBelow(target,base))privateGame=true;
   for(Path base:volumes)if(strictBelow(target,base)){
    shared=true;Path rel=base.relativize(target);
    if(rel.getNameCount()>0&&rel.getName(0).toString().equalsIgnoreCase("Android")&&!privateGame)
     throw new IOException("Không được xóa dữ liệu riêng của ứng dụng hoặc thư mục Android.");
   }
   if(!privateGame&&!shared)throw new IOException("Đường dẫn không thuộc bộ nhớ game được phép xóa.");
   for(Path p:volumes)if(within(p,target))throw protectedRoot();
   for(Path p:dedicated)if(within(p,target))throw protectedRoot();
   for(Path p:containers)if(within(p,target))throw protectedRoot();
   if(within(imports,target))throw protectedRoot();
   for(Path p:forbidden)if(overlap(target,p))throw protectedRoot();
   if(!archive&&target.getFileName()!=null&&CONTAINER_NAMES.contains(target.getFileName().toString().toLowerCase(Locale.ROOT)))throw protectedRoot();
   if(strictBelow(target,imports)){
    Path rel=imports.relativize(target);
    if(IMPORT_RESERVED.contains(rel.getName(0).toString().toLowerCase(Locale.ROOT)))throw protectedRoot();
   }
  }
  private static IOException protectedRoot(){return new IOException("Không thể xóa thư mục bộ nhớ chung hoặc khu vực dữ liệu được bảo vệ. Chỉ được xóa đúng game.");}
 }
 static final class Plan {
  final String id,engine,entry,asar;final Path root,target,parent;final boolean archive;
  private final BasicFileAttributes identity,parentIdentity;
  Plan(Game game,Path root,Path target,BasicFileAttributes attrs,BasicFileAttributes parentAttrs){
   this.id=game.id;engine=game.engine;entry=game.entry;asar=game.asar;this.root=root;this.target=target;parent=target.getParent();archive=game.singleFile();identity=attrs;parentIdentity=parentAttrs;
  }
 }
 static final class Result {final long deleted;Result(long count){deleted=count;}}
 private static final class Counter {long deleted;}
 private static Path canon(File f)throws IOException{if(f==null)throw new IOException("Thiếu đường dẫn");return f.getCanonicalFile().toPath();}
 private static boolean within(Path child,Path root){
  // Case-insensitive conservative containment also covers FAT/emulated aliases.
  String x=child.toString().toLowerCase(Locale.ROOT),y=root.toString().toLowerCase(Locale.ROOT);return x.equals(y)||x.startsWith(y.endsWith(File.separator)?y:y+File.separator);
 }
 private static boolean strictBelow(Path child,Path root){return within(child,root)&&!child.toString().equalsIgnoreCase(root.toString());}
 private static boolean overlap(Path a,Path b){return within(a,b)||within(b,a);}
 private static Path exact(File f)throws IOException{
  if(!f.isAbsolute())throw new IOException("Đường dẫn game không tuyệt đối.");
  Path raw=f.toPath();for(Path p:raw)if(p.toString().equals(".")||p.toString().equals(".."))throw new IOException("Đường dẫn game không an toàn.");
  Path abs=raw.toAbsolutePath().normalize(),canonical=canon(f);
  if(!abs.equals(canonical)||Files.isSymbolicLink(abs))throw new IOException("Không xóa game qua đường dẫn liên kết tượng trưng. Hãy liên kết lại thư mục thật.");
  return abs;
 }
 private static BasicFileAttributes attrs(Path path)throws IOException{return Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);}
 private static BasicFileAttributes attrs(SecureDirectoryStream<Path> stream,Path name)throws IOException{
  return stream.getFileAttributeView(name,BasicFileAttributeView.class,LinkOption.NOFOLLOW_LINKS).readAttributes();
 }
 private static BasicFileAttributes self(SecureDirectoryStream<Path> stream)throws IOException{return stream.getFileAttributeView(BasicFileAttributeView.class).readAttributes();}
 private static void requireIdentity(BasicFileAttributes a)throws IOException{if(a.fileKey()==null)throw new IOException("Bộ nhớ này không cung cấp nhận dạng tệp an toàn; không xóa game.");}
 private static boolean same(BasicFileAttributes a,BasicFileAttributes b){return a.fileKey()!=null&&a.fileKey().equals(b.fileKey())&&a.isDirectory()==b.isDirectory()&&a.isRegularFile()==b.isRegularFile()&&a.isSymbolicLink()==b.isSymbolicLink();}
 private static boolean sameAtConfirmation(BasicFileAttributes a,BasicFileAttributes b){return same(a,b)&&a.size()==b.size()&&a.lastModifiedTime().equals(b.lastModifiedTime())&&a.creationTime().equals(b.creationTime());}
 private static Path archivePath(Game game,Path root)throws IOException{
  String rel=game.asar;if(rel==null||rel.isEmpty()||rel.contains("\\")||rel.startsWith("/")||!rel.toLowerCase(Locale.ROOT).endsWith(".asar"))throw new IOException("Đường dẫn ASAR không an toàn.");
  for(String part:rel.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals(".."))throw new IOException("Đường dẫn ASAR không an toàn.");
  Path target=exact(new File(root.toFile(),rel));if(!strictBelow(target,root))throw new IOException("ASAR nằm ngoài thư mục đã chọn.");return target;
 }
 private static Path embeddedPath(Game game,Path root)throws IOException{
  if(!game.embeddedExe()||!yuri.vnsvault.shared.GodotEmbeddedPck.validName(game.entry))throw new IOException("Đường dẫn EXE không an toàn.");
  Path target=exact(new File(root.toFile(),game.entry));if(!strictBelow(target,root))throw new IOException("EXE nằm ngoài thư mục đã chọn.");return target;
 }
 private static Path otherTarget(Game other)throws IOException{
  if(other.path==null||other.path.trim().isEmpty())throw new IOException("Không kiểm tra được đường dẫn của game khác.");
  // Resolve even other entries using aliases, so overlapping data cannot be missed.
  Path root=canon(other.root());
  if(other.embeddedExe())return embeddedPath(other,root);
  if(!other.packedAsar())return root;
  Path archive=canon(new File(root.toFile(),other.asar));
  if(!strictBelow(archive,root))throw new IOException("Không kiểm tra được ASAR của game khác.");
  return archive;
 }
 private static void checkOverlap(Game selected,Path target,Path root,Game other)throws IOException{
  if(overlap(target,otherTarget(other))||(!selected.singleFile()&&!other.embeddedExe()&&overlap(root,canon(other.root()))))
   throw new IOException("Đường dẫn trùng hoặc chứa game khác trong thư viện/mục đã xóa. Không xóa để bảo vệ dữ liệu.");
 }
 static Plan prepare(Game game,Collection<Game> active,Collection<Game> removed,Policy policy)throws Exception{
  if(game==null||game.id.isEmpty()||game.path==null||game.path.trim().isEmpty())throw new IOException("Không tìm thấy game.");
  Path root=policy.exactGame(game.root());Path target=game.packedAsar()?archivePath(game,root):game.embeddedExe()?embeddedPath(game,root):root;
  policy.check(target,game.singleFile());
  for(Game other:active)if(!other.id.equals(game.id))checkOverlap(game,target,root,other);
  for(Game other:removed){
   if(other.id.equals(game.id))throw new IOException("Có mục đã xóa trùng ID. Hãy kiểm tra thư viện trước khi xóa.");
   checkOverlap(game,target,root,other);
  }
  BasicFileAttributes a=attrs(target);
  if(game.packedAsar()){
   if(!a.isRegularFile()||a.isSymbolicLink())throw new IOException("Không tìm thấy tệp ASAR hợp lệ.");
   Asar.Reader reader=Asar.open(game);if(!(reader.layout.webPrefix+"index.html").equalsIgnoreCase(game.entry))throw new IOException("ASAR đã đổi nội dung khởi chạy.");
  }else if(game.embeddedExe()){
   if(!a.isRegularFile()||a.isSymbolicLink())throw new IOException("Không tìm thấy tệp EXE Godot hợp lệ.");
   Game detected=Game.detectEmbedded(target.toFile());if(!detected.engine.equals(game.engine)||!detected.entry.equals(game.entry))throw new IOException("EXE Godot đã đổi phiên bản; chọn lại tệp gốc.");
  }else{
   if(!a.isDirectory()||a.isSymbolicLink())throw new IOException("Không tìm thấy thư mục game.");
   Game detected=Game.detect(root.toFile());
   if(detected==null||!detected.engine.equals(game.engine)||!detected.entry.equalsIgnoreCase(game.entry))
    throw new IOException("Không còn nhận diện đúng engine tại thư mục game. Không xóa tệp không xác định.");
  }
  BasicFileAttributes p=attrs(target.getParent());requireIdentity(a);requireIdentity(p);
  if(!p.isDirectory()||p.isSymbolicLink())throw new IOException("Thư mục cha không an toàn.");
  return new Plan(game,root,target,a,p);
 }
 static Result execute(Plan expected,Game current,Collection<Game> active,Collection<Game> removed,Policy policy)throws Exception{
  Plan now=prepare(current,active,removed,policy);
  if(!expected.id.equals(now.id)||!expected.engine.equals(now.engine)||!expected.entry.equals(now.entry)||!expected.asar.equals(now.asar)
   ||!expected.root.equals(now.root)||!expected.target.equals(now.target)||!sameAtConfirmation(expected.identity,now.identity)||!same(expected.parentIdentity,now.parentIdentity))
   throw new IOException("Đường dẫn hoặc nội dung game đã thay đổi sau khi xác nhận. Hãy kiểm tra lại.");
  Counter counter=new Counter();boolean complete=false;
  try(DirectoryStream<Path> ds=Files.newDirectoryStream(now.parent)){
   if(!(ds instanceof SecureDirectoryStream))throw new IOException("Bộ nhớ này không hỗ trợ xóa an toàn qua thư mục mở; không xóa game.");
   SecureDirectoryStream<Path> parent=(SecureDirectoryStream<Path>)ds;
   exact(now.parent.toFile());exact(now.target.toFile());
   if(!same(now.parentIdentity,self(parent))||!sameAtConfirmation(now.identity,attrs(parent,now.target.getFileName())))
    throw new IOException("Thư mục hoặc game đã thay đổi khi bắt đầu xóa.");
   remove(parent,now.target.getFileName(),now.identity,0,counter);complete=true;
  }catch(IOException|RuntimeException e){
   if(complete&&!Files.exists(now.target,LinkOption.NOFOLLOW_LINKS))return new Result(counter.deleted);
   if(counter.deleted>0)throw new IOException("Đã xóa "+counter.deleted+" mục trước khi gặp lỗi. Game có thể đã bị xóa một phần; mục thư viện vẫn còn. "+(e.getMessage()==null?"":e.getMessage()),e);
   if(e instanceof IOException)throw (IOException)e;
   throw new IOException("Không xóa được game: "+e.getMessage(),e);
  }
  if(Files.exists(now.target,LinkOption.NOFOLLOW_LINKS))throw new IOException("Đã xóa "+counter.deleted+" mục nhưng đường dẫn game xuất hiện lại. Mục thư viện vẫn còn.");
  return new Result(counter.deleted);
 }
 private static void remove(SecureDirectoryStream<Path> parent,Path name,BasicFileAttributes expected,int depth,Counter counter)throws IOException{
  if(depth>MAX_DEPTH)throw new IOException("Thư mục game quá sâu.");
  BasicFileAttributes found=attrs(parent,name);
  if(!same(expected,found))throw new IOException("Một tệp hoặc thư mục đã thay đổi trong lúc xóa.");
  if(found.isDirectory()&&!found.isSymbolicLink()){
   try(SecureDirectoryStream<Path> child=parent.newDirectoryStream(name,LinkOption.NOFOLLOW_LINKS)){
    if(!same(found,self(child)))throw new IOException("Thư mục đã thay đổi trong lúc xóa.");
    List<Path> leaves=new ArrayList<>();
    for(Path path:child){
     Path leaf=path.getFileName();if(leaf==null||leaf.getNameCount()!=1||leaf.toString().equals(".")||leaf.toString().equals(".."))throw new IOException("Tên tệp không an toàn.");
     leaves.add(leaf);
    }
    for(Path leaf:leaves){BasicFileAttributes a=attrs(child,leaf);remove(child,leaf,a,depth+1,counter);}
   }
   if(!same(found,attrs(parent,name)))throw new IOException("Thư mục đã thay đổi trước khi xóa.");
   parent.deleteDirectory(name);
  }else{
   // deleteFile unlinks the entry itself, including symbolic links; never
   // follows a symbolic link or traverses its target.
   parent.deleteFile(name);
  }
  counter.deleted++;
 }
}
