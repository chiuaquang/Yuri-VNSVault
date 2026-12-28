package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

public final class EasyRpgPatchWriterTest {
 static int checks;
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
 static byte[] bytes(File f)throws IOException{return Files.readAllBytes(f.toPath());}
 static String read(File f)throws IOException{return Files.readString(f.toPath());}
 static void save(File f,String data)throws IOException{Files.writeString(f.toPath(),data);}
 static byte[] latin(String s){return s.getBytes(Charset.forName("windows-1252"));}
 static File fixture(File parent)throws Exception{
  File root=new File(parent,"game");root.mkdirs();
  byte[] basic=EasyRpgTranslationTest.commands(),move;
  ByteArrayOutputStream e=new ByteArrayOutputStream();e.write(basic,0,basic.length-4);
  EasyRpgTranslationTest.cmd(e,11330,0,"",5,4,0,0,34,5,70,111,114,234,116,2,0);e.write(new byte[4]);byte[] cmds=e.toByteArray();
  ByteArrayOutputStream m=new ByteArrayOutputStream();OfflineSave.varint(m,34);byte[] resource=latin("Forêt");OfflineSave.varint(m,resource.length);m.write(resource);OfflineSave.varint(m,2);move=m.toByteArray();
  byte[] db=OfflineSave.encode(EasyRpgTranslationTest.seq(11,EasyRpgTranslationTest.records(7,EasyRpgTranslationTest.seq(1,latin("Café"),3,latin("Forêt"),4,OfflineSave.enc(3))),0x19,EasyRpgTranslationTest.records(1,EasyRpgTranslationTest.seq(0x15,OfflineSave.enc(cmds.length),0x16,cmds))),"LcfDataBase");
  byte[] map=OfflineSave.encode(EasyRpgTranslationTest.seq(0x47,new byte[]{(byte)0xfe,0x01},0x51,EasyRpgTranslationTest.records(5,EasyRpgTranslationTest.seq(1,latin("Événement"),5,EasyRpgTranslationTest.records(2,EasyRpgTranslationTest.seq(0x15,latin("Forêt"),0x29,EasyRpgTranslationTest.seq(0x0b,OfflineSave.enc(move.length),0x0c,move).bytes(),0x33,OfflineSave.enc(cmds.length),0x34,cmds))))),"LcfMapUnit");
  ByteArrayOutputStream tree=new ByteArrayOutputStream();OfflineSave.varint(tree,10);tree.write("LcfMapTree".getBytes(StandardCharsets.UTF_8));
  tree.write(EasyRpgTranslationTest.records(1,EasyRpgTranslationTest.seq(1,latin("Forêt"),0x16,latin("Écran"))));OfflineSave.varint(tree,1);OfflineSave.varint(tree,1);OfflineSave.varint(tree,1);tree.write(EasyRpgTranslationTest.seq(1,OfflineSave.enc(1),2,OfflineSave.enc(3),3,OfflineSave.enc(4)).bytes());
  Files.write(new File(root,"RPG_RT.ldb").toPath(),db);Files.write(new File(root,"Map0001.lmu").toPath(),map);Files.write(new File(root,"Map0002.lmu").toPath(),map);Files.write(new File(root,"RPG_RT.lmt").toPath(),tree.toByteArray());
  Files.write(new File(root,"RPG_RT.ini").toPath(),latin("[RPG_RT]\nGameTitle=Café\n[EasyRPG]\nEncoding=1252\n"));return root;
 }
 static OfflineSave.Seq firstRow(byte[] a,int id)throws Exception{OfflineSave.Cursor c=new OfflineSave.Cursor(a);check(c.number()==1&&c.number()==id,"Record ID "+id+" preserved");return OfflineSave.seq(c,false);}
 public static void main(String[] args)throws Exception{
  File temp=Files.createTempDirectory("native-easy-lcf").toFile(),root=fixture(temp),downloads=new File(temp,"Download");downloads.mkdirs();
  Game g=Game.detect(root);File dict=new File(temp,"private.json");save(dict,new JSONObject().put("Café","Quán cà phê").put("Hello \\V[3]","Xin chào \\V[3]").put("Yes","Có").put("Forêt","Không dịch tên file").toString());
  File original=new File(root,"Map0001.lmu");byte[] before=bytes(original),dbBefore=bytes(new File(root,"RPG_RT.ldb")),treeBefore=bytes(new File(root,"RPG_RT.lmt"));
  File legacy=new File(root,"Translations/yuri-en-vi.json");legacy.getParentFile().mkdirs();save(legacy,"{\"legacy\":\"bản dịch cũ\"}");
  File patch=EasyRpgPatchWriter.writeNow(g,dict,"en","vi",downloads);
  check(patch.equals(new File(root,"Translations/patch-en-vi")),"EasyRPG adjacent native folder");
  File map=new File(patch,"Map0001.lmu"),db=new File(patch,"RPG_RT.ldb"),tree=new File(patch,"RPG_RT.lmt"),ini=new File(patch,"RPG_RT.ini");
  check(map.isFile()&&new File(patch,"Map0002.lmu").isFile()&&db.isFile()&&tree.isFile()&&ini.isFile(),"All maps + native LDB/LMT/INI emitted");
  File marker=new File(patch,"Yuri/.yuri-easy-lcf-Map0001.lmu");
  File oldMarker=new File(patch,".yuri-easy-lcf-Map0001.lmu");
  check(marker.isFile()&&!oldMarker.exists()&&Arrays.stream(patch.listFiles()).allMatch(f->f.isFile()?f.getName().matches("(?i).+\\.(lmu|ldb|lmt|ini)"):f.getName().equals("Yuri")),"Fresh EasyRPG export groups all ownership journals inside patch/Yuri");
  Files.move(marker.toPath(),oldMarker.toPath());
  EasyRpgPatchWriter.writeNow(g,dict,"en","vi",downloads);
  check(marker.isFile()&&!oldMarker.exists(),"Verified v0.2.56 LCF marker migrated even when native bytes unchanged");
  // Recover interrupted journals with either the old or new complete digest.
  String hash=NativePatchMetadata.hash(map),future="f".repeat(64);
  save(oldMarker,hash+"\n"+future+"\n");marker.delete();
  EasyRpgPatchWriter.writeNow(g,dict,"en","vi",downloads);
  check(marker.isFile()&&!oldMarker.exists(),"Interrupted LCF old-output digest migrated");
  save(oldMarker,future+"\n"+hash+"\n");marker.delete();
  EasyRpgPatchWriter.writeNow(g,dict,"en","vi",downloads);
  check(marker.isFile()&&!oldMarker.exists(),"Interrupted LCF new-output digest migrated");

  check(read(ini).contains("GameTitle=Café")&&read(ini).contains("Encoding=65001")&&!read(ini).contains("Encoding=1252"),"Native UTF-8 engine INI preserves title");
  OfflineSave.Seq ldb=OfflineSave.top(bytes(db),"LcfDataBase"),actor=firstRow(ldb.field(11),7);
  check(new String(actor.field(1),StandardCharsets.UTF_8).equals("Quán cà phê")&&new String(actor.field(3),StandardCharsets.UTF_8).equals("Forêt")&&Arrays.equals(actor.field(4),OfflineSave.enc(3)),"Database display strings translated; asset path transcoded but never translated; index retained");
  OfflineSave.Seq lmu=OfflineSave.top(bytes(map),"LcfMapUnit");
  check(Arrays.equals(lmu.field(0x47),new byte[]{(byte)0xfe,1}),"Tile data byte-identical");
  OfflineSave.Seq event=firstRow(lmu.field(0x51),5),page=firstRow(event.field(5),2),route=OfflineSave.seq(new OfflineSave.Cursor(page.field(0x29)),true);
  check(new String(event.field(1),StandardCharsets.UTF_8).equals("Événement")&&new String(page.field(0x15),StandardCharsets.UTF_8).equals("Forêt"),"Event/editor and resource strings retain Unicode semantics");
  OfflineSave.Cursor move=new OfflineSave.Cursor(route.field(0x0c));check(move.number()==34&&new String(move.take(move.number()),StandardCharsets.UTF_8).equals("Forêt")&&move.number()==2&&move.p==move.b.length&&new OfflineSave.Cursor(route.field(0x0b)).number()==route.field(0x0c).length,"Move route resource bytes and companion byte count correct");
  check(new OfflineSave.Cursor(page.field(0x33)).number()==page.field(0x34).length,"Event command byte-size field updated");
  OfflineSave.Cursor eventCommands=new OfflineSave.Cursor(page.field(0x34));boolean packedOk=false;
  while(eventCommands.p<eventCommands.b.length){int code=eventCommands.number();if(code==0)break;eventCommands.number();eventCommands.take(eventCommands.number());int count=eventCommands.number();int[] values=new int[count];for(int i=0;i<count;i++)values[i]=eventCommands.number();if(code==11330){packedOk=count==14&&values[0]==5&&values[1]==4&&values[4]==34&&values[5]==6&&values[9]==195&&values[10]==170&&values[12]==2&&values[13]==0;}}
  check(packedOk,"Embedded Force Move Event parameter resource transcoded without changing route IDs");
  List<EasyRpgTranslation.Raw> rows=new ArrayList<>();EasyRpgTranslation.eventRows(page.field(0x34),"Map0001.po","",rows);
  List<String> visible=new ArrayList<>();for(EasyRpgTranslation.Raw row:rows)visible.addAll(EasyRpgTranslation.decode(row,StandardCharsets.UTF_8));
  check(visible.containsAll(Arrays.asList("Xin chào \\V[3]","Second line","Có","No","Nested message","Quoted \"message\"")),"Actual binary event text, controls, option grouping and missing rows preserved");
  OfflineSave.Cursor t=new OfflineSave.Cursor(bytes(tree));t.take(t.number());check(t.number()==1&&t.number()==1,"LMT map IDs retained");OfflineSave.Seq mi=OfflineSave.seq(t,false);check(new String(mi.field(1),StandardCharsets.UTF_8).equals("Forêt")&&new String(mi.field(0x16),StandardCharsets.UTF_8).equals("Écran")&&t.number()==1&&t.number()==1&&t.number()==1,"Map tree names, order and active node retained");
  check(Arrays.equals(before,bytes(original))&&Arrays.equals(dbBefore,bytes(new File(root,"RPG_RT.ldb")))&&Arrays.equals(treeBefore,bytes(new File(root,"RPG_RT.lmt")))&&read(legacy).contains("legacy"),"Original LCF files and previous public JSON untouched");
  File zip=new File(temp,"public.zip");EasyRpgPatchWriter.writeZip(g,ManualDictionary.read(dict),zip);try(ZipFile z=new ZipFile(zip)){check(z.size()==5&&Arrays.equals(bytes(map),z.getInputStream(z.getEntry("Map0001.lmu")).readAllBytes())&&z.getEntry("RPG_RT.ini")!=null,"Public ZIP has actual native LCF binaries and INI");}
  ManualDictionary.update(dict,"Second line","Dòng thứ hai");EasyRpgPatchWriter.request(g,dict,"en","vi",downloads);ManualDictionary.update(dict,"No","Không");EasyRpgPatchWriter.request(g,dict,"en","vi",downloads);
  long deadline=System.currentTimeMillis()+14000;while(System.currentTimeMillis()<deadline&&!new String(bytes(map),StandardCharsets.UTF_8).contains("Không"))Thread.sleep(150);
  check(new String(bytes(map),StandardCharsets.UTF_8).contains("Dòng thứ hai")&&new String(bytes(map),StandardCharsets.UTF_8).contains("Không"),"Coalesced live background export applies newest dictionary");
  Files.move(marker.toPath(),oldMarker.toPath());save(map,"manual patch");ManualDictionary.update(dict,"Café","Tiệm cà phê");
  File fallback=EasyRpgPatchWriter.writeNow(g,dict,"en","vi",downloads);
  check(!fallback.equals(patch)&&fallback.getPath().contains("Yuri VNSVault/Translations")&&read(map).equals("manual patch")&&oldMarker.isFile(),"Manual native patch and unverifiable old marker preserved; fallback produced");
  check(new File(fallback,"Yuri/.yuri-easy-lcf-Map0001.lmu").isFile()&&!new File(fallback,".yuri-easy-lcf-Map0001.lmu").exists(),"Fallback native patch also groups journals inside Yuri");
  File bad=new File(root,"Map0002.lmu");byte[] previous=bytes(new File(fallback,"Map0001.lmu"));save(bad,"invalid");
  boolean rejected=false;try{EasyRpgPatchWriter.writeNow(g,dict,"en","vi",downloads);}catch(IOException expected){rejected=expected.getMessage().contains("Map0002");}
  check(rejected&&Arrays.equals(previous,bytes(new File(fallback,"Map0001.lmu"))),"Corrupt source cannot overwrite old native output");
  File second=fixture(new File(temp,"second")),outside=new File(temp,"outside");outside.mkdirs();Files.createSymbolicLink(new File(second,"Translations").toPath(),outside.toPath());
  File safe=EasyRpgPatchWriter.writeNow(Game.detect(second),dict,"en","vi",downloads);
  check(safe.getPath().contains("Yuri VNSVault/Translations")&&outside.list().length==0,"Symlink output cannot escape game");
  check(!new File(safe.getParentFile(),"yuri-en-vi.json").exists(),"No public JSON created on fallback");
  // Unknown non-ASCII extension during legacy-codepage conversion must fail.
  File third=fixture(new File(temp,"third"));Files.write(new File(third,"Map0001.lmu").toPath(),OfflineSave.encode(EasyRpgTranslationTest.seq(0x77,new byte[]{(byte)0xff}),"LcfMapUnit"));
  boolean unknown=false;try{EasyRpgPatchWriter.writeNow(Game.detect(third),dict,"en","vi",downloads);}catch(IOException expected){unknown=expected.getMessage().contains("trường mở rộng");}
  check(unknown&&!new File(third,"Translations").exists(),"Unknown legacy non-ASCII extension fails closed before publication");
  System.out.println("EasyRpgPatchWriterTest: "+checks+" checks passed");
 }
}
