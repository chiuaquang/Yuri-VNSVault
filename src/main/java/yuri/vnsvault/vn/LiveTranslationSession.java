package yuri.vnsvault.vn;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.locks.ReentrantLock;
import org.json.*;

/** Explicitly enabled per game, one bounded provider request at a time. */
final class LiveTranslationSession implements Closeable {
 final File file;final String source,target,provider,model,style,glossary;
 final ReentrantLock lock=new ReentrantLock();
 volatile boolean enabled=true;volatile String error="";volatile HttpURLConnection connection;String effectiveSource="";
 final LinkedHashMap<String,String> cache=new LinkedHashMap<>();
 final HashSet<String> translatedValues=new HashSet<>();
 int consecutiveFailures=0;
 LiveTranslationSession(File file,String source,String target,String provider,String model,String style,String glossary)throws Exception{
  this.file=file;this.source=source;this.target=target;this.provider=provider;this.model=model;this.style=style;this.glossary=glossary;
  if(file.isFile()){JSONObject j=new JSONObject(TranslationCore.read(file));for(Iterator<String> it=j.keys();it.hasNext();){String key=it.next(),v=j.optString(key);if(TranslationCore.valid(key,v)){cache.put(key,v);translatedValues.add(v);}}}
 }
 JSONObject result(JSONObject found,String reason,boolean working)throws JSONException{return new JSONObject().put("translations",found).put("error",reason).put("enabled",enabled).put("busy",working);}
 JSONObject translate(JSONArray lines)throws Exception{
  JSONObject found=new JSONObject();if(!enabled)return result(found,error.isEmpty()?"Dịch trực tiếp đang tắt":error,false);if(!lock.tryLock())return result(found,"",true);
  try{
   if(!enabled)return result(found,error,false);
   ArrayList<String> missing=new ArrayList<>();HashSet<String> seen=new HashSet<>();
   for(int i=0;i<Math.min(12,lines.length());i++){String t=lines.optString(i);if(t.length()>4096||!seen.add(t))continue;
    if(cache.containsKey(t)){found.put(t,cache.get(t));continue;}if(!translatedValues.contains(t)&&TranslationCore.useful(t))missing.add(t);
   }
   if(missing.isEmpty())return result(found,"",false);
   List<String> translations=new ArrayList<>();
   if(provider.equals("mlkit")&&effectiveSource.isEmpty()&&TranslationLanguage.AUTO.equals(source)){String sample=TranslationCore.PROTECTED.matcher(String.join("\n",missing)).replaceAll("");String raw=(String)Class.forName("yuri.vnsvault.vn.MlKitBridge").getMethod("detect",String.class).invoke(null,sample);effectiveSource=TranslationLanguage.detectedCode(raw);if(effectiveSource==null){effectiveSource="";throw new ProviderFailure("ML Kit: chưa nhận diện được nguồn; chọn thủ công trong Việt hóa",true);}}
   if(provider.equals("index"))translations=IndexTranslate.parse(http(IndexTranslate.ENDPOINT,IndexTranslate.request(missing,source,target,model,style,glossary).toString()),missing.size());
   else for(String t:missing){if(!enabled)break;translations.add(ProtectedTranslation.translate(t,this::translateOne));}
   if(!enabled)return result(found,"",false);
   boolean changed=false;
   for(int i=0;i<Math.min(missing.size(),translations.size());i++){String raw=missing.get(i),tr=translations.get(i);if(TranslationCore.valid(raw,tr)){found.put(raw,tr);cache.put(raw,tr);translatedValues.add(tr);changed=true;}}
   if(changed){save();consecutiveFailures=0;error="";}else{error="Dịch vụ không giữ đúng mã game";if(++consecutiveFailures>=3)enabled=false;}
   return result(found,error,false);
  }catch(Exception e){if(!enabled)return result(found,"",false);error=ProviderFailure.reason(e);if((e instanceof ProviderFailure&&((ProviderFailure)e).stop)||++consecutiveFailures>=3)enabled=false;return result(found,error,false);}finally{lock.unlock();}
 }
 String translateOne(String text)throws Exception{
  if(provider.equals("mlkit")){
   if(effectiveSource.isEmpty()){effectiveSource=source;if(TranslationLanguage.AUTO.equals(source)){String raw=(String)Class.forName("yuri.vnsvault.vn.MlKitBridge").getMethod("detect",String.class).invoke(null,text);effectiveSource=TranslationLanguage.detectedCode(raw);if(effectiveSource==null){effectiveSource="";throw new ProviderFailure("ML Kit: hãy chọn ngôn ngữ gốc cụ thể",true);}}if(!TranslationLanguage.mlKitCompatible(effectiveSource,target))throw new ProviderFailure("ML Kit: cặp ngôn ngữ không hỗ trợ",true);}
   if(!TranslationLanguage.mlKitCompatible(effectiveSource,target))throw new ProviderFailure("ML Kit: cặp ngôn ngữ không hỗ trợ",true);return (String)Class.forName("yuri.vnsvault.vn.MlKitBridge").getMethod("translate",String.class,String.class,String.class,boolean.class).invoke(null,text,TranslationLanguage.mlKitCode(effectiveSource),TranslationLanguage.mlKitCode(target),true);
  }
  String raw=http("https://translate.googleapis.com/translate_a/single?client=gtx&sl="+source+"&tl="+target+"&dt=t&q="+URLEncoder.encode(text,"UTF-8"),null);
  JSONArray a=new JSONArray(raw).getJSONArray(0);StringBuilder out=new StringBuilder();for(int i=0;i<a.length();i++)out.append(a.getJSONArray(i).optString(0));return out.toString();
 }
 String http(String url,String body)throws Exception{
  if(!enabled)throw new InterruptedIOException("Đã dừng");
  HttpURLConnection h=(HttpURLConnection)new URL(url).openConnection();connection=h;
  try{h.setInstanceFollowRedirects(false);h.setConnectTimeout(8000);h.setReadTimeout(25000);h.setRequestProperty("Accept","application/json");
   if(body!=null){h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("User-Agent","Index-Translate-Client/1.0");h.setRequestProperty("Content-Type","application/json; charset=utf-8");try(OutputStream out=h.getOutputStream()){out.write(body.getBytes(StandardCharsets.UTF_8));}}
   int status=h.getResponseCode();if(status<200||status>=300)throw ProviderFailure.http(status,h.getHeaderField("Location"));
   try(InputStream in=h.getInputStream();ByteArrayOutputStream b=new ByteArrayOutputStream()){FilesUtil.copy(in,b);return b.toString("UTF-8");}
  }finally{connection=null;h.disconnect();}
 }
 void save()throws Exception{
  if(!enabled)return;file.getParentFile().mkdirs();File tmp=File.createTempFile("live-dict-",".tmp",file.getParentFile());try{AssistConfig.write(tmp,new JSONObject(cache).toString());if(!tmp.renameTo(file))throw new IOException("Không lưu được từ điển realtime");}finally{tmp.delete();}
 }
 public void close(){enabled=false;HttpURLConnection h=connection;if(h!=null)new Thread(()->{try{h.disconnect();}catch(Exception ignored){}},"stop-live").start();}
}
