package yuri.vnsvault.shared;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.zip.*;

/** Structural validation only: the user must obtain the original SDK from
 * Live2D. Do not execute native code while importing or trust filenames alone. */
public final class CubismCoreFile {
 public static final String NAME="libLive2DCubismCore.so",LEGACY="legacy",MODERN="modern";
 public static final long MAX_ARCHIVE=1024L*1024*1024, MAX_CORE=32L*1024*1024;
 private static final String ENTRY="Core/dll/android/arm64-v8a/"+NAME;
 private static final Set<String> COMMON=new HashSet<>(Arrays.asList(
  "csmGetDrawableConstantFlags","csmGetDrawableCount","csmGetDrawableDrawOrders","csmGetDrawableDynamicFlags",
  "csmGetDrawableIds","csmGetDrawableIndexCounts","csmGetDrawableIndices","csmGetDrawableMaskCounts",
  "csmGetDrawableMasks","csmGetDrawableMultiplyColors","csmGetDrawableOpacities","csmGetDrawableScreenColors",
  "csmGetDrawableTextureIndices","csmGetDrawableVertexCounts","csmGetDrawableVertexPositions","csmGetDrawableVertexUvs",
  "csmGetLatestMocVersion","csmGetLogFunction","csmGetMocVersion","csmGetParameterCount","csmGetParameterDefaultValues",
  "csmGetParameterIds","csmGetParameterMaximumValues","csmGetParameterMinimumValues","csmGetParameterValues",
  "csmGetPartCount","csmGetPartIds","csmGetPartOpacities","csmGetPartParentPartIndices","csmGetSizeofModel",
  "csmGetVersion","csmInitializeModelInPlace","csmReadCanvasInfo","csmResetDrawableDynamicFlags",
  "csmReviveMocInPlace","csmSetLogFunction","csmUpdateModel"));
 private static final Set<String> ANDROID_DEPS=new HashSet<>(Arrays.asList("libc.so","libm.so","libdl.so","liblog.so","libandroid.so","libstdc++.so","libz.so"));
 private CubismCoreFile(){}
 public static final class Info{
  public final boolean legacy,modern,page16;public final String sha256;public final long length;
  Info(boolean l,boolean m,boolean p,String h,long n){legacy=l;modern=m;page16=p;sha256=h;length=n;}
  public boolean supports(String slot){return LEGACY.equals(slot)?legacy:MODERN.equals(slot)&&modern;}
 }
 public static String slot(String runtime){return "8.5.3".equals(runtime)?MODERN:LEGACY;}
 private static IOException bad(){return new IOException("Tệp không phải Cubism Core Android ARM64 hợp lệ");}
 private static long u32(RandomAccessFile f)throws IOException{return Integer.reverseBytes(f.readInt())&0xffffffffL;}
 private static int u16(RandomAccessFile f)throws IOException{return Short.toUnsignedInt(Short.reverseBytes(f.readShort()));}
 private static long u64(RandomAccessFile f)throws IOException{long n=Long.reverseBytes(f.readLong());if(n<0)throw bad();return n;}
 private static boolean inside(long off,long size,long len){return off>=0&&size>=0&&off<=len&&size<=len-off;}
 private static void check(boolean v)throws IOException{if(!v)throw bad();}
 private static String stringAt(RandomAccessFile f,long base,long length,long at)throws IOException{
  check(at>=0&&at<length&&inside(base,length,f.length()));f.seek(base+at);
  ByteArrayOutputStream out=new ByteArrayOutputStream();
  while(at++<length&&out.size()<1024){int b=f.read();if(b<0)throw bad();if(b==0)return out.toString("UTF-8");out.write(b);}
  throw bad();
 }
 private static String sha(File f)throws Exception{
  MessageDigest digest=MessageDigest.getInstance("SHA-256");
  try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)digest.update(b,0,n);}
  StringBuilder s=new StringBuilder();for(byte b:digest.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
 }
 /** ELF64 AArch64 shared object, genuine dynamic function exports; no PIE or foreign dependencies. */
 public static Info inspect(File file)throws Exception{
  try(RandomAccessFile f=new RandomAccessFile(file,"r")){
   long len=f.length();check(len>=1024&&len<=MAX_CORE);
   byte[] ident=new byte[16];f.readFully(ident);
   check(ident[0]==0x7f&&ident[1]=='E'&&ident[2]=='L'&&ident[3]=='F'&&ident[4]==2&&ident[5]==1&&ident[6]==1);
   check(u16(f)==3&&u16(f)==183&&u32(f)==1); // ET_DYN, AArch64
   u64(f);long ph=u64(f),sh=u64(f);u32(f);int eh=u16(f),pe=u16(f),pn=u16(f),se=u16(f),sn=u16(f);u16(f);
   check(eh==64&&pe==56&&pn>0&&pn<=128&&inside(ph,(long)pe*pn,len)&&se==64&&sn>0&&sn<=4096&&inside(sh,(long)se*sn,len));
   boolean dynamic=false,exe=false,page16=true;List<long[]> loads=new ArrayList<>();long dynOff=0,dynLen=0;
   for(int i=0;i<pn;i++){
    f.seek(ph+(long)i*pe);long type=u32(f),flags=u32(f),off=u64(f),va=u64(f);u64(f);long size=u64(f),mem=u64(f),align=u64(f);
    check(inside(off,size,len));
    if(type==3)throw bad(); // PT_INTERP indicates executable, not a library.
    if(type==1){check(mem>=size&&align>=4096&&off%4096==va%4096);loads.add(new long[]{off,va,size});if((flags&1)!=0)exe=true;page16&=align>=16384&&off%16384==va%16384;}
    if(type==2){check(!dynamic&&size>=16&&size<=1024*1024);dynamic=true;dynOff=off;dynLen=size;}
   }
   check(dynamic&&exe&&!loads.isEmpty());
   long strVa=-1,strLen=0,symVa=-1,syment=0;List<Long> needed=new ArrayList<>();Long soname=null;
   boolean terminator=false;
   for(long off=0;off+16<=dynLen;off+=16){
    f.seek(dynOff+off);long tag=u64(f),value=u64(f);if(tag==0){terminator=true;break;}
    if(tag==1){check(needed.size()<64);needed.add(value);}
    else if(tag==5)strVa=value;else if(tag==10)strLen=value;else if(tag==6)symVa=value;else if(tag==11)syment=value;else if(tag==14)soname=value;
    else if(tag==15||tag==29)throw new IOException("Core có đường dẫn tải thư viện ngoài không được hỗ trợ"); // RPATH/RUNPATH
   }
   check(terminator&&strVa>=0&&strLen>0&&strLen<=MAX_CORE&&symVa>=0&&syment==24);
   long strOff=-1,symOff=-1;
   for(long[] load:loads){long base=load[1],size=load[2];if(strVa>=base&&strVa-base<=size&&strLen<=size-(strVa-base))strOff=load[0]+strVa-base;if(symVa>=base&&symVa-base<size)symOff=load[0]+symVa-base;}
   check(strOff>=0&&symOff>=0);
   if(soname!=null)check(NAME.equals(stringAt(f,strOff,strLen,soname)));
   for(long n:needed){String dep=stringAt(f,strOff,strLen,n);if(!ANDROID_DEPS.contains(dep))throw new IOException("Core cần thư viện không hỗ trợ: "+dep);}
   Set<String> exports=new HashSet<>();boolean dynsym=false;
   for(int i=0;i<sn;i++){
    f.seek(sh+(long)i*se);u32(f);long type=u32(f);u64(f);u64(f);long off=u64(f),size=u64(f);long link=u32(f);u32(f);u64(f);long ent=u64(f);
    if(type!=11)continue; // SHT_DYNSYM; static symbols and strings do not prove exports.
    check(!dynsym&&off==symOff&&ent==24&&size%24==0&&size/24<=262144&&inside(off,size,len)&&link<sn);dynsym=true;
    f.seek(sh+link*se);u32(f);check(u32(f)==3);u64(f);u64(f);check(u64(f)==strOff&&u64(f)>=strLen);
    for(long j=0;j<size;j+=24){
     f.seek(off+j);long name=u32(f);int info=f.readUnsignedByte(),other=f.readUnsignedByte(),ndx=u16(f);
     if(ndx==0||((info>>4)!=1&&(info>>4)!=2)||((info&15)!=2&&(info&15)!=10)||(other&3)!=0&&(other&3)!=3)continue;
     String n=stringAt(f,strOff,strLen,name);if(n.startsWith("csm"))exports.add(n);
    }
   }
   check(dynsym);
   Set<String> missing=new TreeSet<>(COMMON);missing.removeAll(exports);
   if(!missing.isEmpty())throw new IOException("Thiếu API Cubism Core: "+missing.iterator().next());
   boolean old=exports.contains("csmGetDrawableRenderOrders"),modern=exports.contains("csmGetRenderOrders");
   if(!old&&!modern)throw new IOException("Core thiếu API render order cần cho Ren’Py");
   return new Info(old,modern,page16,sha(file),len);
  }
 }
 public static void copyBounded(InputStream in,File target,long limit)throws Exception{
  if(in==null)throw new IOException("Không đọc được tệp");
  try(InputStream input=in;FileOutputStream out=new FileOutputStream(target)){
   byte[] b=new byte[65536];long total=0;int n;
   while((n=input.read(b))!=-1){total+=n;if(total>limit)throw new IOException("Tệp vượt giới hạn dung lượng");out.write(b,0,n);}
   if(total==0)throw new IOException("Tệp rỗng");
  }
 }
 /** Accept exact SDK member, optionally within the official single root
  * directory. No other entries are inflated or written. */
 static boolean entryName(String name){
  return ENTRY.equals(name)||name!=null&&name.matches("CubismSdkForNative-[A-Za-z0-9._-]{1,100}/"+java.util.regex.Pattern.quote(ENTRY));
 }
 private static void checkZipDirectory(File archive)throws Exception{
  try(RandomAccessFile f=new RandomAccessFile(archive,"r")){
   long len=f.length();if(len<22||len>MAX_ARCHIVE)throw new IOException("SDK ZIP không hợp lệ hoặc quá lớn");
   int tail=(int)Math.min(len,65557L);byte[] b=new byte[tail];f.seek(len-tail);f.readFully(b);
   for(int i=tail-22;i>=0;i--)if(b[i]==0x50&&b[i+1]==0x4b&&b[i+2]==5&&b[i+3]==6){
    java.nio.ByteBuffer h=java.nio.ByteBuffer.wrap(b,i,22).order(java.nio.ByteOrder.LITTLE_ENDIAN);
    h.getInt();int disk=Short.toUnsignedInt(h.getShort()),cd=Short.toUnsignedInt(h.getShort()),n=Short.toUnsignedInt(h.getShort()),total=Short.toUnsignedInt(h.getShort());long size=Integer.toUnsignedLong(h.getInt()),off=Integer.toUnsignedLong(h.getInt());int comment=Short.toUnsignedInt(h.getShort());
    if(i+22+comment!=tail)continue;
    if(disk!=0||cd!=0||n!=total||total==65535||total>50000||size>64L*1024*1024||!inside(off,size,len)||off+size!=len-tail+i)break;
    return;
   }
   throw new IOException("SDK ZIP có bảng nội dung không hỗ trợ");
  }
 }
 public static Info extract(File archive,File target)throws Exception{
  checkZipDirectory(archive);
  try(ZipFile z=new ZipFile(archive)){
   ZipEntry selected=null;Enumeration<? extends ZipEntry> entries=z.entries();
   while(entries.hasMoreElements()){ZipEntry e=entries.nextElement();if(entryName(e.getName())){if(selected!=null)throw new IOException("SDK có nhiều Core ARM64, không thể chọn an toàn");selected=e;}}
   if(selected==null||selected.isDirectory())throw new IOException("Không tìm thấy Core/dll/android/arm64-v8a/"+NAME+" trong SDK Native");
   if(selected.getSize()<1024||selected.getSize()>MAX_CORE)throw new IOException("Kích thước Core không hợp lệ");
   CRC32 crc=new CRC32();long total=0;
   try(InputStream in=z.getInputStream(selected);FileOutputStream out=new FileOutputStream(target)){
    byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){total+=n;if(total>MAX_CORE)throw new IOException("Core vượt giới hạn dung lượng");crc.update(b,0,n);out.write(b,0,n);}
   }
   if(total!=selected.getSize()||crc.getValue()!=selected.getCrc())throw new IOException("Core bị lỗi CRC");
  }
  return inspect(target);
 }
}
