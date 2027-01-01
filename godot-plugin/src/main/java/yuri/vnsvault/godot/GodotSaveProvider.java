package yuri.vnsvault.godot;

import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.*;
import yuri.vnsvault.shared.GodotSaveArchive;

/** Same-signer exact caller only. No browsable/raw paths, only scoped ZIP RPC. */
public final class GodotSaveProvider extends ContentProvider {
 private static final String MAIN="yuri.vnsvault.vn",PERMISSION="yuri.vnsvault.permission.GODOT_BRIDGE";
 @Override public boolean onCreate(){return true;}
 private void authorize(){Context c=getContext();if(c==null||!MAIN.equals(getCallingPackage())||c.checkCallingPermission(PERMISSION)!=PackageManager.PERMISSION_GRANTED||c.getPackageManager().checkSignatures(c.getPackageName(),MAIN)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("DENIED");}
 @Override public Bundle call(String method,String id,Bundle args){
  authorize();if(!GodotSaveArchive.validId(id)||!("export".equals(method)||"restore".equals(method)))throw new SecurityException("INVALID_REQUEST");
  Context c=getContext();Bundle result=new Bundle();File stage=null;
  // Input/output descriptors are anonymous to the caller; no path is returned.
  try{
   stage=File.createTempFile("godot-save-", ".zip",c.getCacheDir());GodotSaveArchive.Result count;
   if("export".equals(method)){
    count=yuri.vnsvault.shared.GodotPhoenixSave.export(c.getFilesDir(),id,c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS),stage);
    if(count==null)count=GodotSaveArchive.exportZip(c.getFilesDir(),id,stage,f->yuri.vnsvault.shared.GodotPck.inspect(f).project);result.putParcelable("zip",ParcelFileDescriptor.open(stage,ParcelFileDescriptor.MODE_READ_ONLY));
   }else{
    ParcelFileDescriptor fd=args==null?null:args.getParcelable("zip");
    if(fd==null||!args.getBoolean("confirmed",false))throw new IOException("INVALID_REQUEST");
    try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(fd)){GodotSaveArchive.stageInput(in,stage);}
    count=yuri.vnsvault.shared.GodotPhoenixSave.restore(c.getFilesDir(),id,c.getExternalFilesDir(android.os.Environment.DIRECTORY_DOCUMENTS),stage);
    if(count==null)count=GodotSaveArchive.restoreZip(c.getFilesDir(),id,stage);
   }
   result.putInt("files",count.files);result.putLong("bytes",count.bytes);result.putString("scope",count.scope);result.putBoolean("ok",true);
  }catch(GodotSaveArchive.NoSaves e){
   result.putString("error","NO_SAVES");result.putInt("scan_files",e.files);result.putInt("scan_groups",e.groups);result.putInt("scan_ignored",e.ignored);result.putInt("scan_previews",e.previews);result.putInt("scan_cache_candidates",e.cacheCandidates);result.putInt("scan_cache_roots",e.cacheRoots);result.putInt("scan_cache_groups",e.cacheGroups);result.putInt("scan_cache_files",e.cacheFiles);GodotSaveTrace.counts(c.getFilesDir(),id,result);
  }catch(IOException|RuntimeException e){String msg=e.getMessage();result.putString("error",msg!=null&&msg.matches("[A-Z_]{1,40}")?msg:"STORAGE");}
  finally{if(stage!=null)stage.delete();}
  return result;
 }
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new SecurityException("DENIED");}
 @Override public String getType(Uri u){return null;}
 @Override public Uri insert(Uri u,ContentValues v){throw new SecurityException("DENIED");}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new SecurityException("DENIED");}
 @Override public int delete(Uri u,String s,String[] a){throw new SecurityException("DENIED");}
}
