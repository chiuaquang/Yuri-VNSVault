package yuri.vnsvault.shared;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public final class CubismCoreFileTest{
 static int n;
 static void ok(boolean v,String name){if(!v)throw new AssertionError(name);n++;System.out.println("PASS "+name);}
 interface Checked{void run()throws Exception;}
 static void rejected(Checked action,String name){try{action.run();throw new AssertionError(name+" accepted");}catch(Exception expected){ok(true,name);}}
 @SuppressWarnings("unchecked")
 static byte[] elf(boolean old,boolean modern,boolean complete,String dep,int machine,int align)throws Exception{
  java.lang.reflect.Field field=CubismCoreFile.class.getDeclaredField("COMMON");field.setAccessible(true);
  Set<String> names=new TreeSet<>((Set<String>)field.get(null));
  if(!complete)names.remove("csmGetVersion");
  if(old)names.add("csmGetDrawableRenderOrders");if(modern)names.add("csmGetRenderOrders");
  byte[] bytes=new byte[12288];ByteBuffer b=ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
  b.put(new byte[]{0x7f,'E','L','F',2,1,1,0,0,0,0,0,0,0,0,0});
  b.putShort((short)3).putShort((short)machine).putInt(1).putLong(0).putLong(64).putLong(8192).putInt(0)
   .putShort((short)64).putShort((short)56).putShort((short)2).putShort((short)64).putShort((short)3).putShort((short)0);
  b.position(64);b.putInt(1).putInt(5).putLong(0).putLong(0).putLong(0).putLong(bytes.length).putLong(bytes.length).putLong(align);
  b.putInt(2).putInt(4).putLong(512).putLong(512).putLong(512).putLong(128).putLong(128).putLong(8);
  ByteArrayOutputStream strings=new ByteArrayOutputStream();strings.write(0);
  int need=strings.size();strings.write((dep+"\0").getBytes("UTF-8"));int soname=strings.size();strings.write((CubismCoreFile.NAME+"\0").getBytes("UTF-8"));
  b.position(4096+24);
  for(String s:names){int offset=strings.size();strings.write((s+"\0").getBytes("UTF-8"));b.putInt(offset).put((byte)0x12).put((byte)0).putShort((short)1).putLong(256).putLong(8);}
  int symbols=b.position()-4096;byte[] str=strings.toByteArray();
  b.position(1024);b.put(str);b.position(512);b.putLong(1).putLong(need).putLong(5).putLong(1024).putLong(10).putLong(str.length).putLong(6).putLong(4096).putLong(11).putLong(24).putLong(14).putLong(soname).putLong(0).putLong(0);
  b.position(8192+64);b.putInt(0).putInt(3).putLong(2).putLong(1024).putLong(1024).putLong(str.length).putInt(0).putInt(0).putLong(1).putLong(0);
  b.putInt(0).putInt(11).putLong(2).putLong(4096).putLong(4096).putLong(symbols).putInt(1).putInt(1).putLong(8).putLong(24);
  return bytes;
 }
 static File file(File root,String name,byte[] data)throws Exception{File f=new File(root,name);Files.write(f.toPath(),data);return f;}
 static File zip(File root,String name,Map<String,byte[]> members)throws Exception{
  File f=new File(root,name);try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){for(Map.Entry<String,byte[]> e:members.entrySet()){z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();}}return f;
 }
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("cubism-structural-test").toFile();
  byte[] legacy=elf(true,false,true,"libc.so",183,4096),modern=elf(false,true,true,"libc.so",183,16384),both=elf(true,true,true,"libc.so",183,16384);
  CubismCoreFile.Info old=CubismCoreFile.inspect(file(root,"legacy.so",legacy)),nw=CubismCoreFile.inspect(file(root,"modern.so",modern)),dual=CubismCoreFile.inspect(file(root,"both.so",both));
  ok(old.legacy&&!old.modern&&!old.page16&&nw.modern&&!nw.legacy&&nw.page16&&dual.legacy&&dual.modern,"Actual dynamic exports classify compatible legacy and modern slots independently; 16KB alignment detected");
  ok(CubismCoreFile.slot("7.6.3").equals("legacy")&&CubismCoreFile.slot("8.4.1").equals("legacy")&&CubismCoreFile.slot("8.5.0").equals("legacy")&&CubismCoreFile.slot("8.5.3").equals("modern"),"Runtime API slots select correctly");
  rejected(()->CubismCoreFile.inspect(file(root,"linux.so",elf(true,false,true,"libc.so.6",183,4096))),"Linux ARM64 dependencies rejected");
  rejected(()->CubismCoreFile.inspect(file(root,"x64.so",elf(true,false,true,"libc.so",62,4096))),"Desktop x86_64 ELF rejected");
  rejected(()->CubismCoreFile.inspect(file(root,"incomplete.so",elf(true,false,false,"libc.so",183,4096))),"Missing common exported API rejected");
  rejected(()->CubismCoreFile.inspect(file(root,"neither.so",elf(false,false,true,"libc.so",183,4096))),"Missing both render order APIs rejected");
  String target="Core/dll/android/arm64-v8a/"+CubismCoreFile.NAME,prefix="CubismSdkForNative-4-r.6_2/";
  Map<String,byte[]> members=new LinkedHashMap<>();members.put("sample/game/irrelevant.bin",new byte[1024]);members.put(prefix+target,legacy);
  File out=new File(root,"extracted.so");CubismCoreFile.Info extracted=CubismCoreFile.extract(zip(root,"sdk.zip",members),out);
  ok(extracted.sha256.equals(old.sha256)&&Arrays.equals(Files.readAllBytes(out.toPath()),legacy)&&!new File(root,"sample").exists(),"Exact SDK member extracted and validated; other entries not written");
  members.put(target,modern);rejected(()->CubismCoreFile.extract(zip(root,"ambiguous.zip",members),out),"Ambiguous multiple SDK Core entries rejected");
  members.clear();members.put("game/lib/py2-linux-x86_64/"+CubismCoreFile.NAME,legacy);
  rejected(()->CubismCoreFile.extract(zip(root,"game.zip",members),out),"Game-embedded native binary path is never auto-imported");
  members.clear();members.put("../"+target,legacy);
  rejected(()->CubismCoreFile.extract(zip(root,"traversal.zip",members),out),"Traversal archive member not selected");
  rejected(()->CubismCoreFile.copyBounded(new ByteArrayInputStream(new byte[100]),out,10),"Bounded SDK copy rejects oversize");
  System.out.println("TOTAL CUBISM VALIDATION PASS: "+n);
 }
}
