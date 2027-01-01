package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.*;
import java.util.*;
import java.util.zip.*;

/** Native save-only export. ZIP paths match the existing restore contract.
 * Read-only sources; verify byte-for-byte stable snapshots before publication. */
final class GameSaveExport {
 static String filename(String title){
  String clean=FilesUtil.clean(title==null?"":title.replaceAll("[\\p{Cntrl}]","_").trim());
  return (clean.isEmpty()?"Game":clean)+"-save.zip";
 }

 static final long MAX_BYTES=512L*1024*1024;
 private static final int MAX_FILES=2048, MAX_VISITED=200000;
 static final class Result {
  final int files; final long bytes; final String scope;
  Result(int files,long bytes){this(files,bytes,"");}
  Result(int files,long bytes,String scope){this.files=files;this.bytes=bytes;this.scope=scope==null?"":scope;}
 }
 interface Selector {boolean accept(String rel,File f)throws IOException;}
 private static final class Entry {
  final File file; final String path,canonical; final BasicFileAttributes attrs;
  Entry(File file,String path)throws IOException{this.file=file;this.path=path;canonical=file.getCanonicalPath();attrs=attributes(file);}
 }
 static boolean supports(String e){return e.startsWith("RPG Maker ")||Game.WOLF.equals(e)||e.equals("NScripter")||e.equals("TyranoScript")||e.startsWith("Ren'Py");}
 private static boolean portable(String path){
  if(path==null||path.isEmpty()||path.length()>768||path.startsWith("/")||path.contains("\\")||path.contains(":"))return false;
  for(String p:path.split("/",-1)){if(p.isEmpty()||p.equals(".")||p.equals("..")||p.startsWith("."))return false;for(int i=0;i<p.length();i++)if(Character.isISOControl(p.charAt(i)))return false;}
  return true;
 }
 private static BasicFileAttributes attributes(File f)throws IOException {
  BasicFileAttributes a=Files.readAttributes(f.toPath(),BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
  if(!a.isRegularFile()||Files.isSymbolicLink(f.toPath()))throw new IOException("Save không phải tệp thường");
  return a;
 }
 private static boolean same(BasicFileAttributes a,BasicFileAttributes b){return a.size()==b.size()&&a.lastModifiedTime().equals(b.lastModifiedTime())&&Objects.equals(a.fileKey(),b.fileKey());}
 private static boolean within(File base,File f)throws IOException{return f.getCanonicalPath().startsWith(base.getCanonicalPath()+File.separator);}
 private static void walk(File base,File cur,String rel,int depth,int maxDepth,Selector selector,Map<String,Entry> out,int[] seen,boolean preferExisting)throws IOException {
  if(depth>maxDepth||Files.isSymbolicLink(cur.toPath()))return;
  if(++seen[0]>MAX_VISITED)throw new IOException("Quá nhiều tệp cần kiểm tra save");
  if(!rel.isEmpty()&&(!portable(rel)||!within(base,cur)))return;
  if(cur.isDirectory()){
   File[] children=cur.listFiles();if(children==null)throw new IOException("Không đọc được thư mục save");
   Arrays.sort(children,Comparator.comparing(File::getName));
   for(File f:children)walk(base,f,rel.isEmpty()?f.getName():rel+"/"+f.getName(),depth+1,maxDepth,selector,out,seen,preferExisting);
  }else if(cur.isFile()&&selector.accept(rel,cur)){
   String key=rel.toLowerCase(Locale.ROOT);
   Entry prev=out.get(key);
   if(prev!=null){if(preferExisting)return;throw new IOException("Tên save trùng: "+rel);}
   if(out.size()>=MAX_FILES)throw new IOException("Quá nhiều save");
   out.put(key,new Entry(cur,rel));
  }
 }
 private static void collect(File dir,int maxDepth,Selector selector,Map<String,Entry> out,int[] seen,boolean preferExisting)throws IOException {
  if(!dir.exists())return;
  if(!dir.isDirectory()||Files.isSymbolicLink(dir.toPath()))throw new IOException("Thư mục save không hợp lệ");
  walk(dir,dir,"",0,maxDepth,selector,out,seen,preferExisting);
 }
 private static File child(File root,String rel)throws IOException {
  File out=root;
  for(String p:rel.split("/")){out=new File(out,p);if(Files.isSymbolicLink(out.toPath())||!within(root,out))throw new IOException("Đường dẫn save không hợp lệ");}
  return out;
 }
 private static boolean mv(String rel){return !rel.contains("/")&&rel.matches("(?i)[^/]+\\.(?:rpgsave|rmmzsave)(?:\\.bak)?");}
 private static boolean easy(String rel,File f)throws IOException{
  if(!rel.matches("(?i)Save[0-9]{1,4}\\.lsd")||f.length()<13||f.length()>32L*1024*1024)return false;
  try(DataInputStream in=new DataInputStream(new FileInputStream(f))){byte[] h=new byte[12];in.readFully(h);return h[0]==11&&"LcfSaveData".equals(new String(h,1,11,java.nio.charset.StandardCharsets.US_ASCII));}
 }
 private static boolean renpy(String rel){String name=rel.substring(rel.lastIndexOf('/')+1);return name.equals("persistent")||name.endsWith(".save");}
 private static boolean ons(String rel){String n=rel.substring(rel.lastIndexOf('/')+1).toLowerCase(Locale.ROOT);return n.matches("save[0-9]+\\.dat")||Arrays.asList("global.sav","gloval.sav","envdata","kidoku.dat","labellog.dat","filelog.dat").contains(n);}
 private static boolean tyrano(String rel){
  if(!rel.matches("tyrano/[A-Za-z0-9_-]{1,220}\\.json"))return false;
  try{
   String encoded=rel.substring(7,rel.length()-5);
   byte[] bytes=Base64.getUrlDecoder().decode(encoded);
   if(!Base64.getUrlEncoder().withoutPadding().encodeToString(bytes).equals(encoded))return false;
   String key=new String(bytes,java.nio.charset.StandardCharsets.UTF_8);
   // Common Tyrano native save slot, system flags and auto/quick saves.
   return key.endsWith("_sf")||key.matches(".+_tyrano_(?:data|save|auto_save|quick_save|global|system)");
  }catch(IllegalArgumentException ignored){return false;}
 }
 private static List<Entry> snapshot(String engine,File game,File web,File privateSaves)throws IOException {
  TreeMap<String,Entry> rows=new TreeMap<>();int[] seen={0};
  if(!game.isDirectory()||!game.canRead())throw new IOException("Không đọc được thư mục game");
  if(engine.equals("RPG Maker MV")||engine.equals("RPG Maker MZ")){
   if(privateSaves.exists())collect(privateSaves,1,(p,f)->mv(p),rows,seen,false);
   else {collect(child(web,"save"),1,(p,f)->mv(p),rows,seen,false);if(rows.isEmpty()&&!web.equals(game))collect(child(game,"save"),1,(p,f)->mv(p),rows,seen,false);}
  }else if(Game.rgss(engine)){
   for(String p:RgssSaveBackup.list(game)){File f=child(game,p);if(rows.put(p.toLowerCase(Locale.ROOT),new Entry(f,p))!=null)throw new IOException("Tên save trùng: "+p);}
  }else if(engine.equals("RPG Maker 2000/2003")){
   collect(privateSaves,1,GameSaveExport::easy,rows,seen,false);
   collect(game,1,GameSaveExport::easy,rows,seen,true);
   collect(child(game,"Save"),1,GameSaveExport::easy,rows,seen,true);
   if(!child(game,"Save").exists())collect(child(game,"save"),1,GameSaveExport::easy,rows,seen,true);
  }else if(engine.equals("Ren'Py")){
   File original=child(game,"game/saves");
   if(!original.exists())original=child(game,"saves");
   if(original.exists())collect(original,3,(p,f)->renpy(p),rows,seen,false);
   else collect(privateSaves,3,(p,f)->renpy(p),rows,seen,false);
  }else if(engine.equals("Ren'Py Web")){
   collect(privateSaves,5,(p,f)->renpy(p),rows,seen,false);
  }else if(engine.equals("TyranoScript")){
   // Yuri's synchronous Tyrano storage preserves original slot structures as
   // JSON keyed by base64url storage name. Exclude tombstones and unrelated files.
   collect(privateSaves,2,(p,f)->tyrano(p),rows,seen,false);
  }else if(Game.WOLF.equals(engine)){
   // The native WOLF runtime uses WCS, not Windows .sav. Include stable
   // game-created private overlays but never the original PC save folder.
   collect(privateSaves,9,WolfSave::accept,rows,seen,false);
  }else if(engine.equals("NScripter")){
   // savedir is user/game-defined, so retain relative native slot paths.
   collect(game,8,(p,f)->ons(p),rows,seen,false);
  }else throw new IOException("Engine này chưa có cầu nối save chuẩn để xuất");
  return new ArrayList<>(rows.values());
 }
 private static byte[] transfer(Entry e,OutputStream out)throws Exception {
  if(!e.canonical.equals(e.file.getCanonicalPath()))throw changed();
  BasicFileAttributes before=attributes(e.file);
  if(!same(e.attrs,before))throw changed();
  MessageDigest digest=MessageDigest.getInstance("SHA-256");long bytes=0;
  try(InputStream in=new BufferedInputStream(Files.newInputStream(e.file.toPath(),LinkOption.NOFOLLOW_LINKS))){
   byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){bytes+=n;if(bytes>e.attrs.size())throw changed();digest.update(b,0,n);if(out!=null)out.write(b,0,n);}
  }
  if(bytes!=e.attrs.size()||!e.canonical.equals(e.file.getCanonicalPath())||!same(before,attributes(e.file)))throw changed();
  return digest.digest();
 }
 private static IOException changed(){return new IOException("Save đang thay đổi. Hãy lưu và thoát hẳn game rồi thử lại.");}
 static Result write(Game g,File privateSaves,File output)throws Exception {return write(g.engine,g.root(),g.webRoot(),privateSaves,output);}
 static Result write(String engine,File game,File web,File privateSaves,File output)throws Exception {
  List<Entry> rows=snapshot(engine,game,web,privateSaves);
  if(rows.isEmpty())throw new IOException("Chưa tìm thấy save "+engine+". Hãy lưu game trước.");
  long total=0;for(Entry e:rows){if(e.attrs.size()>MAX_BYTES-total)throw new IOException("Save vượt giới hạn 512 MB");total+=e.attrs.size();if(total>MAX_BYTES)throw new IOException("Save vượt giới hạn 512 MB");}
  Map<String,byte[]> hashes=new HashMap<>();boolean ok=false;
  try{
   try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))){
    for(Entry e:rows){ZipEntry item=new ZipEntry(e.path);item.setTime(e.attrs.lastModifiedTime().toMillis());zip.putNextEntry(item);hashes.put(e.path,transfer(e,zip));zip.closeEntry();}
   }
   List<Entry> after=snapshot(engine,game,web,privateSaves);
   if(after.size()!=rows.size())throw changed();
   for(int i=0;i<rows.size();i++){Entry a=rows.get(i),b=after.get(i);if(!a.path.equals(b.path)||!a.file.equals(b.file)||!same(a.attrs,b.attrs)||!Arrays.equals(hashes.get(a.path),transfer(b,null)))throw changed();}
   ok=true;return new Result(rows.size(),total);
  }finally{if(!ok)output.delete();}
 }
}
