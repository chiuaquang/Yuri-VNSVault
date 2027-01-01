package yuri.vnsvault.shared;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.zip.*;
/** App-owned nearby mirror; native private state remains authoritative. No silent
 * adoption of existing folders or overwrite of externally modified copies. */
public final class GodotNearbyMirror {
 public static final String FOLDER="Yuri Saves";
 private static final String OWNER=".yuri-owner-v1";
 private static final long MAX_FILE=128L*1024*1024,MAX_TOTAL=512L*1024*1024;
 private GodotNearbyMirror(){}
 private static File child(File base,String name)throws IOException{File f=new File(base,name);if(!base.equals(f.getParentFile())||!f.getCanonicalFile().equals(f)||Files.isSymbolicLink(f.toPath()))throw new IOException("UNSAFE_PATH");return f;}
 private static void mkdir(File f)throws IOException{if(!f.isDirectory()&&!f.mkdir())throw new IOException("MIRROR_UNAVAILABLE");}
 private static String readSmall(File f,int max)throws IOException{
  if(!f.isFile()||f.length()>max||Files.isSymbolicLink(f.toPath()))throw new IOException("MIRROR_OWNER");byte[] b=new byte[(int)f.length()];try(DataInputStream in=new DataInputStream(Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS))){in.readFully(b);if(in.read()!=-1)throw new IOException("MIRROR_OWNER");}return new String(b,java.nio.charset.StandardCharsets.US_ASCII);
 }
 public static synchronized File prepare(File game,String id)throws IOException{
  if(!GodotSaveArchive.validId(id))throw new IOException("INVALID_GAME");File root=game.getCanonicalFile();if(!root.isDirectory()||!root.canWrite())throw new IOException("MIRROR_UNAVAILABLE");
  File mirror=child(root,FOLDER),owner=child(mirror,OWNER);boolean created=false;
  if(!mirror.exists()){if(!mirror.mkdir())throw new IOException("MIRROR_UNAVAILABLE");created=true;}
  if(created){try(OutputStream out=Files.newOutputStream(owner.toPath(),StandardOpenOption.CREATE_NEW,StandardOpenOption.WRITE)){out.write((id+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));}}
  if(!mirror.isDirectory()||!readSmall(owner,80).equals(id+"\n"))throw new IOException("MIRROR_OWNER");return mirror;
 }
 public static File existing(File game,String id)throws IOException{File root=game.getCanonicalFile(),mirror=child(root,FOLDER);if(!mirror.isDirectory()||!readSmall(child(mirror,OWNER),80).equals(id+"\n"))throw new IOException("MIRROR_OWNER");return mirror;}
 private static String scopeDir(String scope)throws IOException{if("USERDATA".equals(scope))return "userdata";if("PACK_ADJACENT".equals(scope))return "pack-adjacent";throw new IOException("INVALID_SCOPE");}
 private static File descend(File root,String rel,boolean create)throws IOException{if(!GodotSaveArchive.savePath(rel))throw new IOException("INVALID_SAVE");String[] parts=rel.split("/");File cur=root;for(int i=0;i<parts.length;i++){cur=child(cur,parts[i]);if(create&&i<parts.length-1)mkdir(cur);}return cur;}
 private static MessageDigest sha()throws IOException{try{return MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new IOException(e);}}
 private static String hex(byte[] b){StringBuilder s=new StringBuilder();for(byte v:b)s.append(String.format(Locale.ROOT,"%02x",v&255));return s.toString();}
 private static String digest(File f)throws IOException{if(!f.isFile()||f.length()>MAX_FILE||Files.isSymbolicLink(f.toPath()))throw new IOException("MIRROR_CONFLICT");MessageDigest d=sha();try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}return hex(d.digest());}
 public static String key(String scope,String rel)throws IOException{return hex(sha().digest((scope+"/"+rel).getBytes(java.nio.charset.StandardCharsets.UTF_8)));}
 public static final class Written {public final String hash;public final long bytes;Written(String h,long b){hash=h;bytes=b;}}
 /** previousDigest is the main app's private ledger, never from game files. */
 public static synchronized Written write(File mirror,String scope,String rel,InputStream in,long length,String previousDigest)throws IOException{
  if(length<0||length>MAX_FILE)throw new IOException("MIRROR_LIMIT");File base=child(mirror,scopeDir(scope));mkdir(base);File out=descend(base,rel,true);
  if(out.exists()&&(previousDigest==null||!previousDigest.matches("[0-9a-f]{64}")||!previousDigest.equals(digest(out))))throw new IOException("MIRROR_CONFLICT");
  File tmp=File.createTempFile(".yuri-writing-",".tmp",out.getParentFile());boolean moved=false;MessageDigest d=sha();long total=0;
  try{
   try(FileOutputStream w=new FileOutputStream(tmp)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if(n>length-total)throw new IOException("SAVE_CHANGED");w.write(b,0,n);d.update(b,0,n);total+=n;}w.getFD().sync();}
   if(total!=length)throw new IOException("SAVE_CHANGED");String hash=hex(d.digest());
   if(out.exists()){
    if(previousDigest==null||!previousDigest.equals(digest(out)))throw new IOException("MIRROR_CONFLICT");
    if(hash.equals(previousDigest))return new Written(hash,total);
    Files.move(tmp.toPath(),out.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
   }else Files.move(tmp.toPath(),out.toPath()); // never request replacement for a new file
   moved=true;return new Written(hash,total);
  }finally{if(!moved)tmp.delete();}
 }
 /** Only recognized standard user:// files are restorable by current bridge. */
 public static synchronized GodotSaveArchive.Result userZip(File mirror,File output)throws IOException{return exportZip(mirror,output,"USERDATA");}
 public static synchronized GodotSaveArchive.Result exportZip(File mirror,File output,String scope)throws IOException{return exportVerifiedZip(mirror,output,scope,null);}
 /** Automatic fallback requires the exact private ledger for every row. */
 public static synchronized GodotSaveArchive.Result exportVerifiedZip(File mirror,File output,String scope,Map<String,String> expected)throws IOException{
  File root=child(mirror,scopeDir(scope));if(!root.isDirectory())throw new IOException("NO_SAVES");List<String> rows=GodotSaveArchive.mirrorRows(root,false);if(rows.isEmpty())throw new IOException("NO_SAVES");if(expected!=null&&!expected.keySet().equals(new HashSet<>(rows)))throw new IOException("MIRROR_CONFLICT");long total=0;boolean ok=false;
  try{try(ZipOutputStream zip=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(output)))){if("PACK_ADJACENT".equals(scope)){zip.putNextEntry(new ZipEntry("__yuri_godot_save_scope_v1.txt"));zip.write("YURI_GODOT_ADJACENT_V1\nPACK_ADJACENT\n".getBytes(java.nio.charset.StandardCharsets.US_ASCII));zip.closeEntry();}for(String p:rows){File f=descend(root,p,false);long size=f.length(),modified=f.lastModified();if(size>MAX_FILE||size>MAX_TOTAL-total)throw new IOException("SAVE_LIMIT");zip.putNextEntry(new ZipEntry(p));MessageDigest verified=expected==null?null:sha();try(InputStream in=Files.newInputStream(f.toPath(),LinkOption.NOFOLLOW_LINKS)){byte[] b=new byte[65536];long n=0;int k;while((k=in.read(b))!=-1){if(k>size-n)throw new IOException("SAVE_CHANGED");zip.write(b,0,k);if(verified!=null)verified.update(b,0,k);n+=k;}if(n!=size||size!=f.length()||modified!=f.lastModified())throw new IOException("SAVE_CHANGED");if(verified!=null&&!hex(verified.digest()).equals(expected.get(p)))throw new IOException("MIRROR_CONFLICT");total+=n;}zip.closeEntry();}}ok=true;return new GodotSaveArchive.Result(rows.size(),total,scope);}finally{if(!ok)output.delete();}
 }
}
