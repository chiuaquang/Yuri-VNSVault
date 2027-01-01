package yuri.vnsvault.vn;
import android.content.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.GodotNearbyMirror;
import yuri.vnsvault.shared.GodotSaveArchive;
/** Durable exact-game session capability. Only main owns the original directory;
 * companion gets a random token, never an external filesystem path. */
final class GodotNearbySave {
 static final String AUTHORITY="yuri.vnsvault.godot.nearby";
 private static final String PREF="godot-nearby-v1";
 private static final long TTL=72L*60*60*1000,MAX_TOTAL=512L*1024*1024;
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 static synchronized String prepare(Context c,Game g,String pkg){
  if(!Game.GODOT.equals(g.engine)||!GodotNative.PKG.equals(pkg)||!GodotSaveArchive.validId(g.id))return null;
  SharedPreferences p=prefs(c);try{
   if(c.getPackageManager().checkSignatures(c.getPackageName(),pkg)!=android.content.pm.PackageManager.SIGNATURE_MATCH||c.getPackageManager().getPackageInfo(pkg,0).versionCode<10){p.edit().putString("status:"+g.id,"UPDATE_REQUIRED").remove("token:"+g.id).apply();return null;}
   File root=g.root().getCanonicalFile();GodotNearbyMirror.prepare(root,g.id);String token=UUID.randomUUID().toString();
   if(!p.edit().putString("root:"+g.id,root.getPath()).putString("token:"+g.id,token).putLong("created:"+g.id,System.currentTimeMillis()).putString("status:"+g.id,"READY").commit())return null;
   return token;
  }catch(Exception unavailable){p.edit().putString("status:"+g.id,"UNAVAILABLE").remove("token:"+g.id).apply();return null;}
 }
 static String status(Context c,Game g){if(prefs(c).getBoolean("conflict:"+g.id,false))return "Có tệp đã thay đổi ngoài Yuri; không ghi đè";String s=prefs(c).getString("status:"+g.id,"");if("READY".equals(s)||"WRITTEN".equals(s))return "Yuri Saves · bản sao riêng cạnh game";if("CONFLICT".equals(s))return "Có tệp đã thay đổi ngoài Yuri; không ghi đè";if("UNAVAILABLE".equals(s))return "Không ghi được thư mục gần game; save riêng vẫn giữ";if("UPDATE_REQUIRED".equals(s))return "Cần Godot 4.6.3 plugin code 10";return "Tự tạo Yuri Saves khi khởi chạy bằng plugin code 10";}
 static synchronized GodotNearbyMirror.Written accept(Context c,String id,String token,String scope,String rel,long length,ParcelFileDescriptor fd)throws IOException{
  if(!GodotSaveArchive.validId(id)||!GodotSaveArchive.validId(token)||fd==null)throw new IOException("INVALID_REQUEST");SharedPreferences p=prefs(c);long now=System.currentTimeMillis(),created=p.getLong("created:"+id,0);
  if(!token.equals(p.getString("token:"+id,""))||created<=0||now<created||now-created>TTL)throw new IOException("INVALID_SESSION");
  String raw=p.getString("root:"+id,"");if(raw.isEmpty())throw new IOException("MIRROR_UNAVAILABLE");File game=new File(raw),canonical=game.getCanonicalFile();if(!canonical.equals(game)||!game.isDirectory())throw new IOException("MIRROR_UNAVAILABLE");
  File mirror=GodotNearbyMirror.existing(game,id);String key=id+":"+GodotNearbyMirror.key(scope,rel),sizeKey="size:"+key,hashKey="hash:"+key;
  long before=p.getLong(sizeKey,0),total=0;int count=0;for(Map.Entry<String,?> e:p.getAll().entrySet())if(e.getKey().startsWith("size:"+id+":")){if(!(e.getValue() instanceof Long))throw new IOException("MIRROR_LIMIT");long n=(Long)e.getValue();if(n<0||n>MAX_TOTAL-total)throw new IOException("MIRROR_LIMIT");total+=n;count++;}
  if(length<0||length>MAX_TOTAL-total+before||(!p.contains(sizeKey)&&count>=2048))throw new IOException("MIRROR_LIMIT");
  try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){
   GodotNearbyMirror.Written result=GodotNearbyMirror.write(mirror,scope,rel,in,length,p.getString(hashKey,null));
   if(!p.edit().putString(hashKey,result.hash).putLong(sizeKey,result.bytes).putString("status:"+id,"WRITTEN").commit())throw new IOException("MIRROR_LEDGER");return result;
  }catch(IOException e){if("MIRROR_CONFLICT".equals(e.getMessage()))p.edit().putString("status:"+id,"CONFLICT").putBoolean("conflict:"+id,true).apply();throw e;}
 }
 /** Only use a single provenance-owned nearby scope after the private
  * provider explicitly reports NO_SAVES. Every file must match our ledger
  * during ZIP writing; externally edited/stale-unknown copies are never used. */
 static synchronized GameSaveExport.Result verifiedFallback(Context c,Game g,File output)throws IOException{
  if(!Game.GODOT.equals(g.engine))return null;File mirror;try{mirror=GodotNearbyMirror.existing(g.root(),g.id);}catch(IOException absent){return null;}
  String selected=null;Map<String,String> hashes=null;SharedPreferences p=prefs(c);
  for(String scope:new String[]{"USERDATA","PACK_ADJACENT"}){
   File root=new File(mirror,"USERDATA".equals(scope)?"userdata":"pack-adjacent");if(!root.isDirectory())continue;List<String> rows=GodotSaveArchive.mirrorRows(root,false);if(rows.isEmpty())continue;
   if(selected!=null)throw new IOException("Có nhiều kho save gần game; Yuri không tự chọn hoặc gộp dữ liệu.");selected=scope;hashes=new HashMap<>();
   for(String rel:rows){String key=g.id+":"+GodotNearbyMirror.key(scope,rel),hash=p.getString("hash:"+key,null);File f=GodotSaveArchive.mirrorFile(root,rel);if(hash==null||!hash.matches("[0-9a-f]{64}")||p.getLong("size:"+key,-1)!=f.length())throw new IOException("Bản save gần game đã thay đổi hoặc chưa xác minh; Yuri không tự dùng thay save riêng.");hashes.put(rel,hash);}
  }
  if(selected==null)return null;
  try{GodotSaveArchive.Result r=GodotNearbyMirror.exportVerifiedZip(mirror,output,selected,hashes);return new GameSaveExport.Result(r.files,r.bytes,"NEARBY_"+r.scope);}
  catch(IOException e){throw new IOException("Không xác minh được bản sao gần game; không tự dùng thay save riêng.");}
 }
 static GameSaveExport.Result restore(Context c,Game g)throws IOException{
  if(!Game.GODOT.equals(g.engine))throw new IOException("Chỉ Godot 4.6.3 hiện có bản save gần game.");File z=File.createTempFile("nearby-godot-", ".zip",c.getCacheDir());
  try{GodotNearbyMirror.userZip(GodotNearbyMirror.existing(g.root(),g.id),z);return GodotSaveBridge.restore(c,g,GodotNative.PKG,Uri.fromFile(z));}
  catch(IOException e){if("NO_SAVES".equals(e.getMessage()))throw new IOException("Chưa có bản save user:// ở Yuri Saves gần game. Save cạnh PCK chưa hỗ trợ khôi phục tự động.");throw e;}finally{z.delete();}
 }
 private GodotNearbySave(){}
}
