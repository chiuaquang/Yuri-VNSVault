package yuri.vnsvault.vn;
import java.net.*;
import java.util.*;
import org.json.*;
final class GoogleFreeTest {
 static void check(boolean condition){if(!condition)throw new AssertionError();}
 static void fails(String body)throws Exception{try{GoogleFree.parse(body);throw new AssertionError("Expected invalid body");}catch(ProviderFailure e){check(e.stop);}}
 public static void main(String[] args)throws Exception {
  String url=GoogleFree.url("Hello & world? #你好","en","vi");
  check(url.contains("sl=en&tl=vi&dt=t&q=Hello+%26+world%3F+%23"));
  check(GoogleFree.url("Hello","auto","zh-TW").contains("sl=auto&tl=zh-TW"));
  check(GoogleFree.parse("[[[\"Xin chào\",\"Hello\"],[\" thế giới\",\" world\"]],null,\"en\"]").equals("Xin chào thế giới"));
  fails("<html>Sorry</html>");fails("[[]]");fails("[[[null,\"abc\"]]]");fails("[[[42,\"abc\"]]]");
  check(((ProviderFailure)GoogleFree.httpError(429,null,"")).stop);
  check(((ProviderFailure)GoogleFree.httpError(403,null,"")).stop);
  check(!((ProviderFailure)GoogleFree.httpError(503,null,"")).stop);
  String validBody="[[[\"Xin chào\",\"Hello\"]],null,\"en\"]";
  check(GoogleFree.parse(")]}'\n"+validBody).equals("Xin chào"));
  check(GoogleFree.parse("[[null,[\"Xin chào\",\"Hello\"]]]").equals("Xin chào"));
  try{GoogleFree.parse("<html>captcha verification</html>");throw new AssertionError("Expected verification failure");}catch(ProviderFailure e){check(e.stop&&e.getMessage().contains("xác minh"));}
  String initial=GoogleFree.url("Hello","en","vi");
  String redirect=GoogleFree.ENDPOINT+"?tl=vi&q=Hello&client=gtx&dt=t&sl=en&hl=en";
  int[] hops={0};
  check(GoogleFree.translate("Hello","en","vi",u->{if(hops[0]++==0){check(u.equals(initial));throw GoogleFree.httpError(302,redirect,"");}check(u.equals(redirect));return validBody;},()->false).equals("Xin chào")&&hops[0]==2);
  check(GoogleFree.redirect(initial,initial,new GoogleFree.Redirect(307,"?tl=vi&q=Hello&client=gtx&dt=t&sl=en&hl=en")).equals(redirect));
  String[] rejected={"https://www.google.com/sorry/index","https://consent.google.com/","http://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=vi&dt=t&q=Hello","https://translate.googleapis.com/translate_a/other?client=gtx&sl=en&tl=vi&dt=t&q=Hello",GoogleFree.ENDPOINT+"?client=gtx&sl=en&tl=vi&dt=t&q=Different",initial+"&tl=de",initial+"&continue=https://other.invalid",initial+"#fragment","https://translate.googleapis.com@other.invalid/translate_a/single?client=gtx&sl=en&tl=vi&dt=t&q=Hello"};
  for(String location:rejected){
   int[] count={0};try{GoogleFree.translate("Hello","en","vi",u->{count[0]++;throw GoogleFree.httpError(302,location,"");},()->false);throw new AssertionError("Unsafe redirect accepted");}catch(ProviderFailure e){check(e.stop&&count[0]==1&&!e.getMessage().contains("Hello"));}
  }
  try{GoogleFree.translate("Hello","en","vi",u->{throw GoogleFree.httpError(302,initial,"");},()->false);throw new AssertionError("Redirect cycle accepted");}catch(ProviderFailure e){check(e.stop&&e.getMessage().contains("lặp"));}
  check(((ProviderFailure)GoogleFree.httpError(302,null,"")).getMessage().contains("thiếu"));
  try{GoogleFree.translate("Hello","en","vi",u->{throw new UnknownHostException("internal");},()->false);throw new AssertionError("DNS error lost");}catch(ProviderFailure e){check(!e.stop&&e.getMessage().contains("DNS"));}
  try{GoogleFree.translate("Hello","en","vi",u->{throw new javax.net.ssl.SSLHandshakeException("internal");},()->false);throw new AssertionError("TLS error lost");}catch(ProviderFailure e){check(e.stop&&e.getMessage().contains("bảo mật"));}
  String longText=("Hello 世界 😃 ").repeat(1000);
  List<String> chunks=GoogleFree.chunks(longText);
  check(chunks.size()>1&&String.join("",chunks).equals(longText));
  for(String chunk:chunks)check(URLEncoder.encode(chunk,"UTF-8").length()<=GoogleFree.MAX_ENCODED_LENGTH);
  String echoed=GoogleFree.translate(longText,"en","vi",u->{
   String value=URLDecoder.decode(u.substring(u.indexOf("&q=")+3),"UTF-8");
   return new JSONArray().put(new JSONArray().put(new JSONArray().put(value).put(value))).toString();
  },()->false);
  check(echoed.equals(longText));
  try{GoogleFree.translate("hello","en","vi",u->{throw new AssertionError("Unexpected request");},()->true);throw new AssertionError("Expected cancellation");}catch(java.io.InterruptedIOException good){}
  String source="Hello [mc_name]!\n{color=#fff}Long line{/color}";
  String replaced=ProtectedTranslation.translate(source,t->GoogleFree.translate(t,"en","vi",u->{
   String val=URLDecoder.decode(u.substring(u.indexOf("&q=")+3),"UTF-8");
   return new JSONArray().put(new JSONArray().put(new JSONArray().put(val.toUpperCase(Locale.ROOT)).put(val))).toString();
  },()->false));
  check(replaced.contains("[mc_name]")&&replaced.contains("{color=#fff}")&&replaced.contains("{/color}")&&replaced.contains("\n"));
  int[] dispatch={0};
  LiveTranslationSession.Transport transport=new LiveTranslationSession.Transport(){
   public String http(String u,String body,String auth)throws Exception{check(body==null&&auth==null);if(dispatch[0]++==0){check(u.equals(initial));throw GoogleFree.httpError(302,redirect,"");}check(u.equals(redirect));return validBody;}
   public String mlkit(String t,String from,String to){throw new AssertionError("Provider silently changed");}
   public String offline(String provider,String t,String from,String to){throw new AssertionError("Provider silently changed");}
  };
  try(LiveTranslationSession live=new LiveTranslationSession(null,"en","vi","google","","","",transport)){
   check(live.translateGameText("Hello").equals("Xin chào")&&dispatch[0]==2);
  }
  System.out.println("GoogleFreeTest passed");
 }
}
