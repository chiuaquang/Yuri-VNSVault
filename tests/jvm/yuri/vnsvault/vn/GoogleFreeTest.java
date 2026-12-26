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
  check(GoogleFree.httpError(429,null,"").stop);
  check(GoogleFree.httpError(403,null,"").stop);
  check(!GoogleFree.httpError(503,null,"").stop);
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
  System.out.println("GoogleFreeTest passed");
 }
}
