package yuri.vnsvault.vn;

import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import java.io.IOException;

/** Check companion/embedded runtimes before and after native save snapshots. */
final class SaveRuntimeStatus {
 static void requireIdle(Context c,Game g)throws IOException {
  if(g.engine.equals("RPG Maker 2000/2003")){
   if(EasyRpgNative.installed(c))check(c,EasyRpgNative.SAVES,"status",null,false);
   if(EasyRpgNative.hasLegacySaveProvider(c))check(c,EasyRpgNative.OLD_SAVES,"status",null,false);
  }else if(g.engine.equals("Ren'Py")&&RenpyNative.installed(c)){
   check(c,"content://yuri.vnsvault.renpy.cache","saveStatus",g.id,true);
  }
 }
 private static void check(Context c,String uri,String method,String id,boolean plugin)throws IOException {
  Bundle state;
  try{state=c.getContentResolver().call(Uri.parse(uri),method,id,new Bundle());}
  catch(RuntimeException e){throw new IOException(plugin?"Hãy cập nhật Plugin Ren’Py cùng phiên bản Yuri trước khi xuất save.":"Không kiểm tra được phiên EasyRPG.",e);}
  if(state==null||!state.containsKey("active"))throw new IOException(plugin?"Hãy cập nhật Plugin Ren’Py cùng phiên bản Yuri trước khi xuất save.":"Không kiểm tra được phiên EasyRPG.");
  if(state.getBoolean("active"))throw new IOException("Game đang chạy. Hãy lưu và thoát hẳn trò chơi trước khi xuất save.");
 }
}
