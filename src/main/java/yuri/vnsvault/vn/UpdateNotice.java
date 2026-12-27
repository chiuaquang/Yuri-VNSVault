package yuri.vnsvault.vn;

import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.widget.*;
import android.view.ViewGroup;
import java.util.Locale;

/** Lifecycle-safe update notice. The user's browser/Android installer handles
 * any explicit APK download; we never silently install an update. */
final class UpdateNotice {
 private final MainActivity activity;
 private final SharedPreferences prefs;
 private boolean running,manualRequested,showing,pendingManual,notificationPermissionPending,notificationPermissionManual;
 private ReleaseUpdate.Info pending;
 UpdateNotice(MainActivity a){activity=a;prefs=a.getSharedPreferences("release_update",0);}
 boolean automatic(){return prefs.getBoolean("automatic",true);}
 void setAutomatic(boolean enabled){prefs.edit().putBoolean("automatic",enabled).apply();if(enabled)onFocus();}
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
  if(notificationPermissionManual&&!activity.isFinishing()&&activity.settingsSubpageOpen)activity.showUpdateInfo();notificationPermissionManual=false;
 }
 private boolean ready(){return !activity.isFinishing()&&!activity.isDestroyed()&&activity.hasWindowFocus()&&!activity.introShowing&&!activity.busy&&!activity.returningFromGame;}
 void onFocus(){
  if(!ready()||showing||notificationPermissionPending)return;
  // Ask after the existing onboarding/storage permission flow, not during a game.
  if(background()&&activity.importAccess()&&!UpdateNotificationJob.permission(activity)&&!prefs.getBoolean("notification_permission_asked",false)){
   prefs.edit().putBoolean("notification_permission_asked",true).apply();
   requestNotificationPermission();return;
  }
  UpdateNotificationJob.sync(activity);
  if(activity.consumeUpdateNotification()){check(true);return;}
  if(pending!=null&&(automatic()||pendingManual)){ReleaseUpdate.Info info=pending;boolean manual=pendingManual;pending=null;pendingManual=false;offer(info,manual);return;}
  if(!automatic())return;
  if(running)return;
  long now=System.currentTimeMillis(),last=prefs.getLong("last_attempt",0);
  long interval=prefs.getBoolean("last_success",false)?ReleaseUpdate.SUCCESS_INTERVAL:ReleaseUpdate.RETRY_INTERVAL;
  if(ReleaseUpdate.due(now,last,interval))check(false);
 }
 void check(boolean manual){
  if(manual){manualRequested=true;if(running){activity.toast("Đang kiểm tra phiên bản…");return;}}
  if(running||activity.isFinishing()||activity.isDestroyed())return;
  running=true;long now=System.currentTimeMillis();prefs.edit().putLong("last_attempt",now).putBoolean("last_success",false).apply();
  if(manual)activity.toast("Đang kiểm tra phiên bản…");
  new Thread(()->{
   ReleaseUpdate.Info result=null;boolean success=false;
   try{result=ReleaseUpdate.check();success=true;}catch(Exception ignored){}
   final ReleaseUpdate.Info info=result;final boolean ok=success;
   activity.runOnUiThread(()->{
    running=false;boolean explicit=manualRequested;manualRequested=false;
    if(activity.isFinishing()||activity.isDestroyed()){prefs.edit().putLong("last_attempt",0).apply();return;}
    prefs.edit().putBoolean("last_success",ok).apply();
    if(!ok){if(explicit)activity.toast("Chưa kiểm tra được GitHub. Hãy thử lại khi có mạng.");return;}
    if(!ReleaseUpdate.newer(activity.versionName(),info.version)){if(explicit)activity.toast("Bạn đang dùng phiên bản mới nhất.");return;}
    if(!ready()||showing){pending=info;pendingManual=explicit;return;}
    if(automatic()||explicit)offer(info,explicit);
   });
  },"yuri-release-check").start();
 }
 private void offer(ReleaseUpdate.Info info,boolean manual){
  if(!ReleaseUpdate.newer(activity.versionName(),info.version)||showing)return;
  if(!manual&&ReleaseUpdate.snoozed(info.version,prefs.getString("snoozed",""),System.currentTimeMillis(),prefs.getLong("snoozed_at",0)))return;
  showing=true;
  AlertDialog dialog=createDialog(info);
  // Avoid repeatedly interrupting the library if dismissed or tapped.
  prefs.edit().putString("snoozed",info.version).putLong("snoozed_at",System.currentTimeMillis()).apply();
  dialog.setOnDismissListener(d->showing=false);
  dialog.show();UpdateNotificationJob.markSeen(activity,info.version);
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
    .setPositiveButton("Tải cập nhật",(d,w)->activity.openSupportLink(info.apk))
    .setNeutralButton("Chi tiết",(d,w)->activity.openSupportLink(info.page))
    .setNegativeButton("Để sau",null).create();
 }

}
