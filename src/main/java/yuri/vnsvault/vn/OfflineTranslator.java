package yuri.vnsvault.vn;

import android.content.Context;
import android.os.Build;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import org.json.*;

/** One CPU-only llama.cpp model resident, shared by batch, live and signed Ren'Py broker. */
final class OfflineTranslator {
 private static final ReentrantLock lock=new ReentrantLock(true);
 private static final ScheduledExecutorService idle=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"yuri-offline-idle");t.setDaemon(true);return t;});
 private static volatile Process process;private static volatile HttpURLConnection activeHttp;private static String modelId="",token="",address="";private static ScheduledFuture<?> expiry;
 static boolean obviousUntranslated(String from,String to,String original,String output){
  if(!"en".equals(from)||!"vi".equals(to))return false;
  String clean=TranslationCore.PROTECTED.matcher(original).replaceAll(" ").trim();
  // Leave short labels and proper names alone. A long English sentence repeated verbatim is not a translation.
  return original.trim().equalsIgnoreCase(output.trim())&&clean.matches("(?s).*[A-Za-z].*")&&clean.split("\\s+").length>=5&&clean.matches("(?s).*(?i:\\b(the|and|is|was|are|were|he|she|you|they|that|it|to|of|his|her|my|this|with|can't)\\b).*");
 }
 static String gameText(Context c,String id,String from,String to,String original,BooleanSupplier stop)throws Exception{
  return gameText(c,id,from,to,original,stop,false);
 }
 static String gameText(Context c,String id,String from,String to,String original,BooleanSupplier stop,boolean live)throws Exception{
  // Never send real inline engine tokens to a model. Keep full sentence
  // context for plain text; for mixed dialogue mask tokens first and restore
  // only exact markers. Small models that alter markers fall back to natural spans.
  if(!TranslationCore.useful(original))throw new ProviderFailure("Bỏ qua mã game, không có văn bản để dịch.",false);
  if(!TranslationCore.PROTECTED.matcher(original).find()&&!original.contains("\n")&&!original.contains("\r")){
   String output=request(c,id,from,to,original,stop,live);
   if(TranslationCore.valid(original,output))return output;
   throw new ProtectedTranslation.InvalidResponse("Model không giữ đúng văn bản.");
  }
  ProtectedTranslation.Batch masked=ProtectedTranslation.mask(Collections.singletonList(original));
  try{
   String output=request(c,id,from,to,masked.inputs.get(0),stop,live);
   String restored=masked.restore(Collections.singletonList(output)).get(0);
   if(TranslationCore.valid(original,restored)&&!obviousUntranslated(from,to,original,restored))return restored;
  }catch(ProviderFailure ex){if(ex.stop||ex.busy)throw ex;}
  String safe=ProtectedTranslation.translate(original,text->request(c,id,from,to,text,stop,live));
  if(!TranslationCore.valid(original,safe)||obviousUntranslated(from,to,original,safe))throw new ProtectedTranslation.InvalidResponse("Model không giữ đúng mã game hoặc chưa dịch.");
  return safe;
 }
 static String request(Context c,String id,String from,String to,String text,BooleanSupplier cancelled)throws Exception{
  return request(c,id,from,to,text,cancelled,false);
 }
 static String request(Context c,String id,String from,String to,String text,BooleanSupplier cancelled,boolean live)throws Exception{
  OfflineModels.Spec s=OfflineModels.get(id);OfflineModels.checkPair(s,from,to);
  if(Build.VERSION.SDK_INT<28)throw new ProviderFailure("Model GGUF cần Android 9 trở lên.",true);
  if(text.length()>2400)throw new ProtectedTranslation.InvalidResponse("Đoạn văn quá dài với model nhẹ; hãy chia đoạn.");
  // Never permit raw protocol delimiters as input.
  if(text.contains("<|")||text.contains("[plamo-translate]"))throw new ProviderFailure("Văn bản chứa mã điều khiển model.",false);
  if(live){if(!lock.tryLock(2,TimeUnit.SECONDS))throw ProviderFailure.busy("Model ngoại tuyến đang xử lý câu khác; sẽ thử lại");}
  else lock.lockInterruptibly();
  final java.util.concurrent.atomic.AtomicBoolean running=new java.util.concurrent.atomic.AtomicBoolean(true);
  ScheduledFuture<?> watchdog=idle.scheduleWithFixedDelay(()->{
   if(running.get()&&cancelled.getAsBoolean()){Process child=process;if(child!=null)child.destroyForcibly();HttpURLConnection h=activeHttp;if(h!=null)h.disconnect();}
  },200,200,TimeUnit.MILLISECONDS);
  try{
   OfflineModels.cancel(cancelled);if(expiry!=null)expiry.cancel(false);
   OfflineModels.verify(s,cancelled,null);
   ensure(c,s,cancelled);
   JSONObject payload=payload(s,from,to,text);
   JSONObject response=http(s==OfflineModels.ZHIYI?"/completion":"/v1/chat/completions",payload,120000);
   OfflineModels.cancel(cancelled);
   String output=parse(s,response).trim();
   if(output.isEmpty()||output.contains("<|")||output.contains("[plamo-translate]")||obviousUntranslated(from,to,text,output))throw new ProviderFailure("Model trả bản dịch không hợp lệ.",false);
   return output;
  }catch(InterruptedIOException | InterruptedException e){stopLocked();throw e;}catch(Exception e){if(process!=null&&!process.isAlive())stopLocked();throw e;}
  finally{running.set(false);watchdog.cancel(false);expiry=idle.schedule(()->{if(lock.tryLock())try{stopLocked();}finally{lock.unlock();}},90,TimeUnit.SECONDS);lock.unlock();}
 }
 static JSONObject payload(OfflineModels.Spec s,String from,String to,String text)throws JSONException{
  if(s==OfflineModels.ZHIYI)return new JSONObject().put("prompt","<|im_start|>system\nTranslate the input method candidate into "+TranslationLanguage.english(to)+". Use the context only to pick the meaning. Output only the translation.<|im_end|>\n<|im_start|>user\n"+TranslationLanguage.english(from)+": "+text+"<|im_end|>\n<|im_start|>assistant\n").put("temperature",0).put("n_predict",768).put("stop",new JSONArray().put("<|im_end|>")).put("cache_prompt",false);
  String f=from.startsWith("zh-")?"zh":from,t=to.startsWith("zh-")?"zh":to;
  return new JSONObject().put("messages",new JSONArray().put(new JSONObject().put("role","system").put("content","[plamo-translate]\ntarget_lang="+t+"\nsource_lang="+f+"\n---")).put(new JSONObject().put("role","user").put("content",text))).put("temperature",0).put("max_tokens",768);
 }
 static String parse(OfflineModels.Spec s,JSONObject response)throws Exception {
  if(s==OfflineModels.ZHIYI){if(response.optBoolean("truncated")||"limit".equals(response.optString("stop_type")))throw new IOException("Model trả bản dịch bị cắt");return response.getString("content");}
  JSONObject choice=response.getJSONArray("choices").getJSONObject(0);if("length".equals(choice.optString("finish_reason")))throw new IOException("Model trả bản dịch bị cắt");return choice.getJSONObject("message").getString("content");
 }
 static void ensure(Context context,OfflineModels.Spec s,BooleanSupplier stop)throws Exception{
  if(process!=null&&process.isAlive()&&modelId.equals(s.id))return;
  stopLocked();
  File dir=new File(context.getApplicationInfo().nativeLibraryDir),exe=new File(dir,"libyuri_llama_server.so");
  if(!exe.isFile()||!exe.canExecute())throw new ProviderFailure("Thiếu runtime llama.cpp ARM64 trong APK.",true);
  int port;try(ServerSocket sock=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"))){port=sock.getLocalPort();}
  address="http://127.0.0.1:"+port;token=UUID.randomUUID().toString()+UUID.randomUUID();modelId=s.id;
  ProcessBuilder pb=new ProcessBuilder(exe.getAbsolutePath(),"--model",OfflineModels.file(s).getAbsolutePath(),"--host","127.0.0.1","--port",String.valueOf(port),"--api-key",token,"--ctx-size","2048","--threads","2","--threads-batch","2","--parallel","1","--n-gpu-layers","0","--no-webui");
  pb.directory(dir);pb.environment().put("LD_LIBRARY_PATH",dir.getAbsolutePath());pb.redirectErrorStream(true);
  process=pb.start();final Process child=process;
  // Discard logs: no conversation or game content persisted.
  Thread drain=new Thread(()->{try(InputStream in=child.getInputStream()){byte[] data=new byte[8192];while(in.read(data)!=-1){}}catch(IOException ignored){}},"yuri-llama-log");drain.setDaemon(true);drain.start();
  long end=System.currentTimeMillis()+90000L;
  try{while(System.currentTimeMillis()<end){OfflineModels.cancel(stop);if(!child.isAlive())throw new ProviderFailure("Runtime offline dừng trước khi sẵn sàng; kiểm tra Android/RAM.",true);try{if("ok".equals(http("/health",null,1000).optString("status")))return;}catch(IOException ignored){}Thread.sleep(300);}throw new ProviderFailure("Quá thời gian nạp model offline.",true);}
  catch(Exception e){stopLocked();throw e;}
 }
 static JSONObject http(String path,JSONObject payload,int timeout)throws Exception{
  HttpURLConnection h=(HttpURLConnection)new URL(address+path).openConnection(Proxy.NO_PROXY);h.setConnectTimeout(Math.min(timeout,3000));h.setReadTimeout(timeout);h.setInstanceFollowRedirects(false);h.setRequestProperty("Authorization","Bearer "+token);h.setRequestProperty("Accept","application/json");activeHttp=h;
  try{if(payload!=null){h.setRequestMethod("POST");h.setDoOutput(true);h.setRequestProperty("Content-Type","application/json");try(OutputStream out=h.getOutputStream()){out.write(payload.toString().getBytes(StandardCharsets.UTF_8));}}if(h.getResponseCode()!=200)throw new IOException("Runtime offline chưa sẵn sàng");try(InputStream in=h.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1){if(out.size()+n>1048576)throw new IOException("Kết quả quá lớn");out.write(b,0,n);}return new JSONObject(out.toString("UTF-8"));}}finally{activeHttp=null;h.disconnect();}
 }
 static void deleteModel(OfflineModels.Spec s)throws Exception{
  if(!lock.tryLock())throw new IOException("Model đang hoạt động. Hãy dừng dịch rồi thử lại.");
  try{if(s.id.equals(modelId)){if(expiry!=null)expiry.cancel(false);stopLocked();}OfflineModels.delete(s);}finally{lock.unlock();}
 }
 private static void stopLocked(){Process child=process;process=null;modelId="";if(child!=null){child.destroy();try{if(!child.waitFor(2,TimeUnit.SECONDS)){child.destroyForcibly();child.waitFor(2,TimeUnit.SECONDS);}}catch(InterruptedException e){child.destroyForcibly();Thread.currentThread().interrupt();}}}
}
