package yuri.vnsvault.vn;

import android.Manifest;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;

/** Deferrable OS-managed periodic check, no always-running service or exact
 * alarm. Android may delay it in Doze/force-stop; no promise of instant push. */
public final class UpdateNotificationJob extends JobService {
 static final int JOB_ID=0x59555249, NOTIFICATION_ID=0x59555150, PERMISSION_REQUEST=81;
 static final String CHANNEL="yuri_app_updates", OPEN_ACTION="yuri.vnsvault.vn.OPEN_UPDATE";
 static final long PERIOD_MS=15L*60*1000, FLEX_MS=5L*60*1000;
 private static volatile boolean appForeground;
 static void setForeground(boolean foreground){appForeground=foreground;}
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("release_update",0);}
 static boolean backgroundEnabled(Context c){return prefs(c).getBoolean("background",true);}
 static boolean permission(Context c){return Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
 static NotificationManager manager(Context c){return c.getSystemService(NotificationManager.class);}
 static boolean notificationsAllowed(Context c){NotificationManager m=manager(c);return permission(c)&&m!=null&&m.areNotificationsEnabled();}
 static void channel(Context c){
  NotificationManager m=manager(c);if(m==null)return;
  NotificationChannel channel=new NotificationChannel(CHANNEL,"Cập nhật Yuri VNSVault",NotificationManager.IMPORTANCE_HIGH);
  channel.setDescription("Báo phiên bản mới chính thức từ GitHub");
  m.createNotificationChannel(channel);
 }
 static void sync(Context c){
  JobScheduler scheduler=c.getSystemService(JobScheduler.class);if(scheduler==null)return;
  try{
   if(!backgroundEnabled(c)||!notificationsAllowed(c)){scheduler.cancel(JOB_ID);cancelNotice(c);return;}
   channel(c);
   JobInfo existing=scheduler.getPendingJob(JOB_ID);
   if(existing!=null&&existing.isPeriodic()&&existing.isPersisted()
      &&existing.getIntervalMillis()==PERIOD_MS&&existing.getFlexMillis()==FLEX_MS)return;
   // Rescheduling with the same ID migrates the old hourly persisted job.
   // Do not cancel/recreate an already-correct job every time the UI opens.
   JobInfo job=new JobInfo.Builder(JOB_ID,new ComponentName(c,UpdateNotificationJob.class)).setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
     .setPersisted(true).setPeriodic(PERIOD_MS,FLEX_MS).build();
   scheduler.schedule(job);
  }catch(RuntimeException ignored){}
 }
 static void setEnabled(Context c,boolean enabled){
  prefs(c).edit().putBoolean("background",enabled).apply();sync(c);
 }
 static void cancelNotice(Context c){NotificationManager m=manager(c);if(m!=null)m.cancel(NOTIFICATION_ID);}
 static String installed(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ignored){return "";}}
 static ReleaseUpdate.Info tappedRelease(Context c){
  try{return ReleaseUpdate.cachedNotification(prefs(c).getString("notified_info",""),System.currentTimeMillis(),prefs(c).getLong("notified_info_at",0));}
  catch(Exception ignored){return null;}
 }
 static void markSeen(Context c,String version){
  prefs(c).edit().putString("notified_version",version).apply();cancelNotice(c);
 }
 static synchronized boolean notifyUpdate(Context c,ReleaseUpdate.Info info){
  if(appForeground||!backgroundEnabled(c)||!notificationsAllowed(c)||!ReleaseUpdate.newer(installed(c),info.version))return false;
  SharedPreferences p=prefs(c);if(info.version.equals(p.getString("notified_version","")))return false;
  channel(c);NotificationManager m=manager(c);NotificationChannel existing=m.getNotificationChannel(CHANNEL);
  if(existing==null||existing.getImportance()==NotificationManager.IMPORTANCE_NONE)return false;
  Intent intent=new Intent(c,MainActivity.class).setAction(OPEN_ACTION).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  PendingIntent open=PendingIntent.getActivity(c,JOB_ID,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  String desc="Có bản mới "+info.tag+" · Chạm để xem nội dung cập nhật";
  String detail=info.notes.isEmpty()?desc:desc+"\n\n"+(info.notes.length()>700?info.notes.substring(0,700)+"…":info.notes);
  Notification n=new Notification.Builder(c,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download_done)
   .setContentTitle("Yuri VNSVault • "+info.tag).setContentText(desc).setStyle(new Notification.BigTextStyle().bigText(detail))
   .setContentIntent(open).setAutoCancel(true).setOnlyAlertOnce(true).setCategory(Notification.CATEGORY_STATUS).setVisibility(Notification.VISIBILITY_PUBLIC).build();
  try{
   // Cache the just-verified response before posting: a tap can open the
   // native update dialog even if the user temporarily loses connectivity.
   p.edit().putString("notified_info",ReleaseUpdate.notificationCache(info)).putLong("notified_info_at",System.currentTimeMillis()).apply();
   m.notify(NOTIFICATION_ID,n);p.edit().putString("notified_version",info.version).apply();return true;
  }catch(Exception denied){return false;}
 }
 private Thread worker;
 @Override public boolean onStartJob(JobParameters params){
  if(!backgroundEnabled(this)||!notificationsAllowed(this)||ReleaseUpdate.blocked(System.currentTimeMillis(),prefs(this).getLong("rate_limit_until",0)))return false;
  final Handler main=new Handler(Looper.getMainLooper());
  Thread task=new Thread(()->{
   ReleaseUpdate.Info info=null;
   try{info=ReleaseUpdate.check();}catch(ReleaseUpdate.RateLimited limit){prefs(this).edit().putLong("rate_limit_until",Math.max(limit.until,prefs(this).getLong("rate_limit_until",0))).apply();}catch(Exception ignored){}
   final ReleaseUpdate.Info result=info;Thread current=Thread.currentThread();
   main.post(()->{
    if(worker!=current)return;worker=null;
    if(result!=null){if(ReleaseUpdate.newer(installed(this),result.version))notifyUpdate(this,result);else cancelNotice(this);}
    jobFinished(params,false);
   });
  },"yuri-update-background");
  worker=task;task.start();return true;
 }
 @Override public boolean onStopJob(JobParameters params){Thread old=worker;worker=null;if(old!=null)old.interrupt();return backgroundEnabled(this);}
 @Override public void onDestroy(){Thread old=worker;worker=null;if(old!=null)old.interrupt();super.onDestroy();}
}
