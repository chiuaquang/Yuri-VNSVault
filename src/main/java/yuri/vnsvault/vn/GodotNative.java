package yuri.vnsvault.vn;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import yuri.vnsvault.shared.GodotPck;

/** Secure, short-lived read-only transfer to a separate, no-network Godot UID. */
final class GodotNative {
 static final String PKG="yuri.vnsvault.godot", PKG3="yuri.vnsvault.godot3",PKG47="yuri.vnsvault.godot47";
 static String packageFor(String engine){return Game.GODOT3.equals(engine)?PKG3:Game.GODOT.equals(engine)?PKG:Game.GODOT47.equals(engine)?PKG47:null;}
 static final String PERMISSION="yuri.vnsvault.permission.GODOT_BRIDGE";
 static final String AUTHORITY="yuri.vnsvault.godot.packs";
 static final long LEASE_MS=2*60*60*1000L;
 static final class Session {
  final File root; final String pkg;final List<File> files;final long[] sizes,modified;final long created=SystemClock.elapsedRealtime();
  Session(GodotPck.GamePack p,String pkg){
   root=p.root;this.pkg=pkg;files=new ArrayList<>();sizes=new long[p.files.size()];modified=new long[p.files.size()];
   for(int k=0;k<p.files.size();k++){File f=p.files.get(k).file;files.add(f);sizes[k]=f.length();modified[k]=f.lastModified();}
  }
  Session(File original,String pkg)throws IOException{
   File f=original.getCanonicalFile();if(!f.equals(original.getAbsoluteFile())||!f.isFile()||!f.canRead())throw new IOException("Tệp EXE gốc không còn đọc được");
   root=f.getParentFile();this.pkg=pkg;files=Collections.singletonList(f);sizes=new long[]{f.length()};modified=new long[]{f.lastModified()};
  }
  File file(int index)throws IOException{
   if(index<0||index>=files.size())throw new IOException("Invalid pack handle");
   File f=files.get(index);
   if(!f.isFile()||!f.getCanonicalFile().equals(f)||!root.equals(f.getParentFile())||f.length()!=sizes[index]||f.lastModified()!=modified[index])throw new IOException("PCK đã thay đổi; nhập lại");
   return f;
  }
 }
 private static final Map<String,Session> sessions=new LinkedHashMap<>();
 static synchronized Session get(String token){
  Session s=sessions.get(token);
  if(s!=null&&SystemClock.elapsedRealtime()-s.created>LEASE_MS){sessions.remove(token);return null;}
  return s;
 }
 static synchronized String register(Session s){
  sessions.entrySet().removeIf(e->SystemClock.elapsedRealtime()-e.getValue().created>LEASE_MS);
  while(sessions.size()>=4)sessions.remove(sessions.keySet().iterator().next());
  String token=UUID.randomUUID().toString();sessions.put(token,s);return token;
 }
 static boolean installed(Context c){return installed(c,Game.GODOT);}
 static boolean installed(Context c,String engine){
  String pkg=packageFor(engine);if(pkg==null)return false;
  try{
   PackageManager pm=c.getPackageManager();
   if(pm.checkSignatures(c.getPackageName(),pkg)!=PackageManager.SIGNATURE_MATCH)return false;
   return "0.2.74".equals(pm.getPackageInfo(pkg,0).versionName)&&pm.resolveActivity(new Intent().setClassName(pkg,pkg+".ImportActivity"),0)!=null;
  }catch(Exception e){return false;}
 }
 static boolean installed(Context c,Game g){
  if(!installed(c,g.engine))return false;
  if(!g.embeddedExe())return true;
  // Only the updated Godot 4.7.2 companion implements direct held-FD EXE mounting.
  if(!Game.GODOT47.equals(g.engine))return false;
  try{return c.getPackageManager().getPackageInfo(PKG47,0).versionCode>=2;}catch(Exception e){return false;}
 }
 static Intent prepare(Context c,Game g)throws Exception{
  String pkg=packageFor(g.engine);if(pkg==null||!installed(c,g))throw new IOException("Cần đúng Yuri Godot Plugin Beta hỗ trợ định dạng game");
  UUID.fromString(g.id);
  if(g.embeddedExe())return prepareEmbedded(c,g,pkg);
  GodotPck.GamePack p=Game.GODOT3.equals(g.engine)?GodotPck.discover3(g.root()):Game.GODOT47.equals(g.engine)?GodotPck.discover47(g.root()):GodotPck.discover(g.root());if(p==null||!p.main.getName().equals(g.entry))throw new IOException("PCK chính đã đổi; nhập lại game");
  Session s=new Session(p,pkg);
  ArrayList<String> names=new ArrayList<>();MessageDigest digest=MessageDigest.getInstance("SHA-256");
  digest.update(p.root.getCanonicalPath().getBytes(StandardCharsets.UTF_8));
  for(int k=0;k<s.files.size();k++){
   File f=s.file(k);names.add(f.getName());
   digest.update((f.getName()+"\n"+s.sizes[k]+":"+s.modified[k]+"\n").getBytes(StandardCharsets.UTF_8));
  }
  StringBuilder fp=new StringBuilder();for(byte b:digest.digest())fp.append(String.format(Locale.ROOT,"%02x",b&255));
  return new Intent().setClassName(pkg,pkg+".ImportActivity").putExtra("game_id",g.id).putExtra("token",register(s)).putExtra("main_pack",p.main.getName()).putExtra("fingerprint",fp.toString()).putExtra("sizes",s.sizes).putStringArrayListExtra("packs",names);
 }
 private static Intent prepareEmbedded(Context c,Game g,String pkg)throws Exception{
  File root=g.root().getCanonicalFile(),original=new File(root,g.entry);
  if(!yuri.vnsvault.shared.GodotEmbeddedPck.validName(g.entry)||!original.getCanonicalFile().equals(original)||!root.equals(original.getParentFile()))throw new IOException("Đường dẫn EXE Godot không hợp lệ");
  Session s=new Session(original,pkg);
  yuri.vnsvault.shared.GodotEmbeddedPck.Pack pack=yuri.vnsvault.shared.GodotEmbeddedPck.inspect(s.file(0));
  if(!g.engine.equals(pack.engine)||pack.offset+pack.length+12!=s.sizes[0])throw new IOException("EXE Godot đã thay đổi; chọn lại tệp gốc");
  ArrayList<String> names=new ArrayList<>(Collections.singletonList(original.getName()));
  MessageDigest digest=MessageDigest.getInstance("SHA-256");
  digest.update((root.getCanonicalPath()+"\n"+original.getName()+"\n"+s.sizes[0]+":"+s.modified[0]+":"+pack.offset+":"+pack.length).getBytes(StandardCharsets.UTF_8));
  StringBuilder fp=new StringBuilder();for(byte b:digest.digest())fp.append(String.format(Locale.ROOT,"%02x",b&255));
  return new Intent().setClassName(pkg,pkg+".ImportActivity").putExtra("game_id",g.id).putExtra("token",register(s)).putExtra("main_pack",original.getName()).putExtra("fingerprint",fp.toString()).putExtra("sizes",s.sizes).putStringArrayListExtra("packs",names).putExtra("embedded_exe",true).putExtra("embedded_offset",pack.offset).putExtra("embedded_length",pack.length);
 }
 private GodotNative(){}
}
