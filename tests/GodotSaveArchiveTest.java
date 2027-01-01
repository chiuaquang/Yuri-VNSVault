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

  // Numbered plural folders and extensionless/native custom slots, not labels assumed from a game.
  String numbered=UUID.randomUUID().toString();File nu=new File(files,"games/"+numbered+"/userdata"),nz=new File(files,"numbered.zip");
  put(new File(nu,"Saves/Saves1"),"one");put(new File(nu,"Saves/Saves2"),"two");put(new File(nu,"QuickSaves/QuickSaves1.dat"),"quick");put(new File(nu,"AutoSaves/AutoSaves1/state.custom"),"auto");put(new File(nu,"Saves/Saves3/game_state"),"three");put(new File(nu,"Saves4.ext"),"four");
  byte[] png={(byte)137,80,78,71,13,10,26,10,0,0,0,0};Files.write(new File(nu,"Saves/Saves1.png").toPath(),png);Files.write(new File(nu,"Saves/Saves3/preview.png").toPath(),png);Files.write(new File(nu,"Saves/orphan.png").toPath(),png);put(new File(nu,"Saves/Saves2.png"),"not a png");
  put(new File(nu,"Saves/Saves3/password.json"),"private");put(new File(nu,"QuickSaves/cache/slot.sav"),"cache");put(new File(nu,"AutoSaves/AutoSaves1/run.exe"),"binary");put(new File(nu,"Saves/unrecognized.xyz"),"not state");put(new File(nu,"Saves/slot1/save_token.json"),"private");
  count=GodotSaveArchive.exportZip(files,numbered,nz);check(count.files==8,"six state slots and two paired valid previews");
  try(ZipFile z=new ZipFile(nz)){
   for(String name:new String[]{"Saves/Saves1","Saves/Saves2","QuickSaves/QuickSaves1.dat","AutoSaves/AutoSaves1/state.custom","Saves/Saves3/game_state","Saves4.ext","Saves/Saves1.png","Saves/Saves3/preview.png"})check(z.getEntry(name)!=null,"recognized native slot "+name);
   for(String name:new String[]{"Saves/orphan.png","Saves/Saves2.png","Saves/Saves3/password.json","QuickSaves/cache/slot.sav","AutoSaves/AutoSaves1/run.exe","Saves/unrecognized.xyz","Saves/slot1/save_token.json"})check(z.getEntry(name)==null,"excluded "+name);
  }
  put(new File(nu,"Saves/Saves1"),"changed");count=GodotSaveArchive.restoreZip(files,numbered,nz);check(count.files==8&&get(new File(nu,"Saves/Saves1")).equals("one"),"numbered restore preserves native relative names");
  check(get(new File(nu,"Saves/Saves3/password.json")).equals("private")&&get(new File(nu,"AutoSaves/AutoSaves1/run.exe")).equals("binary"),"excluded files remain original");
  try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(bad))){z.putNextEntry(new ZipEntry("Saves/orphan.png"));z.write(png);z.closeEntry();}
  rejected(()->GodotSaveArchive.restoreZip(files,numbered,bad),"orphan thumbnail ZIP rejected");
  zip(bad,"Saves/Saves1","bad","Saves/Saves1.png","not png");rejected(()->GodotSaveArchive.restoreZip(files,numbered,bad),"invalid preview ZIP rejected atomically");check(get(new File(nu,"Saves/Saves1")).equals("one"),"bad thumbnail did not change save");
  String miss=UUID.randomUUID().toString();File mu=new File(files,"games/"+miss+"/userdata");put(new File(mu,"Saves/unknown.xyz"),"unknown");Files.write(new File(mu,"Saves/orphan.png").toPath(),png);put(new File(mu,"secret.json"),"secret");
  try{GodotSaveArchive.exportZip(files,miss,new File(files,"none.zip"));throw new AssertionError("expected diagnostics");}catch(GodotSaveArchive.NoSaves report){check(report.files==2&&report.groups==1&&report.ignored==2&&report.previews==1,"bounded metadata-only scan counts");check("NO_SAVES".equals(report.getMessage()),"no private filenames in error");}

  // PC games may choose OS.get_executable_path()/res:// rather than user://.
  // Historical verified cache can be exported before a fresh launch; never
  // include PCK assets, unrelated dirs, secrets, or other UUIDs.
  String legacy=UUID.randomUUID().toString(),fp="a".repeat(64),fp2="b".repeat(64);
  File lg=new File(files,"games/"+legacy),lu=new File(lg,"userdata"),packDir=new File(lg,"packs/"+fp),lp=new File(packDir,"game.pck");put(new File(lu,"logs/engine.log"),"do not export");put(new File(lu,"shader_cache/a.bin"),"cache");
  byte[] pck=new byte[116];pck[0]='G';pck[1]='D';pck[2]='P';pck[3]='C';lp.getParentFile().mkdirs();Files.write(lp.toPath(),pck);
  put(new File(packDir,"Saves/Saves1"),"native slot");put(new File(packDir,"Saves/Saves2"),"native slot 2");put(new File(packDir,"media/a.bin"),"unrelated");put(new File(packDir,"Saves/secret.json"),"private");
  File lz=new File(files,"legacy.zip");
  try{GodotSaveArchive.exportZip(files,legacy,lz,f->false);throw new AssertionError("provider verifier must reject invalid PCK");}catch(GodotSaveArchive.NoSaves e){check(e.cacheCandidates==1&&e.cacheRoots==0,"provider verification required for historical root");}
  count=GodotSaveArchive.exportZip(files,legacy,lz,f->true);
  check(count.files==2&&"PACK_ADJACENT".equals(count.scope),"historical safe alternate root");
  try(ZipFile z=new ZipFile(lz)){check(z.getEntry("__yuri_godot_save_scope_v1.txt")!=null&&z.getEntry("Saves/Saves1")!=null&&z.getEntry("Saves/Saves2")!=null,"source tagged native slot ZIP");check(z.getEntry("game.pck")==null&&z.getEntry("media/a.bin")==null&&z.getEntry("Saves/secret.json")==null,"pack assets and credentials not exported");}
  check(Arrays.equals(pck,Files.readAllBytes(lp.toPath()))&&get(new File(packDir,"Saves/Saves1")).equals("native slot"),"source bytes unchanged");
  try{GodotSaveArchive.restoreZip(files,legacy,lz);throw new AssertionError("alternate restore must be explicit");}catch(IOException e){check("ADJACENT_RESTORE_UNSUPPORTED".equals(e.getMessage()),"alternate ZIP must not target user://");}
  check(!new File(lu,"Saves/Saves1").exists(),"no implicit restore to user://");
  File second=new File(lg,"packs/"+fp2),sp=new File(second,"game.pck");second.mkdirs();Files.write(sp.toPath(),pck);put(new File(second,"Saves/Saves1"),"another cache");
  try{GodotSaveArchive.exportZip(files,legacy,new File(files,"ambiguous.zip"));throw new AssertionError("expected ambiguity");}catch(IOException e){check("AMBIGUOUS_SAVE_ROOTS".equals(e.getMessage()),"ambiguous historical caches cannot silently mix");}
  check(get(new File(second,"Saves/Saves1")).equals("another cache")&&get(new File(packDir,"Saves/Saves1")).equals("native slot"),"all stale cache slots preserved");
  // Other cache remains intact, but without a valid PCK header it is not a verified source.
  Files.write(sp.toPath(),new byte[116]);count=GodotSaveArchive.exportZip(files,legacy,lz);check(count.files==2,"unverified invalid cache not scanned");
  try(GodotSaveArchive.Lease l=GodotSaveArchive.acquire(files,legacy)){GodotSaveArchive.rememberLaunchRoot(files,legacy,"PACK",fp);}
  Files.write(lp.toPath(),new byte[116]);count=GodotSaveArchive.exportZip(files,legacy,lz);check(count.files==2&&"PACK_ADJACENT".equals(count.scope),"verified prior launch marker preserves recovery from corrupt PCK");
  // Import repair must never recursively delete a target with unknown extra data.
  List<String> expected=Arrays.asList("game.pck");File stageRepair=new File(lg,"packs/stage-repair");stageRepair.mkdir();Files.write(new File(stageRepair,"game.pck").toPath(),pck);
  check(!GodotSaveArchive.cacheHasOnlyExpectedPacks(packDir,expected),"game-created directories detected before repair");
  try{GodotSaveArchive.publishPackCache(stageRepair,packDir,expected);throw new AssertionError("repair must refuse");}catch(IOException e){check("CACHE_HAS_GAME_DATA".equals(e.getMessage()),"corrupt PCK plus save dir repair blocked with precise code");}
  check(get(new File(packDir,"Saves/Saves1")).equals("native slot")&&stageRepair.isDirectory()&&Arrays.equals(new byte[116],Files.readAllBytes(lp.toPath())),"failed repair retained target and owned stage");
  String fp3="c".repeat(64);File clean=new File(lg,"packs/"+fp3);clean.mkdir();Files.write(new File(clean,"game.pck").toPath(),new byte[116]);check(GodotSaveArchive.cacheHasOnlyExpectedPacks(clean,expected),"PCK-only corrupt cache can repair");
  GodotSaveArchive.publishPackCache(stageRepair,clean,expected);check(Arrays.equals(pck,Files.readAllBytes(new File(clean,"game.pck").toPath()))&&!stageRepair.exists(),"atomic PCK-only repair publishes validated stage");
  // A direct runtime cache has no PCK copy; only persisted validated launch marker enables it.
  String directId=UUID.randomUUID().toString();File dg=new File(files,"games/"+directId),dd=new File(dg,"direct/"+fp);put(new File(dd,"QuickSaves/QuickSaves1"),"direct slot");new File(dg,"userdata").mkdirs();
  try{GodotSaveArchive.exportZip(files,directId,new File(files,"direct.zip"));throw new AssertionError("historical direct root must be unclaimed");}catch(GodotSaveArchive.NoSaves e){check(e.cacheRoots==0,"unclaimed direct root ignored");}
  try(GodotSaveArchive.Lease l=GodotSaveArchive.acquire(files,directId)){GodotSaveArchive.rememberLaunchRoot(files,directId,"DIRECT",fp);}
  count=GodotSaveArchive.exportZip(files,directId,new File(files,"direct.zip"));check(count.files==1&&"DIRECT_ADJACENT".equals(count.scope),"verified direct root export");
  check(!new String(Files.readAllBytes(new File(dg,"yuri-save-origin-v1").toPath()),"US-ASCII").contains(dg.getAbsolutePath()),"launch marker contains no absolute path");

  String hidden=UUID.randomUUID().toString();File hu=new File(files,"games/"+hidden+"/userdata");put(new File(hu,".saves/Saves1"),"hidden slot");put(new File(hu,".quicksaves/slot2.dat"),"quick");put(new File(hu,".saves/token.json"),"private");put(new File(hu,".config/Saves/Saves1"),"not permitted");
  File hz=new File(files,"hidden.zip");count=GodotSaveArchive.exportZip(files,hidden,hz);check(count.files==2,"exact hidden save-only groups recognized");try(ZipFile zz=new ZipFile(hz)){check(zz.getEntry(".saves/Saves1")!=null&&zz.getEntry(".quicksaves/slot2.dat")!=null,"hidden native relative paths");check(zz.getEntry(".saves/token.json")==null&&zz.getEntry(".config/Saves/Saves1")==null,"hidden credential and config still excluded");}
  put(new File(hu,".saves/Saves1"),"changed");GodotSaveArchive.restoreZip(files,hidden,hz);check(get(new File(hu,".saves/Saves1")).equals("hidden slot"),"exact hidden save restore");
  System.out.println("Godot save archive: "+tests+" checks passed");
 }
}
