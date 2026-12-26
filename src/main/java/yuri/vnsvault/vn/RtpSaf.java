package yuri.vnsvault.vn;

import android.content.*;
import android.content.res.AssetFileDescriptor;
import android.database.Cursor;
import android.net.Uri;
import android.os.CancellationSignal;
import android.os.OperationCanceledException;
import android.provider.DocumentsContract;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.*;

/** SAF adapter using one cancellable metadata query per directory, then streaming selected files only. */
final class RtpSaf {
 private final Context context;
 private final Uri selected;
 private final RtpImporter.Session session;
 private final CancellationSignal signal=new CancellationSignal();
 RtpSaf(Context c,Uri u,RtpImporter.Session s)throws IOException{
  context=c.getApplicationContext();selected=u;session=s;session.provider(signal::cancel);
 }
 private IOException error(Throwable cause){return new IOException("Không thể đọc nguồn RTP. Kiểm tra quyền đọc, thẻ nhớ hoặc tải file về máy trước.",cause);}
 private Cursor query(Uri uri,String[] columns)throws IOException{
  session.check();session.activity();
  try {Cursor cursor=context.getContentResolver().query(uri,columns,null,null,null,signal);session.activity();if(cursor==null)throw new IOException("Nhà cung cấp tệp không trả dữ liệu.");return cursor;}
  catch(OperationCanceledException e){throw new InterruptedIOException("Đã hủy nhập RTP");}catch(SecurityException|IllegalArgumentException e){throw error(e);}
 }
 static String rootName(String id){if(id==null||id.isEmpty())return "RTP";int n=Math.max(id.lastIndexOf('/'),id.lastIndexOf(':'));return n>=0?id.substring(n+1):id;}
 RtpImporter.Node root()throws IOException{
  try{String id=DocumentsContract.getTreeDocumentId(selected);return new SafNode(id,rootName(id),true,-1);}
  catch(RuntimeException e){throw error(e);}
 }
 private final class SafNode extends RtpImporter.Node {
  final String id;List<RtpImporter.Node> cached;
  SafNode(String id,String name,boolean dir,long size){super(name,dir,size);this.id=id;}
  @Override List<RtpImporter.Node> children()throws IOException{
   if(cached!=null)return cached;if(!directory)throw new IOException("Không phải thư mục RTP.");ArrayList<RtpImporter.Node> out=new ArrayList<>();Set<String> seenIds=new HashSet<>();
   Uri list=DocumentsContract.buildChildDocumentsUriUsingTree(selected,id);
   String[] columns={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE};
   try(Cursor cur=query(list,columns)){
    while(cur.moveToNext()){
     session.check();session.activity();if(out.size()>=60000)throw new IOException("Thư mục quá nhiều tệp. Chọn riêng thư mục RTP.");
     String child=cur.getString(0),n=cur.getString(1),mime=cur.getString(2);
     if(child==null||n==null||!seenIds.add(child)||child.equals(id))throw new IOException("Cấu trúc thư mục do ứng dụng tệp cung cấp không hợp lệ.");
     long size=cur.isNull(3)?-1:cur.getLong(3);out.add(new SafNode(child,n,DocumentsContract.Document.MIME_TYPE_DIR.equals(mime),size));
    }
   }catch(OperationCanceledException e){throw new InterruptedIOException("Đã hủy nhập RTP");}catch(SecurityException e){throw error(e);}
   cached=out;return new ArrayList<>(out);
  }
  @Override InputStream open()throws IOException{return RtpSaf.this.open(DocumentsContract.buildDocumentUriUsingTree(selected,id));}
 }
 String archiveName()throws IOException{
  try(Cursor cur=query(selected,new String[]{OpenableColumns.DISPLAY_NAME})){if(cur.moveToFirst()&&!cur.isNull(0))return cur.getString(0);}
  catch(InterruptedIOException e){throw e;}catch(Exception ignored){}
  return "RTP";
 }
 long archiveSize()throws IOException{
  try(Cursor cur=query(selected,new String[]{OpenableColumns.SIZE})){if(cur.moveToFirst()&&!cur.isNull(0))return cur.getLong(0);}
  catch(InterruptedIOException e){throw e;}catch(Exception ignored){}
  return -1;
 }
 InputStream openArchive()throws IOException{return open(selected);}
 private InputStream open(Uri uri)throws IOException{
  session.check();session.activity();
  AssetFileDescriptor descriptor=null;
  try{
   descriptor=context.getContentResolver().openAssetFileDescriptor(uri,"r",signal);session.activity();
   if(descriptor==null)throw new IOException("Không mở được tài nguyên RTP.");
   InputStream stream=descriptor.createInputStream();if(stream==null)throw new IOException("Không mở được tài nguyên RTP.");
   AssetFileDescriptor retained=descriptor;descriptor=null;
   return new FilterInputStream(stream){@Override public void close()throws IOException{try{super.close();}finally{try{retained.close();}catch(IOException ignored){}}}};
  }catch(OperationCanceledException e){throw new InterruptedIOException("Đã hủy nhập RTP");}catch(SecurityException|IllegalArgumentException e){throw error(e);}
  finally{if(descriptor!=null)try{descriptor.close();}catch(IOException ignored){}}
 }
}
