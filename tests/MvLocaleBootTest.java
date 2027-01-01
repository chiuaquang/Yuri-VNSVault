package yuri.vnsvault.vn;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
public final class MvLocaleBootTest {
 static void check(boolean x,String message){if(!x)throw new AssertionError(message);System.out.println("PASS "+message);}
 static void put(File f,String s)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),s.getBytes(StandardCharsets.UTF_8));}
 static void db(File web,String dir)throws Exception{
  put(new File(web,dir+"/System.json"),"{\"gameTitle\":\"Test\"}");
  put(new File(web,dir+"/MapInfos.json"),"[]");
  put(new File(web,dir+"/Actors.json"),"[]");
 }
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("mv-locale-").toFile(),web=new File(root,"www");
  try{
   db(web,"data");db(web,"data_en");db(web,"data_fr");db(web,"data_tc");put(new File(root,"lng.txt"),"en");
   String source="var LngMode = \"jp\"; // locale\r\nvar fs = require('fs');\r\nLngMode = fs.readFileSync(\"lng.txt\", 'utf-8');\r\nfunction route(src){var url='data/'+src;if (LngMode != \"jp\") url = 'data_' + LngMode + '/' + src;return url;}\r\nfunction protectedCheck(){return require('other');}";
   Game g=new Game("Test","RPG Maker MV",root,"www/index.html");
   String auto=MvLocaleBoot.adapt(g,"auto",source);
   check(auto.contains("LngMode = \"en\";"),"Auto honors the game's valid plain-text language preference");
   check(auto.contains("function protectedCheck(){return require('other');}"),"Unrelated require calls are preserved");
   check(MvLocaleBoot.adapt(g,"fr",source).contains("LngMode = \"fr\";"),"An explicit language selects its actual recognized data folder");
   check(MvLocaleBoot.adapt(g,"zh-TW",source).contains("LngMode = \"tc\";"),"Canonical Traditional Chinese selects the actual tc folder alias");
   check(MvLocaleBoot.adapt(g,"ja",source).contains("LngMode = \"jp\";"),"Japanese root keeps the game-specific jp sentinel");
   check(MvLocaleBoot.adapt(g,"ko",source).contains("LngMode = \"en\";"),"Missing requested folder preserves the valid game preference");
   check(MvLocaleBoot.adapt(g,"auto","var fs = require('fs');").equals("var fs = require('fs');"),"Unknown Node-dependent scripts remain untouched");
   check(Files.readString(new File(root,"lng.txt").toPath()).equals("en"),"Game preference file untouched");
   put(new File(root,"lng.txt"),"../escape");check(MvLocaleBoot.adapt(g,"auto",source).contains("LngMode = \"jp\";"),"Invalid preference safely falls back to real root data");
   if(args.length==1){
    File game=new File(args[0]),manager=new File(game,"www/js/rpg_managers.js");File w=new File(game,"www");
    if(!manager.isFile()){manager=new File(game,"js/rpg_managers.js");w=game;}
    Game actual=new Game("Fixture","RPG Maker MV",game,w.equals(game)?"index.html":"www/index.html");
    String original=Files.readString(manager.toPath());
    String patched=MvLocaleBoot.adapt(actual,"en",original);
    check(!patched.equals(original)&&patched.contains("LngMode = \"en\";")&&patched.contains("var fs = typeof require"),"Exact supplied game managers script selects verified English data without a fake require");
    check(Files.readString(manager.toPath()).equals(original),"Exact supplied manager on disk is unchanged");
   }
  }finally{FilesUtil.remove(root);}
 }
}
