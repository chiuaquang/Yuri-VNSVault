package yuri.vnsvault.renpy;
import android.content.*;import android.database.Cursor;import android.net.Uri;import android.os.ParcelFileDescriptor;import java.io.*;
/** Same-signature read-only bridge for the native cache. */
public final class NativeCacheProvider extends ContentProvider{
 public boolean onCreate(){return true;}
 public ParcelFileDescriptor openFile(Uri u,String m)throws FileNotFoundException{if(!"r".equals(m)||u.getPathSegments().size()!=3)throw new FileNotFoundException();String id=u.getPathSegments().get(0),s=u.getPathSegments().get(1),t=u.getPathSegments().get(2);if(!NativeTranslationBridge.validId(id)||!NativeTranslationBridge.allowedPair(s,t))throw new FileNotFoundException();File f=NativeTranslationBridge.cacheFile(getContext(),id,s,t);if(!f.isFile())throw new FileNotFoundException();return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);}
 /** ContentProvider.call is explicitly checked in addition to manifest permissions. */
 @Override public android.os.Bundle call(String method,String arg,android.os.Bundle extras){
  if(!"lastError".equals(method)&&!"saveStatus".equals(method))return super.call(method,arg,extras);
  Context c=getContext();
  c.enforceCallingPermission("yuri.vnsvault.permission.RENPY_BRIDGE","Yuri launcher only");
  String caller=getCallingPackage();
  if(!"yuri.vnsvault.vn".equals(caller)||c.getPackageManager().checkSignatures(c.getPackageName(),caller)!=android.content.pm.PackageManager.SIGNATURE_MATCH)throw new SecurityException("Yuri launcher only");
  if(!yuri.vnsvault.shared.RenpySessionReport.validId(arg))throw new IllegalArgumentException("Invalid game ID");
  android.os.Bundle out=new android.os.Bundle();
  if("saveStatus".equals(method)){
   android.app.ActivityManager manager=(android.app.ActivityManager)c.getSystemService(Context.ACTIVITY_SERVICE);
   if(manager==null)return out;
   java.util.List<android.app.ActivityManager.RunningAppProcessInfo> processes=manager.getRunningAppProcesses();
   if(processes==null)return out;
   boolean active=false;for(android.app.ActivityManager.RunningAppProcessInfo info:processes){
    if(info.uid==android.os.Process.myUid()&&(info.processName.equals(c.getPackageName()+":game_engine")||info.processName.equals(c.getPackageName()+":game_engine_legacy")))active=true;
   }
   out.putBoolean("active",active);return out;
  }
  try{out.putString("report",RenpyDiagnostics.report(c,arg));out.putBoolean("ok",true);}
  catch(Exception e){out.putBoolean("ok",false);}
  return out;
 }
 public String getType(Uri u){return "application/json";}public Cursor query(Uri u,String[] a,String b,String[] c,String d){return null;}public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
