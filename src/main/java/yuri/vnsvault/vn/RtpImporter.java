package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;

/** Imports only RTP resource trees into the exact mkxp launch directory; never runs installers. */
final class RtpImporter {
 static final String[] LABELS={"RPG Maker XP","RPG Maker VX","RPG Maker VX Ace"};
 static final String[] DIRS={"Standard","RPGVX","RPGVXAce"};
 static final String OFFICIAL_PAGE="https://www.rpgmakerweb.com/run-time-package";
 static final String[] DOWNLOAD_URLS={
  "https://assets.rpgmakerweb.com/xp_rtp104e.exe",
  "https://assets.rpgmakerweb.com/vx_rtp102e.zip",
  "https://assets.rpgmakerweb.com/RPGVXAce_RTP.zip"
 };
 static final String[] DOWNLOAD_NAMES={"xp_rtp104e.exe","vx_rtp102e.zip","RPGVXAce_RTP.zip"};
 static final int MAX_FILES=60000,MAX_DEPTH=24,MAX_SCAN=100;
 static final long MAX_BYTES=8L*1024*1024*1024,MAX_FILE=2L*1024*1024*1024;
 private static final Set<String> IMAGE=new HashSet<>(Arrays.asList("png","jpg","jpeg","bmp","gif","webp","tga"));
 private static final Set<String> AUDIO=new HashSet<>(Arrays.asList("ogg","wav","mp3","mid","midi","wma","m4a","aac","flac","opus"));
 private static final Set<String> FONT=new HashSet<>(Arrays.asList("ttf","otf","ttc"));
 private static final Set<String> MOVIE=new HashSet<>(Arrays.asList("ogv","mp4","avi","webm","mpeg"));
 private RtpImporter(){}
 interface Listener{void progress(String message,int percent);}
 interface InstallerExtractor{void extract(File exe, File dest,Session session)throws IOException;}
 static final class Session {
  final Listener listener;volatile boolean cancelled,committed;volatile long lastActivity=System.nanoTime();
  private volatile Closeable active;private volatile Runnable cancelProvider;
  private long lastNotify=0;
  Session(Listener listener){this.listener=listener;}
  void check()throws InterruptedIOException{if(cancelled||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã hủy nhập RTP");}
  boolean cancel(){synchronized(this){if(committed||cancelled)return false;cancelled=true;}Closeable old=active;Runnable provider=cancelProvider;if(provider!=null){Thread t=new Thread(()->{try{provider.run();}catch(Exception ignored){}},"rtp-cancel-provider");t.setDaemon(true);t.start();}if(old!=null){Thread t=new Thread(()->{try{old.close();}catch(IOException ignored){}},"rtp-cancel-stream");t.setDaemon(true);t.start();}return true;}
  void provider(Runnable cancel)throws InterruptedIOException{cancelProvider=cancel;check();}
  void active(Closeable in)throws IOException{active=in;if(cancelled){try{if(in!=null)in.close();}finally{check();}}check();}
  void release(Closeable in){if(active==in)active=null;}
  void activity(){lastActivity=System.nanoTime();}
  boolean stalled(long millis){return !committed&&!cancelled&&(System.nanoTime()-lastActivity)/1000000L>millis;}
  void report(String message,int percent,boolean force){long now=System.nanoTime();if(force||(now-lastNotify)/1000000L>=250){lastNotify=now;listener.progress(message,percent);}}
 }
 abstract static class Node {
  final String name;final boolean directory;final long size;
  Node(String name,boolean directory,long size){this.name=name;this.directory=directory;this.size=size;}
  abstract List<Node> children()throws IOException;
  abstract InputStream open()throws IOException;
  long crc(){return -1;}
 }
 static Node local(File root)throws IOException{
  File f=root.getCanonicalFile();if(!f.isDirectory()||!f.canRead())throw new IOException("Không đọc được thư mục RTP đã chọn.");return new LocalNode(f,f);
 }
 private static final class LocalNode extends Node {
  final File root,file;
  LocalNode(File root,File file){super(file.getName(),file.isDirectory(),file.isFile()?file.length():-1);this.root=root;this.file=file;}
  List<Node> children()throws IOException{
   File[] all=file.listFiles();if(all==null)throw new IOException("Không đọc được thư mục "+name);
   if(all.length>MAX_FILES)throw new IOException("Thư mục quá nhiều tệp; chọn riêng thư mục RTP.");
   List<Node> result=new ArrayList<>();for(File f:all){if(Files.isSymbolicLink(f.toPath()))continue;File canonical=f.getCanonicalFile();if(!canonical.getPath().startsWith(root.getPath()+File.separator))continue;if(canonical.isDirectory()||canonical.isFile())result.add(new LocalNode(root,canonical));}return result;
  }
  InputStream open()throws IOException{
   if(!file.isFile()||Files.isSymbolicLink(file.toPath())||!file.getCanonicalPath().startsWith(root.getPath()+File.separator))throw new IOException("Đường dẫn RTP thay đổi.");return new FileInputStream(file);
  }
 }
 static final class ZipTree implements Closeable {
  final ZipFile zip;final ZipNode root;
  ZipTree(File archive,Session s)throws IOException{this(archive,archive.getName(),s);}
  ZipTree(File archive,String sourceName,Session s)throws IOException{
   zip=new ZipFile(archive);root=new ZipNode(zip,sourceName,true,null);int count=0;
   try{
    for(Enumeration<? extends ZipEntry> it=zip.entries();it.hasMoreElements();){
     s.check();s.activity();ZipEntry entry=it.nextElement();if(++count>MAX_FILES)throw new IOException("ZIP có quá nhiều tệp.");
     if(entry.isDirectory()&&(entry.getName().equals(".")||entry.getName().equals("./")))continue;String path=ArchivePath.checked(entry.getName(),true);String[] parts=path.split("/");if(parts.length>MAX_DEPTH)throw new IOException("ZIP có đường dẫn quá sâu.");
     ZipNode parent=root;for(int i=0;i<parts.length;i++){
      boolean folder=i<parts.length-1||entry.isDirectory();ZipNode existing=parent.nodes.get(parts[i]);
      if(existing==null){existing=new ZipNode(zip,parts[i],folder,folder?null:entry);parent.nodes.put(parts[i],existing);}
      else if(existing.directory!=folder||!folder)throw new IOException("ZIP có tên tệp trùng hoặc cấu trúc không hợp lệ.");
      parent=existing;
     }
    }
   }catch(Exception e){zip.close();throw e;}
  }
  public void close()throws IOException{zip.close();}
 }
 private static final class ZipNode extends Node {
  final ZipFile zip;final ZipEntry entry;final Map<String,ZipNode> nodes=new LinkedHashMap<>();
  ZipNode(ZipFile zip,String name,boolean directory,ZipEntry e){super(name,directory,e==null?-1:e.getSize());this.zip=zip;entry=e;}
  List<Node> children(){return new ArrayList<>(nodes.values());}
  InputStream open()throws IOException{return zip.getInputStream(entry);}
  long crc(){return entry==null?-1:entry.getCrc();}
 }
 static final class Result {
  final File path;final int files;final long bytes;final boolean hasAudio;
  Result(File path,int files,long bytes,boolean hasAudio){this.path=path;this.files=files;this.bytes=bytes;this.hasAudio=hasAudio;}
 }
 private static int typeHint(String name){
  String n=name.toLowerCase(Locale.ROOT).replaceAll("\\.(zip|exe|7z|rar)$","").replaceAll("[^a-z0-9]","");
  if(n.contains("vxace")||n.equals("ace")||n.equals("rtp3"))return 2;
  if(n.equals("rpgvx")||n.contains("rpgmakervx")||n.equals("vx")||n.startsWith("vxrtp")||n.equals("rtp2"))return 1;
  if(n.equals("standard")||n.contains("rpgmakerxp")||n.equals("rpgxp")||n.equals("xp")||n.startsWith("xprtp")||n.equals("rtp1"))return 0;
  return -1;
 }
 private static boolean named(Node n,String name){return n.directory&&n.name.equalsIgnoreCase(name);}
 private static Node dir(List<Node> list,String name)throws IOException{
  Node found=null;for(Node n:list)if(named(n,name)){if(found!=null)throw new IOException("Có nhiều thư mục "+name+" trùng tên.");found=n;}return found;
 }
 private static final class Root{final Node node;final List<Node> children;final int hint;Root(Node n,List<Node> c,int h){node=n;children=c;hint=h;}}
 private static final class NoResources extends IOException{
  final List<Node> archives;final List<Installer> installers;final boolean installer;
  NoResources(List<Node> archives,List<Installer> installers,boolean installer){super("Không tìm thấy tài nguyên Graphics trong nguồn đã chọn.");this.archives=archives;this.installers=installers;this.installer=installer;}
 }
 private static final class Installer{
  final Node exe;final List<Node> parts;
  Installer(Node exe,List<Node> siblings){this.exe=exe;parts=new ArrayList<>();
   String stem=exe.name.substring(0,exe.name.length()-4).toLowerCase(Locale.ROOT);
   for(Node n:siblings){String name=n.name.toLowerCase(Locale.ROOT);if(!n.directory&&name.startsWith(stem+"-")&&name.endsWith(".bin"))parts.add(n);}
  }
 }
 static boolean installerName(String filename){
  String n=filename.toLowerCase(Locale.ROOT);
  return n.endsWith(".exe")||n.endsWith(".msi")||n.endsWith(".cab")||n.matches("setup[-.]?.*\\.bin");
 }
 static String installerMessage(int edition){
  return "Nguồn này là bộ cài Windows "+LABELS[edition]+", chưa phải thư mục tài nguyên RTP. Không trích xuất được bằng bộ đọc Inno Setup. Yuri không chạy Setup.exe/Setup.msi.\n"
   +"Trên Windows: mở gói RTP chính thức, chạy bộ cài và chọn thư mục đích. Sao chép thư mục RTP đã cài (có Graphics và Audio) sang điện thoại. Trong Yuri vào Engine → Nhập RTP → "+LABELS[edition]+" → Chọn thư mục (hoặc ZIP nén thư mục đó).";
 }
 /** Search only shallow wrappers, skip assets. Avoid blindly copying every file from Download/SD. */
 private static Root find(Node start,int edition,Session s)throws IOException{
  ArrayDeque<Node> queue=new ArrayDeque<>();ArrayDeque<Integer> depth=new ArrayDeque<>(),hints=new ArrayDeque<>();queue.add(start);depth.add(0);hints.add(typeHint(start.name));
  List<Root> candidates=new ArrayList<>();List<Node> archives=new ArrayList<>();List<Installer> installers=new ArrayList<>();boolean installer=false;int visited=0;
  while(!queue.isEmpty()){
   s.check();Node n=queue.remove();int d=depth.remove(),hint=hints.remove();if(++visited>MAX_SCAN)throw new IOException("Thư mục quá rộng. Hãy chọn đúng thư mục RTP chứa Graphics và Audio.");
   s.report("Đang tìm đúng thư mục RTP • "+visited+" thư mục\n"+n.name,-1,false);s.activity();
   List<Node> children=new ArrayList<>(n.children());s.activity();if(dir(children,"Graphics")!=null){
    for(Node child:children)if(!child.directory&&(child.name.equalsIgnoreCase("Game.ini")||child.name.toLowerCase(Locale.ROOT).endsWith(".rgssad")||child.name.toLowerCase(Locale.ROOT).endsWith(".rgss2a")||child.name.toLowerCase(Locale.ROOT).endsWith(".rgss3a")))throw new IOException("Đây là thư mục game, không phải bộ RTP riêng.");
    Root candidate=new Root(n,children,hint);
    if(d==0){if(candidate.hint>=0&&candidate.hint!=edition)throw new IOException("Đã chọn sai loại RTP: "+LABELS[candidate.hint]+".");return candidate;}
    candidates.add(candidate);continue;
   }
   for(Node child:children)if(!child.directory){if(installerName(child.name))installer=true;String lower=child.name.toLowerCase(Locale.ROOT);if(lower.endsWith(".exe"))installers.add(new Installer(child,children));if(lower.endsWith(".zip"))archives.add(child);}
   if(d>=8)continue;
   children.sort(Comparator.comparingInt(child->typeHint(child.name)==edition?0:1));
   for(Node child:children)if(child.directory&&!child.name.startsWith(".")&&!Arrays.asList("graphics","audio","fonts","movies","save","saves","cache","data","images").contains(child.name.toLowerCase(Locale.ROOT))){
    if(queue.size()+visited>=MAX_SCAN)throw new IOException("Thư mục quá rộng. Hãy chọn riêng thư mục RTP đã giải nén.");queue.add(child);depth.add(d+1);int h=typeHint(child.name);hints.add(h>=0?h:hint);
   }
  }
  List<Root> preferred=new ArrayList<>(),generic=new ArrayList<>();
  for(Root c:candidates)if(c.hint==edition)preferred.add(c);else if(c.hint<0)generic.add(c);
  if(preferred.size()==1)return preferred.get(0);
  if(preferred.isEmpty()&&generic.size()==1)return generic.get(0);
  if(!candidates.isEmpty())throw new IOException("Không xác định duy nhất RTP "+LABELS[edition]+". Chọn đúng thư mục chứa Graphics và Audio của loại này.");
  throw new NoResources(archives,installers,installer);
 }
 private static final class Item {final Node node;final String path;Item(Node n,String p){node=n;path=p;}}
 private static final class Plan {final List<Item> files=new ArrayList<>();final HashSet<String> paths=new HashSet<>();long bytes;boolean known=true;int graphics,audio,dirs;}
 private static final Map<String,String> CANON=new HashMap<>();
 static{for(String n:new String[]{"Animations","Autotiles","Battlebacks","Battlebacks1","Battlebacks2","Battlers","Characters","Faces","Fogs","Gameovers","Icons","Panoramas","Parallaxes","Pictures","System","Tilesets","Titles","Titles1","Titles2","Transitions","Windowskins","BGM","BGS","ME","SE"})CANON.put(n.toLowerCase(Locale.ROOT),n);}
 private static String component(String name)throws IOException{
  String v=ArchivePath.checked(name,false);if(!v.equals(name)||v.contains("/"))throw new IOException("Tên tệp RTP không an toàn.");return v;
 }
 private static String ext(String name){int p=name.lastIndexOf('.');return p<0?"":name.substring(p+1).toLowerCase(Locale.ROOT);}
 private static void plan(Node node,String path,String category,Plan plan,Session s,int depth)throws IOException{
  s.check();if(depth>MAX_DEPTH||++plan.dirs>MAX_FILES)throw new IOException("Cấu trúc RTP quá sâu hoặc nhiều thư mục.");
  s.activity();List<Node> children=node.children();s.activity();
  for(Node child:children){
   s.check();String n=component(child.name);if(n.startsWith("."))continue;
   if(child.directory){String next=depth==0?CANON.getOrDefault(n.toLowerCase(Locale.ROOT),n):n;plan(child,path+"/"+next,category,plan,s,depth+1);}
   else{
    Set<String> allowed=category.equals("Graphics")?IMAGE:category.equals("Audio")?AUDIO:category.equals("Fonts")?FONT:MOVIE;
    if(!allowed.contains(ext(n)))continue;
    if(child.size==0)continue;
    String rel=path+"/"+n;if(!plan.paths.add(rel.toLowerCase(Locale.ROOT)))throw new IOException("RTP có tệp trùng đường dẫn: "+rel);
    if(plan.files.size()>=MAX_FILES||child.size>MAX_FILE)throw new IOException("RTP quá lớn hoặc có quá nhiều tệp.");
    if(child.size<0)plan.known=false;else{if(child.size>MAX_BYTES-plan.bytes)throw new IOException("RTP vượt 8 GB.");plan.bytes+=child.size;}
    plan.files.add(new Item(child,rel));if(category.equals("Graphics"))plan.graphics++;if(category.equals("Audio"))plan.audio++;
    s.report("Đang thống kê RTP • "+plan.files.size()+" tài nguyên\n"+rel,-1,false);
   }
  }
 }
 private static String units(long n){return n>=1024L*1024*1024?String.format(Locale.US,"%.2f GB",n/1073741824d):String.format(Locale.US,"%.1f MB",n/1048576d);}
 private static int percent(long done,long total){return total>0?(int)Math.min(100,Math.max(0,100d*done/total)):-1;}
 static void spool(InputStream input,File archive,long size,Session s)throws IOException{
  if(input==null)throw new IOException("Không mở được ZIP RTP.");if(size>MAX_BYTES){input.close();throw new IOException("ZIP RTP vượt 8 GB.");}if(size>0&&archive.getParentFile().getUsableSpace()>0&&size>archive.getParentFile().getUsableSpace()){input.close();throw new IOException("Không đủ bộ nhớ để đọc ZIP RTP.");}
  long total=0;s.report("Đang đọc ZIP RTP…",size>0?0:-1,true);
  try(InputStream in=input;OutputStream out=new FileOutputStream(archive)){
   s.active(in);byte[] b=new byte[131072];int n;
   while((n=in.read(b))!=-1){s.check();if(n==0)continue;if(n>MAX_BYTES-total)throw new IOException("ZIP RTP vượt 8 GB.");total+=n;out.write(b,0,n);s.activity();s.report("Đang đọc ZIP RTP • "+units(total)+(size>0?" / "+units(size):""),percent(total,size),false);}
  }finally{s.release(input);}
  s.check();if(total==0||size>0&&total!=size)throw new IOException("ZIP RTP rỗng hoặc chưa tải xong.");
 }
 static Result install(Node start,File base,int edition,Session s)throws IOException{
  return install(start,base,edition,s,null);
 }
 static Result install(Node start,File base,int edition,Session s,InstallerExtractor extractor)throws IOException{
  return install(start,base,edition,s,0,extractor);
 }
 static Result installArchive(File archive,String name,File base,int edition,Session s)throws IOException{return installArchive(archive,name,base,edition,s,null);}
 static Result installArchive(File archive,String name,File base,int edition,Session s,InstallerExtractor extractor)throws IOException{
  // ZipFile checks the central directory and supports ZIP regardless of file extension.
  // An EXE that is not a resource ZIP must not be executed.
  try(ZipTree tree=new ZipTree(archive,name,s)){return install(tree.root,base,edition,s,0,extractor);}
  catch(ZipException e){
   if(installerName(name)){
    if(extractor!=null&&name.toLowerCase(Locale.ROOT).endsWith(".exe")){
     File stage=newInstallerStage(base);try{return extractInstall(archive,stage,base,edition,s,extractor);}finally{FilesUtil.remove(stage);}
    }
    throw new IOException(installerMessage(edition),e);
   }
   throw new IOException("Không đọc được ZIP RTP. Chọn ZIP đã giải nén từ bộ cài và chứa Graphics/Audio hợp lệ.",e);
  }
 }
 private static File newInstallerStage(File base)throws IOException{
  ArchivePath.ensureDirectory(base);File stage=new File(base,".rtp-extract-"+UUID.randomUUID());ArchivePath.ensureDirectory(stage);return stage;
 }
 private static Result extractInstall(File exe,File stage,File base,int edition,Session s,InstallerExtractor extractor)throws IOException{
  File out=new File(stage,"extracted");ArchivePath.ensureDirectory(out);
  try{extractor.extract(exe,out,s);}catch(InterruptedIOException ex){throw ex;}catch(IOException ex){throw new IOException(installerMessage(edition)+"\n"+ex.getMessage(),ex);}
  return install(local(out),base,edition,s,0,null);
 }
 private static Result install(Node start,File base,int edition,Session s,int archiveDepth,InstallerExtractor extractor)throws IOException{
  if(edition<0||edition>=DIRS.length)throw new IOException("Loại RTP không hợp lệ.");
  s.check();Root root;
  try{root=find(start,edition,s);}
  catch(NoResources missing){
   if(!missing.archives.isEmpty()&&archiveDepth<2){
    if(missing.archives.size()!=1)throw new IOException("Nguồn có nhiều ZIP lồng nhau. Hãy chọn riêng ZIP RTP "+LABELS[edition]+".");
    Node nested=missing.archives.get(0);ArchivePath.ensureDirectory(base);
    File tmp=File.createTempFile(".rtp-nested-", ".zip",base);
    try{
     spool(nested.open(),tmp,nested.size,s);
     try(ZipTree tree=new ZipTree(tmp,nested.name,s)){return install(tree.root,base,edition,s,archiveDepth+1,extractor);}
     catch(ZipException e){throw new IOException("ZIP RTP lồng nhau không hợp lệ.",e);}
    }finally{tmp.delete();}
   }
   if(extractor!=null&&!missing.installers.isEmpty()){
    if(missing.installers.size()!=1)throw new IOException("Nguồn có nhiều bộ cài EXE; hãy chọn riêng bộ RTP của "+LABELS[edition]+".");
    Installer installer=missing.installers.get(0);File stage=newInstallerStage(base);
    try{
     File exe=ArchivePath.newOutput(stage,component(installer.exe.name));spool(installer.exe.open(),exe,installer.exe.size,s);
     long total=exe.length();for(Node part:installer.parts){
      if(part.size>MAX_BYTES-total)throw new IOException("Bộ cài RTP quá lớn.");
      File f=ArchivePath.newOutput(stage,component(part.name));spool(part.open(),f,part.size,s);total+=f.length();if(total>MAX_BYTES)throw new IOException("Bộ cài RTP quá lớn.");
     }
     return extractInstall(exe,stage,base,edition,s,extractor);
    }finally{FilesUtil.remove(stage);}
   }
   if(missing.installer)throw new IOException(installerMessage(edition));
   throw new IOException("Không tìm thấy thư mục Graphics của RTP. Chọn đúng thư mục chứa Graphics và Audio hoặc ZIP chứa các thư mục đó.");
  }
  s.report("Đang thống kê tài nguyên RTP…",-1,true);
  Plan p=new Plan();for(String category:new String[]{"Graphics","Audio","Fonts","Movies"}){Node n=dir(root.children,category);if(n!=null)plan(n,category,category,p,s,0);}
  if(p.graphics==0)throw new IOException("Thư mục Graphics không có ảnh RTP hợp lệ. Hãy chọn bộ RTP đã giải nén.");
  ArchivePath.ensureDirectory(base);long usable=base.getUsableSpace();if(p.known&&usable>0&&p.bytes>usable)throw new IOException("Không đủ dung lượng trống cho RTP mới. RTP cũ được giữ nguyên.");
  File stage=new File(base,".rtp-stage-"+UUID.randomUUID()),target=new File(base,DIRS[edition]),backup=new File(base,"."+DIRS[edition]+".previous-"+UUID.randomUUID());
  ArchivePath.ensureDirectory(stage);boolean committed=false;long total=0;int completed=0;byte[] b=new byte[131072];
  try{
   s.report("Đang nhập "+LABELS[edition]+" • 0 / "+p.files.size()+" tệp",p.known?0:-1,true);
   for(Item item:p.files){
    s.check();File dst=ArchivePath.newOutput(stage,item.path);CRC32 crc=new CRC32();long written=0;
    try(InputStream in=item.node.open();OutputStream out=new FileOutputStream(dst)){
     if(in==null)throw new IOException("Không đọc được "+item.path);s.active(in);int n;
     while((n=in.read(b))!=-1){s.check();if(n==0)continue;if(n>MAX_FILE-written||n>MAX_BYTES-total)throw new IOException("RTP vượt giới hạn kích thước.");written+=n;total+=n;out.write(b,0,n);if(item.node.crc()>=0)crc.update(b,0,n);s.activity();s.report("Đang nhập "+LABELS[edition]+" • "+completed+" / "+p.files.size()+" tệp\n"+units(total)+(p.known?" / "+units(p.bytes):"")+"\n"+item.path,p.known?percent(total,p.bytes):-1,false);}
    }finally{s.active(null);}
    if(written<=0||item.node.size>=0&&written!=item.node.size||item.node.crc()>=0&&item.node.crc()!=crc.getValue())throw new IOException("Tệp RTP bị thiếu hoặc lỗi CRC: "+item.path);
    completed++;s.activity();s.report("Đang nhập "+LABELS[edition]+" • "+completed+" / "+p.files.size()+" tệp\n"+units(total)+(p.known?" / "+units(p.bytes):""),p.known?percent(total,p.bytes):-1,false);
   }
   synchronized(s){
    s.check();s.report("Đang xác nhận RTP đã nhập…",100,true);
    commit(stage,target,backup);s.committed=true;committed=true;
   }
   if(backup.exists())FilesUtil.remove(backup);s.report("Đã nhập "+completed+" tệp • "+units(total),100,true);
   return new Result(target,completed,total,p.audio>0);
  }finally{if(!committed&&stage.exists())FilesUtil.remove(stage);}
 }
 /** Directory rename is on the same private filesystem. Never replace existing RTP until validation passes. */
 static synchronized void commit(File stage,File target,File backup)throws IOException{
  if(!stage.isDirectory()||!new File(stage,"Graphics").isDirectory())throw new IOException("RTP mới chưa hoàn chỉnh.");
  if(Files.isSymbolicLink(target.toPath())||backup.exists())throw new IOException("Đường dẫn cài RTP không an toàn.");
  boolean old=target.exists();
  if(old&&!target.renameTo(backup))throw new IOException("Không tạo được bản dự phòng RTP cũ. Dữ liệu cũ vẫn giữ nguyên.");
  if(!stage.renameTo(target)){
   if(old&&!backup.renameTo(target))throw new IOException("Không cài được RTP; bản cũ vẫn ở "+backup.getName()+".");
   throw new IOException("Không thể cài RTP mới; RTP cũ vẫn giữ nguyên.");
  }
 }
 /** Upgrade a previously imported RTP to public storage without writing
  * over any user-selected destination. Copy and validate in an isolated
  * staging root; retain the original as a safe fallback. */
 static boolean migrate(File source,File publicBase,int edition)throws IOException{
  File target=new File(publicBase,DIRS[edition]);
  if(Files.isSymbolicLink(source.toPath())||!source.isDirectory()||!new File(source,"Graphics").isDirectory()||Files.exists(target.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS))return false;
  ArchivePath.ensureDirectory(publicBase);
  File temp=new File(publicBase,".rtp-migration-"+UUID.randomUUID());
  ArchivePath.ensureDirectory(temp);
  try{
   Result copied=install(local(source),temp,edition,new Session((msg,pct)->{}),null);
   synchronized(RtpImporter.class){
    if(Files.exists(target.toPath(),java.nio.file.LinkOption.NOFOLLOW_LINKS))return false;
    if(!copied.path.renameTo(target))throw new IOException("Không thể chuyển RTP tới Download.");
   }
   return true;
  }finally{FilesUtil.remove(temp);}
 }
 /** Repair an interrupted rename after process death, before starting another transaction. */
 static void recover(File base,int edition){
  File target=new File(base,DIRS[edition]);if(target.exists())return;
  File[] old=base.listFiles(f->f.isDirectory()&&f.getName().startsWith("."+DIRS[edition]+".previous-"));
  if(old!=null){Arrays.sort(old,Comparator.comparingLong(File::lastModified).reversed());for(File f:old)if(new File(f,"Graphics").isDirectory()&&f.renameTo(target))break;}
 }
}
