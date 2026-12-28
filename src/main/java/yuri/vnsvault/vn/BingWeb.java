package yuri.vnsvault.vn;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.regex.*;
import org.json.*;
import yuri.vnsvault.shared.LiveRowFailure;

/** Experimental public Bing web translation. Uses only an ordinary session
 * issued by Bing; never retries a rejection, rotates identities or keys, or
 * sends fabricated warm-up requests. No supplied plugin code is embedded. */
final class BingWeb implements Closeable {
 static final String ORIGIN="https://www.bing.com", PAGE=ORIGIN+"/translator";
 private final CookieManager cookies=new CookieManager(null,CookiePolicy.ACCEPT_ORIGINAL_SERVER);
 private Session session;
 private int requestNumber;
 private volatile HttpURLConnection connection;
 private volatile boolean closed;
 static final class Session {
  final String ig,iid,key,token;
  final long created;
  Session(String i,String d,String k,String t){ig=i;iid=d;key=k;token=t;created=System.currentTimeMillis();}
 }
 private static String match(String html,String pattern)throws ProviderFailure{
  Matcher m=Pattern.compile(pattern).matcher(html);
  if(!m.find())throw new ProviderFailure("Bing Free: trang web đã đổi hoặc không cấp phiên dịch.",true);
  return m.group(1);
 }
 static Session parseSession(String html)throws Exception{
  String ig=match(html,"IG:\\s*\"([A-Za-z0-9]+)\"");
  String iid=match(html,"id=\"rich_tta\"\\s+data-iid=\"([A-Za-z0-9._-]+)\"");
  JSONArray keys=new JSONArray(match(html,"params_AbusePreventionHelper\\s*=\\s*(\\[[^\\]\\r\\n]{1,4096}\\])"));
  String key=keys.get(0).toString(),token=keys.getString(1);
  if(!key.matches("[0-9]{1,30}")||token.isEmpty()||token.length()>2048)throw new ProviderFailure("Bing Free: phiên dịch không hợp lệ.",true);
  return new Session(ig,iid,key,token);
 }
 static String language(String code,boolean from){
  if(from&&"auto".equals(code))return "auto-detect";
  if("zh-CN".equalsIgnoreCase(code)||"zh".equalsIgnoreCase(code))return "zh-Hans";
  if("zh-TW".equalsIgnoreCase(code))return "zh-Hant";
  return code;
 }
 static String encode(String s)throws Exception{return URLEncoder.encode(s,"UTF-8");}
 static String form(Session s,String raw,String from,String to)throws Exception{
  return "fromLang="+encode(language(from,true))+"&to="+encode(language(to,false))+"&text="+encode(raw)+"&key="+encode(s.key)+"&token="+encode(s.token);
 }
 static String parseTranslation(String raw)throws Exception{
  Object value=new JSONTokener(raw).nextValue();
  if(value instanceof JSONObject){
   int status=((JSONObject)value).optInt("statusCode",0);
   if(status!=0)throw failure(status);
   throw new ProviderFailure("Bing Free: phản hồi không có bản dịch.",true);
  }
  JSONArray array=(JSONArray)value;
  JSONObject first=array.getJSONObject(0);int status=first.optInt("statusCode",0);
  if(status!=0&&status!=200)throw failure(status);
  String out=first.getJSONArray("translations").getJSONObject(0).getString("text");
  if(out.trim().isEmpty())throw LiveRowFailure.invalid();
  return out;
 }
 static ProviderFailure failure(int status){
  if(status==401||status==403||status==429||status>=300&&status<400)
   return new ProviderFailure("Bing Free bị từ chối hoặc giới hạn (HTTP "+status+"). Dừng và chọn ML Kit hoặc thử lại sau.",true);
  return new ProviderFailure("Bing Free: HTTP "+status,status<500);
 }
 private void check(BooleanSupplier cancelled)throws InterruptedIOException{
  if(closed||cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã dừng");
 }
 private String request(String url,String body,BooleanSupplier cancelled)throws Exception{
  check(cancelled); URI uri=new URI(url);
  if(!"https".equals(uri.getScheme())||!"www.bing.com".equals(uri.getHost())||uri.getPort()!=-1)throw new ProviderFailure("Bing Free: địa chỉ không hợp lệ.",true);
  HttpURLConnection h=(HttpURLConnection)uri.toURL().openConnection();connection=h;
  try{
   h.setInstanceFollowRedirects(false);h.setConnectTimeout(8000);h.setReadTimeout(12000);
   h.setRequestProperty("User-Agent","YuriVNSVault/0.2.35");
   h.setRequestProperty("Accept",body==null?"text/html":"application/json");
   for(Map.Entry<String,List<String>> e:cookies.get(uri,Collections.emptyMap()).entrySet())
    if(e.getKey()!=null&&!e.getValue().isEmpty())h.setRequestProperty(e.getKey(),String.join("; ",e.getValue()));
   if(body!=null){
    h.setRequestMethod("POST");h.setDoOutput(true);
    h.setRequestProperty("Content-Type","application/x-www-form-urlencoded; charset=UTF-8");
    h.setRequestProperty("Origin",ORIGIN);h.setRequestProperty("Referer",PAGE);
    byte[] bytes=body.getBytes(StandardCharsets.UTF_8);
    h.setFixedLengthStreamingMode(bytes.length);
    try(OutputStream os=h.getOutputStream()){os.write(bytes);}
   }
   int status=h.getResponseCode();if(status!=200)throw failure(status);
   cookies.put(uri,h.getHeaderFields());
   try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
    byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){check(cancelled);if(out.size()+n>3*1024*1024)throw new IOException("Bing Free: phản hồi quá lớn");out.write(b,0,n);}
    return out.toString("UTF-8");
   }
  }finally{connection=null;h.disconnect();}
 }
 synchronized String translate(String text,String from,String to,BooleanSupplier cancelled)throws Exception{
  check(cancelled);
  if(text.length()>2000)throw new LiveRowFailure(LiveRowFailure.SKIP,"Bing Free: tối đa 2.000 ký tự mỗi đoạn.");
  try{
   // Refresh normally only before a request if a successfully issued session
   // is old. A server rejection is returned immediately, never bypassed.
   if(session==null||System.currentTimeMillis()-session.created>300000){session=parseSession(request(PAGE,null,cancelled));requestNumber=0;}
   String url=ORIGIN+"/ttranslatev3?IG="+encode(session.ig)+"&IID="+encode(session.iid+"."+(++requestNumber));
   return parseTranslation(request(url,form(session,text,from,to),cancelled));
  }catch(ProviderFailure e){if(e.stop){session=null;closed=true;}throw e;}
 }
 public void close(){closed=true;HttpURLConnection h=connection;if(h!=null)h.disconnect();}
}
