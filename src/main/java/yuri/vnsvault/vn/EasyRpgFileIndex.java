package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.Normalizer;
import java.util.*;
import org.json.*;

/** The index format consumed by the official EasyRPG WebAssembly runtime.
 * Build once per launch, with the same Unicode normalization as liblcf.
 * Do not recurse into Yuri backups, saves, hidden or symlink directories.
 */
final class EasyRpgFileIndex {
 private static final int MAX_DEPTH=32, MAX_ENTRIES=150000;
 private static final Set<String> MEDIA=new HashSet<>(Arrays.asList(
  "png","bmp","xyz","wav","mid","midi","mp3","ogg","oga","opus","wma","flac","mod","it","s3m","xm","mpg","avi","mp4","webm","fnt","fon","bdf","ttf","ttc","otf","woff","woff2"));
 private static final Set<String> ROOT_PRIVATE=new HashSet<>(Arrays.asList("translations","save","saves","__macosx","_backup","yuri-backup","rtp"));
 private static final Set<String> RTP_DIRS=new HashSet<>(Arrays.asList("backdrop","battle","battle2","battlecharset","battleweapon","charset","chipset","faceset","gameover","monster","movie","music","panorama","picture","sound","system","system2","title","font"));
 private int entries;
 static final class Result{
  final JSONObject tree;final Map<String,RtpFile> fallback=new HashMap<>();
  Result(JSONObject tree){this.tree=tree;}
  File resource(String path){String normalized=key(path);if(path.startsWith("/")||path.contains("\\")||normalized.contains("../")||normalized.endsWith("/.."))return null;RtpFile found=fallback.get(normalized);return found==null?null:found.checked();}
 }
 private static final class RtpFile{
  final File base,file;
  RtpFile(File base,File file){this.base=base;this.file=file;}
  File checked(){try{if(!base.equals(base.getCanonicalFile())||Files.isSymbolicLink(file.toPath()))return null;File canonical=file.getCanonicalFile();return canonical.isFile()&&canonical.getPath().startsWith(base.getPath()+File.separator)?canonical:null;}catch(IOException|SecurityException e){return null;}}
 }
 static String key(String name){return Normalizer.normalize(name.toLowerCase(Locale.ROOT),Normalizer.Form.NFKC);}
 private static boolean safeKey(String s){return !s.isEmpty()&&!s.equals(".")&&!s.equals("..")&&s.indexOf('/')<0&&s.indexOf('\\')<0&&s.indexOf('\0')<0;}
 static File rootFile(File root,String name)throws IOException{
  File[] fs=root.listFiles();if(fs==null)return null;
  File choice=null;for(File f:fs)if(f.isFile()&&!Files.isSymbolicLink(f.toPath())&&key(f.getName()).equals(key(name))){
   if(f.getName().equals(name))return f;
   if(choice==null||f.getName().compareTo(choice.getName())<0)choice=f;
  }
  return choice;
 }
 static void checkProject(File root)throws IOException{
  checkData(root,"RPG_RT.ldb","LcfDataBase");checkData(root,"RPG_RT.lmt","LcfMapTree");
 }
 private static void checkData(File root,String name,String expected)throws IOException{
  File f=rootFile(root,name);
  if(f==null||!f.canRead())throw new IOException("EasyRPG: thiếu hoặc không đọc được "+name+". Hãy chọn thư mục gốc chứa cả RPG_RT.ldb và RPG_RT.lmt.");
  // Player accepts nonstandard header contents of the correct length, with
  // a warning. Reject only impossible/truncated headers before launching.
  int length=expected.getBytes(StandardCharsets.US_ASCII).length;
  if(f.length()<=length+1)throw new IOException("EasyRPG: "+name+" thiếu dữ liệu hoặc bị hỏng.");
  try(InputStream in=new FileInputStream(f)){if(in.read()!=length)throw new IOException("EasyRPG: định dạng "+name+" không đúng LCF (2000/2003).");}
 }
 static JSONObject build(File root)throws IOException,JSONException{return build(root,null).tree;}
 static Result build(File root,File sharedRtp)throws IOException,JSONException{
  EasyRpgFileIndex b=new EasyRpgFileIndex();Result result=new Result(b.walk(root,0));
  // Emscripten has no external RTP search path. Overlay only known resource
  // directories from a user-supplied RTP folder, keeping game files first.
  File local=rootFileDir(root,"RTP");b.overlay(result,local);
  if(sharedRtp!=null&&!sharedRtp.equals(local))b.overlay(result,sharedRtp);
  return result;
 }
 private static File rootFileDir(File root,String name){
  File[] all=root.listFiles();if(all!=null)for(File f:all)if(f.isDirectory()&&!Files.isSymbolicLink(f.toPath())&&key(f.getName()).equals(key(name)))return f;return null;
 }
 private void overlay(Result result,File rtp)throws IOException,JSONException{
  if(rtp==null||!rtp.isDirectory()||Files.isSymbolicLink(rtp.toPath()))return;File base=rtp.getCanonicalFile();File[] dirs=base.listFiles();if(dirs==null)return;
  Arrays.sort(dirs,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER).thenComparing(File::getName));
  for(File dir:dirs){if(!dir.isDirectory()||Files.isSymbolicLink(dir.toPath())||!RTP_DIRS.contains(key(dir.getName())))continue;
   String lower=key(dir.getName());JSONObject target=result.tree.optJSONObject(lower);
   if(target==null){if(result.tree.has(lower))continue;target=new JSONObject().put("_dirname",dir.getName());result.tree.put(lower,target);}
   mergeRtp(result,target,base,dir,target.optString("_dirname",dir.getName()),0);
  }
 }
 private void mergeRtp(Result result,JSONObject target,File base,File dir,String path,int depth)throws IOException,JSONException{
  if(depth>MAX_DEPTH)throw new IOException("EasyRPG: thư mục RTP lồng quá sâu");
  File[] fs=dir.listFiles();if(fs==null)return;Arrays.sort(fs,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER).thenComparing(File::getName));
  for(File f:fs){TranslationCore.checkInterrupted();String n=f.getName(),lower=key(n);if(!safeKey(lower)||"_dirname".equals(lower)||n.startsWith(".")||Files.isSymbolicLink(f.toPath()))continue;
   if(++entries>MAX_ENTRIES)throw new IOException("EasyRPG: RTP có quá nhiều tệp để lập chỉ mục");
   if(f.isDirectory()){JSONObject child=target.optJSONObject(lower);if(child==null){if(target.has(lower))continue;child=new JSONObject().put("_dirname",n);target.put(lower,child);}mergeRtp(result,child,base,f,path+"/"+child.optString("_dirname",n),depth+1);}
   else if(f.isFile()){
    int dot=lower.lastIndexOf('.');if(dot<=0||!MEDIA.contains(lower.substring(dot+1)))continue;
    String k=lower.substring(0,dot);if(!safeKey(k))continue;boolean added=false;
    if(!target.has(k)){target.put(k,n);added=true;}
    if(!target.has(lower)){target.put(lower,n);added=true;}
    if(added)result.fallback.putIfAbsent(key(path+"/"+n),new RtpFile(base,f));
   }
  }
 }
 private JSONObject walk(File dir,int depth)throws IOException,JSONException{
  if(depth>MAX_DEPTH)throw new IOException("EasyRPG: thư mục game lồng quá sâu");
  TranslationCore.checkInterrupted();
  JSONObject node=new JSONObject();if(depth!=0)node.put("_dirname",dir.getName());
  File[] children=dir.listFiles();if(children==null)throw new IOException("EasyRPG: không đọc được thư mục "+dir.getName());
  // Stable ordering: duplicate extensionless keys choose the same file
  // on every launch rather than depending on directory iteration order.
  Arrays.sort(children,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER).thenComparing(File::getName));
  for(File f:children){TranslationCore.checkInterrupted();String n=f.getName(),lower=key(n);
   if(!safeKey(lower)||"_dirname".equals(lower)||n.startsWith(".")||Files.isSymbolicLink(f.toPath()))continue;
   boolean directory=f.isDirectory();if(directory&&depth==0&&ROOT_PRIVATE.contains(lower))continue;
   if(!directory&&!f.isFile())continue;
   if(++entries>MAX_ENTRIES)throw new IOException("EasyRPG: thư mục game có quá nhiều tệp để lập chỉ mục");
   if(directory){
    if(!node.has(lower))node.put(lower,walk(f,depth+1));
   }else{
    int dot=lower.lastIndexOf('.');String ext=dot>0?lower.substring(dot+1):"";
    // Keep the original extension in the URL and strip it only from asset
    // lookup keys. Fonts and tracker audio are among Player's supported files.
    String k=dot>0&&MEDIA.contains(ext)?lower.substring(0,dot):lower;
    if(!safeKey(k))continue;
    if(!node.has(k))node.put(k,n);
    // Also register the exact name to support explicitly suffixed requests.
    if(!lower.equals(k)&&!node.has(lower))node.put(lower,n);
   }
  }
  return node;
 }
}
