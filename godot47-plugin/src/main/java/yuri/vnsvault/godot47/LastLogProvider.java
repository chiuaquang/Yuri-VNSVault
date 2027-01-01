package yuri.vnsvault.godot47;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.nio.charset.StandardCharsets;

/** Read-only signed main-app diagnostic bridge. No arbitrary file access or raw logcat. */
public final class LastLogProvider extends ContentProvider {
 static final String AUTHORITY="yuri.vnsvault.godot47net.lastlog",MAIN="yuri.vnsvault.vn";
 @Override public boolean onCreate(){return true;}
 private String gameId(Uri uri)throws FileNotFoundException{
  Context context=getContext();
  if(context==null||!MAIN.equals(getCallingPackage())||context.getPackageManager().checkSignatures(context.getPackageName(),MAIN)!=PackageManager.SIGNATURE_MATCH)
   throw new SecurityException("Diagnostic access requires signed Yuri main app");
  if(!AUTHORITY.equals(uri.getAuthority())||uri.getQuery()!=null||uri.getFragment()!=null||uri.getPathSegments().size()!=1
    ||!DirectLaunchInput.validId(uri.getPathSegments().get(0)))throw new FileNotFoundException("Invalid diagnostic ID");
  return uri.getPathSegments().get(0);
 }
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new SecurityException("Read-only diagnostic provider");
  String id=gameId(uri);Context context=getContext();
  try{
   String snapshot=LaunchHistory.snapshot(context.getFilesDir(),id,(pid,start)->AndroidExitLookup.lookup(context,pid,start));
   byte[] bytes=snapshot.getBytes(StandardCharsets.UTF_8);
   if(bytes.length>LaunchHistory.MAX)throw new IOException("Diagnostic snapshot too large");
   ParcelFileDescriptor[] pipe=ParcelFileDescriptor.createPipe();
   Thread writer=new Thread(()->{try(OutputStream out=new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])){out.write(bytes);}catch(IOException ignored){}},"godot47-lastlog");
   writer.setDaemon(true);writer.start();return pipe[0];
  }catch(IOException e){throw new FileNotFoundException("Diagnostic snapshot unavailable");}
 }
 @Override public String getType(Uri uri){try{gameId(uri);return "text/plain";}catch(FileNotFoundException e){return null;}}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
 @Override public Uri insert(Uri u,ContentValues v){throw new SecurityException("Read-only diagnostics");}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new SecurityException("Read-only diagnostics");}
 @Override public int delete(Uri u,String s,String[] a){throw new SecurityException("Read-only diagnostics");}
}
