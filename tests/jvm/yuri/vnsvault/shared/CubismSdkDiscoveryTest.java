package yuri.vnsvault.shared;

import java.io.*;
import java.nio.file.*;
import java.util.*;
public final class CubismSdkDiscoveryTest {
 static int n;
 static void check(boolean ok,String desc){if(!ok)throw new AssertionError(desc);System.out.println("PASS "+desc);n++;}
 static File f(File root,String name)throws Exception{File f=new File(root,name);Files.write(f.toPath(),new byte[64]);return f;}
 public static void main(String[] args)throws Exception{
  File temp=Files.createTempDirectory("cubism-discovery").toFile(),download=new File(temp,"Download"),game=new File(temp,"game-root");download.mkdirs();game.mkdirs();
  File original=f(download,"CubismSdkForNative-4-r.6_2.zip"),newer=f(download,"CubismSdkForNative-5-r.5.zip");
  newer.setLastModified(original.lastModified()+1000);
  f(download,"CubismSdkForNative-5-r.5.zip.crdownload");f(download,"game.zip");f(download,"libLive2DCubismCore.so");f(download,"CubismSdkForNative-.zip");
  File nested=new File(download,"Other");nested.mkdirs();f(nested,"CubismSdkForNative-4-r.7.zip");
  File outside=f(temp,"CubismSdkForNative-4-r.3.zip");Files.createSymbolicLink(new File(download,"CubismSdkForNative-3-r.3.zip").toPath(),outside.toPath());
  File fakeDir=new File(download,"CubismSdkForNative-4-r.0.zip");fakeDir.mkdirs();
  List<CubismSdkDiscovery.Candidate> c=CubismSdkDiscovery.candidates(download);
  check(c.size()==2&&c.get(0).path.equals(newer.getCanonicalFile())&&c.get(1).path.equals(original.getCanonicalFile()),"Only two exact official-style files in Download root, ordered for explicit choice; nested/partial/game/foreign/symlink/directory ignored");
  check(c.get(0).label().contains(newer.getName()),"Confirmation identifies exact filename");
  try(InputStream in=c.get(1).open(download)){check(in.read()==0,"Explicit candidate stream opens matching immutable snapshot");}
  Files.write(original.toPath(),new byte[128]);
  try{c.get(1).open(download);throw new AssertionError("changed archive accepted");}catch(IOException expected){check(true,"Source changed after confirmation rejected");}
  check(!CubismSdkDiscovery.visibleGameEvidence(game),"No visible game metadata means no launch prompt");
  File data=new File(game,"game");data.mkdirs();f(data,"normal.rpy");f(data,"archive.rpa");
  check(!CubismSdkDiscovery.visibleGameEvidence(game),"Ordinary script/RPA names do not trigger a Live2D launch prompt");
  File folder=new File(data,"images");folder.mkdirs();f(folder,"actor.model3.json");
  check(CubismSdkDiscovery.visibleGameEvidence(game),"Visible model3 metadata triggers confirmation without opening game content");
  Files.delete(new File(folder,"actor.model3.json").toPath());f(folder,"actor.moc3");
  check(CubismSdkDiscovery.visibleGameEvidence(game),"Visible moc3 metadata also triggers confirmation");
  Files.delete(new File(folder,"actor.moc3").toPath());File foreign=new File(temp,"foreign");foreign.mkdirs();f(foreign,"external.moc3");
  Files.createSymbolicLink(new File(data,"link").toPath(),foreign.toPath());
  check(!CubismSdkDiscovery.visibleGameEvidence(game),"Game symlink to unrelated folder does not trigger discovery");
  File r4=f(download,"CubismSdkForNative-5-r.4.1.zip"),r6=f(download,"CubismSdkForNative-5-r.6.zip");
  List<CubismSdkDiscovery.Candidate> both=CubismSdkDiscovery.candidates(download);
  List<CubismSdkDiscovery.Candidate> oldApi=CubismSdkDiscovery.prefer(both,CubismCoreFile.LEGACY),newApi=CubismSdkDiscovery.prefer(both,CubismCoreFile.MODERN);
  check(oldApi.size()==1&&oldApi.get(0).path.equals(r4.getCanonicalFile()),"WitchHunter 7.6.3 suggests verified R4.1 SDK name without choosing wrong R6");
  check(newApi.size()==1&&newApi.get(0).path.equals(r6.getCanonicalFile()),"RenPy 8.5.3 suggests R6 SDK name");
  check(CubismSdkDiscovery.prefer(both,null).size()==both.size(),"Management UI still lists all SDK choices");
  System.out.println("TOTAL CUBISM DISCOVERY PASS: "+n);
 }
}
