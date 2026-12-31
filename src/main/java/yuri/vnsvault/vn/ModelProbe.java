package yuri.vnsvault.vn;

import android.content.Context;
import android.os.SystemClock;
import java.io.InterruptedIOException;
import java.io.IOException;
import java.net.URL;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import yuri.vnsvault.shared.LiveChoices;

/** Standalone, non-persisting translation test. The same translators as gameplay and workshop are used. */
final class ModelProbe {
 static final int MAX_TEXT=2000;
 static final String SAMPLE="It's raining so much today.";
 static final class Result {
  final String text,message;final long millis;final boolean translated;
  Result(String t,String status,long ms,boolean ok){text=t;message=status;millis=ms;translated=ok;}
 }
 interface Callback {void finished(Result result);}
 private final Context context;private final String choice,source,target,text;
 private final AtomicBoolean cancelled=new AtomicBoolean(false);
 private volatile LiveTranslationSession session;private volatile Thread worker;
 ModelProbe(Context c,String choice,String source,String target,String text){this.context=c.getApplicationContext();this.choice=choice;this.source=source;this.target=target;this.text=text;}
 void cancel(){cancelled.set(true);LiveTranslationSession active=session;if(active!=null)active.close();Thread t=worker;if(t!=null)t.interrupt();}
 boolean cancelled(){return cancelled.get();}
 private void checkCancelled()throws InterruptedIOException{if(cancelled.get()||Thread.currentThread().isInterrupted())throw new InterruptedIOException("Đã hủy kiểm tra");}
 static void validate(String choice,String source,String target,String sample)throws ProviderFailure{
  if(!LiveChoices.valid(choice))throw new ProviderFailure("Chọn model hợp lệ.",true);
  if(source==null||target==null||!Arrays.asList(TranslationLanguage.CODES).contains(source)||!Arrays.asList(TranslationLanguage.CODES).contains(target)||source.equals(target))throw new ProviderFailure("Chọn hai ngôn ngữ khác nhau.",true);
  if(sample==null||sample.trim().isEmpty()||sample.length()>MAX_TEXT||!TranslationCore.useful(sample))throw new ProviderFailure("Nhập văn bản cần dịch (tối đa "+MAX_TEXT+" ký tự; không chỉ mã game).",true);
  String provider=LiveChoices.provider(choice);
  if(LiveChoices.localModel(choice))OfflineModels.checkPair(OfflineModels.get(provider),source,target);
  if("mlkit".equals(provider)&&!TranslationLanguage.mlKitCompatible(source,target))throw new ProviderFailure("Google ML Kit không hỗ trợ cặp ngôn ngữ này.",true);
 }
 /** Do not show a successful badge for identical, empty, malformed or placeholder-breaking output. */
 static Result classify(String sample,String output,long millis,List<String> secrets){
  if(output!=null&&containsSecret(output,secrets))return new Result("","Lỗi: dịch vụ trả dữ liệu nhạy cảm; kết quả đã được ẩn.",millis,false);
  if(output==null||output.trim().isEmpty())return new Result("","Lỗi: model trả bản dịch rỗng.",millis,false);
  if(!TranslationCore.valid(sample,output))return new Result(output,"Lỗi: bản dịch không giữ đúng mã game hoặc xuống dòng.",millis,false);
  if(sample.trim().equalsIgnoreCase(output.trim()))return new Result(output,"Chưa xác nhận dịch: kết quả giống văn bản nguồn.",millis,false);
  return new Result(output,"Đã nhận bản dịch từ model.",millis,true);
 }
 private static boolean containsSecret(String s,List<String> keys){for(String key:keys)if(key!=null&&!key.isEmpty()&&s.contains(key))return true;return false;}
 private static String safe(String s,List<String> secrets){String out=s==null?"Lỗi dịch vụ":s;for(String key:secrets)if(key!=null&&!key.isEmpty())out=out.replace(key,"[API key]");return out;}
 static String methodDescription(String choice){
  if(LiveChoices.localModel(choice)||"mlkit".equals(choice))return "Dịch tại máy • không gửi văn bản lên mạng • model ngôn ngữ/trọng số phải được tải trước.";
  if("bing".equals(choice))return "Bing Translator Web • không API key • gửi văn bản thử qua mạng; có thể bị giới hạn.";
  if(LiveChoices.configuredService(LiveChoices.provider(choice)))return "Dùng endpoint, model và API key đã lưu trong Models. Gửi riêng văn bản thử; API có thể phát sinh phí.";
  return "Gửi riêng văn bản thử đến dịch vụ trực tuyến đã chọn. Không gửi file game, save hay thư viện.";
 }
 void start(Callback callback){
  if(worker!=null)throw new IllegalStateException("Tác vụ đã bắt đầu");
  worker=new Thread(()->callback.finished(execute()),"yuri-model-probe");worker.start();
 }
 /** Package-private synchronously callable by tests; UI always calls start() off the main thread. */
 Result execute(){
  long started=SystemClock.elapsedRealtime();List<String> secrets=Collections.emptyList();
  try {
   checkCancelled();validate(choice,source,target,text);
   String provider=LiveChoices.provider(choice),model=LiveChoices.model(choice);
   try(LiveTranslationSession x=new LiveTranslationSession(null,source,target,provider,model,TranslationPrompt.combine(context,""),"")){
    session=x;checkCancelled();
    if(LiveChoices.configuredService(provider)){
     ModelSettings.Profile profile=ModelSettings.get(context,provider);secrets=profile.keys;if(containsSecret(text,secrets))throw new ProviderFailure("Không nhập API key trong văn bản thử.",true);
     // Standard cloud AI APIs require a credential. Custom/local endpoints may legitimately be public.
     if(yuri.vnsvault.shared.LiveChoices.ai(provider)&&profile.keys.isEmpty()&&standardKeyRequired(profile.endpoint))throw new ProviderFailure("Nhập API key của nhà cung cấp trong Cài đặt → Models trước khi dịch thử.",true);
     x.configurePaid(profile);
    }
    x.configureOffline(context);checkCancelled();
    String out;
    if("index".equals(provider))out=x.translateIndex(Collections.singletonList(text)).get(0);
    else if(yuri.vnsvault.shared.LiveChoices.ai(provider))out=x.translateAi(Collections.singletonList(text)).get(0);
    else out=x.translateGameText(text);
    checkCancelled();
    return classify(text,out,SystemClock.elapsedRealtime()-started,secrets);
   }
  }catch(Exception e){
   long duration=SystemClock.elapsedRealtime()-started;
   if(cancelled.get()||e instanceof InterruptedException||Thread.currentThread().isInterrupted())return new Result("","Đã hủy kiểm tra.",duration,false);
   String reason=safe(ProviderFailure.reason(e),secrets);
   return new Result("","Lỗi: "+reason,duration,false);
  }finally{session=null;}
 }
 private static boolean standardKeyRequired(String endpoint){
  try{String host=new URL(endpoint).getHost().toLowerCase(Locale.ROOT);
   return Arrays.asList("api.openai.com","api.deepseek.com","generativelanguage.googleapis.com","api.anthropic.com","openrouter.ai","dashscope.aliyuncs.com","dashscope-intl.aliyuncs.com").contains(host);
  }catch(Exception e){return false;}
 }
}
