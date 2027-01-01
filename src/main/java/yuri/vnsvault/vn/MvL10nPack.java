package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.*;
import org.json.*;

/** Sparse language packs used by L10nMV-like MV games. These are string/choice
 * overlays, not replacement RPG Maker map objects. Never translate event IDs,
 * page indices, filenames, plugin parameters or dictionary lookup keys. */
final class MvL10nPack {
 private MvL10nPack(){}
 static final Pattern AUX=Pattern.compile("(save_titles|characters)_([a-zA-Z0-9_-]{2,40})\\.json");
 static boolean clean(File f,File parent)throws IOException{
  return !Files.isSymbolicLink(f.toPath())&&f.getCanonicalFile().getParentFile().equals(parent.getCanonicalFile());
 }
 static String language(String folder){return TranslationCore.mvDataLanguage("data_"+folder);}
 static boolean numeric(String key){return key!=null&&key.matches("[0-9]{1,9}");}
 static boolean packDir(File dir){
  try{
   if(!dir.isDirectory()||language(dir.getName()).isEmpty()||!clean(dir,dir.getParentFile()))return false;
   File system=new File(dir,"System.json");if(!system.isFile()||!clean(system,dir))return false;
   if(!(TranslationCore.json(system) instanceof JSONObject))return false;
   File common=new File(dir,"CommonEvents.json");
   if(common.isFile()&&clean(common,dir)){
    Object x=TranslationCore.json(common);
    if(x instanceof JSONObject&&sparse((JSONObject)x,false))return true;
   }
   File[] files=dir.listFiles();if(files!=null)for(File f:files){
    TranslationCore.checkInterrupted();
    if(f.getName().matches("Map[0-9]+\\.json")&&f.isFile()&&clean(f,dir)){
     Object x=TranslationCore.json(f);if(x instanceof JSONObject&&sparse((JSONObject)x,true))return true;
    }
   }
  }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){}
  return false;
 }
 static boolean slots(JSONArray a){
  if(a==null)return false;
  for(int i=0;i<a.length();i++){
   Object x=a.opt(i);if(x==null||x==JSONObject.NULL||x instanceof String)continue;
   if(!(x instanceof JSONArray))return false;
   JSONArray choice=(JSONArray)x;for(int j=0;j<choice.length();j++)if(!(choice.opt(j) instanceof String))return false;
  }return true;
 }
 static boolean pages(Object x){
  if(x instanceof JSONArray){JSONArray a=(JSONArray)x;for(int i=0;i<a.length();i++){Object p=a.opt(i);if(p==JSONObject.NULL||p==null)continue;if(!(p instanceof JSONArray)||!slots((JSONArray)p))return false;}return true;}
  if(x instanceof JSONObject){JSONObject p=(JSONObject)x;for(Iterator<String> it=p.keys();it.hasNext();){String k=it.next();if(!numeric(k)||!slots(p.optJSONArray(k)))return false;}return true;}
  return false;
 }
 static boolean sparse(JSONObject data,boolean map){
  if(data.length()==0)return false;
  for(Iterator<String> it=data.keys();it.hasNext();){String k=it.next();if(!numeric(k)||!(map?pages(data.opt(k)):slots(data.optJSONArray(k))))return false;}return true;
 }
 static List<File> directories(File web){
  ArrayList<File> dirs=new ArrayList<>();
  try{
   File lang=new File(web,"lang");if(!lang.isDirectory()||!clean(lang,web))return dirs;
   File[] all=lang.listFiles();if(all==null)return dirs;
   Arrays.sort(all,Comparator.comparing(File::getName));for(File d:all){TranslationCore.checkInterrupted();if(packDir(d))dirs.add(d);}
  }catch(IOException ignored){}
  return dirs;
 }
 static boolean hasLanguage(File web,String source){for(File dir:directories(web))if(source.equals(language(dir.getName())))return true;return false;}
 static boolean isPackFile(File f){
  File parent=f.getParentFile();
  return parent!=null&&parent.getParentFile()!=null&&parent.getParentFile().getName().equalsIgnoreCase("lang")&&!language(parent.getName()).isEmpty();
 }
 static String context(File f){return "lang/"+f.getParentFile().getName()+"/"+f.getName();}
 static void translateSlots(JSONArray a,String path,TranslationCore.Mapper m)throws JSONException{
  for(int i=0;i<a.length();i++){
   TranslationCore.checkInterrupted();Object v=a.opt(i);String p=path+"/slot/"+i;
   if(v instanceof String)change(a,i,p,m);
   else if(v instanceof JSONArray){JSONArray c=(JSONArray)v;for(int j=0;j<c.length();j++)change(c,j,p+"/choice/"+j,m);}
  }
 }
 static void change(JSONArray a,int i,String path,TranslationCore.Mapper m)throws JSONException{
  String t=a.optString(i);if(TranslationCore.safeSource(t,path)){String out=m.map(t,path);if(TranslationCore.valid(t,out))a.put(i,out);}
 }
 static boolean visit(File f,Object data,TranslationCore.Mapper m)throws Exception{
  if(isPackFile(f)&&!"N_Localize.json".equals(f.getName())){
   String n=f.getName(),p=context(f);
   if("CommonEvents.json".equals(n)||n.matches("Map[0-9]+\\.json")){
    boolean map=!n.equals("CommonEvents.json");
    // Some language directories contain full stock databases instead;
    // don't interpret those as sparse overlays.
    if(data instanceof JSONArray||data instanceof JSONObject&&((JSONObject)data).has("events"))return false;
    if(!(data instanceof JSONObject)||!sparse((JSONObject)data,map))throw new IOException("Sai cấu trúc bản vá L10n: "+n);
    JSONObject obj=(JSONObject)data;
    for(Iterator<String> it=obj.keys();it.hasNext();){String id=it.next();String ep=p+"/overlay/"+id;Object item=obj.get(id);
     if(!map)translateSlots((JSONArray)item,ep,m);
     else if(item instanceof JSONArray){JSONArray a=(JSONArray)item;for(int i=0;i<a.length();i++){JSONArray slots=a.optJSONArray(i);if(slots!=null)translateSlots(slots,ep+"/page/"+i,m);}}
     else {JSONObject pages=(JSONObject)item;for(Iterator<String> jt=pages.keys();jt.hasNext();){String page=jt.next();translateSlots(pages.getJSONArray(page),ep+"/page/"+page,m);}}
    }return true;
   }
   // Standard sparse database rows use the same narrow display-field walker.
   TranslationCore.visit(data,n,(t,c)->m.map(t,"lang/"+f.getParentFile().getName()+"/"+c),false);return true;
  }
  if(f.getParentFile()!=null&&f.getParentFile().getName().equalsIgnoreCase("lang")&&AUX.matcher(f.getName()).matches()){
   if(!(data instanceof JSONObject)||!stringTable((JSONObject)data))throw new IOException("Sai bảng nhãn L10n "+f.getName());
   JSONObject o=(JSONObject)data;for(Iterator<String> it=o.keys();it.hasNext();){
    TranslationCore.checkInterrupted();String k=it.next(),t=o.getString(k),p="lang/"+f.getName()+"/value/"+keyId(k);
    if(TranslationCore.safeSource(t,p)){String out=m.map(t,p);if(TranslationCore.valid(t,out))o.put(k,out);}
   }return true;
  }
  return false;
 }
 static String keyId(String k){try{byte[] b=MessageDigest.getInstance("SHA-256").digest(k.getBytes(StandardCharsets.UTF_8));StringBuilder s=new StringBuilder(64);for(byte x:b)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();}catch(java.security.NoSuchAlgorithmException impossible){throw new AssertionError(impossible);}}
 static boolean stringTable(JSONObject o){for(Iterator<String> it=o.keys();it.hasNext();)if(!(o.opt(it.next()) instanceof String))return false;return o.length()>0;}
 static List<File> auxiliary(File web,Set<String> languages,List<String> errors){
  ArrayList<File> out=new ArrayList<>();
  try{
   File dir=new File(web,"lang");if(!dir.isDirectory()||!clean(dir,web))return out;
   File[] fs=dir.listFiles();if(fs==null)return out;Arrays.sort(fs,Comparator.comparing(File::getName));
   for(File f:fs){
    TranslationCore.checkInterrupted();Matcher a=AUX.matcher(f.getName());if(!a.matches()||!languages.contains(language(a.group(2)))||!f.isFile()||!clean(f,dir))continue;
    try{Object j=TranslationCore.json(f);if(j instanceof JSONObject&&stringTable((JSONObject)j))out.add(f);else if(errors!=null)errors.add(f.getName()+": bảng gốc không hợp lệ, đã giữ nguyên");}
    catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ex){if(errors!=null)errors.add(f.getName()+": JSON gốc không hợp lệ, đã giữ nguyên");}
   }
  }catch(IOException ignored){}
  return out;
 }
 static List<File> files(File web,String source,List<String> errors){
  ArrayList<File> out=new ArrayList<>();Set<String> languages=new LinkedHashSet<>();
  for(File dir:directories(web)){
   String lang=language(dir.getName());if(!"auto".equals(source)&&!source.equals(lang))continue;
   languages.add(lang);out.addAll(TranslationCore.mvFolderFiles(dir));
  }
  if(!languages.isEmpty())out.addAll(auxiliary(web,languages,errors));return out;
 }
 /** Only a verified enabled L10nMV plugin's own config boundary can be
  * adjusted for an explicit selected source; Auto uses the game's preference. */
 static JSONObject plugin(Game g,String name)throws Exception{
  File web=g.webRoot().getCanonicalFile(),f=new File(web,"js/plugins.js");
  if(!f.isFile()||f.length()>1024*1024||Files.isSymbolicLink(f.toPath())||!f.getCanonicalPath().startsWith(web.getPath()+File.separator))return null;
  String raw=TranslationCore.read(f);
  Matcher a=Pattern.compile("(?s)\\bvar\\s+\\$plugins\\s*=\\s*").matcher(raw);if(!a.find())return null;
  JSONTokener t=new JSONTokener(raw.substring(a.end()));Object parsed=t.nextValue();if(!(parsed instanceof JSONArray))return null;
  JSONArray list=(JSONArray)parsed;
  for(int i=0;i<list.length();i++){JSONObject row=list.optJSONObject(i);if(row!=null&&name.equals(row.optString("name"))&&row.optBoolean("status"))return row.optJSONObject("parameters");}
  return null;
 }
 static boolean contract(String js){
  return js!=null&&js.contains("L10nMV.LoadL10nDataFile")&&js.contains("L10nMV.ApplyToEventList")&&js.contains("L10nMV.MergeMapEventsData")&&js.contains("L10nMV.MergeCommonEventsData")&&js.contains("L10nMV.ApplyFromConfig")&&js.contains("L10nMV.Initialize();")&&js.contains("L10nMV.LANG_ROOT=\"./lang/\"");
 }
 static boolean optionalProbes(Game g){
  if(g==null||!"RPG Maker MV".equals(g.engine))return false;
  try{
   JSONObject cfg=plugin(g,"L10nMV");if(cfg==null||"true".equalsIgnoreCase(cfg.optString("strict")))return false;
   File web=g.webRoot().getCanonicalFile(),f=new File(web,"js/plugins/L10nMV.js");
   return f.isFile()&&f.length()<=512*1024&&!Files.isSymbolicLink(f.toPath())&&f.getCanonicalPath().startsWith(web.getPath()+File.separator)&&contract(TranslationCore.read(f));
  }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){return false;}
 }
 static String adapt(Game g,String source,String js){
  if("auto".equals(source)||!contract(js))return js;
  try{
   JSONObject cfg=plugin(g,"L10nMV");if(cfg==null)return js;
   String project=cfg.optString("lang"),code=null;
   if(source.equals(language(project))&&project.matches("[a-zA-Z0-9_-]{2,40}"))code=project;
   else for(File dir:directories(g.webRoot().getCanonicalFile()))if(source.equals(language(dir.getName()))){code=dir.getName();break;}
   if(code==null)return js;
   String specified=cfg.optString("specified-languages");if(!specified.isEmpty()&&!code.equals(project)){
    JSONArray allowed=new JSONArray(specified);boolean found=false;for(int i=0;i<allowed.length();i++)if(code.equals(allowed.optString(i)))found=true;
    if(allowed.length()>0&&!found&&!code.equals(cfg.optString("global-lang")))return js;
   }
   String marker="L10nMV.Initialize();";int at=js.indexOf(marker);if(at<0||js.indexOf(marker,at+marker.length())>=0)return js;
   String injection=";(function(){var apply=L10nMV.ApplyFromConfig;L10nMV.ApplyFromConfig=function(config){var next=Object.assign({},config||{});next.L10nMV=Object.assign({},next.L10nMV||{},{LocalLanguage:"+JSONObject.quote(code)+"});return apply.call(this,next);};})();\n";
   return js.substring(0,at)+injection+js.substring(at);
  }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){return js;}
 }
}
