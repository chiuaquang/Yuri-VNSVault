package yuri.vnsvault.vn;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.TranslationStorage;

/** User-started foreground queue: extraction never depends on an Activity,
 * and no archive/password is placed in an Intent or durable preference. */
public final class GameImportService extends Service {
 static final String OPEN="yuri.import.OPEN", START="yuri.import.START", CANCEL="yuri.import.CANCEL";
 static final String CHANNEL="yuri-game-import", COMPLETED="yuri-game-import-result";
 static final int NOTIFICATION=8240, RESULTS=8241, MAX_PENDING=20;
 private static final Object LOCK=new Object();
 private static final ArrayDeque<Job> queue=new ArrayDeque<>();
 private static Job active;
 private static boolean deletingGame;
 private static final class Job {
  final String token=UUID.randomUUID().toString(),targetId,targetEngine;
  final Uri uri;final boolean folder;final char[] password;final Context context;
  volatile boolean background,committing;volatile String message="Đang chuẩn bị…";volatile int percent=-1;
  volatile ImportProgress progress;
  Job(Context c,Uri u,Game target,boolean folder,char[] password,boolean bg){context=c.getApplicationContext();uri=u;targetId=target==null?"":target.id;targetEngine=target==null?"":target.engine;this.folder=folder;this.password=password;background=bg;}
  String title(){return folder?"Sao chép game":"Giải nén game";}
  void wipe(){if(password!=null)Arrays.fill(password,'\0');}
 }
 static final class Snapshot {
  final String token,title,message;final int percent,waiting;final boolean cancelling,background,committing;
  Snapshot(Job j,int waiting){token=j.token;title=j.title();message=j.message;percent=j.percent;this.waiting=waiting;background=j.background;committing=j.committing;cancelling=j.progress!=null&&j.progress.cancelled;}
 }
 static final class Submission {final String token;final boolean queued;Submission(String token,boolean queued){this.token=token;this.queued=queued;}}
 static final class Result {
  final String token,targetId,kind,message;final Uri uri;final boolean background,retry;final ArrayList<Game> games;
  Result(String token,String targetId,String kind,String message,Uri uri,boolean background,boolean retry,ArrayList<Game> games){this.token=token;this.targetId=targetId;this.kind=kind;this.message=message;this.uri=uri;this.background=background;this.retry=retry;this.games=games;}
  JSONObject json()throws JSONException{JSONArray a=new JSONArray();for(Game g:games)a.put(g.json());return new JSONObject().put("token",token).put("targetId",targetId).put("kind",kind).put("message",message).put("uri",uri==null?"":uri.toString()).put("background",background).put("retry",retry).put("games",a);}
  static Result read(JSONObject o){ArrayList<Game> list=new ArrayList<>();JSONArray a=o.optJSONArray("games");if(a!=null)for(int i=0;i<Math.min(a.length(),500);i++){JSONObject row=a.optJSONObject(i);if(row!=null)list.add(new Game(row));}String u=o.optString("uri");return new Result(o.optString("token"),o.optString("targetId"),o.optString("kind"),o.optString("message"),u.isEmpty()?null:Uri.parse(u),o.optBoolean("background"),o.optBoolean("retry"),list);}
 }
 // A queued task is kept only in process memory; the URI read grant is
 // persisted when supported. A user/OS killed process is not restarted.
 static Submission enqueue(Context c,Uri uri,Game target,boolean folder,char[] password)throws IOException{
  if(uri==null){if(password!=null)Arrays.fill(password,'\0');throw new IOException("Không có tệp được chọn");}
  try{c.getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
  Job job;boolean queued;
  synchronized(LOCK){
   if(deletingGame){if(password!=null)Arrays.fill(password,'\0');throw new IOException("Đang xóa game. Hãy chờ hoàn tất trước khi nhập.");}
   if(queue.size()>=MAX_PENDING){if(password!=null)Arrays.fill(password,'\0');throw new IOException("Hàng đợi giải nén đã đầy");}
   queued=active!=null||!queue.isEmpty();
   job=new Job(c,uri,target,folder,password,queued);
   queue.addLast(job);
   try{
    Context app=c.getApplicationContext();
    // Foreground service start is a direct result of the visible file picker.
    app.startForegroundService(new Intent(app,GameImportService.class).setAction(START).setData(uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
   }catch(Exception e){queue.remove(job);job.wipe();throw new IOException("Không thể bắt đầu giải nén nền: "+message(e),e);}
  }
  return new Submission(job.token,queued);
 }
 /** Block both new enqueue and existing imports while a physical deletion runs. */
 static Closeable reserveDeletion(Context c)throws IOException{
  synchronized(LOCK){
   if(deletingGame||active!=null||!queue.isEmpty())throw new IOException("Đang nhập/giải nén game. Hãy chờ hoàn tất trước khi xóa.");
   for(Result r:readResults(c))if("complete".equals(r.kind))throw new IOException("Còn game nhập xong chưa xử lý. Hãy quay lại thư viện và thử lại.");
   deletingGame=true;
  }
  return ()->{synchronized(LOCK){deletingGame=false;}};
 }
 static Snapshot snapshot(){synchronized(LOCK){Job j=active!=null?active:queue.peekFirst();return j==null?null:new Snapshot(j,queue.size()-(active==null?1:0));}}
 static void background(Context c,String token){synchronized(LOCK){if(active!=null&&active.token.equals(token))active.background=true;for(Job j:queue)if(j.token.equals(token))j.background=true;
  // The worker may finish just as the user taps Nền. Upgrade the durable
  // completed result too, so that no review screen reappears.
  try{ArrayList<Result> rows=readResults(c);boolean changed=false;for(int i=0;i<rows.size();i++){Result r=rows.get(i);if(r.token.equals(token)&&!r.background){rows.set(i,new Result(r.token,r.targetId,r.kind,r.message,r.uri,true,r.retry,r.games));changed=true;}}if(changed)writeResults(c,rows);}catch(Exception ignored){}
 }}
 static void cancel(String token){synchronized(LOCK){if(active!=null&&active.token.equals(token)&&!active.committing&&active.progress!=null){active.progress.cancelled=true;active.message="Đang hủy và dọn tệp tạm…";return;}Iterator<Job> it=queue.iterator();while(it.hasNext()){Job j=it.next();if(j.token.equals(token)){it.remove();j.wipe();return;}}}}
 static ArrayList<Result> results(Context c){synchronized(LOCK){return readResults(c);}}
 private static SharedPreferences state(Context c){return c.getSharedPreferences("game_import_jobs",0);}
 private static ArrayList<Result> readResults(Context c){ArrayList<Result> list=new ArrayList<>();try{JSONArray a=new JSONArray(state(c).getString("results","[]"));for(int i=0;i<a.length();i++){JSONObject row=a.optJSONObject(i);if(row!=null)list.add(Result.read(row));}}catch(Exception ignored){}return list;}
 private static void writeResults(Context c,List<Result> list)throws JSONException,IOException{JSONArray a=new JSONArray();for(Result r:list)a.put(r.json());if(!state(c).edit().putString("results",a.toString()).commit())throw new IOException("Không lưu được kết quả nhập game");}
 static void acknowledge(Context c,String token){synchronized(LOCK){try{ArrayList<Result> a=readResults(c);a.removeIf(r->r.token.equals(token));writeResults(c,a);if(a.isEmpty()){NotificationManager m=c.getSystemService(NotificationManager.class);if(m!=null)m.cancel(RESULTS);}}catch(Exception ignored){}}}
 private static void persist(Context c,Result r)throws Exception{synchronized(LOCK){ArrayList<Result> a=readResults(c);a.add(r);writeResults(c,a);}}
 private volatile boolean destroyed;
 private NotificationManager manager(){return getSystemService(NotificationManager.class);}
 private void channels(){manager().createNotificationChannel(new NotificationChannel(CHANNEL,"Giải nén game Yuri",NotificationManager.IMPORTANCE_LOW));manager().createNotificationChannel(new NotificationChannel(COMPLETED,"Kết quả nhập game Yuri",NotificationManager.IMPORTANCE_DEFAULT));}
 private PendingIntent open(){return PendingIntent.getActivity(this,NOTIFICATION,new Intent(this,MainActivity.class).setAction(OPEN).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
 private Notification notification(Job j){
  int waiting; synchronized(LOCK){waiting=queue.size();}
  String[] lines=j.message.split("\n");String simple=lines[0]+(lines.length>1?" • "+lines[1]:"")+(waiting>0?" • "+waiting+" game chờ":"");
  Notification.Builder b=new Notification.Builder(this,CHANNEL).setSmallIcon(android.R.drawable.stat_sys_download).setContentTitle("Yuri • "+j.title()).setContentText(simple).setStyle(new Notification.BigTextStyle().bigText(simple)).setContentIntent(open()).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE).setOngoing(true).setShowWhen(false).setProgress(j.percent<0?0:100,Math.max(0,j.percent),j.percent<0);
  if(!j.committing&&(j.progress==null||!j.progress.cancelled)){PendingIntent stop=PendingIntent.getService(this,NOTIFICATION+2,new Intent(this,GameImportService.class).setAction(CANCEL).putExtra("token",j.token),PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.addAction(new Notification.Action.Builder(null,"Hủy tác vụ",stop).build());}
  return b.build();
 }
 @Override public int onStartCommand(Intent intent,int flags,int startId){
  String action=intent==null?"":intent.getAction();
  if(CANCEL.equals(action)){cancel(intent.getStringExtra("token"));Job j=active;if(j!=null)update(j);else pump();return START_NOT_STICKY;}
  if(!START.equals(action)){stopSelf(startId);return START_NOT_STICKY;}
  Job j; synchronized(LOCK){j=active!=null?active:queue.peekFirst();}
  if(j==null){stopSelf(startId);return START_NOT_STICKY;}
  channels();try{startForeground(NOTIFICATION,notification(j));}
  catch(Exception e){synchronized(LOCK){for(Job queued:queue){queued.wipe();try{persist(queued.context,new Result(queued.token,queued.targetId,"error","Không thể giải nén nền: "+message(e),queued.uri,queued.background,false,new ArrayList<>()));}catch(Exception ignored){}}queue.clear();}stopSelf();return START_NOT_STICKY;}
  pump();return START_NOT_STICKY;
 }
 private void pump(){
  if(destroyed)return;
  Job job; synchronized(LOCK){if(active!=null){update(active);return;}job=queue.pollFirst();active=job;}
  if(job==null){stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();return;}
  job.progress=new ImportProgress(s->{job.message=s;ImportProgress p=job.progress;job.percent=p==null?-1:p.percent();update(job);});
  update(job);new Thread(()->run(job),"yuri-game-import").start();
 }
 private void update(Job j){if(active==j)try{manager().notify(NOTIFICATION,notification(j));}catch(Exception ignored){}}
 private void run(Job job){
  PowerManager.WakeLock wake=null;Result result;ArrayList<Game> found=new ArrayList<>();ImportProgress progress=job.progress;ImportProgress.CURRENT.set(progress);
  try{
   PowerManager power=getSystemService(PowerManager.class);if(power!=null){wake=power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"Yuri:gameImport");wake.setReferenceCounted(false);wake.acquire(6L*60*60*1000);}
   found=BackgroundGameImport.extract(job.context,job.uri,job.folder,job.password,job.targetEngine,progress,()->{synchronized(LOCK){ImportProgress.check();job.committing=true;update(job);}});
   result=new Result(job.token,job.targetId,"complete","Đã giải nén "+found.size()+" game",job.uri,job.background,false,found);
  }catch(Exception e){boolean cancelled=progress.cancelled||e instanceof InterruptedIOException;result=new Result(job.token,job.targetId,cancelled?"cancelled":e instanceof ArchivePasswordRequired?"password":"error",cancelled?"Đã hủy. Game gốc không bị thay đổi.":message(e),job.uri,job.background,e instanceof ArchivePasswordRequired&&((ArchivePasswordRequired)e).retry,new ArrayList<>());}
  finally{job.wipe();ImportProgress.CURRENT.remove();if(wake!=null&&wake.isHeld())wake.release();}
  final Result completed=result;
  // Persist results before dropping the foreground task so they survive Activity
  // recreation or normal application exit. Passwords are never serialized.
  try{synchronized(LOCK){if(job.background&&!result.background)result=new Result(result.token,result.targetId,result.kind,result.message,result.uri,true,result.retry,result.games);persist(job.context,result);}}catch(Exception e){android.util.Log.e("YuriImport","Cannot save finished import",e);}
  new Handler(Looper.getMainLooper()).post(()->{
   synchronized(LOCK){if(active==job)active=null;}
   if(!"cancelled".equals(completed.kind)){
    String title="complete".equals(completed.kind)?"Yuri • Giải nén hoàn tất":"password".equals(completed.kind)?"Yuri • Cần mật khẩu":"Yuri • Nhập game chưa thành công";
    try{manager().notify(RESULTS,new Notification.Builder(this,COMPLETED).setSmallIcon(android.R.drawable.stat_sys_download_done).setContentTitle(title).setContentText(completed.message).setContentIntent(open()).setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE).build());}catch(Exception ignored){}
   }
   pump();
  });
 }
 static String message(Throwable e){String m=e.getMessage();return m==null||m.isEmpty()?"Không thể giải nén tệp game":m.substring(0,Math.min(1000,m.length()));}
 @Override public IBinder onBind(Intent i){return null;}
 @Override public void onTaskRemoved(Intent rootIntent){super.onTaskRemoved(rootIntent);}
 @Override public void onDestroy(){destroyed=true;synchronized(LOCK){if(active!=null){if(!active.committing&&active.progress!=null)active.progress.cancelled=true;for(Job j:queue)j.wipe();queue.clear();}}super.onDestroy();}
 @Override public void onTimeout(int startId,int fgsType){synchronized(LOCK){if(active!=null&&!active.committing&&active.progress!=null)active.progress.cancelled=true;for(Job j:queue)j.wipe();queue.clear();}stopForeground(STOP_FOREGROUND_REMOVE);stopSelf();}
}
