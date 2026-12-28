package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

public class AsarImportTest {
 static int passed;
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);passed++;System.out.println("PASS "+label);}
 static void put(File file,String value)throws Exception{file.getParentFile().mkdirs();Files.write(file.toPath(),value.getBytes(StandardCharsets.UTF_8));}
 static void add(JSONObject tree,String path,JSONObject data)throws Exception{
  String[] parts=path.split("/");for(int i=0;i<parts.length-1;i++){
   if(!tree.has(parts[i]))tree.put(parts[i],new JSONObject().put("files",new JSONObject()));
   tree=tree.getJSONObject(parts[i]).getJSONObject("files");
  }tree.put(parts[parts.length-1],data);
 }
 static File fixture(File root,String path,String prefix,boolean marker,boolean unpacked,boolean unsafe)throws Exception{
  File file=new File(root,path);file.getParentFile().mkdirs();
  JSONObject files=new JSONObject();ByteArrayOutputStream payload=new ByteArrayOutputStream();
  Map<String,String> entries=new LinkedHashMap<>();entries.put(prefix+"index.html","<html>Tyrano test</html>");
  if(marker)entries.put(prefix+"tyrano/plugins/kag/kag.js","// fixture");
  entries.put(prefix+"data/scenario/scene.ks","Hello from the archive.[p]\n[chara_new name=aunt_id jname=\"大妈\" storage=aunt.png]\n#aunt_id\n#叔叔:smile\n[chara_ptext name=老师 face=smile]\n[glink text=继续 target=*next storage=next.ks]\n[link target=*exit]离开[endlink]\n[button text=\"&f.dynamic\" target=*safe]\n[glink exp=\"f.x + ' text=bogus'\" text=\"回家\" target=*home]");if(marker){entries.put(prefix+"tyrano/libs.js","// bundled script");entries.put(prefix+"data/system/Config.tjs",";projectID = fixture");}entries.put(prefix+"data/image/generated.png","fixture image");
  for(Map.Entry<String,String> e:entries.entrySet()){
   byte[] b=e.getValue().getBytes(StandardCharsets.UTF_8);JSONObject info=new JSONObject().put("size",b.length);
   if(unpacked&&e.getKey().endsWith(".png")){info.put("unpacked",true);put(new File(file.getPath()+".unpacked",e.getKey()),e.getValue());}
   else {info.put("offset",Integer.toString(payload.size()));payload.write(b);}
   add(files,e.getKey(),info);
  }
  if(unsafe)files.put("..",new JSONObject().put("size",0).put("offset","0"));
  byte[] header=new JSONObject().put("files",files).toString().getBytes(StandardCharsets.UTF_8);
  int pad=(4-header.length%4)%4, headerSize=8+header.length+pad;
  try(DataOutputStream out=new DataOutputStream(new FileOutputStream(file))){
   out.writeInt(Integer.reverseBytes(4));out.writeInt(Integer.reverseBytes(headerSize));out.writeInt(Integer.reverseBytes(headerSize-4));out.writeInt(Integer.reverseBytes(header.length));out.write(header);out.write(new byte[pad]);payload.writeTo(out);
  }
  return file;
 }
 static List<Game> linked(File root,File managed)throws Exception{ArrayList<Game> out=new ArrayList<>();GameFolders.scan(Collections.singletonList(root),out,null,managed);return out;}
 public static void main(String[] args)throws Exception{
  File tmp=Files.createTempDirectory("asar-fixture").toFile();
  try{
   File source=new File(tmp,"LNP001"),managed=new File(tmp,"managed");
   File archive=fixture(source,"resources/app.asar","",true,true,false);
   byte[] input=Files.readAllBytes(archive.toPath());
   List<Game> games=linked(source,managed);
   check(games.size()==1&&games.get(0).engine.equals("TyranoScript")&&games.get(0).title.equals("LNP001"),"Linked folder scan recognizes resources/app.asar");
   Game g=games.get(0);
   check(g.linked&&g.packedAsar()&&!managed.exists(),"Discovery links directly without extraction or managed copy");
   check(g.root().equals(source)&&g.entry.equals("index.html")&&g.asar.equals("resources/app.asar"),"Ready virtual web entry");
   Asar.Reader reader=Asar.open(g);
   check(reader.text(reader.find("data/image/generated.png")).equals("fixture image"),"Read unpacked companion directly");
   check(reader.text(reader.find("DATA/SCENARIO/SCENE.KS")).contains("Hello from"),"Case-insensitive indexed lookup");
   try(InputStream in=reader.open(reader.find("data/scenario/scene.ks"),6,4)){check(new String(in.readAllBytes(),StandardCharsets.UTF_8).equals("from"),"Bounded random-access read");}
   check(Arrays.equals(input,Files.readAllBytes(archive.toPath()))&&!new File(source,"lx-asar-extracted").exists(),"Original archive and folder remain untouched");
   check(new Game(g.json()).asar.equals(g.asar)&&linked(source,managed).get(0).storageKey().equals(g.storageKey()),"Persisted path and stable rescanning");
   File nested=new File(tmp,"Nested");File raw=fixture(nested,"Contents/Resources/app.asar","app/dist/web/",true,false,false);
   Game n=linked(nested,managed).get(0);
   check(n.title.equals("Nested")&&n.entry.equals("app/dist/web/index.html")&&Asar.open(n).layout.webPrefix.equals("app/dist/web/"),"macOS and nested virtual root");
   File rawDest=new File(tmp,"rawDest");rawDest.mkdir();
   FilesUtil.decodeFile(raw,FilesUtil.archiveSuffix("APP.ASAR"),rawDest,null);
   List<Game> rawGames=new ArrayList<>();Game.scan(rawDest,rawGames,0);
   check(rawGames.size()==1&&rawGames.get(0).packedAsar()&&Arrays.equals(Files.readAllBytes(raw.toPath()),Files.readAllBytes(new File(rawDest,"app.asar").toPath()))&&rawDest.list().length==1,"SAF fallback copies only intact container");
   check(ImportNames.base("LNP001.asar",true).equals("LNP001"),"ASAR suffix stripped from import title");
   File copied=new File(tmp,"Copied");fixture(copied,"resources/app.asar","www/",true,true,false);
   List<Game> copyGames=new ArrayList<>();Game.scan(copied,copyGames,0);
   check(copyGames.size()==1&&copyGames.get(0).root().equals(copied)&&copyGames.get(0).packedAsar()&&!new File(copied,"lx-asar-extracted").exists(),"Folder-copy/archive scan keeps nested ASAR intact");
   File generic=new File(tmp,"GenericElectron");fixture(generic,"app.asar","",false,false,false);
   boolean genericRejected=false;try{linked(generic,managed);}catch(IOException e){genericRejected=e.getMessage().contains("không chứa game");}check(genericRejected,"Generic Electron ASAR is not a Tyrano game");
   File genericDest=new File(tmp,"genericDest");genericDest.mkdir();boolean rejected=false;try{FilesUtil.decodeFile(new File(generic,"app.asar"),".asar",genericDest,null);}catch(IOException e){rejected=e.getMessage().contains("không chứa game");}
   check(rejected&&Objects.requireNonNull(genericDest.list()).length==0,"Raw unrelated Electron package rejected before copying");
   File broken=new File(tmp,"Broken");File brokenAsar=fixture(broken,"resources/app.asar","",true,true,false);FilesUtil.remove(new File(brokenAsar.getPath()+".unpacked"));
   boolean missing=false;try{linked(broken,managed);}catch(IOException e){missing=e.getMessage().contains(".unpacked");}
   check(missing&&!new File(managed,"Broken").exists(),"Missing companion has clear error, no published partial game");
   File bad=new File(tmp,"Unsafe");fixture(bad,"app.asar","",true,false,true);boolean unsafe=false;try{linked(bad,managed);}catch(IOException e){unsafe=e.getMessage().contains("không an toàn");}
   check(unsafe&&!new File(managed,"Unsafe").exists(),"Traversal rejected, no published game");
   File cancel=new File(tmp,"Cancel");fixture(cancel,"app.asar","",true,false,false);ImportProgress progress=new ImportProgress(x->{});progress.cancelled=true;ImportProgress.CURRENT.set(progress);
   boolean cancelled=false;try{linked(cancel,managed);}catch(InterruptedIOException e){cancelled=true;}finally{ImportProgress.CURRENT.remove();}
   check(cancelled&&!new File(managed,"Cancel").exists(),"Cancel before scan leaves original and destination untouched");
   File bulk=new File(tmp,"Collection"),bulkDest=new File(tmp,"bulkDest");
   fixture(new File(bulk,"One"),"resources/app.asar","",true,false,false);
   fixture(new File(bulk,"Two"),"resources/app.asar","",true,false,false);
   List<Game> candidates=linked(bulk,bulkDest);
   check(candidates.size()==2&&candidates.stream().allMatch(Game::packedAsar)&&!bulkDest.exists(),"Bulk scan recognizes packages without copying either");
   TranslationCore.Catalog catalog=TranslationCore.extract(g);
   check(catalog.errors.isEmpty()&&catalog.context.containsKey("Hello from the archive."),"Workshop reads dialogue directly from ASAR");
   check(catalog.context.keySet().containsAll(Arrays.asList("大妈","叔叔","老师","继续","离开","回家")),"ASAR extracts visible speaker fallback names and native choice labels including short CJK");
   check(!catalog.context.containsKey("aunt_id")&&!catalog.context.containsKey("*next")&&!catalog.context.containsKey("aunt.png")&&!catalog.context.containsKey("&f.dynamic")&&!catalog.context.containsKey("bogus"),"ASAR excludes identifiers, targets, file names and dynamic expressions");
   Map<String,String> nameRows=new LinkedHashMap<>();nameRows.put("Hello from the archive.","Xin chào từ gói game.");nameRows.put("大妈","Bà bác");nameRows.put("叔叔","Chú");nameRows.put("老师","Thầy");nameRows.put("继续","Tiếp tục");nameRows.put("离开","Rời đi");nameRows.put("回家","Về nhà");
   File patch=new File(tmp,"patch.zip");TranslationCore.exportPatch(g,nameRows,patch);
   try(java.util.zip.ZipFile zip=new java.util.zip.ZipFile(patch)){
    String ks=new String(zip.getInputStream(zip.getEntry("data/scenario/scene.ks")).readAllBytes(),StandardCharsets.UTF_8);
    check(zip.size()==1&&ks.contains("Xin chào"),"Workshop exports translated scripts separately");
    check(ks.contains("[chara_new name=aunt_id jname=\"大妈\" storage=aunt.png]")&&ks.contains("#叔叔:smile")&&ks.contains("[chara_ptext name=老师 face=smile]"),"Export preserves stable speaker IDs and original registry aliases");
    check(ks.contains("[glink text=\"Tiếp tục\" target=*next storage=next.ks]")&&ks.contains("[link target=*exit]Rời đi[endlink]")&&ks.contains("text=\"Về nhà\" target=*home"),"Native KS export replaces actual choice text while preserving target and storage");
    check(ks.contains("exp=\"f.x + ' text=bogus'\"")&&ks.contains("text=\"&f.dynamic\" target=*safe"),"Native KS export leaves expressions untouched");
   }
   android.content.Context ctx=new android.content.Context(new File(tmp,"app"),new File("src/main/assets"));
   try(LocalServer server=new LocalServer(ctx,g,true)){
    java.net.HttpURLConnection h=(java.net.HttpURLConnection)new java.net.URL(server.url()).openConnection();
    String html=new String(h.getInputStream().readAllBytes(),StandardCharsets.UTF_8),cookie=h.getHeaderField("Set-Cookie").split(";",2)[0];
    check(html.contains("Tyrano test")&&html.contains("android-loader.js")&&html.contains("__TSUMIGEYA_TOKEN__"),"Real HTTP launch injects translation and save hooks into archive index");
    String base="http://127.0.0.1:"+g.port;
    h=request(base+"/tyrano/libs.js",cookie);check(new String(h.getInputStream().readAllBytes(),StandardCharsets.UTF_8).contains("bundled script")&&h.getResponseCode()==200,"Archive JS served through runtime");
    h=request(base+"/data/scenario/scene.ks",cookie);h.setRequestProperty("Range","bytes=6-9");check(h.getResponseCode()==206&&new String(h.getInputStream().readAllBytes(),StandardCharsets.UTF_8).equals("from"),"HTTP range does not read adjacent archive entry");
    h=request(base+"/data/image/generated.png",cookie);h.setRequestMethod("HEAD");check(h.getResponseCode()==200&&h.getContentLength()==13,"HEAD reports unpacked length");
    h=request(base+"/%2e%2e/secret.txt",cookie);check(h.getResponseCode()==403||h.getResponseCode()==404,"Archive traversal is blocked");
    h=request(base+"/data/scenario/scene.ks",null);check(h.getResponseCode()==403,"Archive requests enforce session");
   }
   check(Arrays.equals(input,Files.readAllBytes(archive.toPath()))&&!new File(source,"data").exists(),"Playback and workshop never write packed game files");
   System.out.println("AsarImportTest: "+passed+" checks passed");
  }finally{FilesUtil.remove(tmp);}
 }
 static java.net.HttpURLConnection request(String url,String cookie)throws Exception{
  java.net.HttpURLConnection h=(java.net.HttpURLConnection)new java.net.URL(url).openConnection();
  if(cookie!=null)h.setRequestProperty("Cookie",cookie);return h;
 }
}
