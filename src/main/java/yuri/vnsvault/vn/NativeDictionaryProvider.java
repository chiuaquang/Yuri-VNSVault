package yuri.vnsvault.vn;
import android.content.*;import android.database.Cursor;import android.net.Uri;import android.os.ParcelFileDescriptor;import java.io.*;import java.util.*;import org.json.*;
/** Read-only dictionary bridge, restricted by the same release signing certificate. */
public final class NativeDictionaryProvider extends ContentProvider {
 @Override public boolean onCreate(){return true;}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  if(!"r".equals(mode)||uri.getPathSegments().size()!=1)throw new FileNotFoundException();
  String id=uri.getLastPathSegment();try{UUID.fromString(id);Context c=getContext();JSONArray arr=new JSONArray(c.getSharedPreferences("library",0).getString("games","[]"));for(int n=0;n<arr.length();n++){Game g=new Game(arr.getJSONObject(n));if(id.equals(g.id)&&g.engine.equals("Ren'Py")&&c.getSharedPreferences("translation",0).getBoolean(g.id,false)){File f=AssistConfig.dictionaryFile(c,g);if(f.isFile())return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);}}}catch(Exception e){throw new FileNotFoundException("Dictionary unavailable");}throw new FileNotFoundException("Dictionary unavailable");
 }
 @Override public String getType(Uri u){return "application/json";}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
