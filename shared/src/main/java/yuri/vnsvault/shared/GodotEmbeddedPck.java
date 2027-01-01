package yuri.vnsvault.shared;

import java.io.*;
import java.nio.channels.SeekableByteChannel;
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
 public static boolean validName(String n){return n!=null&&n.length()<=240&&n.toLowerCase(Locale.ROOT).endsWith(".exe")&&!n.equalsIgnoreCase(".exe")&&!n.startsWith(".")&&!n.contains("/")&&!n.contains("\\")&&!n.contains(":")&&n.indexOf(0)<0&&!n.chars().anyMatch(Character::isISOControl);}
 private static IOException invalid(){return new IOException("EXE không chứa PCK Godot nhúng hợp lệ; Yuri không chạy chương trình Windows");}
 public static Pack inspect(File source)throws IOException{
  if(!source.isFile()||!source.canRead())throw invalid();
  try(RandomAccessFile r=new RandomAccessFile(source,"r")){return inspect(r);}
 }
 public static Pack inspect(RandomAccessFile r)throws IOException{return inspect(r.getChannel());}
 /** Does not close the channel or copy source data. Caller retains the descriptor. */
 public static Pack inspect(SeekableByteChannel channel)throws IOException{
  GodotPck.Reader r=new GodotPck.Reader(channel);
  long len=r.length();if(len<128||len>GodotPck.MAX_TOTAL)throw invalid();
  r.seek(0);if(r.u16()!=0x5a4d)throw invalid();r.seek(60);long pe=r.u32();
  if(pe<64||pe>1024*1024||pe>len-24)throw invalid();
  r.seek(pe);if(r.u32()!=0x4550)throw invalid();
  int machine=r.u16(),sections=r.u16();if(machine!=0x14c&&machine!=0x8664||sections<1||sections>96)throw invalid();
  r.skipBytes(12);int optional=r.u16();r.skipBytes(2);
  long table=pe+24+optional,headersEnd=table+40L*sections;
  if(optional<2||optional>4096||headersEnd>len)throw invalid();
  int kind=r.u16();if((machine==0x14c&&kind!=0x10b)||(machine==0x8664&&kind!=0x20b))throw invalid();
  long sectionStart=-1,sectionSize=-1;
  ArrayList<long[]> ranges=new ArrayList<>();
  for(int i=0;i<sections;i++){
   r.seek(table+40L*i);byte[] name=new byte[8];r.readFully(name);
   r.skipBytes(8);long size=r.u32(),raw=r.u32();
   if(size==0)continue;
   if(raw<headersEnd||raw>len||size>len-raw)throw invalid();
   ranges.add(new long[]{raw,size});
   if(Arrays.equals(name,new byte[]{'p','c','k',0,0,0,0,0})){
    if(sectionStart>=0)throw invalid();
    sectionStart=raw;sectionSize=size;
   }
  }
  if(sectionStart<0||sectionSize<128)throw invalid();
  // Android upstream mounts an embedded PCK through its standard EOF trailer.
  // Do not route signed/trailing-data EXEs whose trailer is not at EOF.
  if(sectionStart+sectionSize!=len)throw new IOException("EXE Godot có dữ liệu sau PCK; chưa hỗ trợ mở trực tiếp trên Android");
  int same=0;
  for(long[] x:ranges){
   if(x[0]==sectionStart&&x[1]==sectionSize){if(++same>1)throw invalid();}
   else if(x[0]<sectionStart+sectionSize&&sectionStart<x[0]+x[1])throw invalid();
  }
  long footer=sectionStart+sectionSize-12;r.seek(footer);
  long length=r.i64();if(r.u32()!=MAGIC||length<116||length>sectionSize-12)throw invalid();
  long offset=footer-length;
  // Official exports pad the section before the pack by at most seven bytes.
  if(offset-sectionStart>7||offset<sectionStart)throw invalid();
  r.seek(offset);if(r.u32()!=MAGIC)throw invalid();
  long format=r.u32(),major=r.u32(),minor=r.u32(),patch=r.u32();
  String engine;
  if(major==4&&minor==6&&patch==3&&format==3)engine=GodotPck.ENGINE;
  else if(major==4&&minor==7&&patch==2&&format==4)engine=GodotPck.ENGINE47;
  else throw new IOException("Đã nhận diện Godot "+major+"."+minor+"."+patch+" · PCK v"+format+" nhưng chưa hỗ trợ EXE nhúng của phiên bản này");
  GodotPck.Info info=GodotPck.inspect4At(r,null,offset,length,(int)format,(int)minor,(int)patch);
  if(!info.project)throw new IOException("PCK nhúng không có project Godot");
  return new Pack(offset,length,engine,info.count);
 }
 private GodotEmbeddedPck(){}
}
