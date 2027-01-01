package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;

/** Actual library removal metadata logic; never operate on real games. */
public final class LibraryRemovalTest {
 static int checks;
 static void check(boolean ok,String name){if(!ok)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
 static File put(File root,String rel)throws IOException{File f=new File(root,rel);f.getParentFile().mkdirs();Files.write(f.toPath(),new byte[]{4,5,6});return f;}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("yuri-remove-game").toFile();
  try{
   File source=new File(root,"source"),copy=new File(root,"managed-copy");
   File sourceFile=put(source,"Game.exe"),copyFile=put(copy,"Game.exe");
   Game linked=new Game("Linked","RPG Maker MV",source,"index.html");linked.linked=true;linked.port=24000;
   Game managed=new Game("Managed","Ren'Py",copy,"");managed.port=24001;
   File nativeSave=put(copy,"game/saves/1-1-LT1.save"),dict=put(root,"dict/"+managed.id+".json"),privateSave=put(root,"saves/"+linked.id+"/file1.rpgsave");
   managed.favorite=true;managed.notes="metadata";managed.minutes=45;
   ArrayList<Game> active=new ArrayList<>(Arrays.asList(linked,managed));
   ArrayList<Game> removed=new ArrayList<>();
   LibraryRemoval.Change a=LibraryRemoval.remove(active,removed,linked.id);
   check(active.size()==2&&removed.isEmpty(),"Preparing removal never mutates active inputs (cancel safe)");
   check(a.active.size()==1&&a.active.get(0).id.equals(managed.id)&&a.removed.size()==1&&a.removed.get(0).id.equals(linked.id),"Only selected linked listing is removed");
   LibraryRemoval.Change b=LibraryRemoval.remove(a.active,a.removed,managed.id);
   check(b.active.isEmpty()&&b.removed.size()==2,"Imported-copy listing removed separately");
   for(File file:new File[]{sourceFile,copyFile,nativeSave,dict,privateSave})check(Arrays.equals(Files.readAllBytes(file.toPath()),new byte[]{4,5,6}),"Source/save/dictionary untouched "+file.getName());
   ArrayList<Game> persisted=LibraryRemoval.decode(LibraryRemoval.encode(b.removed));
   check(persisted.get(0).id.equals(managed.id)&&persisted.get(0).port==managed.port&&persisted.get(0).favorite&&persisted.get(0).notes.equals("metadata")&&persisted.get(0).minutes==45,"Persisted removed item retains ID, port and metadata");
   Game newGame=new Game("New","RPG Maker MZ",new File(root,"new"),"index.html");newGame.port=linked.port;
   LibraryRemoval.Change c=LibraryRemoval.register(b.active,persisted,newGame);
   check(c.game.port!=linked.port&&c.game.port!=managed.port,"New import reserves removed games' ports");
   Game same=new Game("Renamed detection","Ren'Py",copy,"");same.port=28001;
   LibraryRemoval.Change d=LibraryRemoval.register(c.active,c.removed,same);
   check(d.game.id.equals(managed.id)&&d.game.port==managed.port&&d.removed.size()==1&&d.active.size()==2,"Reimport same engine/folder restores original ID and avoids duplicate");
   check(LibraryRemoval.register(d.active,d.removed,same)==null,"Active duplicate folder ignored");
   LibraryRemoval.Change e=LibraryRemoval.restore(d.active,d.removed,linked.id);
   check(e.game.id.equals(linked.id)&&e.game.linked&&e.removed.isEmpty()&&e.active.size()==3,"Explicit restore preserves linked identity");
   Game wrong=new Game("Other engine","WOLF RPG Editor",source,"");
   try{LibraryRemoval.register(Collections.emptyList(),Collections.singletonList(linked),wrong);throw new AssertionError("different engine reused removed save");}catch(IOException expected){check(true,"Different engine at same folder never inherits removed identity");}
   try{LibraryRemoval.restore(Collections.singletonList(new Game("Duplicate","RPG Maker MV",source,"")),Collections.singletonList(linked),linked.id);throw new AssertionError("duplicate restored");}catch(IOException expected){check(true,"Restore cannot duplicate an active folder");}
   Game collision=new Game("Collision","RPG Maker MZ",new File(root,"collision"),"");collision.port=linked.port;
   try{LibraryRemoval.restore(Collections.singletonList(collision),Collections.singletonList(linked),linked.id);throw new AssertionError("port collision");}catch(IOException expected){check(true,"Existing port collision rejected without changing either origin");}
   String filename="Kỳ nghỉ hè đặc biệt của tôi 2 v1.02-save.zip";
   check(GameSaveExport.filename("Kỳ nghỉ hè đặc biệt của tôi 2 v1.02").equals(filename),"Vietnamese save ZIP name is exact, no timestamp");
   check(GameSaveExport.filename(" Game/Title ").equals("Game_Title-save.zip")&&GameSaveExport.filename("").equals("Game-save.zip"),"Unsafe filename characters sanitized, empty title has safe fallback");
   System.out.println("LibraryRemovalTest: "+checks+" checks passed");
  }finally{delete(root);}
 }
 static void delete(File f)throws IOException{if(f.isDirectory())for(File x:f.listFiles())delete(x);Files.delete(f.toPath());}
}
