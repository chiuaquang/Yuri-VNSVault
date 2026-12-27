package com.hatkid.mkxpz;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
public class RgssNativeStartupTest {
 static int count;
 static void ok(boolean pass,String label){if(!pass)throw new AssertionError(label);System.out.println("PASS "+label);count++;}
 static byte[] var(long v){ByteArrayOutputStream o=new ByteArrayOutputStream();do{int x=(int)(v&127);v>>>=7;o.write(v!=0?x|128:x);}while(v!=0);return o.toByteArray();}
 static byte[] cat(byte[]... arrays)throws IOException{ByteArrayOutputStream o=new ByteArrayOutputStream();for(byte[] a:arrays)o.write(a);return o.toByteArray();}
 static byte[] num(int field,long value)throws IOException{return cat(var(field<<3),var(value));}
 static byte[] blob(int field,byte[] value)throws IOException{return cat(var((field<<3)|2),var(value.length),value);}
 static byte[] str(int field,String value)throws IOException{return blob(field,value.getBytes(StandardCharsets.UTF_8));}
 static byte[] frame(String file,String symbol,long pc)throws IOException{return cat(num(1,pc),str(4,symbol),num(5,12),str(6,file),str(8,"aabbccdd11"));}
 static byte[] thread(int tid,byte[] frame)throws IOException{return blob(16,cat(num(1,tid),blob(2,cat(num(1,tid),str(2,"private-thread-name"),blob(3,"register-secret".getBytes()),blob(4,frame),blob(5,"memory-secret".getBytes())))));}
 public static void main(String[] args)throws Exception{
  byte[] crash=cat(num(5,10983),thread(333,frame("/other/secret.so","otherThread",44)),thread(123,frame("/data/app/private-account/lib/arm64/libmkxp-z.so","SharedState::initInstance",0x1234)),num(6,123),blob(10,cat(num(1,11),str(2,"SIGSEGV"),num(3,1),str(4,"SEGV_MAPERR"))),str(9,"private-command-line"),num(20,2),num(22,4096),blob(17,"private-mapping".getBytes()));
  String trace=NativeCrashTrace.read(new ByteArrayInputStream(crash),10983);
  ok(trace.contains("SIGSEGV")&&trace.contains("SEGV_MAPERR"),"Native tombstone signal decoded");
  ok(trace.contains("libmkxp-z.so")&&trace.contains("SharedState::initInstance")&&trace.contains("pc 1234"),"Fatal thread relative PC and symbol decoded");
  ok(trace.contains("4096")&&trace.contains("Uptime: 2 s"),"Native crash page size and uptime");
  ok(!trace.contains("private-")&&!trace.contains("secret")&&!trace.contains("otherThread")&&!trace.contains("/data/"),"Native trace excludes registers, memory, private paths and other threads");
  ok(NativeCrashTrace.read(new ByteArrayInputStream(crash),1).isEmpty(),"Wrong PID rejected");
  try{NativeCrashTrace.read(new ByteArrayInputStream(Arrays.copyOf(crash,crash.length-1)),10983);throw new AssertionError("Malformed protobuf accepted");}catch(IOException expected){ok(true,"Malformed tombstone rejected");}
  try{NativeCrashTrace.read(new ByteArrayInputStream(new byte[8*1024*1024+1]),10983);throw new AssertionError("Oversized trace accepted");}catch(IOException expected){ok(true,"Tombstone bound enforced");}
  ok(RgssStartupRecovery.earlyNative(1000,2000,false,true,false),"Early native crash detected");
  ok(!RgssStartupRecovery.earlyNative(1000,30000,false,true,false)&&!RgssStartupRecovery.earlyNative(1000,2000,true,true,false)&&!RgssStartupRecovery.earlyNative(1000,2000,false,false,false)&&!RgssStartupRecovery.earlyNative(1000,2000,false,true,true),"Late/Ruby/Java/user exits do not trigger startup recovery");
  ok(RgssStartupRecovery.choose(0,true,true,false,false)==1,"First native startup recovery skips recursive path cache");
  ok(RgssStartupRecovery.choose(0,false,true,false,false)==2&&RgssStartupRecovery.choose(1,false,true,false,false)==2,"Crash without path cache selects safer renderer with translation retained");
  ok(RgssStartupRecovery.choose(0,false,true,false,true)==2,"Compatibility launch crash also selects safe-render startup flags");
  ok(RgssStartupRecovery.choose(2,false,true,false,false)==2&&RgssStartupRecovery.choose(2,false,false,false,false)==2&&RgssStartupRecovery.choose(0,true,true,true,false)==0,"Recovery bounded, keeps successful profile and respects quit");
  System.out.println("TOTAL NATIVE STARTUP PASS: "+count);
 }
}
