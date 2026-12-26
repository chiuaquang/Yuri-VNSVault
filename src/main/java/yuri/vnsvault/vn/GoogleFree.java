package yuri.vnsvault.vn;

import java.net.URLEncoder;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import org.json.*;

/** Unofficial public Google Translate endpoint; no keys, cookies or limit bypass. */
final class GoogleFree {
 static final String ENDPOINT="https://translate.googleapis.com/translate_a/single";
 static final int MAX_ENCODED_LENGTH=5500;
 static final ReentrantLock REQUEST=new ReentrantLock(true);
 interface Request { String get(String url)throws Exception; }
 interface Cancelled { boolean get(); }

 static String url(String text,String source,String target)throws Exception {
  if(!source.equals(TranslationLanguage.normalize(source,true))||!target.equals(TranslationLanguage.normalize(target,false))||source.equals(target))
   throw new ProviderFailure("Google Free: cặp ngôn ngữ không hợp lệ.",true);
  return ENDPOINT+"?client=gtx&sl="+URLEncoder.encode(source,"UTF-8")+"&tl="+URLEncoder.encode(target,"UTF-8")+"&dt=t&q="+URLEncoder.encode(text,"UTF-8");
 }

 static String parse(String raw)throws Exception {
  try {
   JSONArray segments=new JSONArray(raw).getJSONArray(0);
   StringBuilder result=new StringBuilder();
   for(int i=0;i<segments.length();i++){
    JSONArray segment=segments.getJSONArray(i);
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
   throw new ProviderFailure("Google Free trả dữ liệu không đúng định dạng. Thử lại sau hoặc chọn dịch vụ khác.",true);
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
    if(begin<end)out.append(parse(request.get(url(chunk.substring(begin,end),source,target))));
    out.append(chunk,end,chunk.length());
   }
   return out.toString();
  }finally{REQUEST.unlock();}
 }

 static ProviderFailure httpError(int status,String location,String body){
  if(status==403||status==429||status>=300&&status<400)
   return new ProviderFailure("Google Free giới hạn hoặc từ chối truy cập (HTTP "+status+"). Tạm dừng, thử lại sau hoặc dùng ML Kit / dịch vụ khác.",true);
  return ProviderFailure.http(status,location,body);
 }
}
