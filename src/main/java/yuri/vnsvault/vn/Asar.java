package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** ASAR is a data container, never an Electron executable. */
final class Asar {
 static final String SOURCE_MARKER=".yuri-asar-source";
 static long le(RandomAccessFile f)throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(f.readInt()));}
 static File locate(File f){Game.Probe p=new Game.Probe(f);for(String path:new String[]{"resources/app.asar","Contents/Resources/app.asar","app.asar","resources/app/app.asar"}){File a=p.find(path);if(a!=null&&a.isFile())return a;}return null;}
 static final class Entry{String name;long size,off;boolean unpacked;Entry(String n,long s,long o,boolean u){name=n;size=s;off=o;unpacked=u;}}
 static final class Layout {
  final List<Entry> entries=new ArrayList<>();long data,total;String webPrefix;
 }
 static void scan(JSONObject j,String prefix,Layout l,int depth,long length)throws Exception{
  if(depth>64)throw new IOException("ASAR quá sâu");
  for(Iterator<String> it=j.keys();it.hasNext();){
   ImportProgress.check();String n=it.next();if(n.isEmpty()||n.equals("..")||n.equals(".")||n.contains("/")||n.contains("\\"))throw new IOException("Đường dẫn ASAR không an toàn");
   String path=ArchivePath.checked(prefix+n,false);if(path.equals(SOURCE_MARKER))throw new IOException("ASAR chứa dấu nội bộ");
   JSONObject obj=j.getJSONObject(n);
   if(obj.has("files")){scan(obj.getJSONObject("files"),path+"/",l,depth+1,length);continue;}
   if(obj.has("link"))continue; // Do not create archive-controlled symlinks.
   boolean unpacked=obj.optBoolean("unpacked");long len=obj.optLong("size",-1),off=unpacked?0:Long.parseLong(obj.optString("offset","-1"));
   if(len<0||off<0||(!unpacked&&(off>length-l.data||len>length-l.data-off)))throw new IOException("ASAR entry ngoài phạm vi");
   if(l.entries.size()>=ArchivePath.MAX_ENTRIES||len>ArchivePath.MAX_BYTES-l.total)throw new IOException("ASAR quá lớn");
   l.total+=len;l.entries.add(new Entry(path,len,off,unpacked));
  }
 }
 static Layout layout(RandomAccessFile rf)throws Exception{
  Layout l=new Layout();long outer=le(rf),header=le(rf),payload=le(rf),n=le(rf);l.data=8+header;
  if(outer!=4||header<8||header>64L*1024*1024||l.data>rf.length()||payload<4||payload>header||n<1||n>header-8)throw new IOException("ASAR header lỗi");
  byte[] json=new byte[(int)n];rf.readFully(json);scan(new JSONObject(new String(json,StandardCharsets.UTF_8)).getJSONObject("files"),"",l,0,rf.length());
  // Require both a real HTML entry and a specific Tyrano marker in the same
  // web root. Merely being an Electron package does not identify a game.
  Set<String> paths=new HashSet<>();for(Entry e:l.entries)paths.add(e.name.toLowerCase(Locale.ROOT));
  for(Entry e:l.entries){String name=e.name.toLowerCase(Locale.ROOT);if(!name.endsWith("index.html")||!(name.equals("index.html")||name.endsWith("/index.html")))continue;
   String prefix=name.substring(0,name.length()-"index.html".length());
   if(paths.contains(prefix+"tyrano/plugins/kag/kag.js")||paths.contains(prefix+"tyrano/kag/kag.js")||paths.contains(prefix+"tyrano/tyrano.js")||(paths.contains(prefix+"data/system/config.tjs")&&paths.contains(prefix+"tyrano/libs.js"))){
    String actual=e.name.substring(0,e.name.length()-"index.html".length());
    if(l.webPrefix==null||actual.length()<l.webPrefix.length())l.webPrefix=actual;
   }
  }
  return l;
 }
 static boolean isTyrano(File a)throws Exception{try(RandomAccessFile rf=new RandomAccessFile(a,"r")){return layout(rf).webPrefix!=null;}}
 static File extract(File archive,File companion,File dest)throws Exception{
  try(RandomAccessFile rf=new RandomAccessFile(archive,"r")){
   Layout l=layout(rf);if(l.webPrefix==null)throw new IOException("ASAR không chứa game TyranoScript (Electron thông thường không được hỗ trợ)");
   FilesUtil.phase("Đang trích xuất dữ liệu TyranoScript từ ASAR");ImportProgress.expect(l.total);
   byte[] b=new byte[131072];for(Entry e:l.entries){
    ImportProgress.check();ImportProgress.file(e.name);File f=ArchivePath.newOutput(dest,e.name);
    try(OutputStream out=new BufferedOutputStream(new FileOutputStream(f))){
     if(e.unpacked){
      if(companion==null||!companion.isDirectory()||Files.isSymbolicLink(companion.toPath()))throw new IOException("Thiếu "+archive.getName()+".unpacked. Hãy chọn thư mục chứa cả ASAR và thư mục .unpacked.");
      File src=ArchivePath.destination(companion,e.name);if(!src.isFile()||src.length()!=e.size)throw new IOException("Thiếu/sai kích thước ASAR unpacked: "+e.name);
      try(InputStream in=new FileInputStream(src)){long remain=e.size;while(remain>0){ImportProgress.check();int len=in.read(b,0,(int)Math.min(b.length,remain));if(len<0)throw new EOFException();out.write(b,0,len);ImportProgress.bytes(len);remain-=len;}}
     }else{rf.seek(l.data+e.off);long remain=e.size;while(remain>0){ImportProgress.check();int len=rf.read(b,0,(int)Math.min(b.length,remain));if(len<0)throw new EOFException();out.write(b,0,len);ImportProgress.bytes(len);remain-=len;}}
    }
   }
   File web=l.webPrefix.isEmpty()?dest:ArchivePath.destination(dest,l.webPrefix.substring(0,l.webPrefix.length()-1));
   Game game=Game.detect(web);if(game==null||!"TyranoScript".equals(game.engine))throw new IOException("Không tìm thấy tệp chạy TyranoScript sau khi giải nén");
   ImportProgress.finish();return web;
  }
 }
 static File companion(File archive){return new File(archive.getParentFile(),archive.getName()+".unpacked");}
 // Existing archive/folder-copy path: only write beneath the owned import stage.
 static File extractTyrano(File root)throws Exception{
  File a=locate(root);if(a==null||!isTyrano(a))return null;
  File dest=new File(root,"lx-asar-extracted");if(dest.isDirectory()){Game old=Game.detect(dest);if(old!=null&&"TyranoScript".equals(old.engine))return dest;}
  return stage(a,companion(a),root,"lx-asar-extracted",null);
 }
 private static File stage(File archive,File companion,File base,String name,String identity)throws Exception{
  File tmp=Files.createTempDirectory(base.toPath(),".yuri-asar-stage-").toFile();
  try{
   File web=extract(archive,companion,tmp);String rel=tmp.toPath().relativize(web.toPath()).toString();
   // The published root is the real web root, so nested resources play without
   // a second scan. Keep outer archive entries alongside it if needed.
   if(identity!=null)Files.write(new File(tmp,SOURCE_MARKER).toPath(),(identity+"\n"+rel).getBytes(StandardCharsets.UTF_8),StandardOpenOption.CREATE_NEW);
   for(int i=1;i<=10000;i++){
    File target=new File(base,i==1?name:name+" ("+i+")");if(Files.exists(target.toPath(),LinkOption.NOFOLLOW_LINKS))continue;
    ImportProgress.check();
    try{Files.move(tmp.toPath(),target.toPath());return rel.isEmpty()?target:new File(target,rel);}catch(FileAlreadyExistsException ignored){}
   }
   throw new IOException("Không tạo được thư mục ASAR");
  }finally{FilesUtil.remove(tmp);}
 }
 /** Linked scans inspect headers only; extraction starts only after user
  * selects an ASAR candidate. Existing managed copies are reused. */
 static Game discover(File sourceRoot,File base)throws Exception{
  File a=locate(sourceRoot);if(a==null)return null;
  File existing=existing(sourceRoot,a,base);if(existing!=null){Game g=Game.detect(existing);g.title=sourceRoot.getName();g.linked=false;return g;}
  if(!isTyrano(a))throw new IOException("ASAR không chứa game TyranoScript (Electron thông thường không được hỗ trợ)");
  Game g=new Game(sourceRoot.getName(),"TyranoScript",sourceRoot,"");g.pendingAsar=true;return g;
 }
 private static String identity(File a)throws IOException{return UUID.nameUUIDFromBytes(a.getCanonicalPath().getBytes(StandardCharsets.UTF_8)).toString();}
 private static File existing(File sourceRoot,File a,File base)throws IOException{
  if(base==null||!base.isDirectory())return null;
  String fingerprint=identity(a),name=ImportNames.base(sourceRoot.getName(),false);
  File[] dirs=base.listFiles(f->f.isDirectory()&&(f.getName().equals(name)||f.getName().startsWith(name+" (")));
  if(dirs!=null)for(File candidate:dirs){File found=findMaterialized(candidate,fingerprint,0);if(found!=null)return found;}
  return null;
 }
 static synchronized File materialize(File sourceRoot,File base)throws Exception{
  File a=locate(sourceRoot);if(a==null)throw new IOException("Không tìm thấy app.asar");
  File existing=existing(sourceRoot,a,base);if(existing!=null)return existing;
  File managed=base.getCanonicalFile(),source=sourceRoot.getCanonicalFile();
  if(managed.equals(source)||managed.getPath().startsWith(source.getPath()+File.separator))throw new IOException("Thư mục đích nằm trong game gốc; không thể giải nén an toàn");
  GameFolders.prepare(managed);
  return stage(a,companion(a),managed,ImportNames.base(sourceRoot.getName(),false),identity(a));
 }
 static Game prepare(Game pending,File base)throws Exception{
  if(!pending.pendingAsar)return pending;
  File web=materialize(pending.root(),base);
  Game g=Game.detect(web);if(g==null||!"TyranoScript".equals(g.engine))throw new IOException("Không tìm được game TyranoScript đã giải nén");
  g.title=pending.title;g.id=pending.id;g.port=pending.port;g.linked=false;return g;
 }
 private static File findMaterialized(File dir,String identity,int depth)throws IOException{
  if(Files.isSymbolicLink(dir.toPath()))return null;
  File marker=new File(dir,SOURCE_MARKER);
  if(marker.isFile()&&!Files.isSymbolicLink(marker.toPath())&&marker.length()<=4200){
   String[] fields=new String(Files.readAllBytes(marker.toPath()),StandardCharsets.UTF_8).split("\\n",2);
   if(fields.length==2&&identity.equals(fields[0])){
    File web=fields[1].isEmpty()?dir:ArchivePath.destination(dir,fields[1]);
    Game g=Game.detect(web);if(g!=null&&"TyranoScript".equals(g.engine))return web;
   }
  }
  return null;
 }
}
