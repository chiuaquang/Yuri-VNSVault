package yuri.vnsvault.shared;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Shared, non-executing runtime detection and selection for the launcher and companion. */
public final class RenpyRuntimeVersion {
 private RenpyRuntimeVersion(){}
 public static final String[] VERSIONS={"7.3.5","7.4.11","7.5.3","7.7.1","7.8.4","8.0.3","8.1.3","8.2.3","8.3.3","8.3.4","8.3.7","8.4.1","8.5.0","8.5.3"};
 // Ren'Py's script_version.txt is the version used for script compatibility,
 // not necessarily the executable engine that shipped with a game. Prefer
 // explicit engine metadata (e.g. an 8.2.3 distribution can retain a 7.4.5
 // script version after an engine upgrade).
 private static final String V="([678])\\.(\\d{1,3})\\.(\\d{1,3})(?=\\.|[\\s'\"]|$)";
 private static final String T="(?:\\(|\\[)\\s*([678])\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})(?=\\s*[,\\)\\]])";
 private static final Pattern ENGINE_STRING=Pattern.compile("(?m)^\\s*(?:version|version_only|version_string|__version__)\\s*=\\s*['\"](?:Ren'Py\\s+)?"+V);
 private static final Pattern ENGINE_TUPLE=Pattern.compile("(?m)^\\s*(?:version|version_tuple|version_info)\\s*=\\s*"+T);
 private static final Pattern SCRIPT_TUPLE=Pattern.compile("(?m)^\\s*(?:(?:script_version|version)\\s*=\\s*)?"+T);
 private static final Pattern SCRIPT_STRING=Pattern.compile("(?m)^\\s*(?:(?:script_version|version)\\s*=\\s*)?['\"]?"+V);
 private static String versionMatch(String data,Pattern... patterns) {
  for(Pattern p:patterns){Matcher m=p.matcher(data);if(m.find())return m.group(1)+"."+m.group(2)+"."+m.group(3);}
  return "";
 }
 private static String readVersionFile(File root,String relative){
  File f=new File(root,relative);if(!f.isFile()||f.length()>256*1024)return "";
  try(FileInputStream in=new FileInputStream(f)){
   byte[] b=new byte[(int)f.length()];int pos=0,n;while(pos<b.length&&(n=in.read(b,pos,b.length-pos))>0)pos+=n;
   return new String(b,0,pos,java.nio.charset.StandardCharsets.UTF_8).replace("\uFEFF","");
  }catch(IOException|SecurityException ignored){return "";}
 }
 public static String engineVersion(File root){
  for(String rel:new String[]{"renpy/vc_version.py","renpy/version.py","renpy/__init__.py"}){
   String found=versionMatch(readVersionFile(root,rel),ENGINE_STRING,ENGINE_TUPLE);
   if(!found.isEmpty())return found;
  }
  return "";
 }
 public static String scriptVersion(File root){return versionMatch(readVersionFile(root,"game/script_version.txt"),SCRIPT_TUPLE,SCRIPT_STRING);}
 public static String detect(File root){
  String engine=engineVersion(root);return engine.isEmpty()?scriptVersion(root):engine;
 }
 public static String select(String wanted){
  if(wanted==null||wanted.isEmpty())return "8.5.3";
  if(Arrays.asList(VERSIONS).contains(wanted))return wanted;
  String[] p=wanted.split("\\.");if(p.length<2)return null;
  String best=null;int latest=-1;for(String v:VERSIONS)if(v.startsWith(p[0]+"."+p[1]+".")){
   int patch=Integer.parseInt(v.substring(v.lastIndexOf('.')+1));if(patch>latest){latest=patch;best=v;}
  }
  return best;
 }
 public static boolean splitLegacy(String version){return "7.3.5".equals(version);}
 public static String override(String requested){
  return requested!=null&&Arrays.asList(VERSIONS).contains(requested)?requested:"";
 }
 public static String resolve(File root,String requested){
  String forced=override(requested);
  if(!forced.isEmpty())return forced;
  String version=detect(root);
  return version.isEmpty()?null:select(version);
 }
}
