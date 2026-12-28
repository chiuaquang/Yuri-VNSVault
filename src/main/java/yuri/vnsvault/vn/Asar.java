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
 /** A read-only view over one ASAR. Each response uses a separate file
  * descriptor and a bounded slice, so concurrent requests cannot share seek
  * positions or accidentally read the next file. No entries are extracted. */
 static final class Reader {
  final File archive,companion;final Layout layout;final long length,modified;
  final Map<String,Entry> exact=new HashMap<>(),folded=new HashMap<>();
  Reader(File a)throws Exception{
   if(!a.isFile()||!a.canRead()||Files.isSymbolicLink(a.toPath()))throw new IOException("Không đọc được ASAR");
   archive=a.getCanonicalFile();companion=companion(archive);length=archive.length();modified=archive.lastModified();
   try(RandomAccessFile rf=new RandomAccessFile(archive,"r")){layout=layout(rf);}
   if(layout.webPrefix==null)throw new IOException("ASAR không chứa game TyranoScript (Electron thông thường không được hỗ trợ)");
   for(Entry e:layout.entries){
    if(exact.put(e.name,e)!=null)throw new IOException("ASAR chứa tên trùng");
    String k=fold(e.name);if(folded.containsKey(k))folded.put(k,null);else folded.put(k,e);
    if(e.unpacked)unpacked(e);
   }
  }
  private static String fold(String s){return s.toLowerCase(Locale.ROOT);}
  File unpacked(Entry e)throws IOException{
   if(!companion.isDirectory()||Files.isSymbolicLink(companion.toPath()))throw new IOException("Thiếu "+archive.getName()+".unpacked. Chọn cả thư mục chứa ASAR.");
   File f=ArchivePath.destination(companion,e.name);
   if(!f.equals(new File(companion.getCanonicalFile(),e.name).getAbsoluteFile())||!f.isFile()||f.length()!=e.size||Files.isSymbolicLink(f.toPath()))
    throw new IOException("Thiếu hoặc không an toàn: "+e.name);
   return f;
  }
  Entry find(String rel)throws IOException{
   if(rel.startsWith("/")||rel.endsWith("/")||rel.contains("//"))throw new IOException("Đường dẫn ASAR không an toàn");
   String checked=ArchivePath.checked(rel,false);if(!checked.equals(rel))throw new IOException("Đường dẫn ASAR không an toàn");
   String path=layout.webPrefix+checked;Entry e=exact.get(path);
   if(e==null)e=folded.get(fold(path));
   return e;
  }
  List<Entry> scenarios(){
   List<Entry> out=new ArrayList<>();String prefix=fold(layout.webPrefix+"data/scenario/");
   for(Entry e:layout.entries)if(fold(e.name).startsWith(prefix)&&fold(e.name).endsWith(".ks"))out.add(e);
   out.sort(Comparator.comparing(e->e.name));return out;
  }
  InputStream open(Entry e,long offset,long count)throws IOException{
   if(e==null||exact.get(e.name)!=e||offset<0||count<0||offset>e.size||count>e.size-offset)throw new IOException("Phạm vi ASAR không hợp lệ");
   if(archive.length()!=length||archive.lastModified()!=modified)throw new IOException("ASAR đã thay đổi. Hãy mở lại game.");
   RandomAccessFile rf=new RandomAccessFile(e.unpacked?unpacked(e):archive,"r");
   try{rf.seek((e.unpacked?0:layout.data+e.off)+offset);}
   catch(IOException ex){rf.close();throw ex;}
   return new InputStream(){
    long remaining=count;
    public int read()throws IOException{if(remaining==0)return -1;int n=rf.read();if(n<0)throw new EOFException();remaining--;return n;}
    public int read(byte[] b,int off,int len)throws IOException{if(off<0||len<0||off>b.length-len)throw new IndexOutOfBoundsException();if(len==0)return 0;if(remaining==0)return -1;int n=rf.read(b,off,(int)Math.min(len,remaining));if(n<0)throw new EOFException();remaining-=n;return n;}
    public void close()throws IOException{rf.close();}
   };
  }
  String text(Entry e)throws IOException{
   if(e==null||e.size>32L*1024*1024)throw new IOException("Tệp ASAR quá lớn hoặc không tồn tại");
   try(InputStream in=open(e,0,e.size);ByteArrayOutputStream b=new ByteArrayOutputStream()){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1){ImportProgress.check();b.write(buf,0,n);}return b.toString("UTF-8");}
  }
 }
 static boolean isTyrano(File a)throws Exception{try(RandomAccessFile rf=new RandomAccessFile(a,"r")){return layout(rf).webPrefix!=null;}}
 static File companion(File archive){return new File(archive.getParentFile(),archive.getName()+".unpacked");}
 static Reader open(Game g)throws Exception{
  if(!g.packedAsar())throw new IOException("Game không dùng ASAR");
  File archive=ArchivePath.destination(g.root(),g.asar);
  if(!archive.equals(new File(g.root().getCanonicalFile(),g.asar).getAbsoluteFile()))throw new IOException("Đường dẫn ASAR không an toàn");
  return new Reader(archive);
 }
 static Game discover(File sourceRoot,File unused)throws Exception{
  File a=locate(sourceRoot);return a==null?null:discoverFile(sourceRoot,a);
 }
 static Game discoverFile(File sourceRoot,File a)throws Exception{
  File root=sourceRoot.getCanonicalFile();File archive=a.getCanonicalFile();
  if(!archive.getPath().startsWith(root.getPath()+File.separator)||!archive.equals(a.getAbsoluteFile()))throw new IOException("Đường dẫn ASAR không an toàn");
  Reader reader=new Reader(archive);
  Game g=new Game(root.getName(),"TyranoScript",root,reader.layout.webPrefix+"index.html");
  g.asar=root.toPath().relativize(archive.toPath()).toString().replace(File.separatorChar,'/');
  g.linked=true;return g;
 }
 // SAF may require copying an opaque container to accessible storage. Copy
 // only the ASAR bytes (and declared loose companions), never packed entries.
 static File copyContainer(File archive,File sourceCompanion,File dest)throws Exception{
  Reader reader=null;
  if(sourceCompanion!=null)reader=new Reader(archive);
  else {try(RandomAccessFile rf=new RandomAccessFile(archive,"r")){Layout l=layout(rf);if(l.webPrefix==null)throw new IOException("ASAR không chứa game TyranoScript");for(Entry e:l.entries)if(e.unpacked)throw new IOException("Chọn thư mục chứa ASAR và .unpacked");}}
  File result=ArchivePath.newOutput(dest,"app.asar");
  FilesUtil.phase("Đang sao chép ASAR nguyên vẹn (không giải nén)");ImportProgress.expect(archive.length());
  try(InputStream in=new FileInputStream(archive);OutputStream out=new FileOutputStream(result)){FilesUtil.copy(in,out);}
  if(reader!=null)for(Entry e:reader.layout.entries)if(e.unpacked){
   File f=ArchivePath.newOutput(companion(result),e.name);
   try(InputStream in=reader.open(e,0,e.size);OutputStream out=new FileOutputStream(f)){FilesUtil.copy(in,out);}
  }
  ImportProgress.finish();return null;
 }
}
