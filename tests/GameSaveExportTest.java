package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.*;

public final class GameSaveExportTest {
 static int checks=0;
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
 static final byte[] SAVE={1,2,3,4}, OTHER={5,6,7};
 static File put(File dir,String relative,byte[] data)throws IOException{File f=new File(dir,relative);f.getParentFile().mkdirs();Files.write(f.toPath(),data);return f;}
 static String key(String s){return Base64.getUrlEncoder().withoutPadding().encodeToString(s.getBytes(StandardCharsets.UTF_8));}
 static Map<String,byte[]> contents(File zip)throws Exception{Map<String,byte[]> rows=new TreeMap<>();try(ZipFile z=new ZipFile(zip)){for(Enumeration<? extends ZipEntry> e=z.entries();e.hasMoreElements();){ZipEntry x=e.nextElement();try(InputStream in=z.getInputStream(x)){rows.put(x.getName(),in.readAllBytes());}}}return rows;}
 static void exact(Map<String,byte[]> rows,String...names){check(rows.keySet().equals(new TreeSet<>(Arrays.asList(names))),"native ZIP rows exactly "+Arrays.toString(names));}
 static void same(Map<String,byte[]> rows,String n,byte[] b){check(Arrays.equals(rows.get(n),b),"native bytes preserved "+n);}
 static void fails(String eng,File game,File web,File priv,File out)throws Exception{
  try{GameSaveExport.write(eng,game,web,priv,out);throw new AssertionError("expected failure "+eng);}
  catch(IOException e){check(!out.exists(),"failed export creates no ZIP: "+eng);}
 }
 static long fnv(byte[] bytes){long hash=0xcbf29ce484222325L;for(byte b:bytes)hash=(hash^(b&255))*0x100000001b3L;return hash;}
 static byte[] wolfSlot(String key)throws IOException{ByteArrayOutputStream payload=new ByteArrayOutputStream();DataOutputStream p=new DataOutputStream(payload);byte[] name=key.getBytes(StandardCharsets.UTF_8);p.writeInt(Integer.reverseBytes(name.length));p.write(name);p.writeInt(0);p.writeInt(0);byte[] b=payload.toByteArray();ByteArrayOutputStream w=new ByteArrayOutputStream();DataOutputStream o=new DataOutputStream(w);o.writeInt(0x57435301);o.writeInt(Integer.reverseBytes((int)fnv(b)));o.write(b);return w.toByteArray();}
 static void run(File base)throws Exception{
  File game=new File(base,"game"),web=new File(game,"www"),priv=new File(base,"private");web.mkdirs();
  File out=new File(base,"out.zip");
  for(String eng:new String[]{"RPG Maker MV","RPG Maker MZ"}){
   String ext=eng.endsWith("MV")?".rpgsave":".rmmzsave";
   File original=put(web,"save/file1"+ext,SAVE);put(web,"save/global"+ext,OTHER);put(web,"save/secrets.json",OTHER);put(web,"data/Map001.json",OTHER);
   GameSaveExport.Result first=GameSaveExport.write(eng,game,web,priv,out);check(first.files==2&&first.bytes==7,"pre-launch imported save and slot metadata count");
   Map<String,byte[]> rows=contents(out);exact(rows,"file1"+ext,"global"+ext);same(rows,"file1"+ext,SAVE);
   put(priv,"file1"+ext,OTHER);put(priv,"global"+ext,SAVE);put(priv,"save-123.tmp",OTHER);
   GameSaveExport.write(eng,game,web,priv,out);rows=contents(out);same(rows,"file1"+ext,OTHER);same(rows,"global"+ext,SAVE);
   check(Arrays.equals(Files.readAllBytes(original.toPath()),SAVE),"export never changes original");
   remove(new File(web,"save"));remove(priv);
  }
  String[] rg={"RPG Maker XP","RPG Maker VX","RPG Maker VX Ace"}, exts={"rxdata","rvdata","rvdata2"};
  for(int i=0;i<rg.length;i++){
   put(game,"Save1."+exts[i],SAVE);put(game,"Save/2.cdat",OTHER);put(game,"Data/Actors."+exts[i],OTHER);put(game,"Save/Scripts."+exts[i],OTHER);
   GameSaveExport.write(rg[i],game,web,priv,out);Map<String,byte[]> rows=contents(out);exact(rows,"Save1."+exts[i],"Save/2.cdat");same(rows,"Save1."+exts[i],SAVE);same(rows,"Save/2.cdat",OTHER);
   Files.delete(new File(game,"Save1."+exts[i]).toPath());remove(new File(game,"Save"));
  }
  byte[] lcf="\013LcfSaveData\001".getBytes(StandardCharsets.US_ASCII);
  put(priv,"Save01.lsd",lcf);put(game,"Save01.lsd",new byte[]{1});put(game,"Save/Save02.lsd",lcf);put(game,"Save/Save03.lsd",new byte[]{1});put(priv,"secret.txt",SAVE);
  GameSaveExport.write("RPG Maker 2000/2003",game,web,priv,out);Map<String,byte[]> rows=contents(out);exact(rows,"Save01.lsd","Save02.lsd");same(rows,"Save01.lsd",lcf);remove(priv);remove(new File(game,"Save"));
  put(game,"game/saves/1-1-LT1.save",SAVE);put(game,"game/saves/persistent",OTHER);put(game,"game/saves/private.json",OTHER);put(game,"game/saves/1-1.save.tmp",OTHER);put(game,"saves/old.save",OTHER);
  GameSaveExport.write("Ren'Py",game,web,priv,out);rows=contents(out);exact(rows,"1-1-LT1.save","persistent");same(rows,"1-1-LT1.save",SAVE);same(rows,"persistent",OTHER);
  remove(new File(game,"game"));GameSaveExport.write("Ren'Py",game,web,priv,out);rows=contents(out);exact(rows,"old.save");same(rows,"old.save",OTHER);
  put(priv,"game/2-1-LT1.save",SAVE);put(priv,"game/persistent",OTHER);put(priv,"game/dictionary.json",OTHER);GameSaveExport.write("Ren'Py Web",game,web,priv,out);rows=contents(out);exact(rows,"game/2-1-LT1.save","game/persistent");same(rows,"game/persistent",OTHER);remove(priv);
  String slots="tyrano/"+key("demo_tyrano_data")+".json",sf="tyrano/"+key("demo_sf")+".json";
  put(priv,slots,SAVE);put(priv,sf,OTHER);put(priv,sf+".deleted.json",SAVE);put(priv,"tyrano/"+key("api_key")+".json",OTHER);put(priv,"dictionary.json",OTHER);
  GameSaveExport.write("TyranoScript",game,web,priv,out);rows=contents(out);exact(rows,slots,sf);same(rows,slots,SAVE);same(rows,sf,OTHER);remove(priv);
  put(game,"save1.dat",SAVE);put(game,"custom/save2.dat",OTHER);put(game,"custom/gloval.sav",SAVE);put(game,"envdata",OTHER);put(game,"script.dat",OTHER);put(game,"Data/Save1.rvdata2",OTHER);
  GameSaveExport.write("NScripter",game,web,priv,out);rows=contents(out);exact(rows,"save1.dat","custom/save2.dat","custom/gloval.sav","envdata");same(rows,"custom/save2.dat",OTHER);
  File origWolf=put(game,"Save/SaveData01.sav",SAVE);String slotKey="Save/SaveData01.sav",slotName=Long.toUnsignedString(fnv(slotKey.getBytes(StandardCharsets.UTF_8)))+".wcs";byte[] wcs=wolfSlot(slotKey);put(priv,slotName,wcs);put(priv,"files/state/custom.dat",OTHER);put(priv,"bad.wcs",SAVE);put(priv,"unrelated.txt",SAVE);
  GameSaveExport.write(Game.WOLF,game,web,priv,out);rows=contents(out);exact(rows,slotName,"files/state/custom.dat");same(rows,slotName,wcs);check(Arrays.equals(Files.readAllBytes(origWolf.toPath()),SAVE),"WOLF export leaves Windows SAV untouched");
  File restore=new File(base,"restoredWolf"),stage=new File(base,"tempWolf");try(InputStream in=new FileInputStream(out)){WolfSave.restore(in,restore,stage);}check(WolfSave.validSlot(new File(restore,slotName)),"WOLF valid checksummed slot restored");check(Arrays.equals(Files.readAllBytes(new File(restore,"files/state/custom.dat").toPath()),OTHER),"WOLF private generated save data restored");
  byte[] corrupt=wcs.clone();corrupt[corrupt.length-1]^=1;put(restore,slotName,corrupt);check(!WolfSave.validSlot(new File(restore,slotName)),"WOLF rejects corrupt slot checksum");put(priv,slotName,corrupt);try{GameSaveExport.write(Game.WOLF,game,web,priv,new File(base,"invalid-wolf.zip"));throw new AssertionError("corrupt WOLF slot silently skipped");}catch(IOException expected){check(expected.getMessage().contains("checksum")&&!new File(base,"invalid-wolf.zip").exists(),"WOLF refuses partial export if recognized slot checksum failed");}remove(priv);remove(new File(game,"Save"));
  // Symlink and invalid path cannot leak another game's save.
  File secret=put(base,"outside/save99.dat",OTHER);Files.createSymbolicLink(new File(game,"linked").toPath(),secret.getParentFile().toPath());
  GameSaveExport.write("NScripter",game,web,priv,out);rows=contents(out);check(rows.size()==4&&!rows.containsKey("linked/save99.dat"),"symlink escape ignored");
  Files.delete(out.toPath());
  fails("HTML5",game,web,priv,out);
  fails("RPG Maker MZ",game,web,priv,out);
  priv.mkdirs();put(priv,"file1.rpgsave",SAVE);put(priv,"File1.rpgsave",OTHER);fails("RPG Maker MV",game,web,priv,out);remove(priv);
  File huge=new File(priv,"file1.rpgsave");priv.mkdirs();try(RandomAccessFile f=new RandomAccessFile(huge,"rw")){f.setLength(GameSaveExport.MAX_BYTES+1);}fails("RPG Maker MV",game,web,priv,out);
 }
 static void remove(File f)throws IOException{if(!f.exists()&&!Files.isSymbolicLink(f.toPath()))return;if(f.isDirectory()&&!Files.isSymbolicLink(f.toPath()))for(File x:f.listFiles())remove(x);Files.delete(f.toPath());}
 public static void main(String[] args)throws Exception{File base=Files.createTempDirectory("save-export-").toFile();try{run(base);System.out.println(checks+" checks passed");}finally{remove(base);}}
}
