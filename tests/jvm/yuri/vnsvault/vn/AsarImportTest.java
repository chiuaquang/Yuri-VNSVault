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
  entries.put(prefix+"data/scenario/scene.ks","[s]");entries.put(prefix+"data/image/generated.png","fixture image");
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
   check(games.get(0).pendingAsar&&!managed.exists(),"Discovery does not extract until user selects Add");
   Game g=Asar.prepare(games.get(0),managed);
   check(!g.linked&&g.root().getCanonicalPath().startsWith(managed.getCanonicalPath()+File.separator),"ASAR links use managed copy, not source");
   check(g.webRoot().equals(g.root())&&g.entry.equals("index.html"),"Ready Tyrano web entry");
   check(Files.readString(new File(g.root(),"data/image/generated.png").toPath()).equals("fixture image"),"Unpacked companion copied exactly");
   check(Arrays.equals(input,Files.readAllBytes(archive.toPath()))&&!new File(source,"lx-asar-extracted").exists(),"Original archive and folder remain untouched");
   put(new File(g.root(),"game-save.txt"),"save survives");
   check(linked(source,managed).get(0).root().equals(g.root())&&new File(g.root(),"game-save.txt").isFile(),"Repeated scan reuses existing copy and keeps saves");
   File nested=new File(tmp,"Nested");File raw=fixture(nested,"Contents/Resources/app.asar","app/dist/web/",true,false,false);
   Game n=Asar.prepare(linked(nested,managed).get(0),managed);
   check(n.title.equals("Nested")&&new File(n.root(),"index.html").isFile()&&n.root().getPath().endsWith("app/dist/web"),"macOS + deeply nested web root recognized");
   check(linked(nested,managed).get(0).root().equals(n.root()),"Nested root reused on repeated scan");
   File rawDest=new File(tmp,"rawDest");rawDest.mkdir();
   File web=FilesUtil.decodeFile(raw,FilesUtil.archiveSuffix("APP.ASAR"),rawDest,null);
   check(Game.detect(web).engine.equals("TyranoScript")&&web.getPath().endsWith("app/dist/web"),"Selected raw ASAR file decoder returns nested launch root");
   check(ImportNames.base("LNP001.asar",true).equals("LNP001"),"ASAR suffix stripped from import title");
   File copied=new File(tmp,"Copied");fixture(copied,"resources/app.asar","www/",true,true,false);
   List<Game> copyGames=new ArrayList<>();Game.scan(copied,copyGames,0);
   check(copyGames.size()==1&&copyGames.get(0).root().getPath().endsWith("lx-asar-extracted/www"),"Folder-copy/archive import scanner extracts nested Tyrano ASAR");
   File generic=new File(tmp,"GenericElectron");fixture(generic,"app.asar","",false,false,false);
   boolean genericRejected=false;try{linked(generic,managed);}catch(IOException e){genericRejected=e.getMessage().contains("không chứa game");}check(genericRejected,"Generic Electron ASAR is not a Tyrano game");
   File genericDest=new File(tmp,"genericDest");genericDest.mkdir();boolean rejected=false;try{FilesUtil.decodeFile(new File(generic,"app.asar"),".asar",genericDest,null);}catch(IOException e){rejected=e.getMessage().contains("không chứa game");}
   check(rejected&&Objects.requireNonNull(genericDest.list()).length==0,"Raw unrelated Electron package rejected before writing assets");
   File broken=new File(tmp,"Broken");File brokenAsar=fixture(broken,"resources/app.asar","",true,true,false);FilesUtil.remove(new File(brokenAsar.getPath()+".unpacked"));
   boolean missing=false;try{Asar.prepare(linked(broken,managed).get(0),managed);}catch(IOException e){missing=e.getMessage().contains(".unpacked");}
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
   check(candidates.size()==2&&candidates.stream().allMatch(x->x.pendingAsar)&&!bulkDest.exists(),"Bulk scan recognizes packages without copying either");
   Asar.prepare(candidates.get(0),bulkDest);
   check(new File(bulkDest,"One").isDirectory()&&!new File(bulkDest,"Two").exists(),"Only selected package is extracted");
   System.out.println("AsarImportTest: "+passed+" checks passed");
  }finally{FilesUtil.remove(tmp);}
 }
}
