package yuri.vnsvault.vn;
import java.io.IOException;
import java.util.Locale;
/** Only explicit decoder evidence triggers a password dialog. Never persist secrets. */
final class ArchivePasswordRequired extends IOException {
 final boolean retry;
 ArchivePasswordRequired(boolean retry){super(retry?"Mật khẩu không đúng hoặc tệp nén bị lỗi.":"Tệp nén được bảo vệ bằng mật khẩu.");this.retry=retry;}
 static boolean detected(Throwable error){
  for(Throwable e=error;e!=null;e=e.getCause()){
   String type=e.getClass().getSimpleName(),msg=String.valueOf(e.getMessage()).toLowerCase(Locale.ROOT);
   if(type.equals("PasswordRequiredException")||type.equals("WrongPasswordException")||msg.contains("passphrase")||msg.contains("password")||msg.contains("encrypted")||msg.contains("encryption"))return true;
  }
  return false;
 }
}

/** Header/CRC failure before any extraction output: retrying the input source is safe. */
final class ArchiveHeaderFailure extends IOException {
 ArchiveHeaderFailure(String message,Throwable cause){super(message,cause);}
}

/** CRC or truncated output; a fresh input may help but verification is mandatory. */
final class ArchiveDataFailure extends IOException {
 ArchiveDataFailure(String message,Throwable cause){super(message,cause);}
}
