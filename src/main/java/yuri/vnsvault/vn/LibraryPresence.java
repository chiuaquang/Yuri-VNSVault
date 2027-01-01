package yuri.vnsvault.vn;

import android.content.Context;
import android.os.Build;
import android.os.Environment;
import android.os.storage.StorageManager;
import android.os.storage.StorageVolume;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;

/** A missing library target is not the same as temporarily inaccessible storage.
 * Only probe the game's registered path; never scan game assets or delete files. */
final class LibraryPresence {
 private LibraryPresence(){}

 static final class Target {
  final String id,path,engine,entry,asar;
  final File file;
  Target(Game g){
   id=g.id;path=g.path;engine=g.engine;entry=g.entry;asar=g.asar;
   File selected=null;
   if(path!=null&&!path.isEmpty()){
    File root=new File(path);
    if(root.isAbsolute()){
     if(g.embeddedExe())selected=child(root,entry);
     else if(g.packedAsar())selected=child(root,asar);
     else if((Game.GODOT.equals(engine)||Game.GODOT3.equals(engine)||Game.GODOT47.equals(engine))&&entry.toLowerCase(Locale.ROOT).endsWith(".pck"))selected=child(root,entry);
     else selected=root;
    }
   }
   file=selected;
  }
  boolean matches(Game g){return g!=null&&id.equals(g.id)&&Objects.equals(path,g.path)&&Objects.equals(engine,g.engine)&&Objects.equals(entry,g.entry)&&Objects.equals(asar,g.asar);}
 }
 private static File child(File root,String name){
  if(name==null||name.isEmpty()||new File(name).isAbsolute()||name.indexOf('\\')>=0)return null;
  for(String part:name.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals(".."))return null;
  return new File(root,name);
 }

 static final class Root {
  final Path path;
  final boolean publicVolume;
  Root(File directory,boolean publicVolume){path=directory.toPath().toAbsolutePath().normalize();this.publicVolume=publicVolume;}
 }
 static List<Root> availableRoots(Context c, boolean sharedAccess){
  ArrayList<Root> roots=new ArrayList<>();
  add(roots,c.getFilesDir(),false);
  try{
   File[] privateExternal=c.getExternalFilesDirs(null);
   if(privateExternal!=null)for(File f:privateExternal)if(mounted(f))add(roots,f,false);
  }catch(RuntimeException ignored){}
  if(sharedAccess){
   try{File primary=Environment.getExternalStorageDirectory();if(mounted(primary))add(roots,primary,true);}catch(RuntimeException ignored){}
   if(Build.VERSION.SDK_INT>=30)try{
    StorageManager manager=c.getSystemService(StorageManager.class);
    if(manager!=null)for(StorageVolume v:manager.getStorageVolumes()){
     File d=v.getDirectory();
     if(d!=null&&mountedState(v.getState())&&mounted(d))add(roots,d,true);
    }
   }catch(RuntimeException ignored){}
  }
  return roots;
 }
 private static boolean mountedState(String state){return Environment.MEDIA_MOUNTED.equals(state)||Environment.MEDIA_MOUNTED_READ_ONLY.equals(state);}
 private static boolean mounted(File f){try{return f!=null&&mountedState(Environment.getExternalStorageState(f));}catch(RuntimeException e){return false;}}
 private static void add(List<Root> roots,File directory,boolean publicVolume){
  if(directory==null)return;
  try{
   roots.add(new Root(directory,publicVolume));
   File canonical=directory.getCanonicalFile();
   if(!canonical.equals(directory.getAbsoluteFile()))roots.add(new Root(canonical,publicVolume));
  }catch(IOException|RuntimeException ignored){}
 }

 static boolean confirmedAbsent(Target target,List<Root> roots){
  if(target.file==null)return false;
  try{
   Path raw=target.file.toPath().toAbsolutePath(),p=raw.normalize();
   if(!raw.equals(p))return false;
   for(Root root:roots){
    if(p.equals(root.path)||!p.startsWith(root.path))continue;
    Path relative=root.path.relativize(p);
    // All-files permission still does not let us inspect other apps' Android/data or obb.
    if(root.publicVolume&&relative.getName(0).toString().equalsIgnoreCase("Android"))continue;
    if(absentBelow(root.path,relative))return true;
   }
  }catch(RuntimeException ignored){}
  return false;
 }
 private static boolean absentBelow(Path root,Path relative){
  try {
   // A mount root or trusted app directory must itself be present and readable.
   BasicFileAttributes base=attributes(root);
   if(!base.isDirectory()||!Files.isReadable(root))return false;
   Path parent=root;
   for(Path name:relative){
    Path next=parent.resolve(name);
    try{
     BasicFileAttributes a=attributes(next);
     if(a.isSymbolicLink())return false;
     if(!a.isDirectory()&&!next.equals(root.resolve(relative)))return false;
     if(!next.equals(root.resolve(relative))&&!Files.isReadable(next))return false;
    }catch(NoSuchFileException absent){
     // Only a successful enumeration of the existing readable parent plus
     // another actual ENOENT can prove absence. Never interpret EACCES, EIO,
     // an unreadable directory or failed listing as a deletion.
     if(!Files.isReadable(parent))return false;
     String[] names=parent.toFile().list();
     if(names==null)return false;
     for(String visible:names)if(visible.equalsIgnoreCase(name.toString()))return false;
     try{attributes(next);return false;}catch(NoSuchFileException confirmed){return true;}
    }
    parent=next;
   }
  }catch(IOException|RuntimeException unavailable){return false;}
  return false;
 }
 private static BasicFileAttributes attributes(Path path)throws IOException{
  return Files.readAttributes(path,BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
 }
}
