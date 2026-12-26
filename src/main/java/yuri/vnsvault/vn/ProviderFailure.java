package yuri.vnsvault.vn;
import java.io.IOException;
import java.net.*;
import javax.net.ssl.SSLException;
final class ProviderFailure extends IOException {
 final boolean stop;
 ProviderFailure(String message,boolean stop){super(message);this.stop=stop;}
 static ProviderFailure http(int status,String location){
  if(status>=300&&status<400)return new ProviderFailure(location!=null&&location.contains("google.com/sorry")?"Google giới hạn truy cập (HTTP "+status+"). Dùng ML Kit hoặc Index-Translate.":"Dịch vụ chuyển hướng (HTTP "+status+"); kiểm tra endpoint.",true);
  if(status==401||status==403)return new ProviderFailure("Dịch vụ từ chối truy cập (HTTP "+status+"); kiểm tra xác thực hoặc chọn dịch vụ khác.",true);
  if(status==429)return new ProviderFailure("Dịch vụ giới hạn tốc độ (HTTP 429). Tạm dừng và thử lại sau.",true);
  if(status==404||status==400||status==422)return new ProviderFailure("API HTTP "+status+"; kiểm tra endpoint, model hoặc cặp ngôn ngữ.",true);
  return new ProviderFailure("API HTTP "+status,status<500);
 }
 static String reason(Throwable e){while(e.getCause()!=null&&e instanceof java.lang.reflect.InvocationTargetException)e=e.getCause();if(e instanceof ProviderFailure)return e.getMessage();if(e instanceof UnknownHostException)return "Không phân giải được địa chỉ dịch vụ";if(e instanceof SocketTimeoutException)return "Kết nối dịch vụ quá thời gian chờ";if(e instanceof SSLException)return "Lỗi kết nối HTTPS";if(e instanceof org.json.JSONException)return "Dịch vụ trả dữ liệu không đúng JSON";return e.getMessage()==null?"Lỗi "+e.getClass().getSimpleName():e.getClass().getSimpleName()+": "+safe(e.getMessage());}
 static String safe(String s){return s.replaceAll("https?://[^\\s]+","[URL]").replaceAll("[\\r\\n]+"," ").substring(0,Math.min(s.replaceAll("https?://[^\\s]+","[URL]").replaceAll("[\\r\\n]+"," ").length(),170));}
}
