package yuri.vnsvault.vn;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.*;
import yuri.vnsvault.shared.GodotNearbyMirror;
/** Signed 4.6.3 pilot only. Capability is per game, random, time-limited and
 * durable across main process recreation. No arbitrary destination path RPC. */
public final class GodotNearbySaveProvider extends ContentProvider {
 @Override public boolean onCreate(){return true;}
 @Override public Bundle call(String method,String token,Bundle args){
  Context c=getContext();String caller=getCallingPackage();if(c==null||!GodotNative.PKG.equals(caller)||c.checkCallingPermission(GodotNative.PERMISSION)!=PackageManager.PERMISSION_GRANTED||c.getPackageManager().checkSignatures(c.getPackageName(),caller)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("DENIED");
  if(!"write".equals(method)||args==null)throw new SecurityException("INVALID_REQUEST");Bundle result=new Bundle();ParcelFileDescriptor fd=args.getParcelable("file");
  try{GodotNearbyMirror.Written w=GodotNearbySave.accept(c,args.getString("id"),token,args.getString("scope"),args.getString("relative"),args.getLong("length",-1),fd);result.putBoolean("ok",true);result.putLong("bytes",w.bytes);}
  catch(IOException|RuntimeException e){String m=e.getMessage();result.putString("error",m!=null&&m.matches("[A-Z_]{1,40}")?m:"MIRROR_UNAVAILABLE");}
  finally{if(fd!=null)try{fd.close();}catch(IOException ignored){}}
  return result;
 }
 @Override public String getType(Uri uri){return null;}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new SecurityException("DENIED");}
 @Override public Uri insert(Uri u,ContentValues v){throw new SecurityException("DENIED");}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new SecurityException("DENIED");}
 @Override public int delete(Uri u,String s,String[] a){throw new SecurityException("DENIED");}
}
