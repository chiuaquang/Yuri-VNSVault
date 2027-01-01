package yuri.vnsvault.godot47;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;

/** Non-exported provider lives in :game. Exact live alias, same UID, read-only positional proxy. */
public final class DirectPackProvider extends ContentProvider {
 static final String AUTHORITY="yuri.vnsvault.godot47net.direct";
 @Override public boolean onCreate(){return true;}
 private DirectPackSession session(Uri uri)throws FileNotFoundException{
  if(Binder.getCallingUid()!=android.os.Process.myUid())throw new SecurityException("Direct pack is private");
  DirectPackSession s=DirectPackSession.find(uri);
  if(s==null)throw new FileNotFoundException("Direct pack lease unavailable");
  return s;
 }
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode))throw new SecurityException("Read-only direct pack");
  DirectPackSession s=session(uri);
  try{return s.proxy(getContext());}catch(IOException e){throw new FileNotFoundException("Direct pack is not seekable");}
 }
 @Override public Cursor query(Uri uri,String[] projection,String selection,String[] selectionArgs,String sortOrder){
  try{
   DirectPackSession s=session(uri);
   String[] cols=projection==null?new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_SIZE}:projection;
   MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];
   for(int j=0;j<cols.length;j++){
    if(DocumentsContract.Document.COLUMN_DISPLAY_NAME.equals(cols[j]))row[j]=s.name;
    else if(DocumentsContract.Document.COLUMN_SIZE.equals(cols[j]))row[j]=s.size();
    else if(DocumentsContract.Document.COLUMN_LAST_MODIFIED.equals(cols[j]))row[j]=0L;
   }
   c.addRow(row);return c;
  }catch(IOException e){return null;}
 }
 @Override public String getType(Uri uri){try{session(uri);return "application/octet-stream";}catch(IOException e){return null;}}
 @Override public Uri insert(Uri uri,ContentValues values){throw new SecurityException("Read-only direct pack");}
 @Override public int update(Uri uri,ContentValues values,String selection,String[] args){throw new SecurityException("Read-only direct pack");}
 @Override public int delete(Uri uri,String selection,String[] args){throw new SecurityException("Read-only direct pack");}
}
