package yuri.vnsvault.godot47;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;

/** The launch process independently verifies, but never rewrites, the staged private cache. */
final class LaunchPlan {
 final File packs,main,user;
 private LaunchPlan(File packs,File main,File user){this.packs=packs;this.main=main;this.user=user;}
 static LaunchPlan open(File filesDir,String id,String fp,String name)throws IOException {
  if(id==null||!validId(id)||fp==null||!fp.matches("[0-9a-f]{64}")||!GodotPck.validName(name))throw new IOException("INVALID_SESSION");
  File game=below(below(filesDir.getCanonicalFile(),"games"),id);
  File packs=below(below(game,"packs"),fp),main=below(packs,name),user=below(game,"userdata");
  if(!packs.isDirectory()||!user.isDirectory()||!main.isFile()||!main.canRead())throw new IOException("CACHE_MISSING");
  if(!GodotPck.inspect47(main).project)throw new IOException("MAIN_PCK_INVALID");
  return new LaunchPlan(packs,main,user);
 }
 private static boolean validId(String id){try{return UUID.fromString(id).toString().equals(id);}catch(IllegalArgumentException e){return false;}}
 private static File below(File root,String name)throws IOException{
  File f=new File(root,name);if(!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile()))throw new IOException("CACHE_PATH_INVALID");return f;
 }
 List<String> command(){return Arrays.asList("--path",packs.getAbsolutePath(),"--main-pack",main.getAbsolutePath(),"--fullscreen");}
}
