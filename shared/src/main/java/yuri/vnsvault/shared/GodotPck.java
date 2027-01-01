package yuri.vnsvault.shared;
import java.io.*;
import java.util.*;
import java.nio.*;
import java.nio.charset.*;
import java.nio.channels.SeekableByteChannel;

/** Bounded Godot PCK metadata; never executes a pack or desktop binary. */
public final class GodotPck {
 public static final String ENGINE="Godot 4", VERSION="4.6.3", ENGINE3="Godot 3", VERSION3="3.6.3", ENGINE47="Godot 4.7.2", VERSION47="4.7.2";
 public static final int MAX_FILES=200000, MAX_PACKS=128, MAX_PATH_BYTES=4096;
 public static final long MAX_TOTAL=64L*1024*1024*1024;
 public static final class Info {
  public final File file; public final boolean project; public final int count;
  Info(File f,boolean p,int c){file=f;project=p;count=c;}
 }
 public static final class GamePack {
  public final File root,main; public final List<Info> files; public final long bytes;
  GamePack(File r,File m,List<Info> f,long b){root=r;main=m;files=Collections.unmodifiableList(f);bytes=b;}
 }
 static long u32(RandomAccessFile r)throws IOException{return Integer.toUnsignedLong(Integer.reverseBytes(r.readInt()));}
 static long i64(RandomAccessFile r)throws IOException{return Long.reverseBytes(r.readLong());}
 /** A bounded seekable source for both local files and a held read-only SAF descriptor. */
 static final class Reader {
  final SeekableByteChannel channel;final long length;final ByteBuffer number=ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN);
  Reader(SeekableByteChannel c)throws IOException{channel=c;length=c.size();if(length<0||length>MAX_TOTAL)throw new IOException("Kích thước nguồn không hợp lệ");}
  long length(){return length;}
  long getFilePointer()throws IOException{return channel.position();}
  void seek(long p)throws IOException{if(p<0||p>length)throw new EOFException("Offset nguồn không hợp lệ");channel.position(p);}
  void skipBytes(int n)throws IOException{long p=getFilePointer();if(n<0||n>length-p)throw new EOFException("Nguồn thiếu dữ liệu");seek(p+n);}
  void fill(ByteBuffer b)throws IOException{
   if(b.remaining()>length-getFilePointer())throw new EOFException("Nguồn thiếu dữ liệu");
   int empty=0;while(b.hasRemaining()){int n=channel.read(b);if(n<0)throw new EOFException("Nguồn thiếu dữ liệu");if(n==0){if(++empty>4)throw new IOException("Nguồn không hỗ trợ đọc trực tiếp");}else empty=0;}
  }
  void readFully(byte[] b)throws IOException{fill(ByteBuffer.wrap(b));}
  private void readNumber(int n)throws IOException{number.clear();number.limit(n);fill(number);number.flip();}
  int u16()throws IOException{readNumber(2);return Short.toUnsignedInt(number.getShort());}
  long u32()throws IOException{readNumber(4);return Integer.toUnsignedLong(number.getInt());}
  long i64()throws IOException{readNumber(8);return number.getLong();}
 }
 public static boolean validName(String n){return n!=null&&n.length()<=240&&n.toLowerCase(Locale.ROOT).endsWith(".pck")&&!n.equals(".pck")&&!n.contains("/")&&!n.contains("\\")&&!n.contains(":")&&n.indexOf(0)<0&&!n.startsWith(".")&&!n.chars().anyMatch(Character::isISOControl);}
 static boolean nativePath(String p){String n=p.toLowerCase(Locale.ROOT);return n.endsWith(".gdextension")||n.endsWith(".gdnlib")||n.endsWith(".so")||n.endsWith(".dll")||n.endsWith(".dylib")||n.endsWith(".exe")||n.endsWith(".jar")||n.endsWith(".dex")||n.endsWith(".apk")||n.endsWith(".cs");}
 static String path(byte[] b)throws IOException{
  int n=b.length;while(n>0&&b[n-1]==0)n--;
  String p=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(b,0,n)).toString();
  if(p.startsWith("res://"))p=p.substring(6);
  if(p.isEmpty()||p.startsWith("/")||p.indexOf('\\')>=0||p.indexOf(':')>=0)throw new IOException("Đường dẫn PCK không hợp lệ");
  for(String component:p.split("/",-1))if(component.isEmpty()||component.equals(".")||component.equals("..")||component.chars().anyMatch(Character::isISOControl))throw new IOException("Đường dẫn PCK không an toàn");
  return p;
 }
 public static Info inspect(File f)throws IOException{return inspect4(f,3,6,3);}
 public static Info inspect47(File f)throws IOException{return inspect4(f,4,7,2);}
 private static Info inspect4(File f,int format,int minor,int patch)throws IOException{
  if(!f.isFile()||!f.canRead()||f.length()<116||!f.getCanonicalFile().equals(f.getAbsoluteFile()))throw new IOException("PCK không hợp lệ");
  try(RandomAccessFile r=new RandomAccessFile(f,"r")){return inspect4At(new Reader(r.getChannel()),f,0,r.length(),format,minor,patch);}
 }
 /** Validate embedded pack metadata in-place. V3/V4 offsets are relative to the PCK header. */
 static Info inspect4At(Reader r,File f,long start,long len,int format,int minor,int patch)throws IOException{
  if(start<0||len<116||len>MAX_TOTAL||start>r.length()||len>r.length()-start)throw new IOException("Phạm vi PCK không hợp lệ");
  long end=start+len;r.seek(start);
   if(r.u32()!=0x43504447L||r.u32()!=format||r.u32()!=4||r.u32()!=minor||r.u32()!=patch)throw new IOException("PCK không đúng Godot 4."+minor+"."+patch+" v"+format);
   if(r.u32()!=2)throw new IOException("PCK mã hóa, sparse hoặc chưa hỗ trợ");
   long base=r.i64(),directory=r.i64();
   if(base<112||directory<base||directory>len-4)throw new IOException("Offset PCK sai");
   r.seek(start+directory);long count=r.u32();
   if(count<1||count>MAX_FILES)throw new IOException("Số mục PCK sai");
   boolean project=false;HashSet<String> paths=new HashSet<>();
   for(int k=0;k<count;k++){
    if(r.getFilePointer()>end-40)throw new IOException("PCK bị thiếu dữ liệu");
    long n=r.u32();if(n<1||n>MAX_PATH_BYTES||n>end-r.getFilePointer()-36)throw new IOException("Tên mục PCK sai");
    byte[] b=new byte[(int)n];r.readFully(b);String p=path(b);
    if(!paths.add(p))throw new IOException("PCK có đường dẫn trùng");
    long off=r.i64(),size=r.i64();r.skipBytes(16);long flags=r.u32();
    if(off<0||size<0||off>directory-base||size>directory-base-off||flags!=0)throw new IOException("PCK bị cắt, mã hóa hoặc patch delta chưa hỗ trợ");
    if(nativePath(p))throw new IOException("PCK chứa module thực thi riêng, không được phép trong Beta");
    if(p.equals("project.binary")||p.equals("project.godot"))project=true;
   }
   return new Info(f,project,(int)count);

 }
 /** Godot 3 PCK format 1: inline index, absolute file offsets; no v3 flags/base. */
 public static Info inspect3(File f)throws IOException{
  if(!f.isFile()||!f.canRead()||f.length()<88||!f.getCanonicalFile().equals(f.getAbsoluteFile()))throw new IOException("PCK Godot 3 không hợp lệ");
  try(RandomAccessFile r=new RandomAccessFile(f,"r")){
   long len=r.length();
   if(u32(r)!=0x43504447L||u32(r)!=1||u32(r)!=3)throw new IOException("Chỉ thử nghiệm Godot 3 PCK v1");
   long minor=u32(r),patch=u32(r);
   if(minor>6||(minor==6&&patch>3)||patch>999)throw new IOException("PCK Godot mới hơn runtime 3.6.3");
   r.seek(84);long count=u32(r);
   if(count<1||count>MAX_FILES||count>(len-88)/37)throw new IOException("Số mục PCK sai");
   boolean project=false;long firstData=len;HashSet<String> paths=new HashSet<>();
   for(int k=0;k<count;k++){
    if(r.getFilePointer()>len-37)throw new IOException("PCK bị thiếu dữ liệu");
    long n=u32(r);if(n<1||n>MAX_PATH_BYTES||n>len-r.getFilePointer()-32)throw new IOException("Tên mục PCK sai");
    byte[] b=new byte[(int)n];r.readFully(b);String p=path(b);
    if(!paths.add(p))throw new IOException("PCK có đường dẫn trùng");
    long off=i64(r),size=i64(r);r.skipBytes(16);
    if(off<88||off>len||size<0||size>len-off)throw new IOException("PCK bị cắt hoặc offset sai");
    firstData=Math.min(firstData,off);
    String lower=p.toLowerCase(Locale.ROOT);
    if(nativePath(p)||lower.endsWith(".gdns")||lower.endsWith(".gde")||lower.endsWith(".csharp"))throw new IOException("PCK có module native/.NET hoặc script mã hóa chưa hỗ trợ");
    if(p.equals("project.binary")||p.equals("project.godot"))project=true;
   }
   if(r.getFilePointer()>firstData)throw new IOException("Dữ liệu PCK đè bảng chỉ mục");
   return new Info(f,project,(int)count);
  }
 }
 public static GamePack discover3(File selected)throws IOException{return discover(selected,1);}
 public static GamePack discover47(File selected)throws IOException{return discover(selected,4);}
 public static GamePack discover(File selected)throws IOException{return discover(selected,3);}
 private static GamePack discover(File selected,int format)throws IOException{
  File root=selected.getCanonicalFile();
  if(!root.isDirectory())return null;
  File[] entries=root.listFiles();if(entries==null)return null;
  ArrayList<File> packs=new ArrayList<>();Set<String> exeNames=new HashSet<>(),names=new HashSet<>();
  for(File f:entries){
   if(!f.isFile())continue;String n=f.getName(),lower=n.toLowerCase(Locale.ROOT);
   if(lower.endsWith(".exe"))exeNames.add(lower.substring(0,lower.length()-4));
   if(lower.endsWith(".x86_64"))exeNames.add(lower.substring(0,lower.length()-7));
   if(lower.endsWith(".pck")){
    if(!validName(n)||!f.getCanonicalFile().equals(f)||!names.add(lower))throw new IOException("Tên PCK không an toàn hoặc bị trùng");
    packs.add(f);if(packs.size()>MAX_PACKS)throw new IOException("Quá nhiều PCK");
   }
  }
  if(packs.isEmpty())return null;
  packs.sort(Comparator.comparing(File::getName));List<Info> infos=new ArrayList<>(),projects=new ArrayList<>(),matching=new ArrayList<>();long bytes=0;
  for(File f:packs){Info info=format==1?inspect3(f):format==4?inspect47(f):inspect(f);infos.add(info);if(f.length()>MAX_TOTAL-bytes)throw new IOException("Dung lượng PCK quá lớn");bytes+=f.length();
   if(info.project){projects.add(info);String n=f.getName().toLowerCase(Locale.ROOT);if(exeNames.contains(n.substring(0,n.length()-4)))matching.add(info);}
  }
  Info chosen=matching.size()==1?matching.get(0):matching.isEmpty()&&projects.size()==1?projects.get(0):null;
  if(chosen==null)throw new IOException("Không xác định được PCK chính duy nhất");
  return new GamePack(root,chosen.file,infos,bytes);
 }
 /** Metadata-only recognition for Godot 3: never hand it to the 4.x runtime. */
 public static File legacyMain(File selected)throws IOException{
  File root=selected.getCanonicalFile();File[] all=root.listFiles();if(all==null)return null;
  ArrayList<File> candidates=new ArrayList<>(),matching=new ArrayList<>();HashSet<String> exe=new HashSet<>();
  for(File f:all){if(!f.isFile())continue;String n=f.getName().toLowerCase(Locale.ROOT);if(n.endsWith(".exe"))exe.add(n.substring(0,n.length()-4));if(n.endsWith(".x86_64"))exe.add(n.substring(0,n.length()-7));}
  for(File f:all){
   if(!f.isFile()||!validName(f.getName())||!f.getCanonicalFile().equals(f)||f.length()<88)continue;
   try(RandomAccessFile r=new RandomAccessFile(f,"r")){
    if(u32(r)!=0x43504447L||u32(r)!=1||u32(r)!=3)continue;
    long minor=u32(r),patch=u32(r);if(minor>99||patch>999)continue;
   }
   candidates.add(f);String n=f.getName().toLowerCase(Locale.ROOT);if(exe.contains(n.substring(0,n.length()-4)))matching.add(f);
  }
  return matching.size()==1?matching.get(0):matching.isEmpty()&&candidates.size()==1?candidates.get(0):null;
 }
 private GodotPck(){}
}
