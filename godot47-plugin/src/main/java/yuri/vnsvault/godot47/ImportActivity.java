package yuri.vnsvault.godot47;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.StatFs;
import android.widget.*;
import java.io.*;
import java.util.*;
import yuri.vnsvault.shared.GodotPck;

/** Scoped private copy: no STORAGE/INTERNET permissions, no desktop executable. */
public final class ImportActivity extends Activity {
 static final String AUTHORITY="yuri.vnsvault.godot.packs";
 private static final java.util.concurrent.locks.ReentrantLock COPY_LOCK=new java.util.concurrent.locks.ReentrantLock();
 private volatile boolean cancelled=false;
 private TextView message;private ProgressBar bar;
 @Override public void onCreate(Bundle b){
  super.onCreate(b);
  LinearLayout layout=new LinearLayout(this);layout.setOrientation(LinearLayout.VERTICAL);int pad=(int)(24*getResources().getDisplayMetrics().density);layout.setPadding(pad,pad,pad,pad);
  message=new TextView(this);message.setText("Đang kiểm tra PCK Godot…");message.setTextSize(17);layout.addView(message);
  bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setMax(1000);layout.addView(bar,new LinearLayout.LayoutParams(-1,-2));
  Button cancel=new Button(this);cancel.setText("Hủy");cancel.setOnClickListener(v->{cancelled=true;cancel.setEnabled(false);message.setText("Đang dừng an toàn…");});layout.addView(cancel);setContentView(layout);
  new Thread(()->prepare(getIntent()),"godot-copy").start();
 }
 @Override public void onBackPressed(){cancelled=true;message.setText("Đang dừng an toàn…");}
 private void status(String s,int progress){runOnUiThread(()->{message.setText(s);bar.setProgress(progress);});}
 private static File child(File dir,String name)throws IOException{
  File f=new File(dir,name);if(!f.getCanonicalFile().equals(f)||!f.getParentFile().equals(dir))throw new IOException("Đường dẫn không an toàn");return f;
 }
 private static void mkdir(File dir)throws IOException{if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục riêng");}
 private static void cleanup(File dir){if(dir==null)return;File[] kids=dir.listFiles();if(kids!=null)for(File f:kids)if(f.isDirectory()&&!java.nio.file.Files.isSymbolicLink(f.toPath()))cleanup(f);else f.delete();dir.delete();}
 static boolean ready(File folder,ArrayList<String> names,long[] lengths,boolean exact)throws IOException{
  if(!folder.isDirectory())return false;if(exact){File[] entries=folder.listFiles();if(entries==null||entries.length!=names.size())return false;}
  for(int k=0;k<names.size();k++){File f=child(folder,names.get(k));if(!f.isFile()||f.length()!=lengths[k])return false;try{GodotPck.inspect47(f);}catch(IOException invalid){return false;}}
  return true;
 }
 private void prepare(Intent i){
  File stage=null;
  boolean locked=false; yuri.vnsvault.shared.GodotSaveArchive.Lease saveLease=null;
  try{
   locked=COPY_LOCK.tryLock();if(!locked)throw new IOException("Một phiên sao chép Godot đang chạy");
   if(i.getBooleanExtra("embedded_exe",false)){
    DirectLaunchInput direct=DirectLaunchInput.parse(i);
    status("Đang mở EXE gốc trực tiếp, không trích xuất hoặc sao chép…",0);
    runOnUiThread(()->{if(cancelled||isFinishing()){finish();return;}startActivity(direct.playIntent(this));finish();});
    return;
   }
   String id=i.getStringExtra("game_id"),token=i.getStringExtra("token"),finger=i.getStringExtra("fingerprint"),main=i.getStringExtra("main_pack");
   ArrayList<String> names=i.getStringArrayListExtra("packs");long[] sizes=i.getLongArrayExtra("sizes");
   if(id==null||!UUID.fromString(id).toString().equals(id)||token==null||!UUID.fromString(token).toString().equals(token)||finger==null||!finger.matches("[0-9a-f]{64}")||!GodotPck.validName(main)||names==null||sizes==null||names.size()!=sizes.length||names.isEmpty()||names.size()>GodotPck.MAX_PACKS||!names.contains(main))throw new IOException("Phiên Godot không hợp lệ");
   Set<String> seen=new HashSet<>();long total=0;
   for(int k=0;k<names.size();k++){
    if(!GodotPck.validName(names.get(k))||!seen.add(names.get(k).toLowerCase(Locale.ROOT))||sizes[k]<116||sizes[k]>GodotPck.MAX_TOTAL-total)throw new IOException("Danh sách PCK không hợp lệ");
    total+=sizes[k];
   }
   File games=child(getFilesDir().getCanonicalFile(),"games");mkdir(games);
   File game=child(games,id);mkdir(game);
   File library=child(game,"packs");mkdir(library);
   File target=child(library,finger);
   saveLease=yuri.vnsvault.shared.GodotSaveArchive.acquire(getFilesDir(),id);
   mkdir(yuri.vnsvault.shared.GodotSaveArchive.recover(getFilesDir(),id));
   if(!ready(target,names,sizes,false)){
    if(target.exists()&&!yuri.vnsvault.shared.GodotSaveArchive.cacheHasOnlyExpectedPacks(target,names))throw new IOException("Bản sao PCK cần sửa nhưng có dữ liệu trò chơi ngoài PCK. Yuri giữ nguyên tất cả, hãy xuất save trước.");
    long avail=new StatFs(library.getPath()).getAvailableBytes();
    long required=total+256L*1024*1024;
    if(avail<required)throw new IOException(String.format(Locale.US,"Cần %.2f GiB trống cho bản sao riêng; còn %.2f GiB. Không thay đổi game gốc.",required/(double)(1L<<30),avail/(double)(1L<<30)));
    stage=java.nio.file.Files.createTempDirectory(library.toPath(),"stage-").toFile();
    long done=0;byte[] buffer=new byte[256*1024];long lastUpdate=0L;
    for(int k=0;k<names.size();k++){
     if(cancelled)throw new InterruptedIOException("Đã hủy");
     File dest=child(stage,names.get(k));Uri uri=Uri.parse("content://"+AUTHORITY+"/"+token+"/"+k);
     try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(dest)){
      if(in==null)throw new IOException("Không đọc được PCK");
      long count=0;int n;
      while((n=in.read(buffer))!=-1){
       if(cancelled)throw new InterruptedIOException("Đã hủy");
       if(n>sizes[k]-count)throw new IOException("PCK thay đổi kích thước");
       out.write(buffer,0,n);count+=n;done+=n;
       long now=android.os.SystemClock.elapsedRealtime();
       if(now-lastUpdate>=300){lastUpdate=now;status(String.format(Locale.US,"Đang sao chép PCK %d/%d · %.2f / %.2f GiB",k+1,names.size(),done/(double)(1L<<30),total/(double)(1L<<30)),(int)(done*1000/total));}
      }
      if(count!=sizes[k])throw new IOException("PCK bị thiếu dữ liệu");
      out.getFD().sync();
     }
     GodotPck.inspect47(dest);
     if(!dest.setWritable(false,true))throw new IOException("Không bảo vệ được bản sao PCK");
    }
    if(cancelled)throw new InterruptedIOException("Đã hủy");
    if(!ready(stage,names,sizes,true)||!GodotPck.inspect47(child(stage,main)).project)throw new IOException("PCK chính không hợp lệ");
    // Retain old cache until replacement has been fully staged. No game originals touched.
    yuri.vnsvault.shared.GodotSaveArchive.publishPackCache(stage,target,names);
    stage=null;
    // Do not delete older private caches while a previous Godot session may still read one.
   }
   if(cancelled)throw new InterruptedIOException("Đã hủy");
   if(!GodotPck.inspect47(child(target,main)).project)throw new IOException("PCK chính không hợp lệ");
   // Release only once all import/cache operations are complete, before :game acquires its lease.
   saveLease.close();saveLease=null;
   Intent play=new Intent(this,PlayActivity.class).putExtra("game_id",id).putExtra("fingerprint",finger).putExtra("main_pack",main);
   runOnUiThread(()->{if(cancelled||isFinishing()){finish();return;}startActivity(play);finish();});
  }catch(Exception e){
   if(stage!=null)cleanup(stage);
   String reason=e instanceof InterruptedIOException?"Đã hủy. Game gốc không thay đổi.":"Chưa thể mở Godot: "+String.valueOf(e.getMessage());
   runOnUiThread(()->{if(isFinishing())return;new AlertDialog.Builder(this).setTitle("Godot 4.7.2 Beta").setMessage(reason).setPositiveButton("OK",(d,w)->finish()).setOnCancelListener(d->finish()).show();});
  }finally{if(saveLease!=null)try{saveLease.close();}catch(IOException ignored){}if(locked)COPY_LOCK.unlock();}
 }
}
