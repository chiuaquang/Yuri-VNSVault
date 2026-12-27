package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** A synthetic custom RGSS save exercises the production backup/restore path,
 * without reading or generating actual game saves. */
public final class RgssCustomSaveBackupTest {
 private static void check(String label,boolean ok){if(!ok)throw new AssertionError(label);System.out.println("PASS "+label);}
 private static void put(File root,String path,byte[] bytes)throws IOException{File f=new File(root,path);f.getParentFile().mkdirs();Files.write(f.toPath(),bytes);}
 public static void main(String[] args)throws Exception{
  File base=Files.createTempDirectory("yuri-custom-save-").toFile();
  try{
   File game=new File(base,"game");game.mkdirs();
   byte[] original={1,2,3}, newer={4,5}, unrelated={9};
   put(game,"Save/1.cdat",original);put(game,"save03.cdat",original);put(game,"Data/1.cdat",unrelated);put(game,"Save/Scripts.cdat",unrelated);put(game,"Other.cdat",unrelated);
   check("RGSS custom-save names are restricted to save paths",RgssSaveBackup.allowed("Save/1.cdat")&&RgssSaveBackup.allowed("save03.cdat")&&!RgssSaveBackup.allowed("Data/1.cdat")&&!RgssSaveBackup.allowed("Other.cdat")&&!RgssSaveBackup.allowed("Save/Scripts.cdat")&&!RgssSaveBackup.allowed("Save/../1.cdat"));
   File zip=new File(base,"backed.zip");RgssSaveBackup.backup(game,zip);
   try(ZipFile z=new ZipFile(zip)){check("Custom save data exported with exact paths only",z.size()==2&&z.getEntry("Save/1.cdat")!=null&&z.getEntry("save03.cdat")!=null);}
   put(game,"Save/1.cdat",newer);
   File staging=new File(base,"stage"),backup=new File(base,"backup");
   try(InputStream in=new FileInputStream(zip)){RgssSaveBackup.stage(in,staging);}
   RgssSaveBackup.restore(staging,game,backup);
   check("Custom save restoration preserves prior newer file as rollback",Arrays.equals(Files.readAllBytes(new File(game,"Save/1.cdat").toPath()),original)&&Arrays.equals(Files.readAllBytes(new File(backup,"Save/1.cdat").toPath()),newer));
   check("Game files and unrelated custom data unchanged",Arrays.equals(Files.readAllBytes(new File(game,"Data/1.cdat").toPath()),unrelated)&&Arrays.equals(Files.readAllBytes(new File(game,"Save/Scripts.cdat").toPath()),unrelated));
  }finally{FilesUtil.remove(base);}
 }
}
