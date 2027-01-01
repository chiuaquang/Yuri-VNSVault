package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;
import yuri.vnsvault.shared.GodotEmbeddedPck;

/** Benign generated PE + Godot PCK; no executable code or game assets. */
public final class GodotEmbeddedPckTest {
 static final long START=1536;
 static void check(boolean ok,String label){if(!ok)throw new AssertionError(label);System.out.println("PASS "+label);}
 static void u16(RandomAccessFile r,int n)throws IOException{r.writeShort(Short.reverseBytes((short)n));}
 static void u32(RandomAccessFile r,long n)throws IOException{r.writeInt(Integer.reverseBytes((int)n));}
 static void u64(RandomAccessFile r,long n)throws IOException{r.writeLong(Long.reverseBytes(n));}
 static void name(RandomAccessFile r,String value)throws IOException{byte[] b=value.getBytes(java.nio.charset.StandardCharsets.UTF_8);u32(r,b.length);r.write(b);}
 static long fixture(File f,int format,int minor,int patch,long dir,long flags,String entry)throws IOException{
  try(RandomAccessFile r=new RandomAccessFile(f,"rw")){
   r.setLength(0);r.seek(START);u32(r,0x43504447L);u32(r,format);u32(r,4);u32(r,minor);u32(r,patch);u32(r,flags);u64(r,112);u64(r,dir);
   long asset=dir>Integer.MAX_VALUE?dir-8:112;r.seek(START+asset);r.write(new byte[]{11,22,33,44});
   r.seek(START+dir);u32(r,1);name(r,entry);u64(r,asset-112);u64(r,4);r.write(new byte[16]);u32(r,0);
   long length=r.getFilePointer()-START;u64(r,length);u32(r,0x43504447L);
   // PE32+ header, a small non-executable placeholder and exact pck section.
   r.seek(0);u16(r,0x5a4d);r.seek(60);u32(r,128);
   r.seek(128);u32(r,0x4550);u16(r,0x8664);u16(r,2);r.write(new byte[12]);u16(r,240);u16(r,0);u16(r,0x20b);
   r.seek(128+24+240);r.write(new byte[]{'.','t','e','x','t',0,0,0});u32(r,512);u32(r,4096);u32(r,512);u32(r,1024);r.write(new byte[16]);
   r.write(new byte[]{'p','c','k',0,0,0,0,0});u32(r,8);u32(r,8192);u32(r,length+12);u32(r,START);r.write(new byte[16]);
   return length;
  }
 }
 static boolean rejects(File f){try{GodotEmbeddedPck.inspect(f);return false;}catch(IOException ok){return true;}}
 static byte[] packBytes(File f,long n)throws IOException{try(RandomAccessFile r=new RandomAccessFile(f,"r")){r.seek(START);byte[] out=new byte[(int)n];r.readFully(out);return out;}}
 public static void main(String[] args)throws Exception{
  Path tmp=Files.createTempDirectory("godot-pe-fixture");
  try{
   File exe=tmp.resolve("demo.exe").toFile();long length=fixture(exe,4,7,2,128,2,"project.binary");
   byte[] before=Files.readAllBytes(exe.toPath());File sibling=tmp.resolve("keep.txt").toFile();Files.write(sibling.toPath(),new byte[]{8,9});
   check(".exe".equals(FilesUtil.archiveSuffix(exe.getName()))&&"demo".equals(ImportNames.base(exe.getName(),true)),"Standalone EXE enters existing import path");
   ImportProgress progress=new ImportProgress(message->{});ArrayList<Game> games=BackgroundGameImport.linkEmbedded(exe,"",progress,()->{});
   Game game=games.get(0);check(game.embeddedExe()&&Game.GODOT47.equals(game.engine)&&exe.equals(game.embeddedFile())&&GodotNative.PKG47.equals(GodotNative.packageFor(game.engine)),"Actual direct import links exact EXE and routes to 4.7.2 companion");
   check(game.linked&&Arrays.equals(before,Files.readAllBytes(exe.toPath()))&&tmp.toFile().list().length==2,"No EXE copy or extracted PCK; sibling and original preserved");
   check(game.storageKey().equals(GameFolders.key(exe)),"Library identity is exact file, not parent folder");
   Game restored=new Game(game.json());check(restored.embeddedExe()&&restored.storageKey().equals(game.storageKey()),"Direct file route survives persisted library reload");
   try{FilesUtil.decodeFile(exe,".exe",tmp.toFile(),null);throw new AssertionError("Silent EXE extraction");}catch(IOException expected){}
   check(tmp.toFile().list().length==2,"Legacy archive decoder refuses to extract EXE");
   try{BackgroundGameImport.linkEmbedded(null,"",progress,()->{});throw new AssertionError("Cloud original silently copied");}catch(IOException expected){}
   check(tmp.toFile().list().length==2,"Unresolvable/nonlocal source never creates a copy");
   // A deliberately generated standalone PCK fixture (not an app export path).
   File standalone=tmp.resolve("standalone").toFile();check(standalone.mkdir(),"Standalone PCK fixture folder");
   File pck=new File(standalone,"game.pck");Files.write(pck.toPath(),packBytes(exe,length));
   Game existing=Game.detect(standalone);
   check(GodotPck.discover47(standalone)!=null&&Game.GODOT47.equals(existing.engine)&&!existing.embeddedExe(),"Separate PCK import still recognized");
   String oldId=existing.id;
   Game candidate=BackgroundGameImport.linkEmbedded(exe,existing.engine,progress,()->{}).get(0);
   check(Game.canRelinkEmbedded(existing,candidate,Collections.singletonList(existing))&&existing.id.equals(oldId)&&pck.isFile(),"Explicit same-engine relink plan keeps existing library UUID and extracted PCK until user confirms");
   check(!Game.canRelinkEmbedded(existing,candidate,Arrays.asList(existing,game)),"Reject relink if another entry already points to exact EXE");
   File ordinary=tmp.resolve("ordinary.exe").toFile();Files.write(ordinary.toPath(),new byte[]{'M','Z',0,0});
   try{BackgroundGameImport.linkEmbedded(ordinary,"",progress,()->{});throw new AssertionError("Generic Windows EXE accepted");}catch(IOException expected){}
   check(ordinary.length()==4,"Generic Windows EXE rejected without modifying source");
   try{GodotPck.inspect(pck);throw new AssertionError("Wrong runtime accepted");}catch(IOException ok){System.out.println("PASS Existing 4.6.3 validator still rejects v4");}
   File old=tmp.resolve("old.exe").toFile();fixture(old,3,6,3,128,2,"project.binary");
   check(Game.GODOT.equals(Game.detectEmbedded(old).engine),"4.6.3 embedded format recognized separately");
   File oldDir=tmp.resolve("old").toFile();check(oldDir.mkdir(),"Previous runtime fixture folder");
   Files.write(new File(oldDir,"game.pck").toPath(),packBytes(old,GodotEmbeddedPck.inspect(old).length));
   check(Game.GODOT.equals(Game.detect(oldDir).engine),"4.6.3 separate PCK still uses existing companion");
   File bad=tmp.resolve("bad.exe").toFile();fixture(bad,4,7,2,128,2,"../project.binary");check(rejects(bad),"Reject traversal index");
   fixture(bad,4,7,2,128,3,"project.binary");check(rejects(bad),"Reject encrypted pack");
   fixture(bad,4,7,2,128,2,"bin/native.dll");check(rejects(bad),"Reject native executable member");
   fixture(bad,4,7,2,128,2,"project.binary");try(RandomAccessFile r=new RandomAccessFile(bad,"rw")){r.setLength(r.length()-1);}check(rejects(bad),"Reject truncated PE footer");
   fixture(bad,4,7,2,128,2,"project.binary");try(RandomAccessFile r=new RandomAccessFile(bad,"rw")){r.setLength(r.length()+8);}check(rejects(bad),"Reject non-EOF pack trailer for stock Android direct mount");
   fixture(bad,4,8,1,128,2,"project.binary");check(rejects(bad),"Reject unverified embedded engine version");
   fixture(bad,4,7,2,128,2,"misc.txt");check(rejects(bad),"Reject a non-project pack");
   fixture(bad,4,7,2,128,2,"project.binary");try(RandomAccessFile r=new RandomAccessFile(bad,"rw")){r.seek(128+24+240+20);u32(r,START);}check(rejects(bad),"Reject overlapping PE sections");
   File large=tmp.resolve("large.exe").toFile();long huge=fixture(large,4,7,2,0x8329bc16L,2,"project.binary");
   GodotEmbeddedPck.Pack meta;
   try(RandomAccessFile r=new RandomAccessFile(large,"r")){
    meta=GodotEmbeddedPck.inspect(r.getChannel());
    check(meta.length==huge&&huge>Integer.MAX_VALUE&&meta.offset==START&&meta.offset+meta.length+12==r.length(),"Validate >2GB original seekable channel and strict footer");
    long pos=START+0x8329bc16L-8;check(pos>Integer.MAX_VALUE,"Fixture resource lies beyond signed int");
    r.seek(pos);byte[] asset=new byte[4];r.readFully(asset);check(Arrays.equals(asset,new byte[]{11,22,33,44}),"Read actual resource bytes beyond 2GB from original EXE without copying");
   }
   check(large.length()==START+huge+12,"Original sparse large file remains intact");
   String log=GodotPreviousLog.sanitize("Yuri Godot 4.7.2 Beta · Android API 37\n100ms NATIVE_SETUP\nEXIT CRASH_NATIVE status=11 timestamp=1798780000000\nRESOURCE_FAILED png 3ee9e36a7429a58d 15\nsecret /storage/private\nhttps://api.meoai.top/token\n");
   check(log.contains("NATIVE_SETUP")&&log.contains("EXIT CRASH_NATIVE")&&log.contains("RESOURCE_FAILED")&&!log.contains("private")&&!log.contains("https"),"Previous-session error snapshot retains sanitized crash/resource data only");
   System.out.println("PASS Godot direct embedded PE import regressions");
  }finally{try(java.util.stream.Stream<Path> p=Files.walk(tmp)){for(Path f:(Iterable<Path>)p.sorted(Comparator.reverseOrder())::iterator)Files.deleteIfExists(f);}}
 }
}
