package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.Files;
public final class ImportNamesTest{
 static int checks;static void check(boolean ok){if(!ok)throw new AssertionError("Import name check "+(checks+1));checks++;}
 public static void main(String[] args)throws Exception{
  check(ImportNames.base("WiredDreams-0.1.0-win.ZIP",true).equals("WiredDreams-0.1.0-win"));
  check(ImportNames.base("Trò chơi [v1.0].rar",true).equals("Trò chơi [v1.0]"));
  check(ImportNames.base("Test.APK",true).equals("Test"));
  check(ImportNames.base("primary:Download/Game Folder",false).equals("Game Folder"));
  check(ImportNames.base("../evil.zip",true).indexOf('/')<0);
  File parent=Files.createTempDirectory("yuri-import-name").toFile();
  try{File a=ImportNames.reserve(parent,"Tên game");check(a.getName().equals("Tên game"));File marker=new File(a,"old-save.txt");check(marker.createNewFile());check(ImportNames.reserve(parent,"Tên game").getName().equals("Tên game (2)"));check(ImportNames.reserve(parent,"Tên game").getName().equals("Tên game (3)"));check(marker.isFile());check(ImportNames.reserve(parent,"game.rar").getName().equals("game.rar"));File fresh=ImportNames.reserve(parent,"archive-123");File save=new File(fresh,"save");check(save.createNewFile());File renamed=ImportNames.renameNew(fresh,"Exact & Game");check(renamed.getName().equals("Exact & Game")&&!fresh.exists()&&new File(renamed,"save").isFile());File second=ImportNames.reserve(parent,"archive-456");check(ImportNames.renameNew(second,"Exact & Game").getName().equals("Exact & Game (2)")&&new File(renamed,"save").isFile());}finally{FilesUtil.remove(parent);}
  System.out.println("ImportNamesTest: "+checks+" checks passed");
 }
}
