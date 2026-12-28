package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class BackgroundGameImportTest {
 static int passed;
 static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);passed++;System.out.println("PASS "+message);}
 static void put(File dir,String name)throws IOException{File f=new File(dir,name);f.getParentFile().mkdirs();Files.write(f.toPath(),new byte[]{1});}
 static ArrayList<Game> scan(File f)throws IOException{ArrayList<Game> found=new ArrayList<>();Game.scanFast(f,found);return found;}
 static boolean rejects(File f,File base,String name){try{BackgroundGameImport.publish(f,base,name);return false;}catch(IOException e){return true;}}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("yuri-import-test").toFile();GameFolders.prepare(root);
  File prior=new File(root,"Demo");put(prior,"existing.txt");
  File stage=Files.createTempDirectory(root.toPath(),BackgroundGameImport.PREFIX).toFile();put(stage,BackgroundGameImport.MARKER);
  File game=new File(stage,"Demo");put(game,"index.html");put(game,"js/rpg_core.js");
  check(scan(root).isEmpty(),"Hidden staging folder is ignored by public scan");
  ArrayList<Game> found=new ArrayList<>();Game.scan(game,found,0);
  check(found.size()==1&&found.get(0).engine.equals("RPG Maker MV"),"Explicit staging scan recognizes complete MV game");
  check(rejects(prior,root,"Other"),"Cannot publish an existing game");
  check(rejects(game,root,"../Escape"),"Reject unsafe publication path");
  File linked=new File(stage,"Link");Files.createSymbolicLink(linked.toPath(),game.toPath());
  check(rejects(linked,root,"Other"),"Reject staging symlink");
  put(game,BackgroundGameImport.MARKER);
  File published=BackgroundGameImport.publish(game,root,"Demo");
  check(published.getName().equals("Demo (2)")&&new File(prior,"existing.txt").isFile(),"Collision keeps original game and selects clean unique name");
  check(scan(root).isEmpty(),"Publication with unfinished marker stays hidden");
  check(new File(published,BackgroundGameImport.MARKER).delete(),"Commit completion removes only own marker");
  check(scan(root).size()==1,"Complete published game is discoverable");
  System.out.println("BackgroundGameImportTest: "+passed+" checks passed");
 }
}
