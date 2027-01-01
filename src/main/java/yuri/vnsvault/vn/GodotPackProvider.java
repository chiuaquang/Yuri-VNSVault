package yuri.vnsvault.vn;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.List;

/** No arbitrary paths or writes, only indexed PCKs from an active signed launch. */
public final class GodotPackProvider extends ContentProvider {
 @Override public boolean onCreate(){return true;}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  try{
   Context c=getContext();
   if(c==null||!"r".equals(mode)||!GodotNative.PKG.equals(getCallingPackage())||c.getPackageManager().checkSignatures(c.getPackageName(),GodotNative.PKG)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("Read-only Godot session");
   List<String> path=uri.getPathSegments();
   if(!GodotNative.AUTHORITY.equals(uri.getAuthority())||path.size()!=2||!path.get(1).matches("[0-9]{1,3}"))throw new SecurityException("Invalid pack handle");
   GodotNative.Session s=GodotNative.get(path.get(0));if(s==null)throw new IOException("Phiên sao chép đã hết hạn");
   int index=Integer.parseInt(path.get(1));File f=s.file(index);
   ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
   if(fd.getStatSize()!=s.sizes[index]){fd.close();throw new IOException("PCK thay đổi");}
   return fd;
  }catch(SecurityException e){throw e;}catch(Exception e){throw new FileNotFoundException(e.getMessage());}
 }
 @Override public String getType(Uri u){return "application/octet-stream";}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
