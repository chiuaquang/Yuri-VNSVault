import yuri.vnsvault.shared.GodotSaveArchive;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
public class GodotSaveArchiveTest {
 static int tests;static void check(boolean b,String m){tests++;if(!b)throw new AssertionError(m);}
 static void put(File f,String s)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),s.getBytes("UTF-8"));}
 static String get(File f)throws Exception{return new String(Files.readAllBytes(f.toPath()),"UTF-8");}
 interface Work{void run()throws Exception;}
 static void rejected(Work w,String m)throws Exception{try{w.run();}catch(IOException e){check(true,m);return;}throw new AssertionError(m);}
 static void zip(File f,String... rows)throws Exception{try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){for(int i=0;i<rows.length;i+=2){z.putNextEntry(new ZipEntry(rows[i]));z.write(rows[i+1].getBytes("UTF-8"));z.closeEntry();}}}
 public static void main(String[] args)throws Exception{
  File files=Files.createTempDirectory("godot-save-fixture").toFile();String id=UUID.randomUUID().toString(),other=UUID.randomUUID().toString();File game=new File(files,"games/"+id),u=new File(game,"userdata"),otherUser=new File(files,"games/"+other+"/userdata");
  put(new File(u,"saves/slot1.json"),"one");put(new File(u,"progress.dat"),"progress");put(new File(u,"slot2.sav"),"two");put(new File(u,"settings.cfg"),"prefs");put(new File(u,"save_token.json"),"secret");put(new File(u,"downloads/save.sav"),"download");put(new File(u,"cache/save.sav"),"cache");put(new File(otherUser,"slot2.sav"),"other");
  Files.createSymbolicLink(new File(u,"foreign.sav").toPath(),new File(otherUser,"slot2.sav").toPath());
  File backup=new File(files,"backup.zip");GodotSaveArchive.Result count=GodotSaveArchive.exportZip(files,id,backup);check(count.files==3,"native save count");
  try(ZipFile z=new ZipFile(backup)){check(z.getEntry("saves/slot1.json")!=null&&z.getEntry("progress.dat")!=null&&z.getEntry("slot2.sav")!=null,"native names");check(z.getEntry("settings.cfg")==null&&z.getEntry("save_token.json")==null&&z.getEntry("downloads/save.sav")==null&&z.getEntry("foreign.sav")==null,"not private/cache/download/link");}
  check(get(new File(u,"slot2.sav")).equals("two"),"export keeps original");
  try(GodotSaveArchive.Lease l=GodotSaveArchive.acquire(files,id)){rejected(()->GodotSaveArchive.exportZip(files,id,new File(files,"busy.zip")),"active export blocked");rejected(()->GodotSaveArchive.restoreZip(files,id,backup),"active restore blocked");}
  rejected(()->GodotSaveArchive.restoreZip(files,id,backup),"suspicious existing symlink prevents restore");Files.delete(new File(u,"foreign.sav").toPath());
  put(new File(u,"slot2.sav"),"changed");count=GodotSaveArchive.restoreZip(files,id,backup);check(count.files==3&&get(new File(u,"slot2.sav")).equals("two"),"round trip");check(get(new File(u,"settings.cfg")).equals("prefs")&&get(new File(u,"save_token.json")).equals("secret")&&get(new File(u,"downloads/save.sav")).equals("download"),"unrelated data unchanged");check(get(new File(otherUser,"slot2.sav")).equals("other"),"other UUID unchanged");
  File bad=new File(files,"bad.zip");zip(bad,"../escape.sav","bad");rejected(()->GodotSaveArchive.restoreZip(files,id,bad),"path traversal blocked");zip(bad,"slot2.sav","bad","SLOT2.SAV","duplicate");rejected(()->GodotSaveArchive.restoreZip(files,id,bad),"case duplicate blocked");zip(bad,"credentials/save.sav","bad");rejected(()->GodotSaveArchive.restoreZip(files,id,bad),"credential path blocked");zip(bad,"slot2.sav","bad","settings.cfg","bad");rejected(()->GodotSaveArchive.restoreZip(files,id,bad),"unknown path blocks entire restore");check(get(new File(u,"slot2.sav")).equals("two"),"failed restore leaves previous files");
  File old=new File(game,"userdata-yuri-rollback"),stage=new File(game,"userdata-yuri-stage");Files.move(u.toPath(),old.toPath());put(new File(stage,"slot2.sav"),"uncommitted");try(GodotSaveArchive.Lease l=GodotSaveArchive.acquire(files,id)){GodotSaveArchive.recover(files,id);}check(get(new File(u,"slot2.sav")).equals("two")&&!stage.exists()&&!old.exists(),"process-death rollback recovery");
  rejected(()->GodotSaveArchive.exportZip(files,"../outside",bad),"invalid ID");check(!GodotSaveArchive.savePath("logs/slot.sav")&&!GodotSaveArchive.savePath("cookies.sav")&&!GodotSaveArchive.savePath("../foo.sav"),"restricted names");
  System.out.println("Godot save archive: "+tests+" checks passed");
 }
}
