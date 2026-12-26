package yuri.vnsvault.vn;

import android.app.*;
import android.os.*;
import android.widget.*;
import android.content.*;
import android.net.Uri;
import java.util.Locale;
import java.util.concurrent.atomic.*;

/** Real byte-based progress for publisher downloads and SHA checks. */
final class OfflineModelUi {
 static String mb(long bytes){return String.format(Locale.US,"%.1f MB",bytes/1000000.0);}
 static String label(OfflineModels.Spec s){return "Offline · "+mb(s.bytes)+" · "+(OfflineModels.present(s)?"Có file, cần xác minh":"Chưa tải");}
 static void show(Activity a,OfflineModels.Spec s,Runnable done){
  if(Build.VERSION.SDK_INT<30||Environment.isExternalStorageManager())try{GameFolders.prepare(OfflineModels.directory());}catch(java.io.IOException|SecurityException ignored){}
  String info=s.label+"\n"+mb(s.bytes)+" · Không cần API key. Dịch bằng CPU, RAM tùy trò chơi. Chỉ nạp một model tại một thời điểm.\n\nNguồn: "+s.page()+"\n\nBạn có thể tải trực tiếp hoặc chép file GGUF đúng tên và SHA-256 vào:\n"+OfflineModels.file(s).getAbsolutePath()+"\n\nChọn cặp ngôn ngữ cụ thể (Anh → Việt).";
  YuriUi ui=new YuriUi(a);LinearLayout contents=ui.col();int pad=ui.dp(18);contents.setPadding(pad,ui.dp(8),pad,ui.dp(12));
  ui.add(contents,ui.label(info,14,ui.text,false),0);
  final AlertDialog[] parent={null};
  // Keep verify-only distinct from download, and expose a real translation test directly.
  ui.add(contents,ui.button("Kiểm tra file (SHA-256)","check",()->{if(parent[0]!=null)parent[0].dismiss();operation(a,s,false,done);},false),12);
  if(OfflineModels.hasFile(s))ui.add(contents,ui.button("Xóa model đã tải · "+mb(OfflineModels.file(s).length()),"delete",()->confirmDelete(a,s,()->{parent[0].dismiss();done.run();}),false),8);
  ScrollView scroll=new ScrollView(a);scroll.addView(contents);
  parent[0]=new AlertDialog.Builder(a).setTitle(s.label).setView(scroll).setNegativeButton("Đóng",null)
   .setNeutralButton("Dịch thử",(d,w)->ModelProbeUi.show(a,s.id))
   .setPositiveButton(OfflineModels.present(s)?"Kiểm tra / tải lại":"Tải model",(d,w)->operation(a,s,true,done)).create();parent[0].show();
 }
 static void confirmDelete(Activity a,OfflineModels.Spec s,Runnable done){
  new AlertDialog.Builder(a).setTitle("Xóa model đã tải?").setMessage(s.label+"\nGiải phóng "+mb(OfflineModels.file(s).length())+" bộ nhớ. Không xóa bản dịch, game hoặc API key. Dừng dịch trước khi xóa; có thể tải lại bất cứ lúc nào.")
   .setNegativeButton("Hủy",null).setPositiveButton("Xóa model",(d,w)->new Thread(()->{
    try{OfflineTranslator.deleteModel(s);a.runOnUiThread(()->{if(a.isDestroyed()||a.isFinishing())return;Toast.makeText(a,"Đã xóa model",Toast.LENGTH_SHORT).show();done.run();});}
    catch(Exception e){a.runOnUiThread(()->{if(a.isDestroyed()||a.isFinishing())return;new AlertDialog.Builder(a).setTitle("Không thể xóa model").setMessage(ProviderFailure.reason(e)).setPositiveButton("OK",null).show();});}
   },"yuri-offline-model-delete").start()).show();
 }
 static void operation(Activity a,OfflineModels.Spec s,boolean download,Runnable done){
  if(Build.VERSION.SDK_INT<28){Toast.makeText(a,"Runtime GGUF cần Android 9 trở lên",Toast.LENGTH_LONG).show();return;}
  if(Build.VERSION.SDK_INT>=30&&!Environment.isExternalStorageManager()){
   new AlertDialog.Builder(a).setTitle("Cần quyền lưu trữ").setMessage("Cấp quyền truy cập bộ nhớ để lưu hoặc đọc model tại Download/Yuri VNSVault/Offline Models.")
    .setPositiveButton("Mở cài đặt",(d,w)->{try{a.startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+a.getPackageName())));}catch(Exception ignored){}}).setNegativeButton("Hủy",null).show();return;
  }
  LinearLayout box=new LinearLayout(a);box.setOrientation(1);int pad=(int)(20*a.getResources().getDisplayMetrics().density);box.setPadding(pad,pad,pad,pad);
  TextView text=new TextView(a);text.setText("Đang kiểm tra…");box.addView(text);
  ProgressBar progress=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(1000);box.addView(progress);
  TextView note=new TextView(a);note.setText("Model do tác giả cung cấp. Không sử dụng file chưa xác minh.");box.addView(note);
  AtomicBoolean cancel=new AtomicBoolean(false);AtomicLong last=new AtomicLong(0);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle(s.label).setView(box).setCancelable(false).setNegativeButton("Hủy",null).create();dialog.show();
  dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{cancel.set(true);text.setText("Đang hủy…");v.setEnabled(false);});
  new Thread(()->{
   try{
    OfflineModels.Progress callback=(phase,n,total)->{long now=System.currentTimeMillis(),previous=last.get();if(n!=total&&now-previous<180)return;if(!last.compareAndSet(previous,now))return;a.runOnUiThread(()->{if(cancel.get()||!dialog.isShowing())return;progress.setProgress((int)(n*1000/total));text.setText(phase+" • "+String.format(Locale.US,"%.1f%%",n*100.0/total)+"\n"+mb(n)+" / "+mb(total));});};
    if(download)OfflineModels.download(s,()->cancel.get()||a.isDestroyed(),callback);else OfflineModels.verify(s,()->cancel.get()||a.isDestroyed(),callback);
    a.runOnUiThread(()->{if(a.isDestroyed()||a.isFinishing())return;dialog.dismiss();Toast.makeText(a,"Model đã xác minh SHA-256, sẵn sàng dịch offline",Toast.LENGTH_LONG).show();done.run();});
   }catch(Exception e){a.runOnUiThread(()->{if(a.isDestroyed()||a.isFinishing())return;dialog.dismiss();if(!cancel.get())new AlertDialog.Builder(a).setTitle("Model chưa sẵn sàng").setMessage(ProviderFailure.reason(e)).setPositiveButton("OK",null).show();});}
  },"yuri-offline-model-download").start();
 }
}
