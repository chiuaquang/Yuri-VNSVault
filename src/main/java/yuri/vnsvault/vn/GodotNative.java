package yuri.vnsvault.vn;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.SystemClock;
import java.io.*;
import java.util.*;
import java.security.MessageDigest;
import java.nio.charset.StandardCharsets;
import yuri.vnsvault.shared.GodotPck;

/** Secure, short-lived read-only transfer to a separate Godot UID, with verified network companion preferred when installed. */
final class GodotNative {
 static final String PKG="yuri.vnsvault.godot", PKG3="yuri.vnsvault.godot3",PKG47="yuri.vnsvault.godot47",PKG47NET="yuri.vnsvault.godot47net";
 static String packageFor(String engine){return Game.GODOT3.equals(engine)?PKG3:Game.GODOT.equals(engine)?PKG:Game.GODOT47.equals(engine)?PKG47:null;}
 private static final String MODE_PREFS="godot-network-mode", LAST_PREFS="godot-last-runtime", OFFLINE="OFFLINE", NOTICE="network-notice-v1";
 static boolean supportsNetwork(Game g){return g!=null&&Game.GODOT47.equals(g.engine);}
 private static String networkOverride(Context c,Game g){return supportsNetwork(g)&&validId(g.id)?c.getSharedPreferences(MODE_PREFS,0).getString(g.id,null):OFFLINE;}
 static boolean networkEnabled(Context c,Game g){
  String key=networkIdentity(g);if(key==null)return false;
  String mode=networkOverride(c,g);
  // Explicit offline survives restarts. An explicit grant is bound to the original file.
  // No override: the user's installed, signature-verified Internet companion is preferred.
  return mode==null?installedPackage(c,PKG47NET):key.equals(mode);
 }
 static String networkModeLabel(Context c,Game g){
  String mode=networkOverride(c,g);
  if(mode==null)return networkEnabled(c,g)?"Tự động · Internet":"Tự động · Offline";
  if(OFFLINE.equals(mode))return "Offline · đã chọn";
  return networkEnabled(c,g)?"Internet · đã chọn":"Offline · nguồn đã đổi";
 }
 static void setNetworkAutomatic(Context c,Game g){
  if(!supportsNetwork(g)||!validId(g.id))throw new IllegalArgumentException("Invalid Godot game");
  c.getSharedPreferences(MODE_PREFS,0).edit().remove(g.id).apply();
 }
 static boolean networkNoticeRequired(Context c){return !c.getSharedPreferences(MODE_PREFS,0).getBoolean(NOTICE,false);}
 static void acceptNetworkNotice(Context c){c.getSharedPreferences(MODE_PREFS,0).edit().putBoolean(NOTICE,true).apply();}
 /** Re-consent if the original selected EXE/main PCK moves or is replaced. */
 private static String networkIdentity(Game g){
  if(!supportsNetwork(g)||!validId(g.id)||g.entry==null||g.entry.isEmpty())return null;
  try{
   File root=g.root().getCanonicalFile(),file=new File(root,g.entry).getCanonicalFile();
   if(!root.equals(file.getParentFile())||!file.isFile())return null;
   MessageDigest d=MessageDigest.getInstance("SHA-256");
   byte[] bytes=d.digest((file.getCanonicalPath()+"\n"+file.length()+":"+file.lastModified()).getBytes(StandardCharsets.UTF_8));
   StringBuilder out=new StringBuilder();for(byte b:bytes)out.append(String.format(Locale.ROOT,"%02x",b&255));return out.toString();
  }catch(Exception invalid){return null;}
 }
 static void setNetworkEnabled(Context c,Game g,boolean enabled){
  if(!supportsNetwork(g)||!validId(g.id))throw new IllegalArgumentException("Invalid Godot game");
  SharedPreferences.Editor e=c.getSharedPreferences(MODE_PREFS,0).edit();
  String key=networkIdentity(g);if(enabled&&key==null)throw new IllegalArgumentException("Không đọc được game gốc");
  if(enabled)e.putString(g.id,key);else e.putString(g.id,OFFLINE);e.apply();
 }
 static String packageFor(Context c,Game g){return networkEnabled(c,g)?PKG47NET:packageFor(g.engine);}
 private static boolean validId(String id){try{return UUID.fromString(id).toString().equals(id);}catch(IllegalArgumentException|NullPointerException invalid){return false;}}
 static String importActivity(String pkg){return (PKG47NET.equals(pkg)?PKG47:pkg)+".ImportActivity";}
 private static Intent importIntent(String pkg){return new Intent().setClassName(pkg,importActivity(pkg));}
 static String lastPackage(Context c,Game g){
  if(supportsNetwork(g)&&validId(g.id)){
   String pkg=c.getSharedPreferences(LAST_PREFS,0).getString(g.id,null);
   if(PKG47.equals(pkg)||PKG47NET.equals(pkg))return pkg;
  }
  return packageFor(c,g);
 }
 static void markLaunched(Context c,Game g,String pkg){
  if(supportsNetwork(g)&&validId(g.id)&&(PKG47.equals(pkg)||PKG47NET.equals(pkg)))
   c.getSharedPreferences(LAST_PREFS,0).edit().putString(g.id,pkg).apply();
 }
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
  return (Game.GODOT47.equals(engine)&&installedPackage(c,PKG47NET))||installedPackage(c,packageFor(engine));
 }
 private static boolean installedPackage(Context c,String pkg){
  if(pkg==null)return false;
  try{
   PackageManager pm=c.getPackageManager();
   if(pm.checkSignatures(c.getPackageName(),pkg)!=PackageManager.SIGNATURE_MATCH)return false;
   android.content.pm.PackageInfo info=pm.getPackageInfo(pkg,0);
   return "0.2.74".equals(info.versionName)&&(!PKG47NET.equals(pkg)||info.versionCode>=5)&&pm.resolveActivity(importIntent(pkg),0)!=null;
  }catch(Exception e){return false;}
 }
 static boolean installed(Context c,Game g){
  String pkg=packageFor(c,g);if(!installedPackage(c,pkg))return false;
  if(!g.embeddedExe())return true;
  // Only the updated Godot 4.7.2 companion implements direct held-FD EXE mounting.
  if(!Game.GODOT47.equals(g.engine))return false;
  try{return c.getPackageManager().getPackageInfo(pkg,0).versionCode>=2;}catch(Exception e){return false;}
 }
 static Intent prepare(Context c,Game g)throws Exception{
  String pkg=packageFor(c,g);if(pkg==null||!installed(c,g))throw new IOException("Cần đúng Yuri Godot Plugin Beta hỗ trợ định dạng game");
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
  return importIntent(pkg).putExtra("game_id",g.id).putExtra("token",register(s)).putExtra("main_pack",p.main.getName()).putExtra("fingerprint",fp.toString()).putExtra("sizes",s.sizes).putStringArrayListExtra("packs",names);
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
  return importIntent(pkg).putExtra("game_id",g.id).putExtra("token",register(s)).putExtra("main_pack",original.getName()).putExtra("fingerprint",fp.toString()).putExtra("sizes",s.sizes).putStringArrayListExtra("packs",names).putExtra("embedded_exe",true).putExtra("embedded_offset",pack.offset).putExtra("embedded_length",pack.length);
 }
 private GodotNative(){}
}
