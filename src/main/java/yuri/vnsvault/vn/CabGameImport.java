package yuri.vnsvault.vn;

import android.content.Context;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.TimeUnit;

/** Reads a single Microsoft cabinet embedded in a Windows RPG Maker self-extractor.
 * The PE is only a container: run the bundled CAB reader, NEVER the game/installer.
 * All file paths and byte counts are checked before and after extraction. */
final class CabGameImport {
 static final int SEARCH_LIMIT=16*1024*1024, MAX_CANDIDATES=64;
 static final class Manifest {
  final Map<String,Long> files=new LinkedHashMap<>(); long bytes;
  boolean rgss(){
   for(String name:files.keySet()) {
    String n=name.toLowerCase(Locale.ROOT);
    if(n.equals("game.rgssad")||n.endsWith("/game.rgssad")||n.equals("game.rgss2a")||n.endsWith("/game.rgss2a")||n.equals("game.rgss3a")||n.endsWith("/game.rgss3a")||n.equals("data/scripts.rxdata")||n.endsWith("/data/scripts.rxdata")||n.equals("data/scripts.rvdata")||n.endsWith("/data/scripts.rvdata")||n.equals("data/scripts.rvdata2")||n.endsWith("/data/scripts.rvdata2")) return true;
   }
   return false;
  }
 }
 private static long u32(RandomAccessFile in)throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(in.readInt()));}
 private static int u16(RandomAccessFile in)throws IOException{return Short.toUnsignedInt(Short.reverseBytes(in.readShort()));}
 private static boolean sig(RandomAccessFile in,long offset,int signature)throws IOException{if(offset<0||offset>in.length()-4)return false;in.seek(offset);return in.readInt()==signature;}
 static Manifest inspect(File source)throws IOException {
  try(RandomAccessFile in=new RandomAccessFile(source,"r")){
   long len=in.length();if(len<36||len>ArchivePath.MAX_BYTES)return null;
   if(sig(in,0,0x4d534346))return parse(in,0);
   in.seek(0);if(in.readUnsignedShort()!=0x4d5a||len<64)return null;
   in.seek(0x3c);long pe=u32(in);if(pe<64||!sig(in,pe,0x50450000))return null;
   byte[] buf=new byte[64*1024+3];int prev=0;long pos=0,limit=Math.min(len,SEARCH_LIMIT);
   while(pos<limit){ImportProgress.check();int wanted=(int)Math.min(64*1024,limit-pos);in.seek(pos);in.readFully(buf,prev,wanted);
    for(int i=0;i+3<prev+wanted;i++)if(buf[i]=='M'&&buf[i+1]=='S'&&buf[i+2]=='C'&&buf[i+3]=='F'){
     long offset=pos-prev+i;
     if(offset>len-36)continue;
     in.seek(offset+4);long reserved=u32(in),cab=u32(in);
     // RPG Maker SFX stores a single cabinet through end-of-file. Do not
     // feed extra embedded payloads, multi-volume cabinets or PE code to the reader.
     if(reserved==0&&cab>=36&&cab==len-offset)return parse(in,offset);
    }
    int carry=Math.min(3,prev+wanted);System.arraycopy(buf,prev+wanted-carry,buf,0,carry);prev=carry;pos+=wanted;
   }
   return null;
  }
 }
 private static Manifest parse(RandomAccessFile in,long base)throws IOException {
  long end=in.length();in.seek(base+4);
  long reserved=u32(in),size=u32(in),reserved2=u32(in),filesOffset=u32(in),reserved3=u32(in);
  int minor=in.readUnsignedByte(),major=in.readUnsignedByte(),folders=u16(in),count=u16(in),flags=u16(in);u16(in);int cabinet=u16(in);
  if(reserved!=0||reserved2!=0||reserved3!=0||size!=end-base||major!=1||minor!=3||folders==0||count==0||cabinet!=0||(flags&~4)!=0)throw new IOException("Bộ cài CAB không hợp lệ hoặc chia nhiều phần.");
  int folderReserve=0;
  if((flags&4)!=0){int headerReserve=u16(in);folderReserve=in.readUnsignedByte();in.readUnsignedByte();if(in.getFilePointer()+headerReserve>end)throw new IOException("CAB header bị thiếu.");in.seek(in.getFilePointer()+headerReserve);}
  if(filesOffset<in.getFilePointer()-base+(long)folders*(8+folderReserve)||filesOffset>=size)throw new IOException("CAB có bảng tệp không hợp lệ.");
  long firstData=size;
  for(int i=0;i<folders;i++){long data=u32(in);int blocks=u16(in);u16(in);if(data<filesOffset||data>=size||blocks==0)throw new IOException("CAB có khối dữ liệu không hợp lệ.");firstData=Math.min(firstData,data);in.seek(in.getFilePointer()+folderReserve);}
  in.seek(base+filesOffset);Manifest m=new Manifest();Set<String> names=new HashSet<>(),dirs=new HashSet<>();
  for(int i=0;i<count;i++){
   ImportProgress.check();if(in.getFilePointer()+17>base+firstData)throw new IOException("CAB thiếu bảng tệp.");long n=u32(in);u32(in);int folder=u16(in);u16(in);u16(in);u16(in);
   if(folder>=folders)throw new IOException("CAB chia nhiều phần không hỗ trợ.");
   ByteArrayOutputStream raw=new ByteArrayOutputStream();int b;
   while((b=in.read())>0){if(raw.size()>=4096||in.getFilePointer()>base+firstData)throw new IOException("Tên tệp CAB quá dài hoặc hỏng.");raw.write(b);}
   if(b<0||in.getFilePointer()>base+firstData)throw new IOException("CAB thiếu tên tệp.");
   String given;try{given=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(raw.toByteArray())).toString();}catch(CharacterCodingException e){throw new IOException("CAB có tên tệp không hợp lệ hoặc mã hóa cũ chưa hỗ trợ.",e);}
   for(int k=0;k<given.length();k++)if(Character.isISOControl(given.charAt(k)))throw new IOException("CAB có ký tự điều khiển trong tên tệp.");
   String path=ArchivePath.checked(given,true);if(!path.equals(given.replace('\\','/'))||path.split("/").length>64)throw new IOException("CAB có đường dẫn không an toàn.");
   String fold=path.toLowerCase(Locale.ROOT);if(dirs.contains(fold)||!names.add(fold))throw new IOException("CAB có đường dẫn trùng.");
   int slash=fold.indexOf('/');while(slash>=0){String parent=fold.substring(0,slash);if(names.contains(parent))throw new IOException("CAB có tệp trùng với thư mục.");dirs.add(parent);slash=fold.indexOf('/',slash+1);}
   if(n>ArchivePath.MAX_BYTES-m.bytes)throw new IOException("CAB quá lớn.");m.files.put(path,n);m.bytes+=n;
  }
  return m;
 }
 static void extract(File bin,File source,File dest,Manifest manifest)throws IOException {
  if(manifest==null||!manifest.rgss())throw new IOException("Bộ cài CAB không chứa dữ liệu RPG Maker XP/VX/VX Ace.");
  if(bin==null||!bin.isFile()||!bin.canExecute())throw new IOException("Thiếu bộ đọc CAB ARM64.");
  File[] initial=dest.listFiles();if(initial==null||initial.length!=0)throw new IOException("Thư mục tạm của CAB không trống.");
  long free=dest.getUsableSpace();if(free>0&&manifest.bytes>free)throw new IOException("Không đủ bộ nhớ để giải nén bộ cài game.");
  FilesUtil.phase("Đang giải nén bộ cài RPG Maker CAB • "+manifest.files.size()+" tệp");ImportProgress.expect(manifest.bytes);
  ProcessBuilder builder=new ProcessBuilder(bin.getAbsolutePath(),"-s","-k","-n","-q","-d",dest.getAbsolutePath(),source.getAbsolutePath()).directory(dest).redirectErrorStream(true);
  // The native CAB reader is a bundled Android PIE executable. No inherited Windows libraries or executable are invoked.
  builder.environment().put("LC_ALL","C.UTF-8");
  Process process=builder.start();StringBuilder diagnostic=new StringBuilder();Thread drain=new Thread(()->{try(InputStream in=process.getInputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)if(diagnostic.length()<4096)diagnostic.append(new String(b,0,Math.min(n,4096-diagnostic.length()),StandardCharsets.UTF_8));}catch(IOException ignored){}},"yuri-cab-log");drain.setDaemon(true);drain.start();
  try{long last=0;while(!process.waitFor(200,TimeUnit.MILLISECONDS)){ImportProgress.check();long now=System.nanoTime();if(now-last>1_000_000_000L){last=now;progress(dest,manifest);}}drain.join(2000);ImportProgress.check();if(process.exitValue()!=0)throw new IOException("Không giải nén được bộ cài CAB (mã "+process.exitValue()+").");}
  catch(InterruptedException e){Thread.currentThread().interrupt();throw new InterruptedIOException("Đã hủy giải nén bộ cài CAB.");}
  finally{process.destroyForcibly();try{drain.join(500);}catch(InterruptedException e){Thread.currentThread().interrupt();}}
  Map<String,File> actual=new HashMap<>();collect(dest,dest,actual,0);
  if(actual.size()!=manifest.files.size())throw new IOException("Bộ cài CAB giải nén thiếu tệp.");
  for(Map.Entry<String,Long> row:manifest.files.entrySet()){ImportProgress.check();File f=actual.get(row.getKey());if(f==null||f.length()!=row.getValue())throw new IOException("CAB có tên hoặc kích thước tệp không khớp: "+row.getKey());}
  progress(dest,manifest);
 }
 private static void progress(File dest,Manifest manifest)throws InterruptedIOException{
  ImportProgress p=ImportProgress.CURRENT.get();if(p==null)return;long bytes=0;int count=0;
  for(Map.Entry<String,Long> row:manifest.files.entrySet()){ImportProgress.check();File f=new File(dest,row.getKey());if(f.isFile()){long n=Math.min(f.length(),row.getValue());bytes+=n;if(n==row.getValue())count++;}}
  p.bytes=bytes;p.files=count;p.publish(false);
 }
 private static void collect(File base,File dir,Map<String,File> rows,int depth)throws IOException{
  ImportProgress.check();if(depth>64)throw new IOException("CAB có thư mục quá sâu.");File[] list=dir.listFiles();if(list==null)throw new IOException("Không đọc được dữ liệu CAB.");
  for(File f:list){ImportProgress.check();if(Files.isSymbolicLink(f.toPath()))throw new IOException("CAB chứa liên kết không an toàn.");String rel=base.toPath().relativize(f.toPath()).toString().replace(File.separatorChar,'/');ArchivePath.destination(base,rel);
   if(f.isDirectory())collect(base,f,rows,depth+1);else if(!f.isFile()||rows.size()>=ArchivePath.MAX_ENTRIES||rows.put(rel,f)!=null)throw new IOException("CAB có tệp không hợp lệ.");}
 }
 static void expandImported(Context c,File root,List<Game> found)throws IOException{
  String dir=c.getApplicationInfo().nativeLibraryDir;expandImported(dir==null?null:new File(dir,"libyuri_cabextract.so"),root,found);
 }
 static void expandImported(File bin,File root,List<Game> found)throws IOException{
  if(!found.isEmpty())return;ArrayList<File> candidates=new ArrayList<>();gather(root,root,candidates,0,new int[]{0});
  for(File exe:candidates){ImportProgress.check();Manifest m=inspect(exe);if(m==null||!m.rgss())continue;
   File stage=Files.createTempDirectory(exe.getParentFile().toPath(),".yuri-cab-").toFile();
   boolean success=false;try{
    extract(bin,exe,stage,m);ArrayList<Game> games=new ArrayList<>();Game.scan(stage,games,0);
    if(games.isEmpty())throw new IOException("CAB không chứa game RPG Maker hợp lệ sau giải nén.");
    for(Game game:games)if(!Game.rgss(game.engine))throw new IOException("Engine CAB không hợp lệ.");
    ImportProgress.check();File previous=stage;String name=ImportNames.base(exe.getName(),false).replaceFirst("(?i)\\.(exe|cab)$","");
    stage=ImportNames.renameNew(stage,name);
    for(Game game:games){String relative=previous.toPath().relativize(game.root().toPath()).toString();game.path=new File(stage,relative).getAbsolutePath();if(relative.isEmpty())game.title=stage.getName();}
    found.addAll(games);success=true;
   }finally{if(!success)FilesUtil.remove(stage);}
   // Delete only the copied wrapper inside the new import staging; never the original selected archive.
   if(!exe.delete())throw new IOException("Không dọn được bộ cài tạm.");
  }
 }
 private static void gather(File root,File dir,List<File> out,int depth,int[] visited)throws IOException{
  ImportProgress.check();if(depth>4||out.size()>=MAX_CANDIDATES||visited[0]++>=1000)return;File[] list=dir.listFiles();if(list==null)return;
  Arrays.sort(list,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));
  for(File f:list){ImportProgress.check();if(out.size()>=MAX_CANDIDATES)return;if(Files.isSymbolicLink(f.toPath())||f.isHidden())continue;if(!f.getCanonicalPath().startsWith(root.getCanonicalPath()+File.separator))continue;
   String n=f.getName().toLowerCase(Locale.ROOT);if(f.isDirectory()){if(!Game.SKIP_SCAN.contains(n))gather(root,f,out,depth+1,visited);}else if(f.isFile()&&(n.endsWith(".exe")||n.endsWith(".cab")))out.add(f);}
 }
}
