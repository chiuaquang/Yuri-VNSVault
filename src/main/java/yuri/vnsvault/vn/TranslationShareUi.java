package yuri.vnsvault.vn;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.ClipData;
import android.net.Uri;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.TranslationStorage;

/** Android document picker + sharing sheet; only the explicit portable dictionary is shared. */
final class TranslationShareUi {
 static final int IMPORT_PACKAGE=64, EXPORT_PACKAGE=65;
 private final TranslatorActivity a;
 TranslationShareUi(TranslatorActivity a){this.a=a;}
 void pick(boolean importing){
  if(!PortableTranslation.supports(a.g)){a.toast("Gói chia sẻ hỗ trợ RPG Maker (MV/MZ/XP/VX/Ace) và Ren’Py.");return;}
  if(a.busy||autoRunning()||TranslationExportService.running(a.g)){a.toast("Hãy tạm dừng hoặc dừng tác vụ dịch trước khi nhập/xuất gói.");return;}
  if(!importing&&a.dict.isEmpty()&&!a.dictFile.isFile()){a.toast("Chưa có bản dịch để chia sẻ.");return;}
  Intent intent=new Intent(importing?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT)
    .addCategory(Intent.CATEGORY_OPENABLE).setType(importing?"*/*":"application/zip");
  if(!importing)intent.putExtra(Intent.EXTRA_TITLE,FilesUtil.clean(a.g.title)+"-"+a.sourceLang+"-"+a.targetLang+PortableTranslation.EXTENSION);
  a.startActivityForResult(intent,importing?IMPORT_PACKAGE:EXPORT_PACKAGE);
 }
 private boolean autoRunning(){return AutoTranslationService.runningGame(a.g);}
 boolean handle(int request, int result, Intent data){
  if(request!=IMPORT_PACKAGE&&request!=EXPORT_PACKAGE)return false;
  if(result!=android.app.Activity.RESULT_OK||data==null||data.getData()==null)return true;
  if(a.busy||autoRunning()||TranslationExportService.running(a.g)){a.toast("Hãy dừng tác vụ đang chạy trước.");return true;}
  Uri uri=data.getData();a.busy=true;a.update();a.stats.setText(request==IMPORT_PACKAGE?"Đang kiểm tra gói bản dịch…":"Đang tạo gói bản dịch…");if(a.progress!=null)a.progress.setIndeterminate(true);
  if(request==EXPORT_PACKAGE)export(uri);else read(uri);
  return true;
 }
 private void finish(String message){a.runOnUiThread(()->{a.busy=false;if(!a.isFinishing()){a.refresh();a.toast(message);}});}
 private void export(Uri uri){
  final String source=a.sourceLang,target=a.targetLang;final File dictionary=a.dictFile;
  try{TranslationExportService.launch(a,a.g,"Đang xuất gói bản dịch",a.getIntent().getBooleanExtra("privacy",false),progress->{
    progress.stage("Đang đọc bản dịch đã lưu");
    if(a.g.engine.equals("Ren'Py"))RenpyNative.mergeCached(a,a.g);
    if(!source.equals(AssistConfig.source(a,a.g))||!target.equals(AssistConfig.target(a,a.g)))throw new IOException("Cặp ngôn ngữ đã đổi; hãy chọn lại.");
    Map<String,String> snapshot=ManualDictionary.read(dictionary);
    if(snapshot.isEmpty())snapshot=new LinkedHashMap<>(a.dict);
    // Validate and write a local temporary package before opening the chosen
    // document destination, so a validation failure cannot truncate it.
    File temp=File.createTempFile("yuri-share-",".zip",a.getCacheDir());
    try{
     int count;try(OutputStream output=new FileOutputStream(temp)){count=PortableTranslation.write(a.g,source,target,snapshot,output,progress::stage);}
     progress.stage("Đang lưu gói ZIP");
     try(InputStream input=new FileInputStream(temp);OutputStream output=a.getContentResolver().openOutputStream(uri,"w")){
      if(output==null)throw new IOException("Không thể tạo tệp gói chia sẻ.");
      FilesUtil.copy(input,output);
     }
     return "Đã lưu "+count+" câu. Gói chỉ chứa bản dịch, không chứa game, save hoặc API key. Người nhận cần có bản game tương thích.";
    }finally{temp.delete();}
   },(message,success)->{
    a.busy=false;if(a.isFinishing()||a.isDestroyed())return;a.refresh();
    if(success)new AlertDialog.Builder(a).setTitle("Đã xuất gói bản dịch").setMessage(message).setPositiveButton("Chia sẻ…",(d,w)->share(uri)).setNegativeButton("Xong",null).show();
    else a.toast(message);
   });a.update();}catch(Exception e){finish("Không xuất được gói: "+ProviderFailure.reason(e));}

 }
 private void share(Uri uri){
  Intent send=new Intent(Intent.ACTION_SEND).setType("application/zip").putExtra(Intent.EXTRA_STREAM,uri)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
  send.setClipData(ClipData.newRawUri("Gói Việt hóa Yuri",uri));
  try{a.startActivity(Intent.createChooser(send,"Chia sẻ bản dịch"));}catch(Exception e){a.toast("Đã lưu gói; có thể chia sẻ từ ứng dụng Tệp.");}
 }
 private void read(Uri uri){
  new Thread(()->{
   try{
    PortableTranslation.Bundle bundle;
    try(InputStream input=a.getContentResolver().openInputStream(uri)){
     if(input==null)throw new IOException("Không mở được tệp.");
     bundle=PortableTranslation.read(input);
    }
    PortableTranslation.Preview p=PortableTranslation.preview(a.g,bundle);
    a.runOnUiThread(()->{
     if(a.isFinishing()){a.busy=false;return;}
     String identity=p.sameContent?"Nội dung game khớp.":p.sameCatalog?"Danh sách văn bản gốc khớp.":"Khác phiên bản; chỉ dùng các câu gốc khớp chính xác.";
     String pair=TranslationLanguage.label(bundle.source)+" → "+TranslationLanguage.label(bundle.target);
     boolean changed=!bundle.source.equals(a.sourceLang)||!bundle.target.equals(a.targetLang);
     String message=bundle.title+" • "+bundle.engine+"\n"+pair+"\n"+identity+"\n"+p.accepted.size()+" câu có thể nhập; "+p.unmatched+" không khớp, "+bundle.invalid+" không hợp lệ."
         +(changed?"\nSẽ chuyển Xưởng sang cặp ngôn ngữ trong gói.":"")
         +"\n\nGiữ bản đã dịch/chỉnh sửa của bạn. Bản dịch được bật khi chơi và không gọi dịch vụ cho các câu còn thiếu, trừ khi bạn chủ động bật dịch trực tiếp.";
     new AlertDialog.Builder(a).setTitle("Nhập gói bản dịch").setMessage(message)
      .setPositiveButton("Nhập và áp dụng",(d,w)->apply(p)).setNegativeButton("Hủy",(d,w)->finish("Đã hủy nhập gói"))
      .setOnCancelListener(d->finish("Đã hủy nhập gói")).show();
    });
   }catch(Exception e){finish("Không nhập được gói: "+String.valueOf(e.getMessage()));}
  },"yuri-share-preview").start();
 }
 private void apply(PortableTranslation.Preview p){
  new Thread(()->{
   try{
    PortableTranslation.Bundle b=p.bundle;
    File file=TranslationLanguage.dictionary(a.getFilesDir(),a.g.id,b.source,b.target);
    // Restore the exact selected pair from either the clean public folder
    // or a recognized previous export before merging a shared package.
    AssistConfig.restoreForLaunch(a,a.g,b.source,b.target);
    int prior=ManualDictionary.read(file).size();Map<String,String> merged=ManualDictionary.mergeMissing(file,p.accepted);final int added=Math.max(0,merged.size()-prior);
    // Persist pair and local-only playback together, never overwrite original game files.
    a.getSharedPreferences("translation",0).edit().putString(a.g.id+"-source-lang",b.source)
      .putString(a.g.id+"-target-lang",b.target).putBoolean(a.g.id,true)
      .putString(a.g.id+"-display","translated").putBoolean(a.g.id+"-live",false).putBoolean(a.g.id+"-rgss-live",false)
      .putBoolean(a.g.id+"-dictionary-only",true).commit();
    try{AssistConfig.mirrorDictionary(a,a.g);}catch(Exception ignored){}
    AssistConfig.scheduleMv(a,a.g,merged);
    if(a.g.engine.equals("Ren'Py")&&"vi".equals(b.target))RenpyLocalization.schedule(a,a.g,merged,b.source);
    a.runOnUiThread(()->{
     a.busy=false;if(a.isFinishing())return;
     a.toast("Đã thêm "+added+" câu, giữ bản cũ; đã bật bản dịch. Mở game để chơi, không cần dịch lại.");
     a.recreate();
    });
   }catch(Exception e){finish("Không lưu được gói: "+String.valueOf(e.getMessage()));}
  },"yuri-share-import").start();
 }
}
