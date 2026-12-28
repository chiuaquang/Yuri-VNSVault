package yuri.vnsvault.renpy;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.ProgressDialog;
import android.os.Environment;
import android.widget.Toast;
import java.io.File;
import java.util.List;
import yuri.vnsvault.shared.CubismCoreFile;
import yuri.vnsvault.shared.CubismSdkDiscovery;

/** Discovery is local metadata only. Import happens after explicit user choice. */
final class CubismDiscoveryDialog {
 private CubismDiscoveryDialog(){}
 private static File downloads(){return Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);}
 private static boolean alive(Activity a){return !a.isFinishing()&&!a.isDestroyed();}
 static String group(String name){return CubismCoreFile.MODERN.equals(name)?"API mới (Ren’Py 8.5.3)":CubismCoreFile.LEGACY.equals(name)?"API cũ (Ren’Py 7.4–8.5.0 có Live2D)":"API cũ hoặc mới";}
 static void beforeLaunch(Activity a,File game,String runtime,Runnable proceed){
  if("7.3.5".equals(runtime)){proceed.run();return;}
  new Thread(()->{
   List<CubismSdkDiscovery.Candidate> found=java.util.Collections.emptyList();
   try{if(CubismCoreStore.pathFor(a,runtime).isEmpty()){List<CubismSdkDiscovery.Candidate> options=CubismSdkDiscovery.candidates(downloads());if(!options.isEmpty()&&CubismSdkDiscovery.visibleGameEvidence(game))found=options;}}catch(Exception ignored){}
   final List<CubismSdkDiscovery.Candidate> matches=found;
   a.runOnUiThread(()->{if(!alive(a))return;if(matches.isEmpty())proceed.run();else prompt(a,matches,CubismCoreFile.slot(runtime),proceed,proceed);});
  },"live2d-launch-discovery").start();
 }
 static void scan(Activity a,boolean automatic,Runnable changed,Runnable done){
  new Thread(()->{
   List<CubismSdkDiscovery.Candidate> found=CubismSdkDiscovery.candidates(downloads());
   a.runOnUiThread(()->{
    if(!alive(a))return;
    if(found.isEmpty()){if(!automatic)Toast.makeText(a,"Không thấy ZIP SDK chính thức ở thư mục Download. Có thể dùng chọn ZIP.",Toast.LENGTH_LONG).show();done.run();return;}
    prompt(a,found,null,()->{changed.run();done.run();},done);
   });
  },"live2d-sdk-discovery").start();
 }
 private static void prompt(Activity a,List<CubismSdkDiscovery.Candidate> candidates,String required,Runnable success,Runnable skip){
  if(!alive(a))return;
  final List<CubismSdkDiscovery.Candidate> preferred=CubismSdkDiscovery.prefer(candidates,required);
  if(preferred.size()==1){confirm(a,preferred.get(0),required,success,skip);return;}
  String[] labels=new String[preferred.size()];
  for(int i=0;i<labels.length;i++)labels[i]=preferred.get(i).label();
  new AlertDialog.Builder(a).setTitle("Tìm thấy "+preferred.size()+" SDK Native · "+group(required))
   .setItems(labels,(d,w)->confirm(a,preferred.get(w),required,success,skip))
   .setNegativeButton("Để sau",(d,w)->skip.run()).setOnCancelListener(d->skip.run()).show();
 }
 private static void confirm(Activity a,CubismSdkDiscovery.Candidate candidate,String required,Runnable success,Runnable skip){
  if(!alive(a))return;
  new AlertDialog.Builder(a).setTitle("Xác nhận SDK Live2D đã tải")
   .setMessage("Đã tìm thấy trong Download:\n"+candidate.label()+"\n\nRuntime cần: "+group(required)+".\n\nAnh chỉ đồng ý nếu tự tải đúng SDK Native ZIP từ Live2D chính thức và đã đọc, chấp nhận điều khoản tại trang của họ. Yuri kiểm tra ELF ARM64 và API trước khi lưu, không tự xác nhận nguồn gốc chỉ từ tên tệp.")
   .setPositiveButton("Xác nhận và nhập",(d,w)->install(a,candidate,required,success,skip))
   .setNegativeButton("Để sau",(d,w)->skip.run()).setOnCancelListener(d->skip.run()).show();
 }
 private static void install(Activity a,CubismSdkDiscovery.Candidate candidate,String required,Runnable success,Runnable skip){
  if(!alive(a))return;
  ProgressDialog progress=new ProgressDialog(a);progress.setTitle("Đang kiểm tra SDK");progress.setMessage("Chỉ lấy Core Android ARM64; không chạy mã trong SDK.");progress.setIndeterminate(true);progress.setCancelable(false);progress.show();
  new Thread(()->{
   String error=null;
   try{CubismCoreStore.importDownloaded(a.getApplicationContext(),downloads(),candidate,required);}catch(Exception e){error=e.getMessage()==null?"Không thể nhập SDK":e.getMessage();}
   final String message=error;
   a.runOnUiThread(()->{
    if(!alive(a))return;progress.dismiss();
    if(message==null){Toast.makeText(a,"Core Live2D sẵn sàng",Toast.LENGTH_SHORT).show();success.run();}
    else new AlertDialog.Builder(a).setTitle("Không thể nhập Core").setMessage(message)
     .setNegativeButton("Bỏ qua",(d,w)->skip.run())
     .setPositiveButton("Tìm lại",(d,w)->new Thread(()->{
       List<CubismSdkDiscovery.Candidate> list=CubismSdkDiscovery.candidates(downloads());
       a.runOnUiThread(()->{if(!alive(a))return;if(list.isEmpty())skip.run();else prompt(a,list,required,success,skip);});
     },"live2d-retry-discovery").start()).setOnCancelListener(d->skip.run()).show();
   });
  },"live2d-confirmed-sdk-import").start();
 }
}
