package yuri.vnsvault.godot47;
import java.io.IOException;

/** Never includes arbitrary exception messages, arguments, paths or user game content. */
final class LaunchDiagnostics {
 static String type(Throwable t){
  String s=t.getClass().getSimpleName();
  return s.matches("[A-Za-z0-9_$]{1,64}")?s:"Exception";
 }
 static String frame(Throwable t){
  Throwable cause=t;
  for(int depth=0;depth<4&&cause!=null;depth++,cause=cause.getCause()){
   for(StackTraceElement f:cause.getStackTrace()){
    String c=f.getClassName(),m=f.getMethodName();
    if((c.startsWith("yuri.vnsvault.godot47.")||c.startsWith("org.godotengine.godot.")||c.startsWith("android.")||c.startsWith("androidx."))&&
       c.matches("[A-Za-z0-9_.$]{1,150}")&&m.matches("[A-Za-z0-9_.$<>]{1,80}"))
     return c+"."+m+":"+Math.max(0,f.getLineNumber());
   }
  }
  return "NO_ENGINE_FRAME";
 }
 static String advice(String stage,Throwable t){
  if("VALIDATE_DIRECT".equals(stage))return "Phiên mở EXE trực tiếp không hợp lệ. Quay lại Yuri và chọn đúng tệp gốc.";
  if("DIRECT_SOURCE_OPEN".equals(stage)||"DIRECT_DESCRIPTOR_READY".equals(stage))return "Không đọc hoặc xác minh được EXE gốc theo vị trí. Hãy chọn tệp cục bộ còn nguyên vẹn.";
  if("DIRECT_PACK_VALIDATED".equals(stage)||"DIRECT_PROXY_OPEN".equals(stage))return "Android không tạo được luồng đọc EXE trực tiếp. Hãy chọn tệp EXE cục bộ khác hoặc gửi nhật ký; Yuri không tự trích hay sao chép game.";
  if("VALIDATE_CACHE".equals(stage)){
   String m=t instanceof IOException?t.getMessage():"";
   if("INVALID_SESSION".equals(m))return "Phiên khởi chạy không hợp lệ. Quay lại Yuri rồi mở trò chơi.";
   if("CACHE_MISSING".equals(m))return "Không tìm thấy bản sao PCK đã chuẩn bị. Mở lại trò chơi từ Yuri để kiểm tra và chỉ sao chép khi cần.";
   if("CACHE_PATH_INVALID".equals(m))return "Đường dẫn bản sao PCK không hợp lệ. Hãy mở trò chơi từ Yuri; không xóa cache trước khi gửi báo lỗi.";
   return "PCK chính không hợp lệ hoặc không đọc được. Hãy kiểm tra bộ tệp gốc trong Yuri.";
  }
  if("WINDOW_ATTACH".equals(stage)||"WINDOW_CREATED".equals(stage))return "Không khởi tạo được cửa sổ Android. Hãy đóng phiên Godot rồi thử lại.";
  if("SET_ENVIRONMENT".equals(stage))return "Không thiết lập được môi trường riêng cho Godot. Hãy gửi nhật ký khởi chạy.";
  if("CREATE_ENGINE".equals(stage))return "Không tạo được runtime Godot. Kiểm tra plugin Godot 4 đã cập nhật đúng phiên bản.";
  if("NATIVE_SETUP".equals(stage))return "Runtime Godot không nạp được cấu hình dự án hoặc PCK chính. Đây không nhất thiết là lỗi tệp; hãy gửi nhật ký.";
  if("RENDER_VIEW".equals(stage))return "Runtime đã nạp PCK nhưng không tạo được màn hình đồ họa. Hãy gửi nhật ký để kiểm tra renderer.";
  return "Lỗi khởi chạy hoặc vòng đời Godot. Hãy gửi nhật ký trước khi thử lại.";
 }
 private LaunchDiagnostics(){}
}
