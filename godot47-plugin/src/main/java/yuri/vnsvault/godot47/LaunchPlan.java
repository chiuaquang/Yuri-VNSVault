package yuri.vnsvault.godot47;
import java.io.*;
import android.net.Uri;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;

/** The launch process independently verifies, but never rewrites, the staged private cache. */
final class LaunchPlan {
 final File packs,main,user;
 final DirectLaunchInput direct;
 final Uri alias;
 private LaunchPlan(File packs,File main,File user,DirectLaunchInput direct,Uri alias){this.packs=packs;this.main=main;this.user=user;this.direct=direct;this.alias=alias;}
 static LaunchPlan open(File filesDir,String id,String fp,String name)throws IOException {
  if(id==null||!validId(id)||fp==null||!fp.matches("[0-9a-f]{64}")||!GodotPck.validName(name))throw new IOException("INVALID_SESSION");
  File game=below(below(filesDir.getCanonicalFile(),"games"),id);
  File packs=below(below(game,"packs"),fp),main=below(packs,name),user=below(game,"userdata");
  if(!packs.isDirectory()||!user.isDirectory()||!main.isFile()||!main.canRead())throw new IOException("CACHE_MISSING");
  if(!GodotPck.inspect47(main).project)throw new IOException("MAIN_PCK_INVALID");
  return new LaunchPlan(packs,main,user,null,null);
 }
 static LaunchPlan openDirect(File filesDir,DirectLaunchInput in)throws IOException{
  File games=below(filesDir.getCanonicalFile(),"games");mkdir(games);
  File game=below(games,in.id);mkdir(game);
  File direct=below(game,"direct");mkdir(direct);
  File work=below(direct,in.fingerprint);mkdir(work);
  File user=below(game,"userdata");mkdir(user);
  return new LaunchPlan(work,null,user,in,DirectPackSession.newAlias(in.name));
 }
 private static void mkdir(File f)throws IOException{if(!f.isDirectory()&&!f.mkdirs())throw new IOException("DIRECT_PRIVATE_DIR_UNAVAILABLE");}
 private static boolean validId(String id){try{return UUID.fromString(id).toString().equals(id);}catch(IllegalArgumentException e){return false;}}
 private static File below(File root,String name)throws IOException{
  File f=new File(root,name);if(!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile()))throw new IOException("CACHE_PATH_INVALID");return f;
 }
 String mainPath(){return direct==null?main.getAbsolutePath():alias.toString();}
 List<String> command(){return Arrays.asList("--path",packs.getAbsolutePath(),"--main-pack",mainPath(),"--fullscreen");}
}
