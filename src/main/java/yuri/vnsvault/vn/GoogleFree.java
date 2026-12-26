package yuri.vnsvault.vn;

import java.net.*;
import java.io.*;
import javax.net.ssl.SSLException;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import org.json.*;

/** Unofficial public Google Translate endpoint; no keys, cookies or limit bypass. */
final class GoogleFree {
 static final String ENDPOINT="https://translate.googleapis.com/translate_a/single";
 static final int MAX_ENCODED_LENGTH=5500;
 static final int MAX_REDIRECTS=2;
 static final ReentrantLock REQUEST=new ReentrantLock(true);
 interface Request { String get(String url)throws Exception; }
 interface Cancelled { boolean get(); }
 /** Internal only: the Location may contain source dialogue; never include it in exceptions shown to users. */
 static final class Redirect extends IOException{
  final int status;final String location;
  Redirect(int status,String location){super("Google Free chuyển hướng HTTP "+status);this.status=status;this.location=location;}
 }


 static String url(String text,String source,String target)throws Exception {
  if(!source.equals(TranslationLanguage.normalize(source,true))||!target.equals(TranslationLanguage.normalize(target,false))||source.equals(target))
   throw new ProviderFailure("Google Free: cặp ngôn ngữ không hợp lệ.",true);
  return ENDPOINT+"?client=gtx&sl="+URLEncoder.encode(source,"UTF-8")+"&tl="+URLEncoder.encode(target,"UTF-8")+"&dt=t&q="+URLEncoder.encode(text,"UTF-8");
 }

 static String parse(String raw)throws Exception {
  try {
   String payload=raw==null?"":raw.trim();
   if(payload.startsWith(")]}'")){int newline=payload.indexOf('\n');if(newline<0)throw new JSONException("Invalid XSSI envelope");payload=payload.substring(newline+1).trim();}
   if(payload.startsWith("<"))throw new JSONException("HTML response");
   if(payload.startsWith("{")){
    JSONObject error=new JSONObject(payload).optJSONObject("error");
    if(error!=null){int code=error.optInt("code",0);if(code>=400&&code<=599)throw httpError(code,null,"");}
   }
   JSONArray segments=new JSONArray(payload).getJSONArray(0);
   StringBuilder result=new StringBuilder();
   for(int i=0;i<segments.length();i++){
    if(segments.isNull(i))continue;JSONArray segment=segments.getJSONArray(i);
    if(segment.isNull(0)){
     if(!segment.isNull(1))throw new JSONException("Missing translation");
     continue;
    }
    Object translated=segment.get(0);
    if(!(translated instanceof String))throw new JSONException("Invalid translation");
    result.append((String)translated);
   }
   if(result.toString().trim().isEmpty())throw new JSONException("Empty translation");
   return result.toString();
  }catch(JSONException e){
   String lower=raw==null?"":raw.substring(0,Math.min(raw.length(),4096)).toLowerCase(Locale.ROOT);
   if(lower.contains("captcha")||lower.contains("unusual traffic")||lower.contains("/sorry/")||lower.contains("consent.google"))
    throw new ProviderFailure("Google Free trả trang xác minh/giới hạn thay vì bản dịch. Yuri không tự vượt xác minh; thử lại sau hoặc chọn dịch vụ khác.",true);
   throw new ProviderFailure("Google Free trả dữ liệu không đúng định dạng (HTTP 200). Kiểm tra kết nối hoặc thử lại sau.",true);
  }
 }

 static List<String> chunks(String text)throws Exception {
  ArrayList<String> out=new ArrayList<>();
  for(int offset=0;offset<text.length();){
   int end=offset,bytes=0,boundary=-1;
   while(end<text.length()){
    int cp=text.codePointAt(end),width=Character.charCount(cp);
    int encoded=URLEncoder.encode(text.substring(end,end+width),"UTF-8").length();
    if(bytes+encoded>MAX_ENCODED_LENGTH)break;
    bytes+=encoded;end+=width;
    if(Character.isWhitespace(cp))boundary=end;
   }
   if(end<text.length()&&boundary>offset)end=boundary;
   out.add(text.substring(offset,end));offset=end;
  }
  return out;
 }

 static String translate(String text,String source,String target,Request request,Cancelled cancelled)throws Exception{
  return translate(text,source,target,request,cancelled,false);
 }
 static String translate(String text,String source,String target,Request request,Cancelled cancelled,boolean live)throws Exception{
  if(live){if(!REQUEST.tryLock(2,java.util.concurrent.TimeUnit.SECONDS))throw ProviderFailure.busy("Google Free đang xử lý câu khác; sẽ thử lại");}
  else REQUEST.lockInterruptibly();
  try{
   StringBuilder out=new StringBuilder();
   for(String chunk:chunks(text)){
    if(cancelled.get()||Thread.currentThread().isInterrupted())throw new java.io.InterruptedIOException("Đã dừng");
    int begin=0,end=chunk.length();
    while(begin<end&&Character.isWhitespace(chunk.charAt(begin)))begin++;
    while(end>begin&&Character.isWhitespace(chunk.charAt(end-1)))end--;
    out.append(chunk,0,begin);
    if(begin<end){
     String original=chunk.substring(begin,end), translated=fetch(url(original,source,target),request,cancelled);
     // A single natural-language span cannot introduce a new game text line.
     // ProtectedTranslation has already separated original CR/LF tokens.
     if(!original.contains("\n")&&!original.contains("\r"))translated=translated.replaceAll("[\\r\\n]+"," ");
     out.append(translated);
    }
    out.append(chunk,end,chunk.length());
   }
   return out.toString();
  }finally{REQUEST.unlock();}
 }

 static String fetch(String initial,Request request,Cancelled cancelled)throws Exception{
  String current=initial;Set<String> visited=new HashSet<>();visited.add(initial);
  for(int i=0;;i++){
   if(cancelled.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã dừng");
   try{return parse(request.get(current));}
   catch(Redirect redirect){
    if(i>=MAX_REDIRECTS)throw new ProviderFailure("Google Free chuyển hướng quá nhiều lần (HTTP "+redirect.status+"). Tạm dừng để tránh gửi lại văn bản.",true);
    current=redirect(initial,current,redirect);
    if(!visited.add(current))throw new ProviderFailure("Google Free chuyển hướng lặp lại (HTTP "+redirect.status+"). Thử lại sau.",true);
   }catch(SSLException e){
    throw new ProviderFailure("Google Free: kết nối HTTPS không xác thực được. Kiểm tra ngày giờ máy, chứng chỉ/mạng; Yuri không tắt kiểm tra bảo mật.",true);
   }catch(SocketTimeoutException e){
    throw new ProviderFailure("Google Free: kết nối quá thời gian chờ. Kiểm tra mạng và thử lại sau.",false);
   }catch(UnknownHostException e){
    throw new ProviderFailure("Google Free: không phân giải được translate.googleapis.com. Kiểm tra mạng/DNS.",false);
   }catch(ConnectException e){
    throw new ProviderFailure("Google Free: không kết nối được translate.googleapis.com. Kiểm tra mạng.",false);
   }
  }
 }
 static Map<String,String> query(URI uri)throws Exception{
  Map<String,String> out=new LinkedHashMap<>();String raw=uri.getRawQuery();if(raw==null)return out;
  for(String part:raw.split("&",-1)){
   int equals=part.indexOf('=');if(equals<=0)throw new IOException("Invalid redirect query");
   String name=URLDecoder.decode(part.substring(0,equals),"UTF-8");
   String value=URLDecoder.decode(part.substring(equals+1),"UTF-8");
   if(out.put(name,value)!=null)throw new IOException("Duplicate redirect query");
  }
  return out;
 }
 static String redirect(String original,String current,Redirect response)throws ProviderFailure{
  String loc=response.location;
  try{
   if(loc==null||loc.isEmpty()||loc.length()>9000||loc.contains("\r")||loc.contains("\n")||loc.contains("\\"))throw new IOException("Invalid Location");
   URI base=new URI(current),target;
   if(loc.startsWith("?"))target=new URI(base.getScheme()+"://"+base.getRawAuthority()+base.getRawPath()+loc);
   else target=base.resolve(new URI(loc));
   String host=target.getHost(),path=target.getRawPath();
   if((host!=null&&(host.equalsIgnoreCase("consent.google.com")||host.equalsIgnoreCase("accounts.google.com")))||path!=null&&(path.toLowerCase(Locale.ROOT).contains("/sorry")||path.toLowerCase(Locale.ROOT).contains("captcha")||path.toLowerCase(Locale.ROOT).contains("/consent")))
    throw new ProviderFailure("Google Free yêu cầu xác minh/đồng ý (HTTP "+response.status+"). Yuri không tự vượt xác minh; dùng dịch vụ khác hoặc thử lại sau.",true);
   // Follow only the server's same-origin HTTPS redirect to the identical API
   // resource. Preserve every translation input; never forward game text elsewhere.
   if(!"https".equalsIgnoreCase(target.getScheme())||!"translate.googleapis.com".equalsIgnoreCase(host)||target.getRawUserInfo()!=null||
      (target.getPort()!=-1&&target.getPort()!=443)||target.getRawFragment()!=null||!"/translate_a/single".equals(path))
    throw new ProviderFailure("Google Free chuyển hướng khỏi API (HTTP "+response.status+"). Yuri không gửi văn bản game đến địa chỉ khác; kiểm tra mạng hoặc thử lại sau.",true);
   Map<String,String> expected=query(new URI(original)),actual=query(target);
   for(String key:Arrays.asList("client","sl","tl","dt","q"))if(!Objects.equals(expected.get(key),actual.get(key))||!actual.containsKey(key))throw new IOException("Changed query");
   for(String key:actual.keySet())if(key.toLowerCase(Locale.ROOT).matches(".*(?:captcha|consent|continue|redirect|sorry|token).*"))throw new IOException("Unsafe query");
   return target.toASCIIString();
  }catch(ProviderFailure e){throw e;}catch(Exception e){
   throw new ProviderFailure("Google Free chuyển hướng không hợp lệ hoặc đổi dữ liệu yêu cầu (HTTP "+response.status+"). Dừng an toàn, không gửi lại.",true);
  }
 }
 static IOException httpError(int status,String location,String body){
  if(status==301||status==302||status==303||status==307||status==308){
   if(location!=null&&!location.trim().isEmpty())return new Redirect(status,location.trim());
   return new ProviderFailure("Google Free chuyển hướng (HTTP "+status+") nhưng thiếu địa chỉ đích. Kiểm tra mạng hoặc thử lại sau.",true);
  }
  if(status==403||status==429)
   return new ProviderFailure("Google Free giới hạn hoặc từ chối truy cập (HTTP "+status+"). Tạm dừng, thử lại sau hoặc dùng ML Kit / dịch vụ khác.",true);
  return ProviderFailure.http(status,location,body);
 }
}
