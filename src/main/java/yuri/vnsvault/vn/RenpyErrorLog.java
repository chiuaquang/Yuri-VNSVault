package yuri.vnsvault.vn;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;

/** Read the companion's game-specific report only on explicit user request. */
public final class RenpyErrorLog {
 private static final Uri CACHE=Uri.parse("content://yuri.vnsvault.renpy.cache");
 private RenpyErrorLog(){}
 public static void show(Activity a,String gameId){
  if(!RenpyNative.installed(a)){
   new AlertDialog.Builder(a).setTitle("Nhật ký lỗi lần trước").setMessage("Chưa cài Yuri Ren’Py Plugin hoặc chữ ký plugin không khớp.").setPositiveButton("Đóng",null).show();
   return;
  }
  new Thread(()->{
   String report=null,message=null;
   try{
    Bundle reply=a.getContentResolver().call(CACHE,"lastError",gameId,new Bundle());
    if(reply==null||!reply.getBoolean("ok"))message="Không đọc được nhật ký. Hãy cập nhật plugin Ren’Py cùng phiên bản Yuri.";
    else report=reply.getString("report","");
   }catch(Exception e){message="Không đọc được nhật ký. Kiểm tra plugin Ren’Py cùng phiên bản Yuri.";}
   final String body=report,notice=message;
   a.runOnUiThread(()->{
    if(a.isFinishing()||a.isDestroyed())return;
    AlertDialog.Builder dialog=new AlertDialog.Builder(a).setTitle("Nhật ký lỗi lần trước");
    if(notice!=null||body==null||body.isEmpty()){
     dialog.setMessage(notice!=null?notice:"Chưa có phiên Ren’Py được ghi. Hãy khởi chạy game một lần bằng phiên bản Yuri và plugin mới, sau đó quay lại đây.").setPositiveButton("Đóng",null).show();
     return;
    }
    dialog.setMessage(body).setNegativeButton("Đóng",null).setPositiveButton("Sao chép",(d,w)->{
     ClipboardManager clip=(ClipboardManager)a.getSystemService(Context.CLIPBOARD_SERVICE);
     if(clip!=null){clip.setPrimaryClip(ClipData.newPlainText("Yuri Ren’Py",body));Toast.makeText(a,"Đã sao chép nhật ký",Toast.LENGTH_SHORT).show();}
    }).show();
   });
  },"renpy-report").start();
 }
}
