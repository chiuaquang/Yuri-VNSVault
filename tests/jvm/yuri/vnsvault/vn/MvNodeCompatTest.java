package yuri.vnsvault.vn;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import org.json.JSONObject;

public final class MvNodeCompatTest{
 static int count;
 static void ok(boolean b,String label){if(!b)throw new AssertionError(label);count++;System.out.println("PASS "+label);}
 static JSONObject req(String op,String path)throws Exception{return new JSONObject().put("op",op).put("path",path);}
 interface Run{void run()throws Exception;}
 static void denied(Run r,String label)throws Exception{try{r.run();throw new AssertionError(label);}catch(SecurityException expected){ok(true,label);}}
 static File put(File base,String rel,String text)throws Exception{File f=new File(base,rel);f.getParentFile().mkdirs();Files.write(f.toPath(),text.getBytes(StandardCharsets.UTF_8));return f;}
 public static void main(String[] args)throws Exception{
  File tmp=Files.createTempDirectory("yuri-mv-node-test").toFile(),game=new File(tmp,"game"),privateRoot=new File(tmp,"private");
  game.mkdirs();privateRoot.mkdirs();
  put(game,"js/plugins/enc_lv2d.js","// fixture only");
  File manifest=put(game,"js/plugins.js","var $plugins=[{\"name\":\"enc_lv2d\",\"status\":false}];");
  ok(!MvNodeCompat.supported(game),"disabled plugin does not enable bridge");
  put(game,"js/plugins.js","var $plugins=[{\"name\":\"enc_lv2d\",\"status\":true}];");
  ok(!MvNodeCompat.supported(game),"same enabled filename without compatible calls does not enable bridge");
  put(game,"js/plugins/enc_lv2d.js","// Synthetic call shape only\nrequire('fs');require('path');path.dirname(process.mainModule.filename);fs.existsSync('game_end_icon3.png');fs.existsSync('game_end_icon3.rpgmvp');fs.readFileSync('live2dModel/example/voice.csv');fs.writeFileSync('auth.txt');");
  ok(MvNodeCompat.supported(game),"enabled compatible call shape enables bridge");
  File icon=put(game,"img/system/game_end_icon3.rpgmvp","synthetic opaque bytes"),voice=put(game,"live2dModel/Model_01/voice.csv","a,b\nViệt,日"),credit=put(game,"data/auth.txt","original credits");
  MvNodeCompat b=new MvNodeCompat(game,privateRoot,"fixture");
  String root=MvNodeCompat.VIRTUAL_ROOT;
  ok(!b.request(req("exists",root+"\\img\\system\\game_end_icon3.png")).getBoolean("exists"),"missing icon is not fabricated");
  ok(b.request(req("exists",root+"\\img\\system\\game_end_icon3.rpgmvp")).getBoolean("exists"),"actual opaque icon exists");
  ok(b.request(req("read",root+"\\live2dModel\\Model_01\\voice.csv")).getString("text").equals("a,b\nViệt,日"),"exact real UTF-8 voice CSV returned");
  ok(b.request(req("read","data/auth.txt")).getString("text").equals("original credits"),"real credits read before private write");
  denied(()->b.request(req("write",root+"\\data\\auth.txt").put("text","forged")),"cannot substitute genuine original credit");
  ok(b.request(req("write",root+"\\data\\auth.txt").put("text","original credits")).getInt("written")=="original credits".getBytes(StandardCharsets.UTF_8).length,"exact genuine credit write returns byte count");
  ok(b.request(req("read","data/auth.txt")).getString("text").equals("original credits")&&new File(privateRoot,"mv-node-compat/fixture/data/auth.txt").isFile(),"private write visible unchanged on read");
  ok(new String(Files.readAllBytes(credit.toPath()),StandardCharsets.UTF_8).equals("original credits"),"original game credits untouched");
  ok(new MvNodeCompat(game,privateRoot,"other").request(req("read","data/auth.txt")).getString("text").equals("original credits")&&!new File(privateRoot,"mv-node-compat/other/data/auth.txt").exists(),"other game does not receive private overlay");
  denied(()->b.request(req("read","/etc/passwd")),"outside absolute path rejected");
  denied(()->b.request(req("exists",root+"/../img/system/game_end_icon3.rpgmvp")),"traversal rejected");
  denied(()->b.request(req("write","img/system/game_end_icon3.rpgmvp").put("text","forbidden")),"cannot write the protected icon");
  denied(()->b.request(req("write","js/plugins/enc_lv2d.js").put("text","forbidden")),"cannot alter plugin code");
  denied(()->b.request(req("read","data/Actors.json")),"unlisted game file rejected");
  denied(()->b.request(req("exec","data/auth.txt")),"unknown operation rejected");
  Files.delete(icon.toPath());
  ok(!b.request(req("exists","img/system/game_end_icon3.rpgmvp")).getBoolean("exists"),"deleted icon immediately reports missing");
  File outside=put(tmp,"other/voice.csv","private sibling");
  File shadow=new File(game,"live2dModel/Link/voice.csv");shadow.getParentFile().mkdirs();Files.createSymbolicLink(shadow.toPath(),outside.toPath());
  denied(()->b.request(req("read","live2dModel/Link/voice.csv")),"symlink cannot disclose another game");
  try(RandomAccessFile f=new RandomAccessFile(voice,"rw")){f.setLength(MvNodeCompat.MAX_READ+1L);}
  try{b.request(req("read","live2dModel/Model_01/voice.csv"));throw new AssertionError("large read");}catch(IOException expected){ok(true,"oversized read fails");}
  try{b.request(req("write","data/auth.txt").put("text",new String(new char[MvNodeCompat.MAX_WRITE+1]).replace((char)0,(char)97)));throw new AssertionError("large write");}catch(IOException expected){ok(true,"oversized write fails");}
  ok(b.request(req("read","data/auth.txt")).getString("text").equals("original credits"),"failed write preserves previous text");
  Files.delete(credit.toPath());ok(!b.request(req("exists","data/auth.txt")).getBoolean("exists"),"private copy does not fabricate missing original credit");
  try{b.request(req("write","data/auth.txt").put("text","original credits"));throw new AssertionError("missing credit");}catch(FileNotFoundException expected){ok(true,"missing original credit write rejected");}
  System.out.println("TOTAL MV NODE PASS: "+count);
 }
}
