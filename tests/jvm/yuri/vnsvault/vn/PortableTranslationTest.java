package yuri.vnsvault.vn;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.*;
import org.json.*;
public class PortableTranslationTest {
 static void ok(boolean b,String text){if(!b)throw new AssertionError(text);System.out.println("PASS "+text);}
 static void write(File f,String s)throws Exception{f.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(f)){out.write(s.getBytes(StandardCharsets.UTF_8));}}
 static Game mv(File root,String name,String... lines)throws Exception{
  write(new File(root,"www/index.html"),"<!doctype html>");
  write(new File(root,"www/js/rpg_core.js"),"// test");
  JSONArray events=new JSONArray();for(String line:lines)events.put(new JSONObject().put("code",401).put("parameters",new JSONArray().put(line)));
  write(new File(root,"www/data/Map001.json"),events.toString());
  Game g=Game.detect(root);g.title=name;return g;
 }
 static byte[] packageBytes(Game g,String s,String t,Map<String,String> values)throws Exception{
  ByteArrayOutputStream out=new ByteArrayOutputStream();PortableTranslation.write(g,s,t,values,out);return out.toByteArray();
 }
 static PortableTranslation.Bundle read(byte[] bytes)throws Exception{return PortableTranslation.read(new ByteArrayInputStream(bytes));}
 interface Work{void run()throws Exception;}
 static void reject(Work w,String text)throws Exception{try{w.run();throw new AssertionError("Accepted invalid: "+text);}catch(IOException expected){System.out.println("PASS "+text);}}
 static byte[] zip(Map<String,byte[]> entries)throws Exception{
  ByteArrayOutputStream out=new ByteArrayOutputStream();try(ZipOutputStream z=new ZipOutputStream(out)){for(Map.Entry<String,byte[]> e:entries.entrySet()){z.putNextEntry(new ZipEntry(e.getKey()));z.write(e.getValue());z.closeEntry();}}return out.toByteArray();
 }
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("portable-yuri").toFile();
  try{
   String[] text={"Hello \\C[27]","Choose a new weapon","Open the silver door","Yukine"};
   Game source=mv(new File(root,"source"),"Original",text),copy=mv(new File(root,"unrelated-folder"),"Different title",text);
   Map<String,String> dict=new LinkedHashMap<>();
   dict.put(text[0],"Xin chào \\C[27]");dict.put(text[1],"Chọn vũ khí mới");dict.put(text[2],"Mở cửa bạc");dict.put(text[3],text[3]);
   dict.put("Runtime only line","Câu khi chơi");dict.put("Invalid \\V[1]","Mất mã");
   byte[] bytes=packageBytes(source,"en","vi",dict);PortableTranslation.Bundle bundle=read(bytes);
   ok(bundle.entries.size()==5&&bundle.entries.get(text[3]).equals(text[3]),"Portable format includes reviewed unchanged names, excludes broken codes");
   try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(bytes))){
    Set<String> names=new HashSet<>();ZipEntry entry;while((entry=z.getNextEntry())!=null)names.add(entry.getName());ok(names.equals(new HashSet<>(Arrays.asList("manifest.json","dictionary.json"))),"ZIP contains metadata and translations only");
   }
   PortableTranslation.Preview p=PortableTranslation.preview(copy,bundle);
   ok(p.sameContent&&p.matched==4&&p.accepted.size()==5,"Matching game at different path/title accepts runtime-only and regular keys");
   ok(!source.id.equals(copy.id),"Game IDs are local and not needed");
   Game updated=mv(new File(root,"updated"),"Original","Hello \\C[27]","Choose a new weapon","Open the silver door","New line");
   PortableTranslation.Preview partial=PortableTranslation.preview(updated,bundle);
   ok(!partial.sameContent&&partial.accepted.size()==3&&partial.unmatched==2,"Different version accepts only exact source text and skip extras");
   Game wrong=mv(new File(root,"wrong"),"Original","Completely different","Yukine");
   reject(()->PortableTranslation.preview(wrong,bundle),"Same game title alone cannot authorize unrelated package");
   Map<String,String> reviewed=new HashMap<>();reviewed.put(text[0],"Đã sửa \\C[27]");reviewed.put("Unrelated old","Cũ");
   PortableTranslation.Merge keep=PortableTranslation.merge(reviewed,p.accepted,false);
   ok(keep.kept==1&&keep.added==4&&keep.merged.get(text[0]).equals("Đã sửa \\C[27]")&&keep.merged.containsKey("Unrelated old"),"Default merge preserves reviewed and unrelated translations");
   PortableTranslation.Merge overwrite=PortableTranslation.merge(reviewed,p.accepted,true);
   ok(overwrite.replaced==1&&overwrite.merged.get(text[0]).equals(dict.get(text[0])),"Explicit replace only changes matching imported keys");
   reject(()->read(zip(Collections.singletonMap("../escape.rpy","invalid".getBytes(StandardCharsets.UTF_8)))),"Traversal and executable patch entry rejected");
   byte[] manifest=null,data=null;try(ZipInputStream z=new ZipInputStream(new ByteArrayInputStream(bytes))){
    ZipEntry e;while((e=z.getNextEntry())!=null){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[2048];int n;while((n=z.read(b))!=-1)out.write(b,0,n);if(e.getName().equals("manifest.json"))manifest=out.toByteArray();else data=out.toByteArray();}
   }
   Map<String,byte[]> tampered=new LinkedHashMap<>();tampered.put("manifest.json",manifest);tampered.put("dictionary.json","{\"tampered\":\"x\"}".getBytes(StandardCharsets.UTF_8));
   reject(()->read(zip(tampered)),"Dictionary checksum mismatch rejected");
   JSONObject m=new JSONObject(new String(manifest,StandardCharsets.UTF_8));m.put("version",99);
   tampered.put("manifest.json",m.toString().getBytes(StandardCharsets.UTF_8));tampered.put("dictionary.json",data);
   reject(()->read(zip(tampered)),"Unsupported package version rejected");
   File a=new File(root,"renA"),b=new File(root,"renB");
   String spanish="# Game original locale";
   String english="translate english start_a:\n    # e \"Hola\"\n    e \"Hello [name]\"\n";
   for(File base:new File[]{a,b}){write(new File(base,"game/script.rpy"),spanish);write(new File(base,"game/tl/english/script.rpy"),english);}
   Game rena=Game.detect(a),renb=Game.detect(b);
   Map<String,String> ren=new HashMap<>();ren.put("Hello [name]","Chào [name]");ren.put("Live text","Đoạn khi chơi");
   PortableTranslation.Bundle rb=read(packageBytes(rena,"en","vi",ren));
   write(new File(b,"game/tl/vietnamese/generated.rpy"),"translate vietnamese strings:\n    old \"changed\"\n    new \"đã đổi\"\n");
   PortableTranslation.Preview rp=PortableTranslation.preview(renb,rb);
   ok(rp.sameContent&&rp.matched==1&&rp.accepted.size()==2,"Ren'Py English source matches while Vietnamese localization is ignored");
   reject(()->PortableTranslation.preview(source,rb),"Wrong engine rejected even if menu text overlaps");
   File packedA=new File(root,"packedA"),packedB=new File(root,"packedB");
   for(File game:new File[]{packedA,packedB})write(new File(game,"game/archive.rpa"),"Same compiled-only archive fixture");
   Game ga=Game.detect(packedA),gb=Game.detect(packedB);
   PortableTranslation.Preview packed=PortableTranslation.preview(gb,read(packageBytes(ga,"en","vi",ren)));
   ok(packed.sameContent&&packed.matched==0&&packed.accepted.size()==2,"Compiled-only Ren'Py matches source archive content without extracting dialogue");
   System.out.println("Portable translation sharing checks passed");
  }finally{FilesUtil.remove(root);}
 }
}
