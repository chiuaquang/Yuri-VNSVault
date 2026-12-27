package yuri.vnsvault.renpy;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.widget.*;
import com.google.android.gms.tasks.Tasks;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.mlkit.common.model.RemoteModelManager;
import com.google.mlkit.nl.translate.*;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import yuri.vnsvault.shared.LiveChoices;

/** The companion's ML Kit store is separate. Require verified language packs,
 * and only download through a user-approved model prompt, never game rendering. */
public final class RenpyModelGate {
 private RenpyModelGate(){}
 private static boolean initialized;
 public static synchronized void initialize(Context c){if(!initialized){try{com.google.mlkit.common.MlKit.initialize(c.getApplicationContext());}catch(IllegalStateException alreadyInitialized){}initialized=true;}}
 static String sdkCode(String code){return code.startsWith("zh-")?"zh":code;}
 static TranslateRemoteModel model(String code)throws IOException{
  String lang=TranslateLanguage.fromLanguageTag(sdkCode(code));
  if(lang==null)throw new IOException("ML Kit không hỗ trợ "+NativeTranslationBridge.label(code));
  return new TranslateRemoteModel.Builder(lang).build();
 }
 static String[] missing(Context c,String source,String target)throws Exception{
  initialize(c);
  if("zh-TW".equals(target)||sdkCode(source).equals(sdkCode(target)))throw new IOException("ML Kit không hỗ trợ cặp ngôn ngữ đã chọn.");
  LinkedHashSet<String> codes=new LinkedHashSet<>();if(!"auto".equals(source))codes.add(source);codes.add(target);
  ArrayList<String> missing=new ArrayList<>();
  for(String code:codes)if(!Boolean.TRUE.equals(Tasks.await(RemoteModelManager.getInstance().isModelDownloaded(model(code)),3,TimeUnit.SECONDS)))missing.add(code);
  return missing.toArray(new String[0]);
 }
 static String labels(String[] codes){ArrayList<String> out=new ArrayList<>();for(String code:codes)out.add(NativeTranslationBridge.label(code)+" ("+code+")");return String.join(", ",out);}
 static final class MissingLanguage extends IOException {
  final String source;
  MissingLanguage(String source,String[] codes){super("Chưa tải "+labels(codes)+". Mở Dịch vụ / Model hoặc Trạng thái → Thử lại để tải ngôn ngữ.");this.source=source;}
 }
 static void require(Context c,String source,String target)throws Exception{
  String[] codes=missing(c,source,target);if(codes.length>0)throw new MissingLanguage(source,codes);
 }
 /** Allow explicit play-without-live confirmation. If source is automatic,
  * verify an explicitly selected language pack without changing runtime source. */
 public static void ensureForLaunch(Activity a,String gameId,String choice,String source,String target,Runnable ready,Runnable skip,Runnable cancel){
  if(!alive(a))return;
  if(!"mlkit".equals(choice)||!"auto".equals(source)){ensure(a,gameId,choice,source,target,ready,skip,cancel);return;}
  SharedPreferences prefs=a.getSharedPreferences("mlkit_launch_source",0);
  String key=String.valueOf(gameId)+"--"+target;
  String previous=prefs.getString(key,"");
  if(!previous.isEmpty()&&TranslateLanguage.fromLanguageTag(sdkCode(previous))!=null&&!sdkCode(previous).equals(sdkCode(target))){
   ensure(a,gameId,choice,previous,target,ready,skip,cancel);return;
  }
  ArrayList<String> codes=new ArrayList<>(), labels=new ArrayList<>();
  String[] all=NativeTranslationBridge.languages(false);
  for(int i=0;i<all.length;i++){String code=NativeTranslationBridge.codeAt(i,false);if(!sdkCode(code).equals(sdkCode(target))&&TranslateLanguage.fromLanguageTag(sdkCode(code))!=null){codes.add(code);labels.add(all[i]);}}
  new AlertDialog.Builder(a).setTitle("ML Kit Ren’Py • chọn ngôn ngữ gốc để tải trước khi chơi")
   .setItems(labels.toArray(new String[0]),(d,index)->{String selected=codes.get(index);ensure(a,gameId,choice,selected,target,()->{prefs.edit().putString(key,selected).apply();ready.run();},skip,cancel);})
   .setNeutralButton("Có, vào game",(d,w)->skip.run()).setNegativeButton("Hủy",(d,w)->abort(cancel)).setOnCancelListener(d->abort(cancel)).show();
 }
 /** UI callback runs only after selected packs/weights were verified. */
 public static void ensure(Activity a,String gameId,String choice,String source,String target,Runnable ready,Runnable savedOnly,Runnable cancel){
  if(!alive(a))return;
  if(!"mlkit".equals(choice)&&!LiveChoices.localModel(choice)){ready.run();return;}
  runCheck(a,gameId,choice,source,target,ready,savedOnly,cancel);
 }
 static boolean alive(Activity a){return !a.isDestroyed()&&!a.isFinishing();}
 static void abort(Runnable cancel){if(cancel!=null)cancel.run();}
 static AlertDialog progress(Activity a,String title,Thread[] worker,AtomicBoolean stop,Runnable cancel){
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);int pad=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,pad);box.addView(new ProgressBar(a));
  AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setView(box).setNegativeButton("Hủy",(di,w)->{stop.set(true);if(worker[0]!=null)worker[0].interrupt();abort(cancel);}).setCancelable(false).create();d.show();return d;
 }
 static void runCheck(Activity a,String gameId,String choice,String source,String target,Runnable ready,Runnable savedOnly,Runnable cancel){
  Thread[] worker={null};AtomicBoolean stop=new AtomicBoolean(false);AlertDialog d=progress(a,"Kiểm tra model Ren’Py",worker,stop,cancel);
  worker[0]=new Thread(()->{
   try{
    if(LiveChoices.localModel(choice)){
     Bundle extras=new Bundle();extras.putString("source",source);extras.putString("target",target);extras.putString("choice",choice);
     Bundle b=a.getContentResolver().call(Uri.parse("content://yuri.vnsvault.renpy.dictionary"),"modelReady",gameId,extras);
     if(b==null||!b.getBoolean("ok",false))throw new IOException(b==null?"Cần cập nhật ứng dụng Yuri VNSVault chính.":b.getString("error","Model chưa tải / xác minh"));
     a.runOnUiThread(()->{if(alive(a)&&d.isShowing()&&!stop.get()){d.dismiss();ready.run();}});return;
    }
    String[] missing=missing(a,source,target);
    a.runOnUiThread(()->{if(!alive(a)||!d.isShowing()||stop.get())return;d.dismiss();if(missing.length==0)ready.run();else prompt(a,gameId,source,target,missing,ready,savedOnly,cancel);});
   }catch(Exception e){a.runOnUiThread(()->{if(!alive(a)||!d.isShowing()||stop.get())return;d.dismiss();
    AlertDialog.Builder message=new AlertDialog.Builder(a).setTitle("Model chưa sẵn sàng").setMessage((e.getMessage()==null?"Không xác nhận được model":e.getMessage())+"\n"+(LiveChoices.localModel(choice)?"Tải và xác minh model ở Yuri VNSVault → Cài đặt → Models, sau đó quay lại game.":"Kiểm tra model ngôn ngữ và thử lại."))
     .setNegativeButton("Hủy",(di,w)->abort(cancel)).setCancelable(false);
    if(LiveChoices.localModel(choice))message.setPositiveButton("Mở Yuri VNSVault",(di,w)->{try{a.startActivity(new Intent().setClassName("yuri.vnsvault.vn","yuri.vnsvault.vn.MainActivity"));}catch(Exception ignored){}abort(cancel);});
    else message.setPositiveButton("Thử lại",(di,w)->runCheck(a,gameId,choice,source,target,ready,savedOnly,cancel));
    if(savedOnly!=null){message.setNeutralButton("Có, vào game",(di,w)->savedOnly.run());}
    message.show();
   });}
  },"renpy-model-check");worker[0].start();
 }
 static void prompt(Activity a,String gameId,String source,String target,String[] missing,Runnable ready,Runnable savedOnly,Runnable cancel){
  CheckBox wifi=new CheckBox(a);wifi.setText("Chỉ tải qua Wi-Fi");wifi.setChecked(true);
  AlertDialog.Builder prompt=new AlertDialog.Builder(a).setTitle("Cần tải ngôn ngữ Ren’Py").setMessage("Để dịch trực tiếp, cần tải gói ML Kit. Plugin chưa có "+labels(missing)+". Khoảng "+30L*missing.length+" MB. Dịch tại máy, không gửi văn bản lên mạng."+(savedOnly!=null?"\nBạn vẫn muốn vào trò chơi với bản dịch đã lưu hoặc văn bản gốc?":""))
   .setView(wifi).setNegativeButton("Hủy",(d,w)->abort(cancel)).setPositiveButton("Tải ngôn ngữ",(d,w)->download(a,gameId,source,target,missing,wifi.isChecked(),ready,savedOnly,cancel)).setCancelable(false);
  if(savedOnly!=null)prompt.setNeutralButton("Có, vào game",(d,w)->savedOnly.run());prompt.show();
 }
 static void download(Activity a,String gameId,String source,String target,String[] codes,boolean wifi,Runnable ready,Runnable savedOnly,Runnable cancel){
  Thread[] worker={null};AtomicBoolean stop=new AtomicBoolean(false);AlertDialog d=progress(a,"Đang tải gói ngôn ngữ…",worker,stop,cancel);
  worker[0]=new Thread(()->{
   try{
    initialize(a);DownloadConditions.Builder conditions=new DownloadConditions.Builder();if(wifi)conditions.requireWifi();
    for(String code:codes){if(stop.get())return;Tasks.await(RemoteModelManager.getInstance().download(model(code),conditions.build()),120,TimeUnit.SECONDS);}
    a.runOnUiThread(()->{if(alive(a)&&d.isShowing()&&!stop.get()){d.dismiss();runCheck(a,gameId,"mlkit",source,target,ready,savedOnly,cancel);}});
   }catch(Exception e){a.runOnUiThread(()->{if(alive(a)&&d.isShowing()&&!stop.get()){d.dismiss();AlertDialog.Builder retry=new AlertDialog.Builder(a).setTitle("Chưa tải xong ngôn ngữ").setMessage("Kiểm tra mạng/dung lượng, rồi thử lại. Không bật dịch cho đến khi model sẵn sàng. SDK có thể vẫn đang tải nền."+(savedOnly!=null?"\nBạn vẫn muốn vào trò chơi?":"")).setNegativeButton("Hủy",(di,w)->abort(cancel)).setPositiveButton("Kiểm tra lại",(di,w)->runCheck(a,gameId,"mlkit",source,target,ready,savedOnly,cancel)).setCancelable(false);if(savedOnly!=null)retry.setNeutralButton("Có, vào game",(di,w)->savedOnly.run());retry.show();}});}
  },"renpy-model-download");worker[0].start();
 }
}
