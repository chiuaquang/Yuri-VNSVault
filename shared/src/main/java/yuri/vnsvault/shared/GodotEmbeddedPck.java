package yuri.vnsvault.shared;

import java.io.*;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.*;

/** Read-only parsing of Godot's standard Windows PE pck section and size trailer.
 * Never executes an EXE, scans its executable code, or disables pack validation. */
public final class GodotEmbeddedPck {
 private static final long MAGIC=0x43504447L;
 public static final class Pack {
  public final long offset,length;
  public final String engine;
  public final int count;
  private Pack(long o,long l,String e,int c){offset=o;length=l;engine=e;count=c;}
 }
 public interface Progress {void bytes(int count)throws IOException;}
 private static int u16(RandomAccessFile r)throws IOException{return Short.toUnsignedInt(Short.reverseBytes(r.readShort()));}
 private static IOException invalid(){return new IOException("EXE không chứa PCK Godot nhúng hợp lệ; Yuri không chạy chương trình Windows");}
 public static Pack inspect(File source)throws IOException{
  if(!source.isFile()||!source.canRead())throw invalid();
  try(RandomAccessFile r=new RandomAccessFile(source,"r")){return inspect(r);}
 }
 public static Pack inspect(RandomAccessFile r)throws IOException{
  long len=r.length();if(len<128||len>GodotPck.MAX_TOTAL)throw invalid();
  r.seek(0);if(u16(r)!=0x5a4d)throw invalid();r.seek(60);long pe=GodotPck.u32(r);
  if(pe<64||pe>1024*1024||pe>len-24)throw invalid();
  r.seek(pe);if(GodotPck.u32(r)!=0x4550)throw invalid();
  int machine=u16(r),sections=u16(r);if(machine!=0x14c&&machine!=0x8664||sections<1||sections>96)throw invalid();
  r.skipBytes(12);int optional=u16(r);r.skipBytes(2);
  long table=pe+24+optional,headersEnd=table+40L*sections;
  if(optional<2||optional>4096||headersEnd>len)throw invalid();
  int kind=u16(r);if((machine==0x14c&&kind!=0x10b)||(machine==0x8664&&kind!=0x20b))throw invalid();
  long sectionStart=-1,sectionSize=-1;
  ArrayList<long[]> ranges=new ArrayList<>();
  for(int i=0;i<sections;i++){
   r.seek(table+40L*i);byte[] name=new byte[8];r.readFully(name);
   r.skipBytes(8);long size=GodotPck.u32(r),raw=GodotPck.u32(r);
   if(size==0)continue;
   if(raw<headersEnd||raw>len||size>len-raw)throw invalid();
   ranges.add(new long[]{raw,size});
   if(Arrays.equals(name,new byte[]{'p','c','k',0,0,0,0,0})){
    if(sectionStart>=0)throw invalid();
    sectionStart=raw;sectionSize=size;
   }
  }
  if(sectionStart<0||sectionSize<128)throw invalid();
  int same=0;
  for(long[] x:ranges){
   if(x[0]==sectionStart&&x[1]==sectionSize){if(++same>1)throw invalid();}
   else if(x[0]<sectionStart+sectionSize&&sectionStart<x[0]+x[1])throw invalid();
  }
  long footer=sectionStart+sectionSize-12;r.seek(footer);
  long length=GodotPck.i64(r);if(GodotPck.u32(r)!=MAGIC||length<116||length>sectionSize-12)throw invalid();
  long offset=footer-length;
  // Official exports pad the section before the pack by at most seven bytes.
  if(offset-sectionStart>7||offset<sectionStart)throw invalid();
  r.seek(offset);if(GodotPck.u32(r)!=MAGIC)throw invalid();
  long format=GodotPck.u32(r),major=GodotPck.u32(r),minor=GodotPck.u32(r),patch=GodotPck.u32(r);
  String engine;
  if(major==4&&minor==6&&patch==3&&format==3)engine=GodotPck.ENGINE;
  else if(major==4&&minor==7&&patch==2&&format==4)engine=GodotPck.ENGINE47;
  else throw new IOException("Đã nhận diện Godot "+major+"."+minor+"."+patch+" · PCK v"+format+" nhưng chưa hỗ trợ EXE nhúng của phiên bản này");
  GodotPck.Info info=GodotPck.inspect4At(r,null,offset,length,(int)format,(int)minor,(int)patch);
  if(!info.project)throw new IOException("PCK nhúng không có project Godot");
  return new Pack(offset,length,engine,info.count);
 }
 /** Copy exactly the previously validated pack bytes, preserving the original EXE.
  * Long offsets/counts intentionally support files above 2 GiB. */
 public static void copyPack(RandomAccessFile source,Pack pack,OutputStream out,Progress progress)throws IOException {
  if(pack.offset<0||pack.length<116||pack.offset>source.length()||pack.length>source.length()-pack.offset)throw invalid();
  source.seek(pack.offset);long remaining=pack.length;byte[] buffer=new byte[256*1024];
  while(remaining>0){
   int n=source.read(buffer,0,(int)Math.min(remaining,buffer.length));
   if(n<=0)throw new EOFException("EXE Godot bị thiếu dữ liệu");
   out.write(buffer,0,n);remaining-=n;
   if(progress!=null)progress.bytes(n);
  }
 }
 public static Pack extract(File source,File dest,Progress progress)throws IOException{
  if(!dest.getAbsoluteFile().equals(dest.getCanonicalFile())||dest.exists())throw new IOException("Tệp PCK đích không an toàn hoặc đã tồn tại");
  boolean created=false,complete=false;
  try(RandomAccessFile r=new RandomAccessFile(source,"r")){
   long size=r.length();Pack pack=inspect(r);
   if(dest.getParentFile().getUsableSpace()<pack.length+256L*1024*1024)throw new IOException("Không đủ dung lượng để trích PCK riêng");
   try(OutputStream out=Files.newOutputStream(dest.toPath(),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){
    created=true;copyPack(r,pack,out,progress);
   }
   if(r.length()!=size||dest.length()!=pack.length)throw new IOException("Nguồn EXE Godot thay đổi kích thước");
   GodotPck.Info info=GodotPck.ENGINE47.equals(pack.engine)?GodotPck.inspect47(dest):GodotPck.inspect(dest);
   if(!info.project||info.count!=pack.count)throw invalid();
   complete=true;return pack;
  }finally{if(created&&!complete)Files.deleteIfExists(dest.toPath());}
 }
 private GodotEmbeddedPck(){}
}
