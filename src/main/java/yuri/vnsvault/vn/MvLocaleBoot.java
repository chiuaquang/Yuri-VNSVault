package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;
import org.json.JSONObject;

/** The WebView has no Node filesystem. Adapt only the known, plain-text MV
 * language preference loader; leave every other require and game check alone. */
final class MvLocaleBoot {
 private static final Pattern PREF=Pattern.compile("(?m)^([ \\t]*)var[ \\t]+fs[ \\t]*=[ \\t]*require\\([ \\t]*['\"]fs['\"][ \\t]*\\)[ \\t]*;[ \\t]*\\r?\\n[ \\t]*LngMode[ \\t]*=[ \\t]*fs\\.readFileSync\\([ \\t]*['\"]lng\\.txt['\"][ \\t]*,[ \\t]*['\"]utf-8['\"][ \\t]*\\)[ \\t]*;");
 private static final Pattern ROOT_MODE=Pattern.compile("\\bvar[ \\t]+LngMode[ \\t]*=[ \\t]*['\"]jp['\"][ \\t]*;");
 private static final Pattern ROUTE=Pattern.compile("['\"]data_['\"][ \\t]*\\+[ \\t]*LngMode[ \\t]*\\+[ \\t]*['\"]/['\"]");
 private static boolean validMode(String mode){return mode!=null&&mode.matches("[a-zA-Z0-9_-]{2,40}");}
 private static boolean data(Game g,String mode){
  if(!validMode(mode))return false;
  String folder=mode.equals("jp")?"data":"data_"+mode;
  Game.Probe p=new Game.Probe(g.webRoot());
  return p.file(folder+"/System.json")&&p.file(folder+"/MapInfos.json");
 }
 private static String savedMode(Game g){
  try{
   File root=g.root().getCanonicalFile(),web=g.webRoot().getCanonicalFile(),parent=web.getParentFile();
   for(File base:new File[]{web,parent,root}){
    if(base==null||!base.getPath().equals(root.getPath())&&!base.getPath().startsWith(root.getPath()+File.separator))continue;
    File f=new Game.Probe(base).find("lng.txt");
    if(f==null||!f.isFile()||f.length()>64)continue;
    String mode=new String(java.nio.file.Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8).trim();
    if(data(g,mode))return mode;
   }
  }catch(IOException|SecurityException ignored){}
  return data(g,"jp")?"jp":null;
 }
 static String adapt(Game g,String source,String javascript){
  if(javascript==null||!g.engine.startsWith("RPG Maker M")||!ROOT_MODE.matcher(javascript).find()||!ROUTE.matcher(javascript).find())return javascript;
  Matcher m=PREF.matcher(javascript);
  if(!m.find())return javascript;
  String mode=savedMode(g);
  if(!TranslationLanguage.AUTO.equals(source)){
   if(TranslationCore.hasMvLocalization(g,source)){
    List<File> files=TranslationCore.mvFiles(g,source);
    if(!files.isEmpty()){
     String folder=files.get(0).getParentFile().getName();
     if(folder.toLowerCase(Locale.ROOT).startsWith("data_")){
      String candidate=folder.substring(5);
      if(data(g,candidate))mode=candidate;
     }
    }
   }else if("ja".equals(source)&&data(g,"jp"))mode="jp";
  }
  if(!validMode(mode)||!data(g,mode))return javascript;
  // No general require/polyfill, no filesystem bridge, no original script write.
  // Only a validated language setting from the game or the user's explicit pair.
  return m.replaceFirst(Matcher.quoteReplacement(m.group(1)+"var fs = typeof require === 'function' ? require('fs') : null;\n"+m.group(1)+"LngMode = "+JSONObject.quote(mode)+";"));
 }
}
