package yuri.vnsvault.shared;
import java.io.*;
import java.util.*;
import java.util.regex.*;

/** Shared, non-executing runtime detection and selection for the launcher and companion. */
public final class RenpyRuntimeVersion {
 private RenpyRuntimeVersion(){}
 public static final String[] VERSIONS={"7.3.5","7.4.11","7.5.3","7.6.3","7.7.1","7.7.3","7.8.4","7.8.7","8.0.3","8.1.3","8.2.3","8.3.3","8.3.4","8.3.7","8.4.1","8.5.0","8.5.3"};
 // Ren'Py's script_version.txt is the version used for script compatibility,
 // not necessarily the executable engine that shipped with a game. Prefer
 // explicit engine metadata (e.g. an 8.2.3 distribution can retain a 7.4.5
 // script version after an engine upgrade).
 private static final String V="([678])\\.(\\d{1,3})\\.(\\d{1,3})(?=\\.|[\\s'\"]|$)";
 private static final String T="(?:\\(|\\[)\\s*([678])\\s*,\\s*(\\d{1,3})\\s*,\\s*(\\d{1,3})(?=\\s*[,\\)\\]])";
 private static final Pattern ENGINE_STRING=Pattern.compile("(?m)^\\s*(?:version|version_only|version_string|__version__)\\s*=\\s*(?:[uU][rR]?|[rR][uU]?)?['\"](?:Ren'Py\\s+)?"+V);
 private static final Pattern ENGINE_TUPLE=Pattern.compile("(?m)^\\s*(?:version|version_tuple|version_info)\\s*=\\s*"+T);
 private static final Pattern SCRIPT_TUPLE=Pattern.compile("(?m)^\\s*(?:(?:script_version|version)\\s*=\\s*)?"+T);
 private static final Pattern SCRIPT_STRING=Pattern.compile("(?m)^\\s*(?:(?:script_version|version)\\s*=\\s*)?(?:(?:[uU][rR]?|[rR][uU]?)?['\"])?"+V);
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
 public static String scriptVersion(File root){
  String plain=versionMatch(readVersionFile(root,"game/script_version.txt"),SCRIPT_TUPLE,SCRIPT_STRING);
  if(!plain.isEmpty())return plain;
  String source=readVersionFile(root,"game/script_version.rpy");
  // Read a literal declaration only; never run or deserialize game scripts.
  return versionMatch(source,Pattern.compile("(?m)^\\s*(?:define\\s+|\\$\\s*)?(?:config\\.)?script_version\\s*=\\s*"+T),
   Pattern.compile("(?m)^\\s*(?:define\\s+|\\$\\s*)?(?:config\\.)?script_version\\s*=\\s*['\"]"+V),
   Pattern.compile("(?m)^\\s*(?:\\$\\s*)?renpy\\.(?:set_script_version|_set_script_version)\\s*\\(\\s*"+T));
 }
 /** A Python runtime directory is family evidence only, not an engine version.
  * Do not infer a family from RPYC or from an arbitrary game filename. */
 public static int pythonFamily(File root){
  File lib=new File(root,"lib");File[] entries=lib.listFiles();if(entries==null)return 0;
  boolean py2=false,py3=false;
  for(File f:entries){if(!f.isDirectory())continue;String name=f.getName().toLowerCase(Locale.ROOT);
   if(name.equals("pythonlib2.7")||name.startsWith("py2-"))py2=true;
   if(name.matches("pythonlib3(?:\\.\\d+)?")||name.startsWith("py3-"))py3=true;
  }
  return py2==py3?0:py2?7:8;
 }
 public static String autoVersion(File root,String engine,String script){
  if((engine!=null&&!engine.isEmpty())||(script!=null&&!script.isEmpty()))return selectAuto(engine,script);
  int family=pythonFamily(root);
  return family==7?"7.8.7":family==8?"8.5.3":null;
 }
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
 /** The shipped engine takes precedence over an old script marker.
  * Prefer an exact engine, then a bundled patch from the same minor line.
  * Never silently jump from Python 2 to Python 3 or guess an unknown branch. */
 public static String selectAuto(String engine,String script){
  String evidence=engine!=null&&!engine.isEmpty()?engine:script;
  if(evidence==null||evidence.isEmpty())return null;
  return select(evidence);
 }
 public static boolean isCompatibilityFallback(String engine,String script){
  String evidence=engine!=null&&!engine.isEmpty()?engine:script;
  String chosen=selectAuto(engine,script);return evidence!=null&&chosen!=null&&!chosen.equals(evidence);
 }
 public static boolean splitLegacy(String version){return "7.3.5".equals(version);}
 public static String override(String requested){
  return requested!=null&&Arrays.asList(VERSIONS).contains(requested)?requested:"";
 }
 public static String resolve(File root,String requested){
  String forced=override(requested);
  if(!forced.isEmpty())return forced;
  return autoVersion(root,engineVersion(root),scriptVersion(root));
 }
}
