package yuri.vnsvault.vn;

/** Native WebView resource streaming is an EasyRPG-specific optimization.
 * Preserve the session-cookie requirement and existing blocked-origin/proxy
 * behavior of every other web engine. */
final class EasyRpgWebPolicy {
 private EasyRpgWebPolicy(){}
 static boolean enabled(String engine,Boolean cookieWritten){return "RPG Maker 2000/2003".equals(engine)&&Boolean.TRUE.equals(cookieWritten);}
 static boolean nativeGet(boolean enabled,String host,String url,String method){
  return enabled&&host!=null&&url!=null&&url.startsWith(host+"/__tsumigeya__/easyrpg/")&&("GET".equals(method)||"HEAD".equals(method));
 }
 static boolean fallback(boolean enabled,boolean critical,int status){return enabled&&critical&&status==403;}
}
