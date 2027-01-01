package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import org.json.*;

/** Physical deletion tests use exclusively temporary, synthetic game fixtures. */
public final class GameDeletionTest {
 static int checks;
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
 interface Throwing {void run()throws Exception;}
 static void reject(Throwing work,String label)throws Exception{try{work.run();throw new AssertionError(label);}catch(IOException expected){check(true,label);}}
 static File put(File root,String rel)throws IOException{File f=new File(root,rel);f.getParentFile().mkdirs();Files.write(f.toPath(),new byte[]{1,2,3});return f;}
 static Game fixture(File root)throws IOException{put(root,"index.html");put(root,"js/rpg_core.js");put(root,"data/sub/keep.txt");return new Game(root.getName(),"RPG Maker MV",root,"index.html");}
 static GameDeletion.Plan plan(Game g,GameDeletion.Policy p)throws Exception{return GameDeletion.prepare(g,Collections.singletonList(g),Collections.emptyList(),p);}
 static void delete(Game g,GameDeletion.Plan p,GameDeletion.Policy policy)throws Exception{GameDeletion.execute(p,g,Collections.singletonList(g),Collections.emptyList(),policy);}
 static File asar(File root,String name)throws Exception{
  File out=new File(root,name);root.mkdirs();JSONObject entries=new JSONObject();ByteArrayOutputStream payload=new ByteArrayOutputStream();
  for(String n:new String[]{"index.html","tyrano/plugins/kag/kag.js","data/scenario/example.ks"}){
   byte[] data="safe fixture".getBytes(StandardCharsets.UTF_8);JSONObject current=entries;String[] parts=n.split("/");
   for(int i=0;i<parts.length-1;i++){if(!current.has(parts[i]))current.put(parts[i],new JSONObject().put("files",new JSONObject()));current=current.getJSONObject(parts[i]).getJSONObject("files");}
   current.put(parts[parts.length-1],new JSONObject().put("size",data.length).put("offset",Integer.toString(payload.size())));payload.write(data);
  }
  byte[] header=new JSONObject().put("files",entries).toString().getBytes(StandardCharsets.UTF_8);int pad=(4-header.length%4)%4,hs=8+header.length+pad;
  try(DataOutputStream d=new DataOutputStream(new FileOutputStream(out))){d.writeInt(Integer.reverseBytes(4));d.writeInt(Integer.reverseBytes(hs));d.writeInt(Integer.reverseBytes(hs-4));d.writeInt(Integer.reverseBytes(header.length));d.write(header);d.write(new byte[pad]);payload.writeTo(d);}
  return out;
 }
 static void run(File base)throws Exception{
  File volume=new File(base,"volume"),downloads=new File(volume,"Download"),imports=new File(downloads,"Yuri VNSVault"),gamesFolder=new File(volume,"Games"),privateRoot=new File(base,"private"),dedicated=new File(privateRoot,"games"),dcim=new File(volume,"DCIM");
  imports.mkdirs();gamesFolder.mkdirs();dedicated.mkdirs();dcim.mkdirs();
  GameDeletion.Policy policy=new GameDeletion.Policy(Arrays.asList(volume),Arrays.asList(dedicated),Arrays.asList(downloads,imports,gamesFolder,privateRoot),Arrays.asList(dcim),imports);
  Game a=fixture(new File(gamesFolder,"selected")),b=fixture(new File(gamesFolder,"sibling"));
  a.linked=true;File privateSave=put(privateRoot,"saves/"+a.id+"/file1.rpgsave"),dictionary=put(privateRoot,"dict/"+a.id+".json");File externalZip=put(downloads,"selected-save.zip");File embedded=put(a.root(),"save/file1.rpgsave");
  GameDeletion.Plan p=GameDeletion.prepare(a,Arrays.asList(a,b),Collections.emptyList(),policy);
  check(a.root().exists()&&embedded.exists(),"Preview/cancel makes no changes");
  LibraryRemoval.Change soft=LibraryRemoval.remove(Arrays.asList(a,b),Collections.emptyList(),a.id);
  check(soft.removed.size()==1&&a.root().exists(),"Soft removal remains recoverable and does not delete files");
  GameDeletion.Result result=GameDeletion.execute(p,a,Arrays.asList(a,b),Collections.emptyList(),policy);
  check(result.deleted>=7&&!a.root().exists(),"Confirmed folder deletion removes nested children and exact root");
  check(b.root().isDirectory()&&privateSave.isFile()&&dictionary.isFile()&&externalZip.isFile(),"Sibling, private save/dictionary and exported ZIP outside root retained");
  LibraryRemoval.Change hard=LibraryRemoval.removePermanently(Arrays.asList(a,b),Collections.emptyList(),a.id);
  check(hard.active.size()==1&&hard.removed.isEmpty(),"Successful physical deletion removes metadata without recovery tombstone");
  Game owned=fixture(new File(dedicated,"owned"));delete(owned,plan(owned,policy),policy);check(!owned.root().exists(),"Dedicated app-private game can be deleted");
  for(File protectedRoot:new File[]{volume,downloads,imports,gamesFolder,privateRoot,dedicated,dcim}){
   Game g=fixture(protectedRoot);reject(()->plan(g,policy),"Protected root refused: "+protectedRoot.getName());check(g.root().isDirectory(),"Protected root still exists");
  }
  Game unrelated=fixture(new File(privateRoot,"dict/unrelated"));reject(()->plan(unrelated,policy),"App-private directory outside game anchor refused");
  Game reserved=fixture(new File(imports,"Translations/fakegame"));reject(()->plan(reserved,policy),"Reserved imported translation area refused");
  Game outer=fixture(new File(gamesFolder,"outer")),inner=fixture(new File(outer.root(),"inner"));
  reject(()->GameDeletion.prepare(outer,Arrays.asList(outer,inner),Collections.emptyList(),policy),"Active nested game blocks parent deletion");
  reject(()->GameDeletion.prepare(inner,Collections.singletonList(inner),Collections.singletonList(outer),policy),"Removed parent game blocks nested deletion");
  File outside=put(base,"outside/secret.txt");
  Game links=fixture(new File(gamesFolder,"links"));
  Files.createSymbolicLink(new File(links.root(),"outside-link").toPath(),outside.getParentFile().toPath());
  Files.createSymbolicLink(new File(links.root(),"file-link").toPath(),outside.toPath());
  delete(links,plan(links,policy),policy);check(outside.isFile()&&!links.root().exists(),"Nested symlink entries unlink without following outside files");
  File rootLink=new File(gamesFolder,"rootlink");Files.createSymbolicLink(rootLink.toPath(),b.root().toPath());Game bad=new Game("link","RPG Maker MV",rootLink,"index.html");
  reject(()->plan(bad,policy),"Selected root symlink refused");check(b.root().isDirectory()&&Files.isSymbolicLink(rootLink.toPath()),"Selected root link and target untouched");
  Game replaced=fixture(new File(gamesFolder,"replaced"));GameDeletion.Plan before=plan(replaced,policy);File old=new File(gamesFolder,"old-root");
  Files.move(replaced.root().toPath(),old.toPath());fixture(replaced.root());
  reject(()->delete(replaced,before,policy),"Replaced root identity refused after confirmation");check(old.isDirectory()&&replaced.root().isDirectory(),"Both replaced and replacement folders untouched");
  Game missing=fixture(new File(gamesFolder,"missing"));GameDeletion.Plan missingPlan=plan(missing,policy);File moved=new File(gamesFolder,"moved");Files.move(missing.root().toPath(),moved.toPath());
  reject(()->delete(missing,missingPlan,policy),"Missing target after confirmation refused");check(moved.isDirectory(),"Moved original retained");
  Game wrong=new Game("wrong","RPG Maker MZ",b.root(),"index.html");reject(()->plan(wrong,policy),"Engine mismatch is not deletable");
  File one=asar(downloads,"one.asar"),two=asar(downloads,"two.asar");File companion=put(downloads,"one.asar.unpacked/keep.txt"),other=put(downloads,"unrelated.txt");
  Game ga=Asar.discoverFile(downloads,one),gb=Asar.discoverFile(downloads,two);
  GameDeletion.Plan direct=GameDeletion.prepare(ga,Arrays.asList(ga,gb),Collections.emptyList(),policy);
  check(direct.archive&&direct.target.equals(one.toPath()),"ASAR plan selects only exact archive from shared parent");
  GameDeletion.Result ar=GameDeletion.execute(direct,ga,Arrays.asList(ga,gb),Collections.emptyList(),policy);
  check(ar.deleted==1&&!one.exists()&&two.isFile()&&companion.isFile()&&other.isFile()&&downloads.isDirectory(),"ASAR deletion retains parent, other archive, companion and sibling");
  File exe1=new File(downloads,"one.exe"),exe2=new File(downloads,"two.exe");
  GodotEmbeddedPckTest.fixture(exe1,4,7,2,128,2,"project.binary");GodotEmbeddedPckTest.fixture(exe2,4,7,2,128,2,"project.binary");
  Game eg1=Game.detectEmbedded(exe1),eg2=Game.detectEmbedded(exe2);
  GameDeletion.Plan ep=GameDeletion.prepare(eg1,Arrays.asList(eg1,eg2),Collections.emptyList(),policy);
  check(ep.archive&&ep.target.equals(exe1.toPath()),"Direct EXE deletion plan selects exact original file, not Download parent");
  GameDeletion.Result er=GameDeletion.execute(ep,eg1,Arrays.asList(eg1,eg2),Collections.emptyList(),policy);
  check(er.deleted==1&&!exe1.exists()&&exe2.isFile()&&two.isFile()&&other.isFile()&&downloads.isDirectory(),"Direct EXE deletion retains parent, sibling EXE and ASAR");
  File extracted=new File(imports,"old-extracted");extracted.mkdirs();File syntheticPack=new File(extracted,"game.pck");
  Files.write(syntheticPack.toPath(),GodotEmbeddedPckTest.packBytes(exe2,yuri.vnsvault.shared.GodotEmbeddedPck.inspect(exe2).length));
  Game oldPack=Game.detect(extracted);GameDeletion.Plan oldPlan=GameDeletion.prepare(oldPack,Arrays.asList(oldPack,eg2),Collections.emptyList(),policy);
  GameDeletion.execute(oldPlan,oldPack,Arrays.asList(oldPack,eg2),Collections.emptyList(),policy);
  check(!extracted.exists()&&exe2.isFile(),"Separately confirmed old PCK deletion retains direct original in enclosing Download");
  Game dup=Asar.discoverFile(downloads,two);reject(()->GameDeletion.prepare(gb,Collections.singletonList(gb),Collections.singletonList(dup),policy),"Removed duplicate ASAR blocks deletion");
 }
 static void cleanup(File f)throws IOException{if(Files.isDirectory(f.toPath(),LinkOption.NOFOLLOW_LINKS)){File[] a=f.listFiles();if(a!=null)for(File x:a)cleanup(x);}Files.deleteIfExists(f.toPath());}
 public static void main(String[] args)throws Exception{File tmp=Files.createTempDirectory("yuri-physical-delete-fixture-").toFile();try{run(tmp);System.out.println("GameDeletionTest: "+checks+" checks passed");}finally{cleanup(tmp);}}
}
