package yuri.vnsvault.vn;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.widget.*;
import android.view.ViewGroup;
import java.util.Locale;

/** Lifecycle-safe update notice. The user's browser/Android installer handles
 * any explicit APK download; we never silently install an update. */
final class UpdateNotice {
 private final MainActivity activity;
 private final SharedPreferences prefs;
 private final java.util.concurrent.Callable<ReleaseUpdate.Info> fetchRelease;
 private final java.util.concurrent.Executor worker;
 private boolean running,manualRequested,showing,pendingManual,notificationPermissionPending,notificationPermissionManual;
 private ReleaseUpdate.Info pending;
 private boolean resumed,freshResume,coldOpen=true;
 private String offeredThisResume="";
 private ReleaseUpdate.Info lastAvailable;private long lastAvailableAt;
 private final Handler foregroundHandler=new Handler(Looper.getMainLooper());
 private final Runnable foregroundTick=()->{if(resumed&&automatic())onFocus();};
 void onResume(){resumed=true;UpdateNotificationJob.setForeground(true);freshResume=true;offeredThisResume="";onFocus();}
 void onPause(){resumed=false;UpdateNotificationJob.setForeground(false);foregroundHandler.removeCallbacks(foregroundTick);
  // A recently verified unacknowledged update can be surfaced immediately when
  // the user leaves, without another network request. The OS periodic job
  // checks for releases published while Yuri is already closed.
  if(lastAvailable!=null&&!ReleaseUpdate.due(System.currentTimeMillis(),lastAvailableAt,ReleaseUpdate.SUCCESS_INTERVAL))
   UpdateNotificationJob.notifyUpdate(activity,lastAvailable);
 }
 private void arm(long delay){
  foregroundHandler.removeCallbacks(foregroundTick);
  if(resumed&&automatic()&&!activity.isDestroyed()&&!activity.isFinishing())
   foregroundHandler.postDelayed(foregroundTick,Math.max(2000,delay));
 }
 private void armDefault(){arm(prefs.getBoolean("last_success",false)?ReleaseUpdate.SUCCESS_INTERVAL:ReleaseUpdate.RETRY_INTERVAL);}

 UpdateNotice(MainActivity a){this(a,ReleaseUpdate::check,action->new Thread(action,"yuri-release-check").start());}
 UpdateNotice(MainActivity a,java.util.concurrent.Callable<ReleaseUpdate.Info> fetcher,java.util.concurrent.Executor executor){
  activity=a;prefs=a.getSharedPreferences("release_update",0);fetchRelease=fetcher;worker=executor;
 }
 boolean automatic(){return prefs.getBoolean("automatic",true);}
 void setAutomatic(boolean enabled){prefs.edit().putBoolean("automatic",enabled).apply();if(enabled){freshResume=true;onFocus();}else foregroundHandler.removeCallbacks(foregroundTick);}
 boolean background(){return UpdateNotificationJob.backgroundEnabled(activity);}
 void setBackground(boolean enabled){
  UpdateNotificationJob.setEnabled(activity,enabled);
  if(enabled&&!UpdateNotificationJob.permission(activity)){
   prefs.edit().putBoolean("notification_permission_asked",true).apply();
   notificationPermissionManual=true;requestNotificationPermission();
  }else if(enabled&&!UpdateNotificationJob.notificationsAllowed(activity)){
   activity.toast("Hãy bật quyền thông báo Yuri trong cài đặt Android.");
   try{activity.startActivity(new android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,activity.getPackageName()));}catch(Exception ignored){}
  }
 }
 private void requestNotificationPermission(){
  if(notificationPermissionPending)return;notificationPermissionPending=true;
  activity.requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},UpdateNotificationJob.PERMISSION_REQUEST);
 }
 void onNotificationPermissionResult(){
  notificationPermissionPending=false;
  UpdateNotificationJob.setEnabled(activity,UpdateNotificationJob.permission(activity));
  if(notificationPermissionManual&&!activity.isFinishing()&&activity.settingsSubpageOpen)activity.showUpdateInfo();notificationPermissionManual=false;onFocus();
 }
 private boolean ready(){return resumed&&!activity.isFinishing()&&!activity.isDestroyed()&&activity.hasWindowFocus()&&!activity.introShowing&&!activity.busy&&!activity.returningFromGame;}
 void onFocus(){
  if(!resumed)return;
  if(!ready()||notificationPermissionPending){arm(ReleaseUpdate.READY_RETRY_INTERVAL);return;}
  if(showing){arm(ReleaseUpdate.SUCCESS_INTERVAL);return;}
  // Ask after the existing onboarding/storage permission flow, not during a game.
  if(background()&&activity.importAccess()&&!UpdateNotificationJob.permission(activity)&&!prefs.getBoolean("notification_permission_asked",false)){
   prefs.edit().putBoolean("notification_permission_asked",true).apply();
   requestNotificationPermission();arm(ReleaseUpdate.READY_RETRY_INTERVAL);return;
  }
  UpdateNotificationJob.sync(activity);
  if(activity.consumeUpdateNotification()){
   ReleaseUpdate.Info tapped=UpdateNotificationJob.tappedRelease(activity);
   if(tapped!=null&&ReleaseUpdate.newer(activity.versionName(),tapped.version)){
    freshResume=false;offer(tapped,true);armDefault();return;
   }
   check(true);return;
  }
  if(pending!=null&&(automatic()||pendingManual)){ReleaseUpdate.Info info=pending;boolean manual=pendingManual;pending=null;pendingManual=false;freshResume=false;offer(info,manual);armDefault();return;}
  if(!automatic())return;
  if(running)return;
  if(freshResume&&!coldOpen&&lastAvailable!=null&&
     !ReleaseUpdate.due(System.currentTimeMillis(),lastAvailableAt,ReleaseUpdate.SUCCESS_INTERVAL)&&
     ReleaseUpdate.shouldOffer(false,true,lastAvailable.version,offeredThisResume,prefs.getString("snoozed",""),System.currentTimeMillis(),prefs.getLong("snoozed_at",0))){
   freshResume=false;offer(lastAvailable,false);armDefault();return;
  }
  long now=System.currentTimeMillis(),last=prefs.getLong("last_attempt",0),blockedUntil=prefs.getLong("rate_limit_until",0);
  if(ReleaseUpdate.blocked(now,blockedUntil)){arm(blockedUntil-now);return;}
  // Updating the APK must not inherit a stale 12-hour throttle from older versions.
  if(!activity.versionName().equals(prefs.getString("last_attempt_version","")))last=0;
  long interval=ReleaseUpdate.foregroundInterval(freshResume,prefs.getBoolean("last_success",false));
  if(ReleaseUpdate.foregroundDue(now,last,coldOpen,freshResume,prefs.getBoolean("last_success",false))){freshResume=false;check(false);}else arm(interval-(now-last));
 }
 void check(boolean manual){
  if(activity.isFinishing()||activity.isDestroyed())return;
  long now=System.currentTimeMillis(),until=prefs.getLong("rate_limit_until",0);
  if(ReleaseUpdate.blocked(now,until)){if(manual)activity.toast("GitHub đang giới hạn truy cập. Vui lòng thử lại sau.");arm(until-now);return;}
  if(manual){manualRequested=true;if(running){activity.toast("Đang kiểm tra phiên bản…");return;}}
  if(running)return;
  running=true;freshResume=false;coldOpen=false;foregroundHandler.removeCallbacks(foregroundTick);
  prefs.edit().putLong("last_attempt",now).putString("last_attempt_version",activity.versionName()).putBoolean("last_success",false).apply();
  if(manual)activity.toast("Đang kiểm tra phiên bản…");
  worker.execute(()->{
   ReleaseUpdate.Info result=null;boolean success=false;long backoff=0;
   try{result=fetchRelease.call();success=true;}catch(ReleaseUpdate.RateLimited limited){backoff=limited.until;}catch(Exception ignored){}
   final ReleaseUpdate.Info info=result;final boolean ok=success;final long limitedUntil=backoff;
   activity.runOnUiThread(()->{
    running=false;boolean explicit=manualRequested;manualRequested=false;
    if(activity.isFinishing()||activity.isDestroyed()){prefs.edit().putLong("last_attempt",0).apply();return;}
    SharedPreferences.Editor edit=prefs.edit().putBoolean("last_success",ok);
    if(limitedUntil>0)edit.putLong("rate_limit_until",Math.max(limitedUntil,prefs.getLong("rate_limit_until",0)));
    edit.apply();
    if(limitedUntil>0)arm(limitedUntil-System.currentTimeMillis());else armDefault();
    if(!ok){lastAvailable=null;if(explicit)activity.toast(limitedUntil>0?"GitHub đang giới hạn truy cập. Vui lòng thử lại sau.":"Chưa kiểm tra được GitHub. Hãy thử lại khi có mạng.");return;}
    if(!ReleaseUpdate.newer(activity.versionName(),info.version)){lastAvailable=null;if(explicit)activity.toast("Bạn đang dùng phiên bản mới nhất.");return;}
    lastAvailable=info;lastAvailableAt=System.currentTimeMillis();
    if(!ready()||showing){pending=info;pendingManual=explicit;arm(ReleaseUpdate.READY_RETRY_INTERVAL);return;}
    if(automatic()||explicit)offer(info,explicit);
   });
  });
 }
 private void offer(ReleaseUpdate.Info info,boolean manual){
  if(!ReleaseUpdate.newer(activity.versionName(),info.version)||showing)return;
  if(!ReleaseUpdate.shouldOffer(manual,automatic(),info.version,offeredThisResume,prefs.getString("snoozed",""),System.currentTimeMillis(),prefs.getLong("snoozed_at",0)))return;
  showing=true;offeredThisResume=info.version;
  AlertDialog dialog=createDialog(info);
  // Deduplicate within this foreground session. Only an explicit "Để sau"
  // snoozes across app opens; manual checking no longer hides later prompts.
  dialog.setOnDismissListener(d->showing=false);
  dialog.show();
 }
 /** Builds the exact production dialog; isolated UI tests supply release metadata. */
 AlertDialog createDialog(ReleaseUpdate.Info info){
  YuriUi ui=activity.ui==null?new YuriUi(activity):activity.ui;
  ScrollView scroll=new ScrollView(activity);scroll.setFillViewport(false);
  LinearLayout content=ui.col();content.setPadding(ui.dp(20),ui.dp(4),ui.dp(20),ui.dp(14));
  LinearLayout summary=ui.panel();LinearLayout header=ui.row();
  ImageView logo=new ImageView(activity);logo.setImageResource(R.drawable.yuri_brand);header.addView(logo,new LinearLayout.LayoutParams(ui.dp(42),ui.dp(42)));
  LinearLayout names=ui.col();names.addView(ui.label("Yuri VNSVault",16,ui.text,true));ui.add(names,ui.label("v"+activity.versionName()+"  →  "+info.tag,14,ui.text,true),5);
  LinearLayout.LayoutParams nlp=new LinearLayout.LayoutParams(0,-2,1);nlp.leftMargin=ui.dp(12);header.addView(names,nlp);summary.addView(header);
  ui.divider(summary);ui.add(summary,ui.label("APK ARM64 · "+String.format(Locale.US,"%.1f MB",info.bytes/1048576.0),12,ui.muted,false),0);
  ui.add(content,summary,4);ui.add(content,ui.label("Nội dung cập nhật",16,ui.text,true),17);
  TextView notes=ui.label(info.notes.isEmpty()?"Xem chi tiết bản phát hành trên GitHub.":info.notes,14,ui.text,false);notes.setLineSpacing(ui.dp(3),1f);ui.add(content,notes,8);
  ui.add(content,ui.label("Cập nhật từ GitHub chính thức. Dữ liệu game được giữ khi cài đè đúng chữ ký.",12,ui.muted,false),14);
  scroll.addView(content,new ScrollView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT));
  return new AlertDialog.Builder(activity).setTitle("Có bản cập nhật mới").setView(scroll)
    .setPositiveButton("Tải cập nhật",(d,w)->{UpdateNotificationJob.markSeen(activity,info.version);activity.openSupportLink(info.apk);})
    .setNeutralButton("Chi tiết",(d,w)->activity.openSupportLink(info.page))
    .setNegativeButton("Để sau",(d,w)->{prefs.edit().putString("snoozed",info.version).putLong("snoozed_at",System.currentTimeMillis()).apply();UpdateNotificationJob.markSeen(activity,info.version);}).create();
 }

}
