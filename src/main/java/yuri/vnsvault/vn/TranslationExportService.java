package yuri.vnsvault.vn;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;

/** User-started translation export; foreground notification is tied to the
 * actual worker, not an Activity timer or synthetic percentage. */
public final class TranslationExportService extends Service {
 static final String START="yuri.translation.export.START",CHANNEL="yuri-translation-export",RESULT_CHANNEL="yuri-translation-export-result";
 static final int NOTIFICATION=8250,RESULT_NOTIFICATION=8251;
 interface Work { String run(Progress progress)throws Exception; }
 interface Completion { void done(String message,boolean success); }
 interface Progress { void stage(String message); void files(int done,int total); default void entries(int done,int total){} default void bytes(long done,long total){} }
 private static Job active;private Job owned;
 private static final class Job {
  final Game game;final String title;final boolean privacy;final Work work;final Completion callback;
  final Closeable reservation;
  volatile Thread worker;volatile String stage="Đang chuẩn bị bản dịch";volatile int done,total;volatile long last;
  Job(Game g,String t,boolean p,Work w,Completion c,Closeable lock){game=g;title=t;privacy=p;work=w;callback=c;reservation=lock;}
 }
 static synchronized boolean running(Game g){return active!=null&&active.game.id.equals(g.id);}
 static synchronized void launch(Activity a,Game g,String title,boolean privacy,Work work,Completion callback)throws Exception{
  if(active!=null)throw new IOException("Đang có tác vụ xuất bản dịch.");
  Closeable reservation=AutoTranslationService.reserveDeletion(g);
  Job j=new Job(g,title,privacy,work,callback,reservation);active=j;
  try{
   a.startForegroundService(new Intent(a,TranslationExportService.class).setAction(START));
  }catch(Exception e){active=null;reservation.close();throw e;}
  try{if(Build.VERSION.SDK_INT>=33&&a.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)
    a.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},79);
  }catch(Exception ignored){}
 }
 private static String formatBytes(long size){
  if(size<1024)return size+" B";
  if(size<1048576)return String.format(Locale.US,"%.1f KiB",size/1024.0);
  return String.format(Locale.US,"%.1f MiB",size/1048576.0);
 }
 private NotificationManager manager(){return getSystemService(NotificationManager.class);}
 private void channels(){
  manager().createNotificationChannel(new NotificationChannel(CHANNEL,"Xuất bản dịch Yuri",NotificationManager.IMPORTANCE_LOW));
  manager().createNotificationChannel(new NotificationChannel(RESULT_CHANNEL,"Kết quả xuất bản dịch Yuri",NotificationManager.IMPORTANCE_DEFAULT));
 }
 private Notification notification(Job j,boolean terminal,boolean success,String result){
  String title=terminal?(success?"Yuri • Đã xuất bản dịch":"Yuri • Xuất bản dịch chưa thành công"):j.title;
  String game=j.privacy?"":j.game.title+" • ";
  String body=game+(terminal?(success?j.title.replaceFirst("^Đang ","")+" hoàn tất.":"Không hoàn tất. Mở Yuri để thử lại."):j.stage);
  Notification.Builder b=new Notification.Builder(this,terminal?RESULT_CHANNEL:CHANNEL)
   .setSmallIcon(terminal?android.R.drawable.stat_sys_download_done:android.R.drawable.stat_sys_download)
   .setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
   .setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setOngoing(!terminal).setAutoCancel(terminal);
  try{
   Intent open=new Intent(this,TranslatorActivity.class).putExtra("game",j.game.json().toString()).putExtra("privacy",j.privacy).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
   b.setContentIntent(PendingIntent.getActivity(this,8250,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE));
  }catch(Exception ignored){}
  if(!terminal){b.setProgress(Math.max(1,j.total),Math.min(j.done,j.total),j.total<=0);if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);}
  return b.build();
 }
 private void update(Job j,boolean force){
  long now=android.os.SystemClock.elapsedRealtime();if(!force&&now-j.last<300)return;j.last=now;
  try{manager().notify(NOTIFICATION,notification(j,false,false,""));}catch(Exception ignored){}
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  Job j;synchronized(TranslationExportService.class){j=active;}
  if(j==null||intent==null||!START.equals(intent.getAction())){stopSelf(startId);return START_NOT_STICKY;}
  if(j.worker!=null)return START_NOT_STICKY;
  owned=j;
  try{channels();manager().cancel(RESULT_NOTIFICATION);startForeground(NOTIFICATION,notification(j,false,false,""));}
  catch(Exception e){complete(j,"Không thể chạy xuất nền: "+ProviderFailure.reason(e),false);return START_NOT_STICKY;}
  j.worker=new Thread(()->{
   String message;boolean success=false;PowerManager.WakeLock wake=null;
   try{
    PowerManager power=getSystemService(PowerManager.class);
    if(power!=null){wake=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Yuri:translationExport");wake.setReferenceCounted(false);wake.acquire(60L*60*1000);}
    message=j.work.run(new Progress(){
     public void stage(String text){j.stage=text;j.done=0;j.total=0;update(j,true);}
     public void files(int done,int total){j.stage="Đang ghi data JSON: "+done+"/"+total+" file";j.done=done;j.total=total;update(j,done==0||done==total);}
     public void entries(int done,int total){j.stage="Đang nén patch ZIP: "+done+"/"+total+" file";j.done=done;j.total=total;update(j,done==0||done==total);}
     public void bytes(long done,long total){boolean first=j.total<=0;j.stage="Đang ghi file: "+formatBytes(done)+" / "+formatBytes(total);j.total=total>0?1000:0;j.done=total>0?(int)Math.min(1000,done*1000.0/total):0;update(j,first||done==0||done==total);}

    });success=true;
   }catch(Exception e){message="Chưa xuất được: "+ProviderFailure.reason(e);}
   finally{if(wake!=null&&wake.isHeld())wake.release();}
   final String result=message;final boolean ok=success;
   new Handler(Looper.getMainLooper()).post(()->complete(j,result,ok));
  },"yuri-translation-export");
  j.worker.start();return START_NOT_STICKY;
 }
 private void complete(Job j,String message,boolean success){
  synchronized(TranslationExportService.class){if(active!=j)return;active=null;}
  try{j.reservation.close();}catch(Exception ignored){}
  try{stopForeground(STOP_FOREGROUND_REMOVE);manager().cancel(NOTIFICATION);manager().notify(RESULT_NOTIFICATION,notification(j,true,success,message));}catch(Exception ignored){}
  try{j.callback.done(message,success);}finally{stopSelf();}
 }
 @Override public IBinder onBind(Intent intent){return null;}
 @Override public void onDestroy(){Job j;synchronized(TranslationExportService.class){j=active;}if(j!=null&&j==owned&&j.worker!=null)j.worker.interrupt();super.onDestroy();}
 @Override public void onTimeout(int startId,int fgsType){Job j;synchronized(TranslationExportService.class){j=active;}if(j!=null&&j==owned&&j.worker!=null)j.worker.interrupt();stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
}
