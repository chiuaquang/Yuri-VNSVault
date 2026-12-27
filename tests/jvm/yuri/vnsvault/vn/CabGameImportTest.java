package yuri.vnsvault.vn;
import java.io.*;import java.nio.charset.StandardCharsets;import java.nio.file.*;import java.util.*;
/** Small generated archive; contains dummy payloads only, no third-party game files. */
public final class CabGameImportTest {
 static void ok(boolean pass,String label){if(!pass)throw new AssertionError(label);System.out.println("PASS CAB "+label);}
 static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
 static void u16(ByteArrayOutputStream o,int n){o.write(n);o.write(n>>>8);}
 static void u32(ByteArrayOutputStream o,int n){u16(o,n);u16(o,n>>>16);}
 static void put(ByteArrayOutputStream o,byte[] b)throws IOException{o.write(b);}
 static byte[] cab(String... names)throws Exception{
  ByteArrayOutputStream files=new ByteArrayOutputStream(), data=new ByteArrayOutputStream();
  int offset=0;for(String n:names){byte[] payload=bytes("sample-"+offset);u32(files,payload.length);u32(files,offset);u16(files,0);u16(files,0);u16(files,0);u16(files,0x80);put(files,bytes(n));files.write(0);put(data,payload);offset+=payload.length;}
  int firstData=44+files.size();ByteArrayOutputStream b=new ByteArrayOutputStream();put(b,bytes("MSCF"));u32(b,0);u32(b,firstData+8+data.size());u32(b,0);u32(b,44);u32(b,0);b.write(3);b.write(1);u16(b,1);u16(b,names.length);u16(b,0);u16(b,0);u16(b,0);u32(b,firstData);u16(b,1);u16(b,0);put(b,files.toByteArray());u32(b,0);u16(b,data.size());u16(b,data.size());put(b,data.toByteArray());return b.toByteArray();
 }
 static File file(File base,String name,byte[] data,boolean pe)throws IOException{
  File f=new File(base,name);try(OutputStream out=new FileOutputStream(f)){if(pe){byte[] stub=new byte[65534];stub[0]='M';stub[1]='Z';stub[0x3c]=64;stub[64]='P';stub[65]='E';out.write(stub);}out.write(data);}return f;
 }
 static void reject(File f)throws Exception{try{CabGameImport.inspect(f);throw new AssertionError("Unsafe CAB accepted");}catch(IOException expected){System.out.println("PASS CAB rejected malformed or unsafe manifest: "+f.getName());}}
 public static void main(String[] args)throws Exception{File base=Files.createTempDirectory("yuri-cab-test").toFile();try{
  String[] vx={"Data\\Scripts.rvdata2","Game.ini","Graphics\\Hero.png","Audio\\sample.txt"};
  File wrapper=file(base,"demo.exe",cab(vx),true);CabGameImport.Manifest m=CabGameImport.inspect(wrapper);ok(m!=null&&m.rgss()&&m.files.size()==4,"detects embedded cabinet across search chunks");
  ok(m.files.containsKey("Data/Scripts.rvdata2"),"recognizes VX Ace markers with Windows paths");
  File normal=file(base,"normal.exe",bytes("not a cabinet"),true);ok(CabGameImport.inspect(normal)==null,"does not execute or recognize ordinary PE");
  ok(CabGameImport.inspect(file(base,"plain.cab",cab("x.txt"),false))!=null&&!CabGameImport.inspect(new File(base,"plain.cab")).rgss(),"non-game cabinet is not recognized as RPG Maker");
  reject(file(base,"traversal.cab",cab("Data\\Scripts.rvdata2","..\\escape"),false));
  reject(file(base,"duplicate.cab",cab("Data\\Scripts.rvdata2","data\\scripts.rvdata2"),false));
  reject(file(base,"collision.cab",cab("Data","Data\\Scripts.rvdata2"),false));
  reject(file(base,"absolute.cab",cab("Data\\Scripts.rvdata2","C:\\outside"),false));
  byte[] split=cab(vx);split[30]=1;reject(file(base,"split.cab",split,false));
  byte[] broken=cab(vx);reject(file(base,"truncated.cab",Arrays.copyOf(broken,broken.length-1),false));
  String bin=System.getenv("CABEXTRACT_TEST_BIN");if(bin!=null&&!bin.isEmpty()){
   File importRoot=new File(base,"import");importRoot.mkdir();File inside=file(importRoot,"Synthetic_VX_Ace.exe",cab(vx),true);List<Game> games=new ArrayList<>();CabGameImport.expandImported(new File(bin),importRoot,games);
   ok(games.size()==1&&games.get(0).engine.equals("RPG Maker VX Ace")&&new File(games.get(0).root(),"Data/Scripts.rvdata2").isFile(),"real CAB reader + engine detection entry point");
   ok(!inside.exists()&&wrapper.exists(),"removes only extracted copy, original preserved");
  }
 }finally{FilesUtil.remove(base);}}
}
