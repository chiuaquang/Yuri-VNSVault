package yuri.vnsvault.vn;
import java.io.IOException;
import java.net.*;
import javax.net.ssl.SSLException;
final class ProviderFailure extends IOException {
 final boolean stop,quota,busy;
 ProviderFailure(String message,boolean stop){this(message,stop,false);}
 ProviderFailure(String message,boolean stop,boolean quota){this(message,stop,quota,false);}
 private ProviderFailure(String message,boolean stop,boolean quota,boolean busy){super(message);this.stop=stop;this.quota=quota;this.busy=busy;}
 static ProviderFailure yuriFreeAuth(boolean publicRelay){
  return new ProviderFailure(publicRelay?"Yuri DeepSeek Free: relay từ chối xác thực (HTTP 401); thử lại sau.":"Yuri DeepSeek Free: key hoặc endpoint riêng bị từ chối (HTTP 401). Kiểm tra key hoặc chọn Models → Relay mặc định → Lưu.",true);
 }
 static ProviderFailure busy(String message){return new ProviderFailure(message,false,false,true);}
 /** A sentence or language is temporarily unavailable, not a broken provider. */
 static final class RowDeferred extends IOException {
  final boolean retry;
  RowDeferred(String reason,boolean retry){super(reason);this.retry=retry;}
 }
 static Throwable unwrap(Throwable e){while(e.getCause()!=null&&(e instanceof java.lang.reflect.InvocationTargetException||e instanceof java.util.concurrent.ExecutionException))e=e.getCause();return e;}
 static ProviderFailure http(int status,String location,String body){String lower=body==null?"":body.toLowerCase(java.util.Locale.ROOT);if(status==456||status==402||((status==429||status==403)&&(lower.contains("insufficient_quota")||lower.contains("quota_exceeded")||lower.contains("dailylimitexceeded")||lower.contains("billing_hard_limit_reached"))))return new ProviderFailure("API key đã hết hạn mức (HTTP "+status+")",true,true);return http(status,location);}
 static ProviderFailure http(int status,String location){
  if(status>=300&&status<400)return new ProviderFailure(location!=null&&location.contains("google.com/sorry")?"Google giới hạn truy cập (HTTP "+status+"). Dùng ML Kit hoặc Index-Translate.":"Dịch vụ chuyển hướng (HTTP "+status+"); kiểm tra endpoint.",true);
  if(status==401||status==403)return new ProviderFailure("Dịch vụ từ chối truy cập (HTTP "+status+"); kiểm tra xác thực hoặc chọn dịch vụ khác.",true);
  if(status==429)return new ProviderFailure("Dịch vụ giới hạn tốc độ (HTTP 429). Tạm dừng và thử lại sau.",true);
  if(status==404||status==400||status==422)return new ProviderFailure("API HTTP "+status+"; kiểm tra endpoint, model hoặc cặp ngôn ngữ.",true);
  return new ProviderFailure("API HTTP "+status,status<500);
 }
 static String reason(Throwable e){e=unwrap(e);if(e instanceof ProviderFailure||e instanceof RowDeferred||e instanceof yuri.vnsvault.shared.LiveRowFailure)return e.getMessage();if(e instanceof UnknownHostException)return "Không phân giải được địa chỉ dịch vụ";if(e instanceof SocketTimeoutException)return "Kết nối dịch vụ quá thời gian chờ";if(e instanceof SSLException)return "Lỗi kết nối HTTPS";if(e instanceof org.json.JSONException)return "Dịch vụ trả dữ liệu không đúng JSON";return e.getMessage()==null?"Lỗi "+e.getClass().getSimpleName():e.getClass().getSimpleName()+": "+safe(e.getMessage());}
 static String safe(String s){return s.replaceAll("https?://[^\\s]+","[URL]").replaceAll("[\\r\\n]+"," ").substring(0,Math.min(s.replaceAll("https?://[^\\s]+","[URL]").replaceAll("[\\r\\n]+"," ").length(),170));}
}
