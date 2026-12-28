package yuri.vnsvault.shared;

import java.io.IOException;

/** A single row isn't a provider outage. Preserve the original display and
 * keep other rows queued. The wire kind crosses the signed Ren'Py broker. */
public final class LiveRowFailure extends IOException {
 private static final long serialVersionUID=1L;
 public static final String SKIP="skip", INVALID="invalid", DEFERRED="deferred";
 public final String kind;
 public LiveRowFailure(String kind,String reason){super(reason);this.kind=kind;}
 public static LiveRowFailure skip(){return new LiveRowFailure(SKIP,"Văn bản không phù hợp để dịch");}
 public static LiveRowFailure invalid(){return new LiveRowFailure(INVALID,"Câu dịch không giữ đúng mã game");}
 public static boolean known(String kind){return SKIP.equals(kind)||INVALID.equals(kind)||DEFERRED.equals(kind);}
 /** Compatibility with the previous main APK, which reported row failures
  * as generic IOExceptions. Never reinterpret authentication or HTTP limits. */
 public static String legacyKind(String message){
  if("IOException: Dịch vụ không giữ đúng mã game".equals(message)||"Dịch vụ không giữ đúng mã game".equals(message)
   ||"Bing Free: bản dịch rỗng.".equals(message)||"Bing Free: tối đa 2.000 ký tự mỗi đoạn.".equals(message))return INVALID;
  return "";
 }
}
