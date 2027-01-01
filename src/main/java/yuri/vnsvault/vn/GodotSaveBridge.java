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
 static final class Readiness{
  final String code,versionName;final long versionCode;
  Readiness(String code, long versionCode,String versionName){this.code=code;this.versionCode=versionCode;this.versionName=versionName!=null&&versionName.matches("[A-Za-z0-9._+-]{1,40}")?versionName:"?";}
  boolean ready(){return "READY".equals(code);}
  String diagnostic(String pkg){return "Godot save: "+code+" · "+pkg+(versionCode>=0?" · v"+versionName+" (code "+versionCode+")":" · chưa thấy gói");}
  String help(String pkg){
   String action;
   switch(code){
    case "NOT_INSTALLED":action="Chưa cài plugin này. Cài đúng "+label(pkg)+" bản 0.2.74 code 9 trở lên để có bảo vệ cache và xuất save.";break;
    case "UPDATE_REQUIRED":action="Plugin đang dùng là bản cũ, chưa có cầu nối ZIP save. Cài đè đúng plugin "+label(pkg)+" bản 0.2.74 code 9 trở lên. Không gỡ plugin cũ để tránh mất save.";break;
    case "WRONG_SIGNATURE":action="Chữ ký plugin không khớp chữ ký Yuri đang dùng. Cần bản plugin chính thức cùng chữ ký; không gỡ plugin hoặc chép save sang kho khác.";break;
    case "PLUGIN_DISABLED":case "PROVIDER_DISABLED":action="Plugin hoặc cầu nối save đang bị tắt. Kiểm tra Cài đặt Android và cập nhật đúng plugin, không gỡ cài đặt.";break;
    case "PROVIDER_MISSING":action="Đã thấy plugin code 7 trở lên nhưng chưa tìm thấy cầu nối save theo authority chính xác. Cài đè bản chính thức tương ứng; nếu vẫn lỗi, gửi mã dưới đây.";break;
    case "PROVIDER_MISMATCH":case "PROVIDER_PERMISSION":action="Cầu nối save có package hoặc quyền chữ ký không đúng. Không dùng cầu nối này; cập nhật đúng plugin chính thức.";break;
    case "INVALID_GAME":action="Game hoặc kho plugin không khớp. Mở lại chi tiết đúng game.";break;
    default:action="Android không cho kiểm tra plugin. Thử mở lại Yuri; nếu vẫn lỗi, gửi mã dưới đây.";
   }
   return action+"\n\n"+diagnostic(pkg);
  }
 }
 static Readiness diagnose(Context c,Game g,String pkg){
  if(!permitted(g,pkg)||!GodotSaveArchive.validId(g.id))return new Readiness("INVALID_GAME",-1,null);
  PackageManager pm=c.getPackageManager();PackageInfo info;
  try{info=pm.getPackageInfo(pkg,PackageManager.GET_PROVIDERS|PackageManager.MATCH_DISABLED_COMPONENTS);}catch(PackageManager.NameNotFoundException e){return new Readiness("NOT_INSTALLED",-1,null);}catch(RuntimeException e){return new Readiness("PACKAGE_CHECK_FAILED",-1,null);}
  long version=android.os.Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;String name=info.versionName;
  try{
   if(pm.checkSignatures(c.getPackageName(),pkg)!=PackageManager.SIGNATURE_MATCH)return new Readiness("WRONG_SIGNATURE",version,name);
   if(version<7)return new Readiness("UPDATE_REQUIRED",version,name);
   if(info.applicationInfo!=null&&!info.applicationInfo.enabled)return new Readiness("PLUGIN_DISABLED",version,name);
   String authority=pkg+".saves";ProviderInfo p=pm.resolveContentProvider(authority,0);
   if(p==null){
    if(info.providers!=null)for(ProviderInfo declared:info.providers)if(authority.equals(declared.authority)&&!declared.enabled)return new Readiness("PROVIDER_DISABLED",version,name);
    return new Readiness("PROVIDER_MISSING",version,name);
   }
   if(!pkg.equals(p.packageName)||!authority.equals(p.authority))return new Readiness("PROVIDER_MISMATCH",version,name);
   if(!p.enabled||!p.exported)return new Readiness("PROVIDER_DISABLED",version,name);
   if(!GodotNative.PERMISSION.equals(p.readPermission)||!GodotNative.PERMISSION.equals(p.writePermission))return new Readiness("PROVIDER_PERMISSION",version,name);
   return new Readiness("READY",version,name);
  }catch(RuntimeException e){return new Readiness("PACKAGE_CHECK_FAILED",version,name);}
 }
 static boolean ready(Context c,Game g,String pkg){return diagnose(c,g,pkg).ready();}
 static List<String> choices(Context c,Game g){List<String> rows=new ArrayList<>();String last=GodotNative.lastPackage(c,g);if(permitted(g,last))rows.add(last);String offline=GodotNative.packageFor(g.engine);if(permitted(g,offline)&&!rows.contains(offline))rows.add(offline);if(Game.GODOT47.equals(g.engine)&&!rows.contains(GodotNative.PKG47NET))rows.add(GodotNative.PKG47NET);return rows;}
 static final class SaveFailure extends IOException{private static final long serialVersionUID=1L;final String code;SaveFailure(String code,String message){super(message);this.code=code;}}
 private static Bundle invoke(Context c,Game g,String pkg,String method,Bundle args)throws IOException{
  Readiness readiness=diagnose(c,g,pkg);if(!readiness.ready())throw new IOException(readiness.help(pkg));
  Bundle out;try{out=c.getContentResolver().call(Uri.parse("content://"+pkg+".saves"),method,g.id,args);}catch(SecurityException e){throw new IOException("Android từ chối quyền cầu nối save.\n\nGodot save: RPC_PERMISSION · "+pkg,e);}catch(RuntimeException e){throw new IOException("Không kết nối được plugin save Godot.\n\nGodot save: RPC_FAILED · "+pkg,e);}
  if(out==null||!out.getBoolean("ok"))throw new SaveFailure(out==null?null:out.getString("error"),responseError(out));
  int files=out.getInt("files",0);long bytes=out.getLong("bytes",-1);if(files<1||files>2048||bytes<0||bytes>GodotSaveArchive.MAX_BYTES)throw new IOException("Phản hồi save không hợp lệ.");return out;
 }
 /** Code8/9 add bounded aggregate scan counts only; no path or file content. */
 static String responseError(Bundle out){
  String reason=out==null?null:out.getString("error");String msg=error(reason);
  if("NO_SAVES".equals(reason)&&out!=null){
   if(out.containsKey("scan_files"))msg+="\n\nGodot save: NO_SAVES · tệp kiểm tra "+scanCount(out,"scan_files",20000)+" · nhóm save "+scanCount(out,"scan_groups",20000)+" · mục bỏ qua "+scanCount(out,"scan_ignored",20000)+" · ảnh ứng viên "+scanCount(out,"scan_previews",2048);
   if(out.containsKey("scan_cache_candidates"))msg+="\nKho cạnh PCK/EXE: ứng viên "+scanCount(out,"scan_cache_candidates",64)+" · đã xác minh "+scanCount(out,"scan_cache_roots",64)+" · nhóm save "+scanCount(out,"scan_cache_groups",20000)+" · tệp save "+scanCount(out,"scan_cache_files",20000);
   else msg+="\n\nHãy cài đè plugin Godot code 9 trở lên trước khi mở lại game; bản cũ chưa bảo vệ dữ liệu nằm cạnh PCK khi làm mới cache.";
   if(out.containsKey("write_user"))msg+="\nMẫu ghi native: user:// "+scanCount(out,"write_user",4096)+" · cạnh PCK "+scanCount(out,"write_pack",4096)+" · riêng plugin ngoài game "+scanCount(out,"write_private_other",4096)+" · bộ nhớ chung "+scanCount(out,"write_shared_other",4096)+" · khác "+scanCount(out,"write_other",4096)+" · mở/ghi lỗi "+scanCount(out,"write_failed",4096)+" · loại bỏ "+scanCount(out,"write_ignored",4096)+" · tên chưa nhận dạng "+scanCount(out,"write_unknown",4096);
  }
  return msg;
 }
 private static int scanCount(Bundle out,String key,int max){return Math.max(0,Math.min(max,out.getInt(key)));}
 private static String error(String code){if("ADJACENT_RESTORE_UNSUPPORTED".equals(code))return "ZIP này chứa save ở thư mục cạnh PCK/EXE. Yuri đã xuất được dữ liệu nhưng chưa hỗ trợ khôi phục an toàn vào kho đó. Không thay đổi save hiện tại.";if("AMBIGUOUS_SAVE_ROOTS".equals(code))return "Có nhiều kho save cạnh PCK/EXE của game này. Yuri không tự gộp hoặc chọn nhầm kho. Tất cả dữ liệu cũ được giữ nguyên.";if("GAME_ACTIVE".equals(code))return "Game đang chạy. Hãy lưu và thoát hẳn game rồi thử lại.";if("NO_SAVES".equals(code))return "Không tìm thấy tệp save nhận dạng được. Hãy lưu trong game trước; Godot có thể dùng tên save riêng chưa được hỗ trợ.";if("NO_GAME".equals(code))return "Chưa có thư mục riêng của game trong plugin này. Hãy mở game bằng đúng plugin trước.";if("SAVE_LIMIT".equals(code)||"TOO_MANY_OR_DUPLICATE".equals(code)||"TOO_MANY_FILES".equals(code))return "Save vượt giới hạn kích thước hoặc số lượng tệp.";if("INVALID_SAVE_ZIP".equals(code)||"UNSAFE_PATH".equals(code))return "ZIP hoặc thư mục save không hợp lệ; không thay đổi save hiện tại.";if("SAVE_CHANGED".equals(code))return "Save đang thay đổi; hãy thoát hẳn game.";return "Không hoàn thành được tác vụ save Godot. Hãy kiểm tra bộ nhớ trống hoặc thử lại.";}
 static String normalizedScope(String scope){return "PACK_ADJACENT".equals(scope)||"DIRECT_ADJACENT".equals(scope)||"USERDATA".equals(scope)||"NEARBY_USERDATA".equals(scope)||"NEARBY_PACK_ADJACENT".equals(scope)?scope:"";}
 static GameSaveExport.Result export(Context c,Game g,String pkg,File output)throws IOException{
  Bundle out=invoke(c,g,pkg,"export",new Bundle());ParcelFileDescriptor p=out.getParcelable("zip");if(p==null)throw new IOException("Không nhận được ZIP save.");boolean ok=false;
  try(InputStream in=new ParcelFileDescriptor.AutoCloseInputStream(p)){GodotSaveArchive.stageInput(in,output);ok=true;}finally{if(!ok)output.delete();}
  return new GameSaveExport.Result(out.getInt("files"),out.getLong("bytes"),normalizedScope(out.getString("scope")));
 }
 static GameSaveExport.Result restore(Context c,Game g,String pkg,Uri input)throws IOException{
  Readiness readiness=diagnose(c,g,pkg);if(!readiness.ready())throw new IOException(readiness.help(pkg));File stage=File.createTempFile("godot-save-import-", ".zip", c.getCacheDir());
  try{try(InputStream in=c.getContentResolver().openInputStream(input)){if(in==null)throw new IOException("Không mở được ZIP.");GodotSaveArchive.stageInput(in,stage);}
   try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(stage,ParcelFileDescriptor.MODE_READ_ONLY)){Bundle args=new Bundle();args.putParcelable("zip",fd);args.putBoolean("confirmed",true);Bundle out=invoke(c,g,pkg,"restore",args);return new GameSaveExport.Result(out.getInt("files"),out.getLong("bytes"));}
  }finally{stage.delete();}
 }
 private GodotSaveBridge(){}
}
