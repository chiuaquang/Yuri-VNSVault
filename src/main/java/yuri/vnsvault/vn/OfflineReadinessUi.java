package yuri.vnsvault.vn;

import android.app.Activity;
import android.app.AlertDialog;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import yuri.vnsvault.shared.LiveChoices;

/** Preflight only the selected offline model. No provider call and no download until explicit approval. */
final class OfflineReadinessUi {
 private OfflineReadinessUi(){}
 static boolean offline(String choice){return "mlkit".equals(choice)||LiveChoices.localModel(choice);}
 static boolean alive(Activity a){return !a.isFinishing()&&!a.isDestroyed();}
 static void ensure(Activity a,String choice,String source,String target,Runnable ready){
  ensure(a,choice,source,target,null,ready);
 }
 // A workshop can supply an already-selected, bounded sample for auto language detection.
 // Live sessions without a sample verify only the destination and recheck the detected source before translating.
 static void ensure(Activity a,String choice,String source,String target,String sample,Runnable ready){
  if(!alive(a))return;
  if(!offline(choice)){ready.run();return;}
  if("mlkit".equals(choice)&&!TranslationLanguage.mlKitCompatible(source,target)){problem(a,"Google ML Kit không hỗ trợ cặp ngôn ngữ đã chọn. Đổi ngôn ngữ gốc/đích trong Xưởng Việt hóa.");return;}
  if(LiveChoices.localModel(choice)){
   OfflineModels.Spec spec=OfflineModels.get(choice);
   if(!OfflineModels.supported(spec,source,target)){problem(a,"Chọn ngôn ngữ gốc và đích cụ thể được model hỗ trợ, ví dụ Anh → Việt, trong Xưởng Việt hóa.");return;}
   if(android.os.Build.VERSION.SDK_INT<28){problem(a,"Model GGUF cần Android 9 trở lên.");return;}
   if(!OfflineModels.present(spec)){
    new AlertDialog.Builder(a).setTitle("Chưa có model ngoại tuyến").setMessage(spec.label+" chưa tải đủ. Hãy tải và xác minh model trước khi bật dịch. Có thể dùng bản dịch đã lưu mà không tải.")
     .setNegativeButton("Hủy",null).setPositiveButton("Tải model",(d,w)->OfflineModelUi.show(a,spec,()->ensure(a,choice,source,target,sample,ready))).show();return;
   }
   checkWeights(a,spec,ready);return;
  }
  checkLanguages(a,source,target,sample,ready);
 }
 private static AlertDialog progress(Activity a,String title,TextView[] status,AtomicBoolean stopped,Thread[] worker){
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);int pad=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,pad);
  status[0]=new TextView(a);status[0].setText("Đang kiểm tra model đã tải trên thiết bị…");box.addView(status[0]);ProgressBar bar=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);bar.setIndeterminate(true);box.addView(bar);
  AlertDialog d=new AlertDialog.Builder(a).setTitle(title).setView(box).setCancelable(false).setNegativeButton("Hủy",(di,w)->{stopped.set(true);if(worker[0]!=null)worker[0].interrupt();}).create();d.show();return d;
 }
 private static void checkWeights(Activity a,OfflineModels.Spec spec,Runnable ready){
  TextView[] status={null};Thread[] worker={null};AtomicBoolean stopped=new AtomicBoolean(false);AlertDialog d=progress(a,"Kiểm tra "+spec.label,status,stopped,worker);
  worker[0]=new Thread(()->{
   try{
    OfflineModels.verify(spec,()->stopped.get()||!alive(a),null);
    a.runOnUiThread(()->{if(!alive(a)||stopped.get()||!d.isShowing())return;d.dismiss();ready.run();});
   }catch(Exception e){a.runOnUiThread(()->{if(!alive(a)||stopped.get()||!d.isShowing())return;d.dismiss();new AlertDialog.Builder(a).setTitle("Model chưa sẵn sàng").setMessage(ProviderFailure.reason(e)+"\nKiểm tra hoặc tải lại đúng file trước khi dịch.")
      .setNegativeButton("Hủy",null).setPositiveButton("Quản lý model",(di,w)->OfflineModelUi.show(a,spec,()->{if(OfflineModels.present(spec))checkWeights(a,spec,ready);else problem(a,"Model chưa được tải hoặc đã xóa. Chưa bật dịch.");})).show();});}
  },"offline-weight-check");worker[0].start();
 }
 private static void checkLanguages(Activity a,String source,String target,String sample,Runnable ready){
  AtomicBoolean stopped=new AtomicBoolean(false);Thread[] worker={null};TextView[] status={null};AlertDialog d=progress(a,"Google ML Kit • kiểm tra ngôn ngữ",status,stopped,worker);
  worker[0]=new Thread(()->{
   try{
    MlKitBridge.initialize(a);
    String detected=source;
    if(TranslationLanguage.AUTO.equals(source)&&sample!=null&&!sample.trim().isEmpty()){
     detected=TranslationLanguage.detectedCode(MlKitBridge.detect(sample.length()>4000?sample.substring(0,4000):sample));
     if(detected==null)throw new ProviderFailure("Chưa nhận diện được ngôn ngữ gốc. Chọn ngôn ngữ gốc thủ công trong Xưởng Việt hóa.",true);
     if(!TranslationLanguage.mlKitCompatible(detected,target))throw new ProviderFailure("Ngôn ngữ nhận diện không tương thích với đích. Chọn nguồn thủ công trong Xưởng Việt hóa.",true);
    }
    String[] missing=MlKitBridge.missingModels(TranslationLanguage.mlKitCode(detected),TranslationLanguage.mlKitCode(target));
    a.runOnUiThread(()->{if(!alive(a)||stopped.get()||!d.isShowing())return;d.dismiss();if(missing.length==0)ready.run();else promptLanguageDownload(a,missing,source,target,sample,ready);});
   }catch(Exception e){a.runOnUiThread(()->{if(!alive(a)||stopped.get()||!d.isShowing())return;d.dismiss();new AlertDialog.Builder(a).setTitle("Không kiểm tra được model ML Kit").setMessage(ProviderFailure.reason(e)).setNegativeButton("Hủy",null).setPositiveButton("Thử lại",(di,w)->checkLanguages(a,source,target,sample,ready)).show();});}
  },"offline-language-check");worker[0].start();
 }
 private static void problem(Activity a,String message){new AlertDialog.Builder(a).setTitle("Model chưa sẵn sàng").setMessage(message).setPositiveButton("OK",null).show();}
 private static String languages(String[] missing){ArrayList<String> labels=new ArrayList<>();for(String code:missing)labels.add(TranslationLanguage.label("zh".equals(code)?"zh-CN":code)+" ("+code+")");return String.join(", ",labels);}
 private static void promptLanguageDownload(Activity a,String[] missing,String source,String target,String sample,Runnable ready){
  if(!alive(a))return;
  CheckBox wifi=new CheckBox(a);wifi.setText("Chỉ tải qua Wi-Fi");wifi.setChecked(true);
  new AlertDialog.Builder(a).setTitle("Cần tải ngôn ngữ ML Kit").setMessage("Chưa tải: "+languages(missing)+"\nKhoảng "+(30L*missing.length)+" MB. Hãy tải đủ trước khi dịch. Không gửi văn bản game lên mạng.\n"+(TranslationLanguage.AUTO.equals(source)&&sample==null?"Nguồn tự nhận diện sẽ được kiểm tra lần nữa khi có câu thoại.\n":"")+"Có thể chơi bằng bản dịch đã lưu nếu không muốn tải.")
   .setView(wifi).setNegativeButton("Hủy",null).setPositiveButton("Tải ngôn ngữ",(di,w)->downloadLanguages(a,missing,wifi.isChecked(),source,target,sample,ready)).show();
 }
 private static void downloadLanguages(Activity a,String[] missing,boolean wifi,String source,String target,String sample,Runnable ready){
  AtomicBoolean stopped=new AtomicBoolean(false);Thread[] worker={null};TextView[] status={null};AlertDialog d=progress(a,"Tải ngôn ngữ Google ML Kit",status,stopped,worker);
  worker[0]=new Thread(()->{
   try{
    MlKitBridge.downloadModels(missing,wifi,p->a.runOnUiThread(()->{if(alive(a)&&d.isShowing()&&!stopped.get())status[0].setText(MlKitBridge.phaseName(p.phase)+" • "+p.code+"\n"+p.verified+"/"+p.total+" model đã xác nhận\nNgừng chờ không hủy tác vụ SDK do Google quản lý.");}));
    a.runOnUiThread(()->{if(!alive(a)||stopped.get()||!d.isShowing())return;d.dismiss();checkLanguages(a,source,target,sample,ready);});
   }catch(Exception e){a.runOnUiThread(()->{if(!alive(a)||stopped.get()||!d.isShowing())return;d.dismiss();new AlertDialog.Builder(a).setTitle("Chưa tải xong ngôn ngữ").setMessage(ProviderFailure.reason(e)+"\nKhông bật dịch khi model chưa được xác nhận.").setNegativeButton("Hủy",null).setPositiveButton("Kiểm tra lại",(di,w)->checkLanguages(a,source,target,sample,ready)).show();});}
  },"offline-language-download");worker[0].start();
 }
}
