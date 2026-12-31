package yuri.vnsvault.vn;

import android.content.*;
import org.json.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;

/** Chat uses the configured OpenAI-compatible profile, never embeds keys. */
final class YuriChatClient implements AutoCloseable {
 static final String PROFILE="yuri-free";
 static final String PREF="translation_models";
 private volatile boolean closed;private volatile HttpURLConnection connection;
 static boolean separate(Context c){return c.getSharedPreferences(PREF,0).getBoolean("yuri-chat.separate",true);}
 static String provider(Context c){return separate(c)?PROFILE:"ai";}
 static ModelSettings.Profile profile(Context c)throws Exception{return ModelSettings.get(c,provider(c));}
 YuriChatProtocol.Reply ask(Context c,String mode,String engine,String rules,String file,JSONArray history,String question,boolean cheat,String replyTo,String gameTitle)throws Exception {
  String provider=provider(c);ModelSettings.Profile p=ModelSettings.get(c,provider);
  if(!ModelSettings.validEndpoint(p.endpoint)||p.model.trim().isEmpty())throw new ProviderFailure("Cấu hình API và model trong Yuri AI",true);
  URL base=new URL(p.endpoint);if(p.keys.isEmpty()&&("api.meoai.top".equalsIgnoreCase(base.getHost())||!separate(c))&&!"localhost".equals(base.getHost())&&!"127.0.0.1".equals(base.getHost()))throw new ProviderFailure("Nhập API key trong Yuri AI hoặc Cài đặt → Models",true);
  String url=p.endpoint.replaceAll("/+$","");if(!url.endsWith("/chat/completions"))url+="/chat/completions";final String target=url;
  String body=YuriChatProtocol.request(p.model,mode,engine,rules,file,history,question,cheat,replyTo,gameTitle).toString();
  String raw=ModelSettings.pool(provider,p).run(key->post(target,body,key));
  JSONObject response=new JSONObject(raw);
  return YuriChatProtocol.parse(response.getJSONArray("choices").getJSONObject(0).getJSONObject("message").getString("content"),mode,cheat);
 }
 private String post(String target,String body,String key)throws Exception{
  if(closed)throw new InterruptedIOException("Đã đóng");
  HttpURLConnection h=(HttpURLConnection)new URL(target).openConnection();connection=h;
  try{
   if(closed)throw new InterruptedIOException("Đã đóng");
   h.setInstanceFollowRedirects(false);h.setConnectTimeout(10000);h.setReadTimeout(60000);h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json; charset=utf-8");h.setRequestProperty("Accept","application/json");
   if(!key.isEmpty())h.setRequestProperty("Authorization","Bearer "+key);
   try(OutputStream out=h.getOutputStream()){out.write(body.getBytes(StandardCharsets.UTF_8));}
   int code=h.getResponseCode();if(code<200||code>=300){String error="";try(InputStream in=h.getErrorStream()){if(in!=null)error=read(in,16384);}catch(IOException ignored){}throw ProviderFailure.http(code,h.getHeaderField("Location"),error);}
   try(InputStream in=h.getInputStream()){return read(in,512*1024);}
  }finally{connection=null;h.disconnect();}
 }
 static String read(InputStream in,int max)throws IOException{
  ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] block=new byte[4096];int n;
  while((n=in.read(block))!=-1){if(out.size()+n>max)throw new IOException("Nội dung quá lớn; hãy chọn đoạn ngắn hơn");out.write(block,0,n);}
  try{return StandardCharsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(out.toByteArray())).toString();}
  catch(java.nio.charset.CharacterCodingException ex){throw new IOException("Chỉ hỗ trợ tệp văn bản UTF-8");}
 }
 public void close(){closed=true;HttpURLConnection h=connection;if(h!=null)new Thread(h::disconnect,"yuri-chat-cancel").start();}
}
