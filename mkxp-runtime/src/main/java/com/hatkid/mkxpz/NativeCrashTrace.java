package com.hatkid.mkxpz;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Minimal, bounded reader for Android's native tombstone protobuf (API 31+).
 * Reference: AOSP system/core/debuggerd/proto/tombstone.proto.
 * Keep just the fatal thread's native modules, symbols and relative PCs;
 * never include raw memory, registers, personal paths, logs or open files. */
final class NativeCrashTrace {
 private static final int MAX=8*1024*1024, MAX_FRAMES=24;
 private NativeCrashTrace(){}
 private static final class Proto {
  final byte[] b;final int end;int p;
  Proto(byte[] b,int p,int end){this.b=b;this.p=p;this.end=end;}
  boolean more(){return p<end;}
  long num()throws IOException{long n=0;for(int i=0;i<10;i++){if(p>=end)throw new EOFException();int a=b[p++]&255;if(i==9&&(a&254)!=0)throw new IOException("varint");n|=(long)(a&127)<<(7*i);if((a&128)==0)return n;}throw new IOException("varint");}
  int tag()throws IOException{long n=num();if(n<8||n>Integer.MAX_VALUE)throw new IOException("tag");return (int)n;}
  void advance(long n)throws IOException{if(n<0||n>end-p)throw new EOFException();p+=(int)n;}
  Proto sub()throws IOException{long n=num();int start=p;advance(n);return new Proto(b,start,p);}
  String string(int limit)throws IOException{Proto s=sub();int n=s.end-s.p;if(n>limit)return "";return new String(b,s.p,n,StandardCharsets.UTF_8);}
  void skip(int tag)throws IOException{switch(tag&7){case 0:num();break;case 1:advance(8);break;case 2:advance(num());break;case 5:advance(4);break;default:throw new IOException("unsupported wire type");}}
 }
 private static String safe(String s,int limit){String t=s.replaceAll("[\\p{Cntrl}\\p{Cf}]","?");return t.length()>limit?t.substring(0,limit):t;}
 private static String module(String path){
  // APEX/library APK pseudo-paths contain personal install IDs; omit them.
  String name=path.replace('\\','/');int cut=name.lastIndexOf('/');if(cut>=0)name=name.substring(cut+1);
  return safe(name,120).replaceAll("[^A-Za-z0-9_.+!?()@ -]","?");
 }
 private static String frame(Proto p)throws IOException{
  long pc=0,offset=0;String fn="",file="",build="";
  while(p.more()){int t=p.tag();switch(t){case 8:pc=p.num();break;case 34:fn=p.string(1024);break;case 40:offset=p.num();break;case 50:file=p.string(4096);break;case 66:build=p.string(128);break;default:p.skip(t);}}
  String name=module(file);String symbol=safe(fn,180);
  if(symbol.indexOf('/')>=0||symbol.indexOf('\\')>=0)symbol="";
  String id=build.matches("[0-9A-Fa-f]{8,128}")?build:"";
  return "pc "+Long.toUnsignedString(pc,16)+" "+(name.isEmpty()?"(unknown module)":name)+(symbol.isEmpty()?"":" ("+symbol+"+"+Long.toUnsignedString(offset,16)+")")+(id.isEmpty()?"":" [build "+id+"]");
 }
 private static final class ThreadRow {long id;final List<String> frames=new ArrayList<>();}
 private static ThreadRow thread(Proto p)throws IOException{
  ThreadRow out=new ThreadRow();
  while(p.more()){int t=p.tag();switch(t){case 8:out.id=p.num();break;case 34:Proto f=p.sub();if(out.frames.size()<MAX_FRAMES)out.frames.add(frame(f));break;default:p.skip(t);}}
  return out;
 }
 private static ThreadRow entry(Proto p)throws IOException{long id=0;ThreadRow value=null;while(p.more()){int t=p.tag();switch(t){case 8:id=p.num();break;case 18:value=thread(p.sub());break;default:p.skip(t);}}
  if(value==null||id<=0||(value.id!=0&&value.id!=id))return null;value.id=id;return value;}
 private static String signal(Proto p)throws IOException{long number=0,code=0;String name="",codeName="";while(p.more()){int t=p.tag();switch(t){case 8:number=p.num();break;case 18:name=p.string(64);break;case 24:code=p.num();break;case 34:codeName=p.string(64);break;default:p.skip(t);}}return "signal "+number+" "+safe(name,40)+" · code "+(int)code+" "+safe(codeName,40);}
 static String read(InputStream stream,int expectedPid)throws IOException{
  if(stream==null||expectedPid<=0)return "";
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[16384];for(int n;(n=stream.read(buf))!=-1;){if(n==0)continue;if(n>MAX-out.size())throw new IOException("tombstone too large");out.write(buf,0,n);}
  byte[] bytes=out.toByteArray();Proto p=new Proto(bytes,0,bytes.length);long pid=0,tid=0,uptime=0,page=0;String signal="";ArrayList<Proto> entries=new ArrayList<>();
  // First pass collects thread slices; fatal tid may occur after the map field.
  while(p.more()){int t=p.tag();switch(t){case 40:pid=p.num();break;case 48:tid=p.num();break;case 82:signal=signal(p.sub());break;case 130:Proto e=p.sub();if(entries.size()<2048)entries.add(e);break;case 160:uptime=p.num();break;case 176:page=p.num();break;default:p.skip(t);}}
  if(pid!=expectedPid||tid<=0)return "";
  StringBuilder s=new StringBuilder("Native backtrace (PID ").append(pid).append(", TID ").append(tid).append(")\n");
  if(!signal.isEmpty())s.append(signal).append('\n');
  s.append("Uptime: ").append(uptime).append(" s");if(page>0)s.append(" · page size: ").append(page);s.append('\n');
  for(Proto e:entries){
   // Inspect map key before parsing thread frames; never parse other threads.
   Proto key=new Proto(e.b,e.p,e.end);long id=0;
   while(key.more()){int t=key.tag();if(t==8){id=key.num();break;}key.skip(t);}
   if(id!=tid)continue;ThreadRow row=entry(e);if(row!=null)for(int i=0;i<row.frames.size();i++)s.append('#').append(i).append(' ').append(row.frames.get(i)).append('\n');break;
  }
  return s.toString();
 }
}
