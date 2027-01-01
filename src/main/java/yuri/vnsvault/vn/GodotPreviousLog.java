package yuri.vnsvault.vn;

import android.content.Context;
import android.content.pm.PackageManager;
import android.content.pm.ProviderInfo;
import android.net.Uri;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.regex.Pattern;

/** Main reads only a signature-bound, per-game, sanitized snapshot from the companion. */
final class GodotPreviousLog {
 static final int MAX_BYTES=64*1024;
 private static final Pattern HEADER=Pattern.compile("Yuri Godot (?:3\\.6\\.3|4\\.6\\.3|4\\.7\\.2) Beta · Android API [0-9]{1,3}");
 private static final Pattern CHECKPOINT=Pattern.compile("[0-9]{1,16}ms [A-Z][A-Z0-9_]{0,55}(?: [0-9-]{1,20}){0,5}");
 private static final Pattern ERROR=Pattern.compile("(?:[0-9]{1,16}ms )?ERROR [A-Z0-9_]{1,56} [A-Za-z0-9_$]{1,64} (?:-|NO_ENGINE_FRAME|(?:yuri\\.vnsvault\\.godot(?:3|47)?\\.|org\\.godotengine\\.godot\\.|android\\.|androidx\\.)[A-Za-z0-9_.$<>]{1,200}:[0-9]{1,10})");
 private static final Pattern NATIVE=Pattern.compile("(?:PACK_(?:EXISTS|MOUNT) [A-Za-z0-9._-]{1,80} (?:absolute|relative|resource|userdata|uid) [01] -?[0-9]{1,10}|PACK_DIRECTORY [01]|PORTABLE_FALLBACK_COUNT [0-9]{1,10}|PACK_SHORT_READ [A-Za-z0-9._-]{1,80} [0-9]{1,20} [0-9]{1,20}|RESOURCE_(?:FAILED|MISSING|THREAD_REQUEST_FAILED|DECOMP_FALLBACK|PC_PORTABLE_FALLBACK|PC_PORTABLE_REJECTED) [A-Za-z0-9._-]{1,12} [0-9a-f]{16} -?[0-9]{1,10}|PACK_LOG_(?:LIMIT|UNAVAILABLE))");
 private static final Pattern PERFORMANCE=Pattern.compile("(?:DIRECT_FD_(?:READY|FALLBACK)|DIRECT_IO(?: [0-9]{1,20}){6}|TEXTURE_DECODE(?: [0-9]{1,20}){3}|DECOMP_FALLBACK_COUNT [0-9]{1,10}|RESOURCE_ERROR_OVERFLOW_COUNT [0-9]{1,20})");
 private static final Pattern EXIT=Pattern.compile("EXIT (?:[A-Z_]{1,32} status=-?[0-9]{1,10} timestamp=[0-9]{1,16}|UNKNOWN)|(?:ANDROID_EXIT|EXIT_INFO|PROCESS_EXIT|SESSION_(?:START|END|INCOMPLETE|PREVIOUS|CURRENT|UNKNOWN|FINISHED|RUNNING|EXIT_REQUESTED)|DESTROY_FAILURE)(?: [A-Za-z0-9_=:.,+-]{1,48}){0,12}");
 private static final Pattern STRUCTURED=Pattern.compile("(?:RUNTIME (?:3\\.6\\.3|4\\.6\\.3|4\\.7\\.2)|API [0-9]{1,3}|PID [0-9]{1,10}|START_EPOCH_MS [0-9]{1,16}|MODE (?:DIRECT_EXE|PCK)|NO_PREVIOUS_LOG)");
 static String sanitize(String input){
  StringBuilder out=new StringBuilder();int rows=0;
  for(String line:input.split("\\r?\\n")){
   if(++rows>1024)break;
   if(line.length()>260)continue;
   if(HEADER.matcher(line).matches()||CHECKPOINT.matcher(line).matches()||ERROR.matcher(line).matches()||NATIVE.matcher(line).matches()||PERFORMANCE.matcher(line).matches()||EXIT.matcher(line).matches()||STRUCTURED.matcher(line).matches()||"--- Godot native pack/resource diagnostics ---".equals(line)){
    if(out.length()>0)out.append('\n');out.append(line);
   }
  }
  return out.toString();
 }
 static String read(Context c,Game game)throws IOException{
  String pkg=GodotNative.lastPackage(c,game);if(pkg==null)return "Game không dùng plugin Godot.";
  try{if(!UUID.fromString(game.id).toString().equals(game.id))throw new IllegalArgumentException();}catch(IllegalArgumentException invalid){throw new IOException("ID game không hợp lệ");}
  String authority=pkg+".lastlog";
  PackageManager pm=c.getPackageManager();ProviderInfo p=pm.resolveContentProvider(authority,0);
  if(p==null||!pkg.equals(p.packageName)||pm.checkSignatures(c.getPackageName(),pkg)!=PackageManager.SIGNATURE_MATCH)
   return "Plugin Godot chưa hỗ trợ đọc nhật ký lần trước. Hãy cập nhật đúng plugin Yuri; nếu game đang mở, dùng nút Sao chép nhật ký trong menu Thoát.";
  Uri uri=new Uri.Builder().scheme("content").authority(authority).appendPath(game.id).build();
  try(InputStream in=c.getContentResolver().openInputStream(uri)){
   if(in==null)return "Chưa có nhật ký lần chơi trước.";
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
   while((n=in.read(buffer))>0){if(bytes.size()+n>MAX_BYTES)throw new IOException("Nhật ký vượt giới hạn an toàn");bytes.write(buffer,0,n);}
   String snapshot=sanitize(new String(bytes.toByteArray(),StandardCharsets.UTF_8));
   return (snapshot.isEmpty()||snapshot.equals("NO_PREVIOUS_LOG"))?"Chưa có nhật ký lần chơi trước hoặc nhật ký không hợp lệ.":snapshot;
  }catch(FileNotFoundException missing){return "Chưa có nhật ký lần chơi trước. Hãy chạy game bằng plugin mới một lần rồi mở lại mục này.";}
  catch(SecurityException denied){throw new IOException("Không đọc được nhật ký từ plugin Yuri cùng chữ ký");}
 }
 private GodotPreviousLog(){}
}
