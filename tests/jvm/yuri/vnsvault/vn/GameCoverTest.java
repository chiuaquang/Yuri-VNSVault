package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.DeflaterOutputStream;

public class GameCoverTest {
 static final byte[] PNG=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jk2kAAAAASUVORK5CYII=");
 static void ok(boolean b,String msg){if(!b)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 static File write(File root,String name,byte[] bytes)throws IOException{File f=new File(root,name);f.getParentFile().mkdirs();Files.write(f.toPath(),bytes);return f;}
 static void text(File root,String name,String text)throws IOException{write(root,name,text.getBytes(StandardCharsets.UTF_8));}
 static void intLE(ByteArrayOutputStream b,int n){for(int i=0;i<4;i++)b.write(n>>>(8*i));}
 static void string(ByteArrayOutputStream b,String s)throws IOException{byte[] raw=s.getBytes(StandardCharsets.UTF_8);b.write('X');intLE(b,raw.length);b.write(raw);}
 static File archive(File root,boolean malicious)throws Exception{
  File f=new File(root,"game/images.rpa");f.getParentFile().mkdirs();int header=34,key=0x12345678;
  ByteArrayOutputStream p=new ByteArrayOutputStream();p.write(0x80);p.write(2);p.write('}');string(p,"gui/main_menu.png");
  p.write(']');p.write('J');intLE(p,header^key);p.write('J');intLE(p,(PNG.length-8)^key);
  p.write('U');p.write(8);p.write(PNG,0,8);p.write(0x87);p.write('a');p.write('s');
  if(malicious){p.write('c');p.write("os\nsystem\n".getBytes(StandardCharsets.UTF_8));}
  p.write('.');
  try(FileOutputStream out=new FileOutputStream(f)){
   String h=String.format(Locale.ROOT,"RPA-3.0 %016x %08x\n",header+PNG.length-8,key);
   if(h.length()!=header)throw new AssertionError("header");out.write(h.getBytes(StandardCharsets.US_ASCII));out.write(PNG,8,PNG.length-8);
   try(DeflaterOutputStream z=new DeflaterOutputStream(out)){z.write(p.toByteArray());}
  }return f;
 }
 public static void main(String[] args)throws Exception{
  File tmp=Files.createTempDirectory("game-cover").toFile(),cache=new File(tmp,"covers");
  File ren=new File(tmp,"Ren");text(ren,"game/options.rpy","define config.window_icon = 'assets/special.png'\n");
  File icon=write(ren,"game/assets/special.png",PNG);Game rg=Game.detect(ren);
  ok(Game.refreshCover(rg,cache)&&new File(rg.cover).equals(icon),"RenPy declared icon artwork");
  File menu=write(ren,"game/gui/main_menu.png",PNG);
  ok(!Game.refreshCover(rg,cache)&&new File(rg.cover).equals(icon),"existing selected cover preserved");
  rg.cover="";Game.inferMetadata(rg);ok(new File(rg.cover).equals(menu),"RenPy main menu artwork");
  File mv=new File(tmp,"MV");text(mv,"www/index.html","<html>");text(mv,"www/js/rpg_core.js","//");text(mv,"www/data/System.json","{\"title1Name\":\"BlueSky\"}");
  File title=write(mv,"www/img/Titles1/Bluesky.PNG",PNG);Game mg=Game.detect(mv);
  ok(Game.refreshCover(mg,cache)&&new File(mg.cover).equals(title),"RPG Maker title1Name / case insensitive");
  File archiveRoot=new File(tmp,"RPA");File rpa=archive(archiveRoot,false);Game ag=Game.detect(archiveRoot);long originalSize=rpa.length();
  ok(Game.refreshCover(ag,cache)&&Arrays.equals(Files.readAllBytes(new File(ag.cover).toPath()),PNG)&&rpa.length()==originalSize,"RPA3 XOR offset and prefix extraction into cache");
  File maliciousRoot=new File(tmp,"UnsafeRPA");archive(maliciousRoot,true);Game bad=Game.detect(maliciousRoot);
  ok(!Game.refreshCover(bad,cache)&&bad.cover.isEmpty(),"RPA rejects untrusted pickle global");
  File vx=new File(tmp,"VX");text(vx,"Data/Scripts.rvdata","data");File legacy=write(vx,"Graphics/Titles/Fantasy.jpg",PNG);Game vg=Game.detect(vx);
  ok(Game.refreshCover(vg,cache)&&new File(vg.cover).equals(legacy),"RGSS title folder artwork");
  File eas=new File(tmp,"Easy");text(eas,"RPG_RT.ldb","data");File easyTitle=write(eas,"Title/Title.png",PNG);
  Game eg=Game.detect(eas);ok(Game.refreshCover(eg,cache)&&new File(eg.cover).equals(easyTitle),"EasyRPG title folder artwork");
  File tyr=new File(tmp,"Tyrano");text(tyr,"index.html","<html>");text(tyr,"tyrano/test.js","");File tyrTitle=write(tyr,"data/bgimage/title.png",PNG);
  Game tg=Game.detect(tyr);ok(Game.refreshCover(tg,cache)&&new File(tg.cover).equals(tyrTitle),"TyranoScript title artwork");
  File ns=new File(tmp,"NScripter");text(ns,"0.txt","game");File nsTitle=write(ns,"title.png",PNG);Game ng=Game.detect(ns);
  ok(Game.refreshCover(ng,cache)&&new File(ng.cover).equals(nsTitle),"NScripter title artwork");
 }
}
