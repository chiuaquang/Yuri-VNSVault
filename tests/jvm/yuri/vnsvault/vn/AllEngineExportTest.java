package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** Compare actual output values across all remaining engine families, not
 * just the number of output files. Auto and English stay separate. */
public final class AllEngineExportTest {
 static int count;
 static final String EN="Open the door.",JP="扉を開けてください。",VI="Mở cửa đi.",VJ="Hãy mở cánh cửa.";
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);count++;System.out.println("PASS "+label);}
 static void put(File f,String s)throws IOException{f.getParentFile().mkdirs();Files.writeString(f.toPath(),s);}
 static String read(File f)throws IOException{return Files.readString(f.toPath());}
 static File dict(File base,Game g)throws Exception{
  File f=TranslationLanguage.dictionary(base,g.id,"auto","vi");
  ManualDictionary.update(f,EN,VI);Map<String,String> stale=NativeExportSnapshot.read(g,f,"auto");
  ManualDictionary.update(f,JP,VJ);Map<String,String> fresh=NativeExportSnapshot.read(g,f,"auto");
  check(stale.size()==1&&fresh.size()==2&&fresh.get(JP).equals(VJ),"Fresh durable Auto snapshot "+g.engine);
  return f;
 }
 static byte[] zip(File z,String path)throws Exception{try(ZipFile f=new ZipFile(z)){ZipEntry e=f.getEntry(path);if(e==null)throw new AssertionError("Missing: "+path);try(InputStream in=f.getInputStream(e)){return in.readAllBytes();}}}
 static String text(File z,String path)throws Exception{return new String(zip(z,path),StandardCharsets.UTF_8);}
 static void audit(Game g,File root,File z,Map<String,String> rows)throws Exception{
  NativeExportAudit.Result direct=NativeExportAudit.directory(g,root,rows,false),packed=NativeExportAudit.zip(g,z,rows);
  check(!direct.unavailable&&!packed.unavailable&&direct.found==2&&packed.found==2&&direct.total==2&&packed.total==2&&direct.errors==0&&packed.errors==0,"Actual written target texts verified in directory and ZIP: "+g.engine+" ("+direct.summary()+"; "+packed.summary()+")");
  Map<String,String> dynamic=new LinkedHashMap<>(rows);dynamic.put("A runtime only sentence.","Một câu xuất hiện khi chạy.");
  NativeExportAudit.Result missing=NativeExportAudit.directory(g,root,dynamic,false);
  check(missing.total==3&&missing.found==2&&missing.sourceAbsent==1&&missing.sourcePresentUnverified==0&&missing.summary().contains("2/2")&&missing.summary().contains("chưa xác minh"),"Runtime-only row is not reported as a written native translation: "+g.engine);
 }
 static File root(File base,String name)throws IOException{File f=new File(base,name);if(!f.mkdirs())throw new IOException(name);return f;}
 static void mv(File base,File privateFiles,String engine)throws Exception{
  File root=root(base,engine);Game g=new Game(engine,engine,root,"www/index.html");
  for(int i=1;i<=2;i++){
   JSONArray commands=new JSONArray().put(new JSONObject().put("code",401).put("parameters",new JSONArray().put(i==1?EN:JP)))
     .put(new JSONObject().put("code",355).put("parameters",new JSONArray().put(EN)));
   put(new File(root,"www/data/Map00"+i+".json"),new JSONObject().put("events",commands).toString());
  }
  File d=dict(privateFiles,g),patch=new File(base,engine+" patch"),z=new File(base,engine+".zip");Map<String,String> rows=NativeExportSnapshot.read(g,d,"auto");
  MvPatchWriter.writeNow(g,patch,rows);TranslationCore.exportPatch(g,rows,z,"auto");
  for(int i=1;i<=2;i++){String name="www/data/Map00"+i+".json",expected=i==1?VI:VJ;
   for(String raw:Arrays.asList(read(new File(patch,name)),text(z,name))){
    JSONArray e=new JSONObject(raw).getJSONArray("events");check(e.getJSONObject(0).getJSONArray("parameters").getString(0).equals(expected)&&e.getJSONObject(1).getJSONArray("parameters").getString(0).equals(EN),"Actual native map text and script unchanged: "+engine+" "+i);
   }
   check(read(new File(root,name)).contains(i==1?EN:JP),"Original "+engine+" map untouched");
  }
  audit(g,patch,z,rows);
 }
 static void repeatedCoverage(File base)throws Exception{
  File root=root(base,"Repeated"),patch=root(base,"Repeated patch");Game g=new Game("Repeated","RPG Maker MV",root,"index.html");
  for(int i=1;i<=3;i++){String original=i==2?JP:EN;
   put(new File(root,"data/Map00"+i+".json"),new JSONObject().put("events",new JSONArray().put(new JSONObject().put("code",401).put("parameters",new JSONArray().put(original)))).toString());}
  Map<String,String> rows=new LinkedHashMap<>();rows.put(EN,VI);rows.put(JP,VI);MvPatchWriter.writeNow(g,patch,rows);
  check(NativeExportAudit.directory(g,patch,rows,false).found==2,"All repeated source locations initially verified");
  Files.copy(new File(root,"data/Map003.json").toPath(),new File(patch,"data/Map003.json").toPath(),StandardCopyOption.REPLACE_EXISTING);
  NativeExportAudit.Result incomplete=NativeExportAudit.directory(g,patch,rows,false);
  check(incomplete.found==1&&incomplete.total==2&&incomplete.sourceAbsent==0&&incomplete.sourcePresentUnverified==1&&incomplete.summary().contains("cần kiểm tra"),"Repeated source in another map and identical destination cannot hide a missing occurrence");
  Files.copy(new File(root,"data/Map002.json").toPath(),new File(patch,"data/Map002.json").toPath(),StandardCopyOption.REPLACE_EXISTING);
  check(NativeExportAudit.directory(g,patch,rows,false).found==0,"One target elsewhere never falsely verifies the other two source locations");
 }
 static void rgss(File base,File privateFiles,String engine)throws Exception{
  File root=root(base,engine);Game g=new Game(engine,engine,root,"Game.exe");String ext=RgssPatchWriter.extension(g);
  for(int i=1;i<=2;i++){
   ByteArrayOutputStream out=new ByteArrayOutputStream();out.write(new byte[]{4,8,'['});MarshalScanner.length(out,2);
   RgssPatchWriterTest.command(out,engine.endsWith("XP")?101:401,i==1?EN:JP);RgssPatchWriterTest.command(out,355,EN);
   RgssPatchWriterTest.put(new File(root,"Data/Map00"+i+ext),out.toByteArray());
  }
  File d=dict(privateFiles,g),patch=new File(base,engine+" patch"),z=new File(base,engine+".zip");Map<String,String> rows=NativeExportSnapshot.read(g,d,"auto");
  check(NativeExportSnapshot.read(g,d,"en").size()==1,"Explicit English filter does not leak Japanese from Auto: "+engine);
  RgssPatchWriter.Result result=RgssPatchWriter.writeNow(g,patch,rows,false);check(result.skipped==0&&result.changed==2,"Both mixed-language native Data files written: "+engine);
  TranslationCore.exportPatch(g,rows,z,"auto");
  for(int i=1;i<=2;i++){String name="Data/Map00"+i+ext,expected=i==1?VI:VJ;for(byte[] bytes:Arrays.asList(Files.readAllBytes(new File(patch,name).toPath()),zip(z,name))){
    MarshalScanner.Node parsed=new MarshalScanner(bytes).parse();
    check(parsed.list.get(0).fields.get("@parameters").list.get(0).s.equals(expected)&&parsed.list.get(1).fields.get("@parameters").list.get(0).s.equals(EN),"Actual native Marshal text and script unchanged: "+engine+" "+i);
   }
  }
  audit(g,patch,z,rows);
 }
 static void tyrano(File base,File privateFiles)throws Exception{
  File root=root(base,"Tyrano");Game g=new Game("Tyrano","TyranoScript",root,"resources/app/index.html");
  String a="resources/app/data/scenario/scripts/chapter.ks",b="resources/app/data/scenario/next.KS";
  put(new File(root,a),EN+"[p]\n[iscript]\nvar x='"+EN+"';\n[endscript]\n");put(new File(root,b),JP+"[p]\n");
  TranslationCore.Catalog source=TranslationCore.extract(g);
  check(source.context.containsKey(EN)&&source.context.containsKey(JP)&&source.errors.isEmpty(),"Tyrano nested Electron webroot, subdirectories, uppercase extension scan");
  File d=dict(privateFiles,g),z=new File(base,"tyrano.zip");Map<String,String> rows=NativeExportSnapshot.read(g,d,"auto");File patch=AssistConfig.writeNativePatch(g,d,"auto","vi",null);
  TranslationCore.exportPatch(g,rows,z,"auto");
  check(read(new File(patch,"data/scenario/scripts/chapter.ks")).contains(VI+"[p]")&&text(z,a).contains(VI+"[p]")&&text(z,a).contains("var x='"+EN+"'"),"Nested Tyrano .ks ZIP and direct preserve script");
  check(read(new File(patch,"data/scenario/next.KS")).contains(VJ)&&text(z,b).contains(VJ)&&read(new File(root,b)).contains(JP),"Second Tyrano native file translated without original overwrite");
  audit(g,patch,z,rows);
  check(WorkshopCache.catalogFile(privateFiles,g.id,g.engine,"auto").getParentFile().getName().equals("catalog-tyrano-v2"),"Old incomplete Tyrano scan cache not reused");
 }
 static void easy(File base,File privateFiles)throws Exception{
  File root=EasyRpgPatchWriterTest.fixture(root(base,"Easy")),downloads=root(base,"Downloads");Game g=Game.detect(root);
  File d=TranslationLanguage.dictionary(privateFiles,g.id,"auto","vi");ManualDictionary.update(d,"Café","Quán cà phê");
  ManualDictionary.update(d,"Hello \\V[3]","Xin chào \\V[3]");Map<String,String> rows=NativeExportSnapshot.read(g,d,"auto");
  File patch=AssistConfig.writeNativePatch(g,d,"auto","vi",downloads),z=new File(base,"easy.zip");TranslationCore.exportPatch(g,rows,z,"auto");
  check(new String(Files.readAllBytes(new File(patch,"RPG_RT.ldb").toPath()),StandardCharsets.UTF_8).contains("Quán cà phê")&&text(z,"RPG_RT.ldb").contains("Quán cà phê"),"EasyRPG native LDB actual translated text");
  check(text(z,"Map0001.lmu").contains("Xin chào \\V[3]")&&text(z,"Map0002.lmu").contains("Xin chào \\V[3]")&&text(z,"RPG_RT.ini").contains("Encoding=65001"),"EasyRPG ZIP is native LCF, all maps and INI, not PO only");
  audit(g,patch,z,rows);
 }
 static void ons(File base,File privateFiles)throws Exception{
  File root=root(base,"ONS");Game g=new Game("ONS","NScripter",root,"0.txt");
  String raw="*define\ncaption \""+EN+"\"\ngame\n*start\n`"+EN+"@\nend\n",next=JP+"@\n";
  put(new File(root,"0.txt"),raw);put(new File(root,"1.txt"),next);
  File d=dict(privateFiles,g),z=new File(base,"ons.zip");Map<String,String> rows=NativeExportSnapshot.read(g,d,"auto");
  File patch=AssistConfig.writeNativePatch(g,d,"auto","vi",null);TranslationCore.exportPatch(g,rows,z,"auto");
  check(read(new File(patch,"0.txt")).contains("`"+VI+"@")&&text(z,"0.txt").contains("caption \""+EN+"\""),"ONS native .txt actual text, command remains exact");
  check(read(new File(patch,"1.txt")).equals("`"+VJ+"@\n")&&text(z,"1.txt").equals("`"+VJ+"@\n"),"Raw CJK translated to safe explicit dialogue, never command");
  check(read(new File(root,"0.txt")).equals(raw)&&read(new File(root,"1.txt")).equals(next),"ONS source files untouched");
  audit(g,patch,z,rows);
  File legacy=root(base,"ONS legacy");Game lg=new Game("Legacy","NScripter",legacy,"0.txt");File file=new File(legacy,"0.txt");
  byte[] bytes=next.getBytes(Charset.forName("windows-31j"));Files.write(file.toPath(),bytes);boolean blocked=false;
  try{TranslationCore.exportPatch(lg,rows,new File(base,"legacy.zip"),"auto");}catch(IOException e){blocked=e.getMessage().contains("encoding");}
  check(blocked&&Arrays.equals(bytes,Files.readAllBytes(file.toPath())),"Incompatible ONS encoding fails without corrupting game or losing saved rows");
  File encrypted=root(base,"ONS encoded");Game eg=new Game("Encoded","NScripter",encrypted,"nscr_sec.dat");File original=new File(encrypted,"nscr_sec.dat");
  byte[] rawEncoded=raw.getBytes(StandardCharsets.UTF_8);OnsScript.cipher(rawEncoded,original.getName());Files.write(original.toPath(),rawEncoded);
  File ed=TranslationLanguage.dictionary(privateFiles,eg.id,"auto","vi");ManualDictionary.update(ed,EN,VI);
  File ep=AssistConfig.writeNativePatch(eg,ed,"auto","vi",null),ez=new File(base,"encoded.zip");
  TranslationCore.exportPatch(eg,NativeExportSnapshot.read(eg,ed,"auto"),ez,"auto");
  File out=new File(ep,"nscr_sec.dat");check(new String(OnsScript.read(out),StandardCharsets.UTF_8).contains("`"+VI+"@")&&Arrays.equals(Files.readAllBytes(out.toPath()),zip(ez,"nscr_sec.dat"))&&Arrays.equals(rawEncoded,Files.readAllBytes(original.toPath())),"Encoded ONS native .dat is re-encoded identically for directory and ZIP; source untouched");

 }
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory("all-engine-native-auto").toFile(),privateFiles=root(base,"Private");
  try{for(String e:Arrays.asList("RPG Maker MV","RPG Maker MZ"))mv(base,privateFiles,e);
   for(String e:Arrays.asList("RPG Maker XP","RPG Maker VX","RPG Maker VX Ace"))rgss(base,privateFiles,e);
   tyrano(base,privateFiles);easy(base,privateFiles);ons(base,privateFiles);repeatedCoverage(base);
   MvLocalizedDataTest.run(base);
   if(args.length>0){
    File root=root(base,"ONS native parser");Game g=new Game("Parser","NScripter",root,"0.txt");
    put(new File(root,"0.txt"),";mode800\n*define\ngame\n*start\n"+JP+"@\nmov $1,\"Internal string\"\nend\n");
    File d=TranslationLanguage.dictionary(privateFiles,g.id,"auto","vi");ManualDictionary.update(d,JP,VJ);
    File out=AssistConfig.writeNativePatch(g,d,"auto","vi",null),fixture=new File(args[0]);fixture.mkdirs();
    Files.copy(new File(out,"0.txt").toPath(),new File(fixture,"0.txt").toPath(),StandardCopyOption.REPLACE_EXISTING);
   }
   System.out.println("AllEngineExportTest: "+count+" checks passed");
  }finally{FilesUtil.remove(base);}
 }
}
