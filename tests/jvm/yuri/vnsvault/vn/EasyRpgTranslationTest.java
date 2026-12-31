package yuri.vnsvault.vn;
import android.content.Context;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

public final class EasyRpgTranslationTest {
 static int checks;
 static void check(boolean condition,String name){if(!condition)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
 static byte[] text(String s){return s.getBytes(StandardCharsets.UTF_8);}
 static OfflineSave.Seq seq(Object... fields){OfflineSave.Seq s=new OfflineSave.Seq();s.terminator=true;for(int i=0;i<fields.length;i+=2)s.set((Integer)fields[i],(byte[])fields[i+1]);return s;}
 static byte[] records(Object... rows)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();OfflineSave.varint(b,rows.length/2);for(int i=0;i<rows.length;i+=2){OfflineSave.varint(b,(Integer)rows[i]);b.write(((OfflineSave.Seq)rows[i+1]).bytes());}return b.toByteArray();}
 static void cmd(ByteArrayOutputStream out,int code,int indent,String value,int... params)throws IOException{OfflineSave.varint(out,code);OfflineSave.varint(out,indent);byte[] b=text(value);OfflineSave.varint(out,b.length);out.write(b);OfflineSave.varint(out,params.length);for(int n:params)OfflineSave.varint(out,n);}
 static byte[] commands()throws IOException{
  ByteArrayOutputStream o=new ByteArrayOutputStream();cmd(o,10110,0,"Hello \\V[3]");cmd(o,20110,0,"Second line");
  cmd(o,10140,0,"");cmd(o,20140,0,"Yes",0);cmd(o,10110,1,"Nested message");cmd(o,20140,0,"No",1);cmd(o,20141,0,"");
  cmd(o,10810,0,"Internal event script");cmd(o,10110,0,"Quoted \"message\"");o.write(new byte[4]);return o.toByteArray();
 }
 static String get(LocalServer server,String path)throws Exception{
  HttpURLConnection c=server.openLocal(server.host()+path,"GET",Collections.emptyMap());try{if(c.getResponseCode()!=200)throw new IOException("HTTP "+c.getResponseCode()+" "+path);try(InputStream in=c.getInputStream()){return new String(in.readAllBytes(),StandardCharsets.UTF_8);}}finally{c.disconnect();}
 }
 public static void main(String[] args)throws Exception{
  File temp=Files.createTempDirectory("easy-po-").toFile(),root=new File(temp,"game");root.mkdirs();
  byte[] commands=commands();
  byte[] ldb=OfflineSave.encode(seq(11,records(1,seq(1,text("Hero"),2,text("Title"),3,text("Hero graphic"),15,text("Face resource"))),12,records(1,seq(1,text("Skill name"),2,text("Skill description"))),13,records(1,seq(1,text("Potion"),2,text("Heals you"))),14,records(1,seq(1,text("Enemy name"),2,text("Enemy graphic"))),0x15,seq(0x72,text("New Game"),0x99,text("No")).bytes(),0x19,records(1,seq(1,text("Common Event label"),0x16,commands)),0x0F,records(1,seq(1,text("Troop label"),0x0B,records(1,seq(0x0C,commands))))),"LcfDataBase");
  byte[] lmu=OfflineSave.encode(seq(0x51,records(1,seq(1,text("Event editor label"),5,records(1,seq(0x15,text("Sprite resource"),0x34,commands))))),"LcfMapUnit");
  Files.write(new File(root,"RPG_RT.ldb").toPath(),ldb);Files.write(new File(root,"RPG_RT.lmt").toPath(),OfflineSave.encode(seq(1,new byte[]{0,0,0}),"LcfMapTree"));Files.write(new File(root,"Map0001.lmu").toPath(),lmu);Files.writeString(new File(root,"RPG_RT.ini").toPath(),"[EasyRPG]\nEncoding=65001\n");
  Game g=Game.detect(root);check(g!=null&&g.engine.equals("RPG Maker 2000/2003"),"LCF RPG Maker 2000/2003 detection");
  TranslationCore.Catalog catalog=TranslationCore.extract(g);
  check(catalog.errors.isEmpty(),"Valid LDB and LMU parsed: "+catalog.errors);
  check(catalog.context.keySet().containsAll(Arrays.asList("Hero","Title","Skill name","Skill description","Potion","Heals you","Enemy name","New Game","Hello \\V[3]","Second line","Yes","No","Nested message","Quoted \"message\"")),"Database, regular/common/battle dialogue and choice extraction");
  check(Collections.disjoint(catalog.context.keySet(),Arrays.asList("Internal event script","Common Event label","Troop label","Event editor label","Enemy graphic","Hero graphic","Face resource","Sprite resource")),"Resource names, comments and event labels excluded");
  Map<String,String> dict=new HashMap<>();dict.put("Hello \\V[3]","Xin chào \\V[3]");dict.put("Yes","Có");dict.put("Nested message","Lời thoại lồng");dict.put("New Game","Trò chơi mới");dict.put("Hero","Anh hùng");dict.put("Hero graphic","Ảnh không được dịch");dict.put("Second line","Không giữ mã");dict.remove("Second line");dict.put("Quoted \"message\"","Bản dịch \"chữ\"");
  // A missing row in a four-line block remains original; the translated row
  // renders immediately because PO replaces the complete message.
  EasyRpgTranslation.Plan plan=new EasyRpgTranslation.Plan(root,dict,"vi",null);
  String map=new String(plan.resource(plan.prefix()+"Map0001.po"),StandardCharsets.UTF_8);
  check(map.contains("msgid \"Hello \\\\V[3]\\nSecond line\"")&&map.contains("msgstr \"Xin chào \\\\V[3]\\nSecond line\""),"Grouped message with cached first line and missing second line");
  check(map.contains("msgid \"Yes\\nNo\"\nmsgstr \"Có\\nNo\""),"Exact option count and unchanged missing option");
  check(map.contains("Lời thoại lồng")&&map.contains("Bản dịch \\\"chữ\\\""),"Nested choice dialogue and PO escape handling");
  String db=new String(plan.resource(plan.prefix()+EasyRpgTranslation.LDB),StandardCharsets.UTF_8);
  check(db.contains("msgctxt \"actors.name\"\nmsgid \"Hero\"\nmsgstr \"Anh hùng\"")&&db.contains("msgctxt \"terms.new_game\"")&&!db.contains("Hero graphic"),"Scoped database keys never rewrite matching file names");
  check(new String(plan.resource(plan.prefix()+EasyRpgTranslation.COMMON),StandardCharsets.UTF_8).contains("Xin chào"),"Native common-event catalog");
  check(new String(plan.resource(plan.prefix()+EasyRpgTranslation.BATTLE),StandardCharsets.UTF_8).contains("Xin chào"),"Native battle-event catalog");
  check(plan.resource("Language/Other/Map0001.po")==null&&plan.resource(plan.prefix()+"../secret")==null,"Virtual patch lookup only generated safe paths");
  File userLanguage=new File(root,"language/"+EasyRpgTranslation.LANGUAGE);userLanguage.mkdirs();Files.writeString(new File(userLanguage,"Meta.ini").toPath(),"original");
  EasyRpgTranslation.Plan collision=new EasyRpgTranslation.Plan(root,dict,"vi",null);
  check(!collision.lang.equals(EasyRpgTranslation.LANGUAGE)&&Files.readString(new File(userLanguage,"Meta.ini").toPath()).equals("original"),"Existing user translation never replaced");
  File chars=new File(root,"CharSet"),rtpChars=new File(root,"RTP/CharSet"),hidden=new File(root,".hidden"),backup=new File(root,"Translations/Old"),fontDir=new File(root,"Font");
  for(File dir:Arrays.asList(chars,rtpChars,hidden,backup,fontDir))dir.mkdirs();
  Files.writeString(new File(chars,"Hero.png").toPath(),"game hero");
  Files.writeString(new File(rtpChars,"Hero.png").toPath(),"RTP duplicate");
  Files.writeString(new File(rtpChars,"Missing.png").toPath(),"RTP fallback");
  Files.writeString(new File(chars,"ＦＩＬＥ.png").toPath(),"NFKC name");
  Files.writeString(new File(fontDir,"Font.ttf").toPath(),"font fixture");
  Files.writeString(new File(hidden,"secret.txt").toPath(),"not indexed");
  Files.writeString(new File(backup,"large.lmu").toPath(),"not indexed");
  Files.writeString(new File(root,"RTP/RPG_RT.ldb").toPath(),"must not replace");
  File outside=new File(temp,"private.txt");Files.writeString(outside.toPath(),"secret");
  Files.createSymbolicLink(new File(root,"Loop").toPath(),root.toPath());
  Files.createSymbolicLink(new File(rtpChars,"Escape.png").toPath(),outside.toPath());
  EasyRpgFileIndex.Result ix=EasyRpgFileIndex.build(root,null);
  check(!ix.tree.has("translations")&&!ix.tree.has(".hidden")&&!ix.tree.has("loop")&&!ix.tree.has("rtp"),"Index skips hidden, backups, raw RTP branch and symlink loop");
  check(ix.tree.getJSONObject("charset").getString("file").equals("ＦＩＬＥ.png"),"Index uses liblcf Unicode NFKC lowercase");
  check(ix.tree.getJSONObject("font").getString("font").equals("Font.ttf"),"Font extensionless asset key");
  check(ix.tree.getJSONObject("charset").getString("hero").equals("Hero.png")&&ix.resource("CharSet/Hero.png")==null,"Game asset wins over same-name RTP file");
  check(ix.tree.getJSONObject("charset").getString("missing").equals("Missing.png")&&ix.resource("CharSet/Missing.png").isFile(),"Virtual RTP index merges missing assets");
  check(ix.resource("RPG_RT.ldb")==null&&ix.resource("CharSet/Escape.png")==null&&ix.resource("../private.txt")==null,"Only approved real RTP assets are exposed");
  File sharedRtp=new File(temp,"sharedRtp/FaceSet");sharedRtp.mkdirs();Files.writeString(new File(sharedRtp,"Face.png").toPath(),"shared face");
  check(EasyRpgFileIndex.build(root,sharedRtp.getParentFile()).resource("FaceSet/Face.png").isFile(),"Shared supplied RTP folder provides missing asset");
  File swap=new File(rtpChars,"Swap.png");Files.writeString(swap.toPath(),"asset");EasyRpgFileIndex.Result before=EasyRpgFileIndex.build(root,null);Files.delete(swap.toPath());Files.createSymbolicLink(swap.toPath(),outside.toPath());
  check(before.resource("CharSet/Swap.png")==null,"Revalidate fallback canonical containment at request time");
  EasyRpgFileIndex.checkProject(root);File missingTree=new File(temp,"missingTree");missingTree.mkdirs();Files.write(new File(missingTree,"RPG_RT.ldb").toPath(),ldb);
  boolean rejected=false;try{EasyRpgFileIndex.checkProject(missingTree);}catch(IOException e){rejected=e.getMessage().contains("RPG_RT.lmt");}
  check(rejected,"Missing LMT gives actionable startup diagnostic");
  File runtime=new File(temp,"runtime");runtime.mkdirs();byte[] wasm=new byte[2048];System.arraycopy(new byte[]{0,97,115,109,1,0,0,0},0,wasm,0,8);Files.write(new File(runtime,"index.wasm").toPath(),wasm);
  Files.writeString(new File(runtime,"index.js").toPath(),"<html>"+ "x".repeat(2000));check(!RuntimeManager.validEasy(runtime),"Reject HTML error body masquerading as runtime JS");
  Files.writeString(new File(runtime,"index.js").toPath(),"var createEasyRpgPlayer = function(){};"+" ".repeat(2500));check(RuntimeManager.validEasy(runtime),"Accept matching official JS and WASM header");
  wasm[4]=0;Files.write(new File(runtime,"index.wasm").toPath(),wasm);new File(runtime,"index.wasm").setLastModified(System.currentTimeMillis()+3000);check(!RuntimeManager.validEasy(runtime),"Reject invalid WASM version/header");
  Context context=new Context(new File(temp,"app"),new File("src/main/assets"));File dictionary=TranslationLanguage.dictionary(context.getFilesDir(),g.id,AssistConfig.source(context,g),AssistConfig.target(context,g));dictionary.getParentFile().mkdirs();Files.writeString(dictionary.toPath(),new JSONObject(dict).toString());
  context.getSharedPreferences("translation",0).edit().putBoolean(g.id,true).commit();
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(context,g)){
   String base="/__tsumigeya__/easyrpg/";
   String html=get(server,base+"index.html");check(html.contains("__YURI_EASY_LANGUAGE__=\""+server.easyTranslation.lang+"\"")&&html.contains("?game=default"),"Actual launch HTML selects native language before loading the engine");
   JSONObject index=new JSONObject(get(server,base+"games/default/index.json")).getJSONObject("cache").getJSONObject("language");
   check(index.has(server.easyTranslation.lang.toLowerCase(Locale.ROOT))&&index.has(EasyRpgTranslation.LANGUAGE.toLowerCase(Locale.ROOT)),"WASM virtual index merges original languages and generated PO files");
   check(get(server,base+"games/default/"+server.easyTranslation.prefix()+"Map0001.po").equals(map),"Actual WASM HTTP route serves Vietnamese map PO");
   check(get(server,base+"games/default/CharSet/Hero.png").equals("game hero"),"Actual HTTP route streams game asset before RTP");
   check(get(server,base+"games/default/CharSet/Missing.png").equals("RTP fallback"),"Actual HTTP route streams RTP resource fallback");
   check(server.easyTranslation.font(server.easyTranslation.prefix()+"Font/Font.ttf")!=null,"Launch mounts Vietnamese Noto Sans fallback");
  }
  check(Arrays.equals(ldb,Files.readAllBytes(new File(root,"RPG_RT.ldb").toPath()))&&Arrays.equals(lmu,Files.readAllBytes(new File(root,"Map0001.lmu").toPath())),"Original map and database unchanged");
  context.getSharedPreferences("translation",0).edit().putBoolean(g.id,false).commit();
  try(LocalServer server=SavedTranslationLaunchTest.openTestServer(context,g)){check(server.easyTranslation==null,"Translation disabled means no generated language");}
  // Large tile/unknown chunks are skipped without allocating them; the old
  // generic 32MB full-file reader rejected this valid event data.
  File huge=new File(root,"Map0099.lmu");int irrelevant=40*1024*1024;
  ByteArrayOutputStream prefix=new ByteArrayOutputStream();byte[] magic=text("LcfMapUnit");OfflineSave.varint(prefix,magic.length);prefix.write(magic);OfflineSave.varint(prefix,0x47);OfflineSave.varint(prefix,irrelevant);
  byte[] events=records(2,seq(5,records(1,seq(0x34,commands))));
  try(RandomAccessFile f=new RandomAccessFile(huge,"rw")){f.write(prefix.toByteArray());f.seek(f.getFilePointer()+irrelevant);ByteArrayOutputStream suffix=new ByteArrayOutputStream();OfflineSave.varint(suffix,0x51);OfflineSave.varint(suffix,events.length);suffix.write(events);suffix.write(0);f.write(suffix.toByteArray());}
  ArrayList<String> hugeRows=new ArrayList<>();EasyRpgTranslation.extract(huge,StandardCharsets.UTF_8,(str,where)->{hugeRows.add(str);return str;});
  check(hugeRows.contains("Nested message")&&huge.length()>32L*1024*1024,"Large map extracts only relevant LCF chunks without reading 40MB layer");
  File malformed=new File(root,"Map0002.lmu");Files.write(malformed.toPath(),new byte[]{1,3,7});
  check(TranslationCore.extract(g).errors.size()==1,"Malformed map reported without dropping valid data");
  EasyRpgTranslation.Plan broken=new EasyRpgTranslation.Plan(root,dict,"vi",null);check(Arrays.equals(broken.resource(broken.prefix()+"Map0002.po"),EasyRpgTranslation.HEADER.getBytes(StandardCharsets.UTF_8)),"Malformed map safely returns empty PO");
  System.out.println("EasyRpgTranslationTest: "+checks+" checks passed");
 }
}
