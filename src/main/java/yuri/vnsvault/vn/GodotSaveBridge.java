package yuri.vnsvault.vn;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.GodotSaveArchive;

/** Explicit, same-signer scoped backup of the selected companion's private save tree. */
final class GodotSaveBridge {
 static String label(String pkg){return GodotNative.PKG47NET.equals(pkg)?"Godot 4.7.2 · Internet":GodotNative.PKG47.equals(pkg)?"Godot 4.7.2 · Offline":GodotNative.PKG3.equals(pkg)?"Godot 3.6.3":"Godot 4.6.3";}
 private static boolean permitted(Game g,String pkg){return g!=null&&pkg!=null&&(pkg.equals(GodotNative.packageFor(g.engine))||Game.GODOT47.equals(g.engine)&&GodotNative.PKG47NET.equals(pkg));}
 static boolean ready(Context c,Game g,String pkg){
  if(!permitted(g,pkg)||!GodotSaveArchive.validId(g.id))return false;
  PackageManager pm=c.getPackageManager();ProviderInfo p=pm.resolveContentProvider(pkg+".saves",0);
  return p!=null&&pkg.equals(p.packageName)&&GodotNative.PERMISSION.equals(p.readPermission)&&GodotNative.PERMISSION.equals(p.writePermission)&&pm.checkSignatures(c.getPackageName(),pkg)==PackageManager.SIGNATURE_MATCH;
 }
 static List<String> choices(Context c,Game g){List<String> rows=new ArrayList<>();String last=GodotNative.lastPackage(c,g);if(permitted(g,last))rows.add(last);String offline=GodotNative.packageFor(g.engine);if(permitted(g,offline)&&!rows.contains(offline))rows.add(offline);if(Game.GODOT47.equals(g.engine)&&!rows.contains(GodotNative.PKG47NET))rows.add(GodotNative.PKG47NET);return rows;}
 private static Bundle invoke(Context c,Game g,String pkg,String method,Bundle args)throws IOException{
  if(!ready(c,g,pkg))throw new IOException("Hãy cập nhật đúng plugin "+label(pkg)+" có hỗ trợ xuất/khôi phục save.");
  Bundle out;try{out=c.getContentResolver().call(Uri.parse("content://"+pkg+".saves"),method,g.id,args);}catch(RuntimeException e){throw new IOException("Không kết nối được plugin save Godot.",e);}
  if(out==null||!out.getBoolean("ok"))throw new IOException(error(out==null?null:out.getString("error")));
  int files=out.getInt("files",0);long bytes=out.getLong("bytes",-1);if(files<1||files>2048||bytes<0||bytes>GodotSaveArchive.MAX_BYTES)throw new IOException("Phản hồi save không hợp lệ.");return out;
 }
 private static String error(String code){if("GAME_ACTIVE".equals(code))return "Game đang chạy. Hãy lưu và thoát hẳn game rồi thử lại.";if("NO_SAVES".equals(code))return "Không tìm thấy tệp save nhận dạng được. Hãy lưu trong game trước; Godot có thể dùng tên save riêng chưa được hỗ trợ.";if("NO_GAME".equals(code))return "Chưa có thư mục riêng của game trong plugin này. Hãy mở game bằng đúng plugin trước.";if("SAVE_LIMIT".equals(code)||"TOO_MANY_OR_DUPLICATE".equals(code)||"TOO_MANY_FILES".equals(code))return "Save vượt giới hạn kích thước hoặc số lượng tệp.";if("INVALID_SAVE_ZIP".equals(code)||"UNSAFE_PATH".equals(code))return "ZIP hoặc thư mục save không hợp lệ; không thay đổi save hiện tại.";if("SAVE_CHANGED".equals(code))return "Save đang thay đổi; hãy thoát hẳn game.";return "Không hoàn thành được tác vụ save Godot. Hãy kiểm tra bộ nhớ trống hoặc thử lại.";}
 static GameSaveExport.Result export(Context c,Game g,String pkg,File output)throws IOException{
  Bundle out=invoke(c,g,pkg,"export",new Bundle());ParcelFileDescriptor p=out.getParcelable("zip");if(p==null)throw new IOException("Không nhận được ZIP save.");boolean ok=false;
  try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(p)){GodotSaveArchive.stageInput(in,output);ok=true;}finally{if(!ok)output.delete();}
  return new GameSaveExport.Result(out.getInt("files"),out.getLong("bytes"));
 }
 static GameSaveExport.Result restore(Context c,Game g,String pkg,Uri input)throws IOException{
  if(!ready(c,g,pkg))throw new IOException("Hãy cập nhật plugin "+label(pkg)+" trước.");File stage=File.createTempFile("godot-save-import-", ".zip", c.getCacheDir());
  try{try(InputStream in=c.getContentResolver().openInputStream(input)){if(in==null)throw new IOException("Không mở được ZIP.");GodotSaveArchive.stageInput(in,stage);}
   try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(stage,ParcelFileDescriptor.MODE_READ_ONLY)){Bundle args=new Bundle();args.putParcelable("zip",fd);args.putBoolean("confirmed",true);Bundle out=invoke(c,g,pkg,"restore",args);return new GameSaveExport.Result(out.getInt("files"),out.getLong("bytes"));}
  }finally{stage.delete();}
 }
 private GodotSaveBridge(){}
}
