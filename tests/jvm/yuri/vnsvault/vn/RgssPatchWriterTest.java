package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class RgssPatchWriterTest {
 static void ok(boolean value,String label){if(!value)throw new AssertionError(label);System.out.println("PASS "+label);}
 static void put(File f,byte[] bytes)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),bytes);}
 static void command(ByteArrayOutputStream out,int code,String text)throws Exception{
  out.write('o');CoreTest.sym(out,"RPG::EventCommand");MarshalScanner.length(out,2);CoreTest.sym(out,"@code");out.write('i');MarshalScanner.length(out,code);CoreTest.sym(out,"@parameters");out.write('[');MarshalScanner.length(out,1);CoreTest.str(out,text);
 }
 static byte[] events(int show)throws Exception{
  ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(4);out.write(8);out.write('[');MarshalScanner.length(out,3);
  command(out,show,"Open the door.");command(out,355,"Open the door.");command(out,401,"Use \\C[1] magic.");return out.toByteArray();
 }
 static void u32(OutputStream out,int value)throws Exception{for(int i=0;i<4;i++)out.write(value>>>(i*8)&255);}
 static byte[] archive(String name,byte[] payload)throws Exception{
  byte[] n=name.getBytes(StandardCharsets.UTF_8);int k=9+3,seed=0x1234ABCD;
  ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(new byte[]{'R','G','S','S','A','D',0,3});u32(out,1);
  int offset=12+16+n.length+4;u32(out,offset^k);u32(out,payload.length^k);u32(out,seed^k);u32(out,n.length^k);for(int i=0;i<n.length;i++)out.write((n[i]^k>>>(8*(i%4)))&255);u32(out,k);
  for(int i=0;i<payload.length;i++){out.write((payload[i]^seed>>>(8*(i%4)))&255);if(i%4==3)seed=seed*7+3;}
  return out.toByteArray();
 }
 static byte[] archiveV1(String name,byte[] payload)throws Exception{
  byte[] n=name.getBytes(StandardCharsets.UTF_8);int k=0xDEADCAFE;
  ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(new byte[]{'R','G','S','S','A','D',0,1});
  u32(out,n.length^k);k=k*7+3;for(byte b:n){out.write((b^k)&255);k=k*7+3;}
  u32(out,payload.length^k);k=k*7+3;
  for(int i=0;i<payload.length;i++){out.write((payload[i]^k>>>(8*(i%4)))&255);if(i%4==3)k=k*7+3;}
  return out.toByteArray();
 }
 static void checkEvent(File f,String expected,boolean xp)throws Exception{
  byte[] bytes=Files.readAllBytes(f.toPath());MarshalScanner.Node root=new MarshalScanner(bytes).parse();
  ok(root.list.get(0).fields.get("@parameters").list.get(0).s.equals(expected),"Native file "+f.getName()+" has actual translated event text");
  ok(root.list.get(1).fields.get("@parameters").list.get(0).s.equals("Open the door."),"Script with same text stays byte-for-byte original");
  ok(root.list.get(2).fields.get("@parameters").list.get(0).s.equals("Use \\C[1] magic."),"Broken control-code translation rejected");
 }
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory("native-rgss-patch").toFile();
  try{
   for(String engine:Arrays.asList("RPG Maker XP","RPG Maker VX","RPG Maker VX Ace")){
    File root=new File(base,engine);root.mkdirs();Game game=new Game(engine,engine,root,"Game.exe");
    String ext=RgssPatchWriter.extension(game);boolean xp=ext.equals(".rxdata");
    byte[] original=events(xp?101:401);File map=new File(root,"Data/Map001"+ext);put(map,original);
    byte[] actor=GameTextSafetyTest.object("RPG::Actor","Alice Baker");put(new File(root,"Data/Actors"+ext),actor);
    put(new File(root,"Data/Scripts"+ext),new byte[]{1,2,3});
    put(new File(root,"Data/MapInfos"+ext),GameTextSafetyTest.object("RPG::MapInfo","Alice Baker"));
    File patch=new File(root,"Translations/patch-en-vi");
    Map<String,String> dict=new LinkedHashMap<>();dict.put("Open the door.","Mở cửa đi.");dict.put("Use \\C[1] magic.","Dùng phép thuật.");dict.put("Alice Baker","Alice Thợ Bánh");
    RgssPatchWriter.Result result=RgssPatchWriter.writeNow(game,patch,dict,true);
    ok(result.files==3&&result.changed==2&&result.skipped==0,"Native "+ext+" export creates selected real database files");
    File exported=new File(patch,"Data/Map001"+ext);checkEvent(exported,"Mở cửa đi.",xp);
    ok(Arrays.equals(original,Files.readAllBytes(map.toPath()))&&!new File(patch,"Data/Scripts"+ext).exists(),"Original Data and Scripts never overwritten");
    ok(Arrays.equals(Files.readAllBytes(new File(root,"Data/MapInfos"+ext).toPath()),Files.readAllBytes(new File(patch,"Data/MapInfos"+ext).toPath())),"Internal map metadata unchanged");
    dict.put("Open the door.","Hãy mở cửa.");RgssPatchWriter.request(game,patch,dict,true);
    long until=System.currentTimeMillis()+8000;while(System.currentTimeMillis()<until){
     MarshalScanner.Node saved=new MarshalScanner(Files.readAllBytes(exported.toPath())).parse();
     if(saved.list.get(0).fields.get("@parameters").list.get(0).s.equals("Hãy mở cửa."))break;Thread.sleep(50);
    }
    checkEvent(exported,"Hãy mở cửa.",xp);
    // A manual export with an edited dictionary starts from original bytes, never layers translations.
    dict.remove("Open the door.");RgssPatchWriter.writeNow(game,patch,dict,true);checkEvent(exported,"Open the door.",xp);
    File mix=new File(base,"mixed-"+ext);mix.mkdirs();Game mixed=new Game(engine,engine,mix,"Game.exe");
    String archiveName=xp?"GAME.RGSSAD":ext.equals(".rvdata")?"GAME.RGSS2A":"GAME.RGSS3A";
    byte[] packed=ext.equals(".rvdata2")?archive("DATA\\map002"+ext.toUpperCase(Locale.ROOT),original):archiveV1("DATA\\map002"+ext.toUpperCase(Locale.ROOT),original);
    put(new File(mix,archiveName),packed);put(new File(mix,"data/ACTORS"+ext.toUpperCase(Locale.ROOT)),actor);
    TranslationCore.Catalog mixedCatalog=TranslationCore.extract(mixed);
    ok(mixedCatalog.context.containsKey("Alice Baker")&&mixedCatalog.context.containsKey("Open the door."),"Mixed loose and packed extraction with case variants: "+engine);
    ok(mixedCatalog.context.get("Open the door.").endsWith("event "+(xp?101:401)),"Packed scanner keeps technical entries out: "+engine);
    File custom=new File(base,"custom-"+ext);custom.mkdirs();Game cu=new Game(engine,engine,custom,"Game.exe");
    byte[] dialog=events(xp?101:401);put(new File(custom,"Data/ExtraDialogue"+ext),dialog);put(new File(custom,"Data/Character_en.rbdata"),actor);
    put(new File(custom,"Data/ScriptsExtra"+ext),dialog);put(new File(custom,"Data/Save01"+ext),dialog);put(new File(custom,"Data/Config_custom.rbdata"),actor);put(new File(custom,"Data/Unknown.rbdata"),new byte[]{1,2,3});
    List<RgssPatchWriter.Source> eligible=RgssPatchWriter.sources(cu);ok(eligible.size()==2&&eligible.stream().anyMatch(f->f.name.equals("ExtraDialogue"+ext))&&eligible.stream().anyMatch(f->f.name.equals("Character_en.rbdata")),"Custom native RGSS and rbdata detected structurally: "+engine);
    TranslationCore.Catalog customCatalog=TranslationCore.extract(cu);ok(customCatalog.context.containsKey("Open the door.")&&customCatalog.context.containsKey("Alice Baker"),"Custom RGSS visible fields enter workshop: "+engine);
    File customPatch=new File(custom,"Translations/patch-en-vi");RgssPatchWriter.writeNow(cu,customPatch,Collections.singletonMap("Open the door.","Mở cửa."),true);ok(new File(customPatch,"Data/ExtraDialogue"+ext).isFile()&&!new File(customPatch,"Data/Save01"+ext).exists()&&!new File(customPatch,"Data/ScriptsExtra"+ext).exists(),"Custom native export excludes save/script/config: "+engine);
   }
   File root=new File(base,"Archived");root.mkdirs();Game g=new Game("Archive","RPG Maker VX Ace",root,"Game.exe");
   byte[] encrypted=archive("Data\\Map002.rvdata2",events(401));File ar=new File(root,"Game.rgss3a");put(ar,encrypted);
   put(new File(root,"Data/Actors.rvdata2"),GameTextSafetyTest.object("RPG::Actor","Alice Baker"));
   File patch=new File(root,"Translations/patch-en-vi");
   RgssPatchWriter.Result r=RgssPatchWriter.writeNow(g,patch,Collections.singletonMap("Open the door.","Mở cửa."),true);
   ok(r.files==2&&r.changed==1,"Mixed loose and archive Data exported together");
   checkEvent(new File(patch,"Data/Map002.rvdata2"),"Mở cửa.",false);
   ok(Arrays.equals(encrypted,Files.readAllBytes(ar.toPath())),"Original archive preserved");
   File zip=new File(root,"test-patch.zip");TranslationCore.exportPatch(g,Collections.singletonMap("Open the door.","Mở cửa."),zip);
   try(java.util.zip.ZipFile packed=new java.util.zip.ZipFile(zip)){
    ok(packed.size()==2&&packed.getEntry("Data/Map002.rvdata2")!=null&&packed.getEntry("Data/Actors.rvdata2")!=null,"Native ZIP also includes loose and archive Data");
    try(InputStream i=packed.getInputStream(packed.getEntry("Data/Map002.rvdata2"))){ok(new MarshalScanner(i.readAllBytes()).fields().stream().anyMatch(f->f.text.equals("Mở cửa.")),"Native ZIP contains translated Marshal bytes");}
   }
   File working=new File(base,"private-dict.json"),legacy=new File(root,"Translations/yuri-en-vi.json");
   byte[] dictionary=new org.json.JSONObject().put("Open the door.","Mở cửa.").toString().getBytes(StandardCharsets.UTF_8);
   put(working,dictionary);put(legacy,dictionary);ok(AssistConfig.removeMigratedRgssJson(working,legacy)&&!legacy.exists()&&working.isFile(),"Verified old public JSON retired only when working dictionary retains all entries");
   put(legacy,new org.json.JSONObject().put("Open the door.","Hãy mở cửa.").toString().getBytes(StandardCharsets.UTF_8));
   ok(!AssistConfig.removeMigratedRgssJson(working,legacy)&&legacy.isFile(),"Externally edited old JSON never silently deleted");
   legacy.delete();AssistConfig.ensureAdjacent(g,"en","vi",working);
   ok(!legacy.exists(),"RGSS launch no longer creates a public JSON backup");

   ByteArrayOutputStream tagged=new ByteArrayOutputStream();tagged.write(new byte[]{4,8});tagged.write('o');CoreTest.sym(tagged,"RPG::EventCommand");MarshalScanner.length(tagged,2);CoreTest.sym(tagged,"@code");tagged.write('i');MarshalScanner.length(tagged,401);CoreTest.sym(tagged,"@parameters");tagged.write('[');MarshalScanner.length(tagged,1);tagged.write('I');CoreTest.str(tagged,"Read this sign");MarshalScanner.length(tagged,1);CoreTest.sym(tagged,"E");tagged.write('F');
   byte[] legacyEncoding=tagged.toByteArray();List<MarshalScanner.Field> visible=new MarshalScanner(legacyEncoding).fields();
   ok(visible.size()==1&&visible.get(0).text.equals("Read this sign")&&!visible.get(0).writableUtf8,"Visible US-ASCII tagged text is extracted for XP/VX runtime dictionary");
   ok(Arrays.equals(legacyEncoding,new MarshalScanner(legacyEncoding).patch(Collections.singletonMap("Read this sign","Đọc biển này"),"Map002.rvdata",true)),"Native export preserves incompatible explicit encoding tag and payload");
   ByteArrayOutputStream table=new ByteArrayOutputStream();table.write(new byte[]{4,8});table.write('[');MarshalScanner.length(table,2);table.write('[');MarshalScanner.length(table,0);table.write('{');MarshalScanner.length(table,2);
   CoreTest.str(table,"Lookup key");CoreTest.str(table,"Read this message");CoreTest.str(table,"Shared key");table.write('@');MarshalScanner.length(table,5);
   byte[] messages=table.toByteArray();File essentials=new File(base,"essentials");essentials.mkdirs();Game ep=new Game("Essentials","RPG Maker XP",essentials,"Game.exe");put(new File(essentials,"Data/messages_game.dat"),messages);
   TranslationCore.Catalog ec=TranslationCore.extract(ep);ok(ec.context.containsKey("Read this message")&&ec.context.containsKey("Shared key")&&!ec.context.containsKey("Lookup key"),"Essentials extracts visible table values, not lookup keys");
   Map<String,String> messageDict=new HashMap<>();messageDict.put("Read this message","Đọc tin nhắn");messageDict.put("Shared key","Khóa chung");messageDict.put("Lookup key","Không đổi khóa");
   File output=new File(essentials,"Translations/patch-en-vi");RgssPatchWriter.Result epResult=RgssPatchWriter.writeNow(ep,output,messageDict,true);MarshalScanner.Node exportedMessages=new MarshalScanner(Files.readAllBytes(new File(output,"Data/messages_game.dat").toPath())).parse().list.get(1);
   ok(epResult.changed==1&&exportedMessages.keys.get(0).s.equals("Lookup key")&&exportedMessages.list.get(0).s.equals("Đọc tin nhắn"),"Native Essentials DAT export translates only a distinct value");
   ok(exportedMessages.keys.get(1).s.equals("Shared key")&&exportedMessages.list.get(1).s.equals("Shared key"),"Shared lookup key object is preserved for runtime translation");
   ByteArrayOutputStream vxTerms=new ByteArrayOutputStream();vxTerms.write(new byte[]{4,8});vxTerms.write('o');CoreTest.sym(vxTerms,"RPG::System::Terms");MarshalScanner.length(vxTerms,4);
   CoreTest.sym(vxTerms,"@new_game");CoreTest.str(vxTerms,"New game");CoreTest.sym(vxTerms,"@shutdown");CoreTest.str(vxTerms,"Quit game");CoreTest.sym(vxTerms,"@gold");CoreTest.str(vxTerms,"Coins");CoreTest.sym(vxTerms,"@internal");CoreTest.str(vxTerms,"Do not translate this code");
   byte[] vxTermBytes=vxTerms.toByteArray();List<MarshalScanner.Field> termFields=new MarshalScanner(vxTermBytes).fields();ok(termFields.size()==3&&termFields.stream().anyMatch(f->f.text.equals("New game"))&&termFields.stream().noneMatch(f->f.text.equals("Do not translate this code")),"VX individual System::Terms UI fields recognized; technical fields excluded");
   Map<String,String> termsDict=new HashMap<>();termsDict.put("New game","Trò chơi mới");termsDict.put("Quit game","Thoát game");termsDict.put("Do not translate this code","Không đổi");MarshalScanner.Node terms=new MarshalScanner(new MarshalScanner(vxTermBytes).patch(termsDict,"System.rvdata",true)).parse();ok(terms.fields.get("@new_game").s.equals("Trò chơi mới")&&terms.fields.get("@shutdown").s.equals("Thoát game")&&terms.fields.get("@internal").s.equals("Do not translate this code"),"VX native System.rvdata term patch is safe");
   ByteArrayOutputStream cp932=new ByteArrayOutputStream();cp932.write(new byte[]{4,8});cp932.write('o');CoreTest.sym(cp932,"RPG::EventCommand");MarshalScanner.length(cp932,2);CoreTest.sym(cp932,"@code");cp932.write('i');MarshalScanner.length(cp932,401);CoreTest.sym(cp932,"@parameters");cp932.write('[');MarshalScanner.length(cp932,1);byte[] jp="扉を開けてください。".getBytes(java.nio.charset.Charset.forName("windows-31j"));cp932.write('"');MarshalScanner.length(cp932,jp.length);cp932.write(jp);
   byte[] legacyJp=cp932.toByteArray();List<MarshalScanner.Field> japanese=new MarshalScanner(legacyJp).fields();ok(japanese.size()==1&&japanese.get(0).text.equals("扉を開けてください。")&&!japanese.get(0).writableUtf8,"Legacy CP932 Japanese dialogue collected for runtime dictionary");
   ok(Arrays.equals(legacyJp,new MarshalScanner(legacyJp).patch(Collections.singletonMap("扉を開けてください。","Hãy mở cửa."),"Map001.rxdata",false)),"Native export never writes UTF-8 into ambiguous legacy codepage");
   byte[] metadata=events(101);
   ok(Arrays.equals(metadata,new MarshalScanner(metadata).patch(Collections.singletonMap("Open the door.","Mở cửa."),"Map001.rvdata2",true)),"VX/Ace face metadata code 101 never translated");
  }finally{FilesUtil.remove(base);}
 }
}
