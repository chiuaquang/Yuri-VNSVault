package yuri.vnsvault.vn;

import android.app.ActivityManager;
import android.app.ApplicationExitInfo;
import android.content.Context;
import android.os.Build;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.*;
import org.json.*;

/** Native EasyRPG checkpoint ledger. The main process is the sole writer;
 * the isolated :easy runtime sends fixed event codes through its same-UID
 * token-authenticated broker. No dialogue, paths, keys, raw errors or native
 * stack/tombstone contents are ingested. */
final class EasyRpgDiagnostics {
 private static final int LIMIT=8192;
 private static final String PROCESS=":easy";
 private static final Map<String,String> LABELS=labels();
 private static Map<String,String> labels(){
  Map<String,String> m=new LinkedHashMap<>();
  m.put("preparing","Chuẩn bị runtime EasyRPG");
  m.put("project-checked","Đã kiểm tra RPG_RT.ldb / RPG_RT.lmt");
  m.put("stage-ready","Dữ liệu khởi chạy sẵn sàng");
  m.put("launcher-created","Tiến trình EasyRPG bắt đầu");
  m.put("project-validated","Đã kiểm tra game trong runtime");
  m.put("saves-ready","Đã chuẩn bị thư mục save");
  m.put("translation-ready","Đã chuẩn bị cấu hình dịch/font");
  m.put("start-player","Mở Activity trình chơi");
  m.put("player-created","Player Activity bắt đầu");
  m.put("libraries-ready","Đã nạp thư viện SDL3 / EasyRPG");
  m.put("player-ready","Giao diện trình chơi sẵn sàng");
  m.put("native-enter","Đi vào hàm chính EasyRPG");
  m.put("native-return","Engine trả về");
  m.put("user-quit","Người dùng yêu cầu thoát");
  m.put("activity-closing","Activity đang đóng");
  m.put("activity-destroyed","Activity đã đóng");
  m.put("prepare-error","Không chuẩn bị được runtime");
  m.put("start-error","Không mở được Activity EasyRPG");
  m.put("launcher-error","Lỗi cấu hình/đường dẫn lúc mở runtime");
  m.put("runtime-prepare-error","Không chuẩn bị được dữ liệu game/save/bản dịch");
  m.put("player-launch-error","Không mở được trình chơi native");
  m.put("libraries-error","Không nạp được thư viện hoặc SDL Java/native khác phiên bản");
  m.put("native-java-error","Lỗi Java hoặc liên kết thư viện trong hàm chính");
  m.put("launch-cancelled","Activity khởi chạy đã đóng trước khi mở game");
  return Collections.unmodifiableMap(m);
 }
 private static boolean id(String value){try{return value!=null&&UUID.fromString(value).toString().equals(value);}catch(IllegalArgumentException e){return false;}}
 static boolean nativeEvent(String code){return LABELS.containsKey(code)&&!Arrays.asList("preparing","project-checked","stage-ready","prepare-error","start-error").contains(code);}
 private static File dir(Context c){File base=c.getFilesDir();try{base=base.getCanonicalFile();}catch(IOException ignored){}return new File(base,"easy-diagnostics");}
 private static File file(File dir,String name,boolean create)throws IOException{
  if(!name.matches("(?:[0-9a-f-]{36}\\.(?:latest|previous)|active)\\.json"))throw new IOException("Invalid diagnostic name");
  File parent=dir.getAbsoluteFile();
  if(!parent.getCanonicalFile().equals(parent)||Files.isSymbolicLink(parent.toPath()))throw new IOException("Unsafe diagnostic directory");
  if(create&&!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Cannot create diagnostics");
  File f=new File(parent,name);if(Files.isSymbolicLink(f.toPath())||!f.getCanonicalFile().equals(f))throw new IOException("Unsafe diagnostic file");return f;
 }
 private static JSONObject read(File dir,String name){
  try{File f=file(dir,name,false);if(!f.isFile()||f.length()>LIMIT)return null;return new JSONObject(new String(Files.readAllBytes(f.toPath()),StandardCharsets.UTF_8));}catch(Exception ignored){return null;}
 }
 private static void write(File dir,String name,JSONObject data)throws Exception{
  byte[] b=data.toString().getBytes(StandardCharsets.UTF_8);if(b.length>LIMIT)throw new IOException("Diagnostics too large");
  File f=file(dir,name,true),tmp=File.createTempFile(".easy-log-",".tmp",f.getParentFile());
  try{try(FileOutputStream out=new FileOutputStream(tmp)){out.write(b);out.getFD().sync();}if(!tmp.renameTo(f))throw new IOException("Cannot store diagnostics");}finally{tmp.delete();}
 }
 private static String latest(String id){return id+".latest.json";}
 private static String previous(String id){return id+".previous.json";}
 private static String safeVersion(String s){return s!=null&&s.matches("[A-Za-z0-9.+_-]{1,40}")?s:"?";}
 private static String safeModel(String s){return s!=null&&s.matches("[A-Za-z0-9 ._+-]{1,60}")?s:"?";}
 private static String version(Context c){try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}catch(Exception ignored){return "?";}}
 static void begin(Context c,String game,String token){begin(dir(c),game,token,System.currentTimeMillis(),version(c),Build.VERSION.SDK_INT,Build.MODEL);}
 static synchronized void begin(File dir,String game,String token,long now,String version,int sdk,String model){
  if(!id(game)||!id(token)||now<=0)return;
  try{
   JSONObject before=read(dir,latest(game));if(before!=null)write(dir,previous(game),before);
   JSONObject s=new JSONObject().put("game",game).put("token",token).put("started",now).put("version",safeVersion(version)).put("sdk",sdk).put("model",safeModel(model)).put("events",new JSONArray());
   add(s,"preparing",0,now);write(dir,latest(game),s);
  }catch(Exception ignored){}
 }
 private static final class Slot {final String name;final JSONObject s;Slot(String name,JSONObject s){this.name=name;this.s=s;}}
 private static Slot slot(File dir,String game,String token){
  if(!id(game)||!id(token))return null;
  for(String name:Arrays.asList(latest(game),previous(game))){
   JSONObject session=read(dir,name);if(session!=null&&game.equals(session.optString("game"))&&token.equals(session.optString("token")))return new Slot(name,session);
  }return null;
 }
 private static void add(JSONObject s,String code,int status,long now)throws Exception{
  JSONArray a=s.optJSONArray("events");if(a==null)a=new JSONArray();
  // Each checkpoint type is fixed. Keep bounded ordered history; dedupe
  // repeated activity lifecycle callbacks without growing or logging text.
  if(a.length()>=32){if(code.endsWith("-error")||code.equals("native-return")||code.equals("user-quit")||code.equals("activity-destroyed")||code.equals("launch-cancelled"))a.remove(31);else return;}
  JSONObject last=a.optJSONObject(a.length()-1);
  if(last!=null&&code.equals(last.optString("code"))&&status==last.optInt("status"))return;
  a.put(new JSONObject().put("code",code).put("time",now).put("status",status));s.put("events",a);
  if(code.endsWith("-error")){s.put("failure",code);s.put("failureAt",now);}
  if(code.equals("user-quit"))s.put("quit",now);
  if(code.equals("native-return"))s.put("returned",now).put("returnStatus",status);
  if(code.equals("activity-destroyed")&&status==0)s.put("destroyed",now);
  if(code.equals("launch-cancelled"))s.put("cancelled",now);
 }
 static void main(Context c,String game,String token,String event){record(dir(c),game,token,event,0,0,System.currentTimeMillis());}
 static void launchFailed(Context c,String game,String token,Throwable ignored){main(c,game,token,"start-error");}
 static boolean fromNative(Context c,String game,String token,String event,int status,int pid){
  if(!nativeEvent(event)||pid<=0)return false;
  return record(dir(c),game,token,event,status,pid,System.currentTimeMillis());
 }
 /** All writes serialized in main process. Test seam uses explicit time/PID. */
 static synchronized boolean record(File dir,String game,String token,String event,int status,int pid,long now){
  if(!LABELS.containsKey(event)||now<=0||pid<0||pid==0&&nativeEvent(event)||pid>0&&!nativeEvent(event))return false;
  if(!event.equals("native-return")&&!event.equals("activity-destroyed")&&!event.equals("activity-closing")&&!event.equals("launcher-created"))status=0;
  if((event.equals("activity-destroyed")||event.equals("activity-closing")||event.equals("launcher-created"))&&status!=0&&status!=1)return false;
  try{
   Slot slot=slot(dir,game,token);if(slot==null)return false;JSONObject s=slot.s;long started=s.optLong("started",0);
   if(now<started||s.has("ceiling"))return false;
   if(pid>0){
    int oldPid=s.optInt("pid",0);
    if(oldPid==0){
     // Only a validated launcher establishes this runtime session's PID.
     if(!event.equals("launcher-created"))return false;
     JSONObject old=read(dir,"active.json");
     if(old!=null&&!token.equals(old.optString("token"))){
      Slot prior=slot(dir,old.optString("game"),old.optString("token"));
      if(prior!=null&&!prior.s.has("ceiling")){prior.s.put("ceiling",now);write(dir,prior.name,prior.s);}
     }
     s.put("pid",pid).put("pidAt",now).put("summarySet",status==1);
     write(dir,"active.json",new JSONObject().put("game",game).put("token",token).put("pid",pid));
    }else if(oldPid!=pid)return false;
   }
   add(s,event,status,now);write(dir,slot.name,s);return true;
  }catch(Exception ignored){return false;}
 }
 static final class Exit{
  final int pid,uid,reason,status;final long time,rss;final String process,summaryToken;
  Exit(int pid,int uid,String process,long time,int reason,int status,long rss,String token){this.pid=pid;this.uid=uid;this.process=process;this.time=time;this.reason=reason;this.status=status;this.rss=rss;this.summaryToken=token;}
 }
 /** Select the first matching death inside the session's actual lifetime.
  * Exact process, PID, UID plus next-session boundary prevent attributing a
  * crash of another game or a recycled Android PID to this session. */
 static Exit matchExit(JSONObject s,List<Exit> values,int uid,String process){
  int pid=s.optInt("pid",0);long from=s.optLong("pidAt",0);
  if(pid<=0||from<=0)return null;
  long until=s.optLong("ceiling",Long.MAX_VALUE);
  // Activity may be destroyed and :easy kept resident. Limit subsequent
  // process exit association to the close itself, not a later game/settings.
  long destroy=s.optLong("destroyed",0),failed=s.optLong("failureAt",0);
  if(destroy>0)until=Math.min(until,destroy+3000);
  else if(failed>0)until=Math.min(until,failed+3000);
  else if(s.optLong("cancelled",0)>0)until=Math.min(until,s.optLong("cancelled")+3000);
  Exit best=null;for(Exit x:values){
   if(x.pid!=pid||x.uid!=uid||!process.equals(x.process)||x.time<from||x.time>=until)continue;
   if(x.summaryToken!=null&&!x.summaryToken.equals(s.optString("token")))continue;
   if(s.optBoolean("summarySet",false)&&x.summaryToken==null)continue; // do not attribute a recycled PID when a summary was registered
   if(best==null||x.time<best.time)best=x;
  }return best;
 }
 private static String summary(byte[] bytes){if(bytes==null||bytes.length==0)return null;String value=new String(bytes,StandardCharsets.UTF_8);String prefix="YURI-EASY:";return value.startsWith(prefix)&&id(value.substring(prefix.length()))?value.substring(prefix.length()):"!other";}
 private static List<Exit> exits(Context c,JSONObject s){
  if(Build.VERSION.SDK_INT<30||s==null||s.optInt("pid",0)<=0)return Collections.emptyList();
  ArrayList<Exit> out=new ArrayList<>();
  try{ActivityManager am=c.getSystemService(ActivityManager.class);if(am==null)return out;
   for(ApplicationExitInfo x:am.getHistoricalProcessExitReasons(c.getPackageName(),s.optInt("pid"),12)){
    out.add(new Exit(x.getPid(),x.getRealUid(),x.getProcessName(),x.getTimestamp(),x.getReason(),x.getStatus(),x.getRss(),summary(x.getProcessStateSummary())));
   }
  }catch(Exception ignored){}
  return out;
 }
 private static String reason(int value){
  switch(value){
   case ApplicationExitInfo.REASON_EXIT_SELF:return "EXIT_SELF";
   case ApplicationExitInfo.REASON_CRASH:return "JAVA_CRASH";
   case ApplicationExitInfo.REASON_CRASH_NATIVE:return "NATIVE_CRASH";
   case ApplicationExitInfo.REASON_ANR:return "ANR";
   case ApplicationExitInfo.REASON_LOW_MEMORY:return "LOW_MEMORY";
   case ApplicationExitInfo.REASON_SIGNALED:return "SIGNALED";
   case ApplicationExitInfo.REASON_PACKAGE_UPDATED:return "PACKAGE_UPDATED";
   default:return "Android reason="+value;
  }
 }
 private static String time(long ms){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT).format(new Date(ms));}
 static String describe(JSONObject s,Exit exit){
  if(s==null)return "";
  StringBuilder out=new StringBuilder("Phiên chơi: ").append(time(s.optLong("started",0))).append(" · EasyRPG Native ARM64 / SDL3\n");
  int pid=s.optInt("pid",0);if(pid>0)out.append("PID ").append(pid).append(" · ");
  out.append("Yuri ").append(safeVersion(s.optString("version"))).append(" · Android API ").append(s.optInt("sdk",0)).append(" · ").append(safeModel(s.optString("model"))).append('\n');
  JSONArray events=s.optJSONArray("events");
  if(events!=null){out.append("Checkpoint khởi động/chạy EasyRPG:\n");
   for(int i=0;i<Math.min(32,events.length());i++){JSONObject e=events.optJSONObject(i);if(e==null)continue;String code=e.optString("code"),label=LABELS.get(code);if(label==null)continue;
    out.append(time(e.optLong("time",0))).append(" · ").append(label);
    if(code.equals("native-return"))out.append(" · status=").append(e.optInt("status"));
    if(code.equals("activity-destroyed")||code.equals("activity-closing"))out.append(" · configuration=").append(e.optInt("status")==1);
    out.append('\n');
   }
  }
  if(exit!=null)out.append("Android: ").append(reason(exit.reason)).append(" · status=").append(exit.status).append(" · ").append(time(exit.time)).append(" · RSS KB=").append(exit.rss).append(exit.summaryToken!=null?" · session khớp":" · PID/thời gian khớp").append('\n');
  else if(pid>0)out.append("Android chưa có lý do thoát khớp phiên này.\n");
  if(s.has("failure"))out.append("Lỗi gần nhất: ").append(LABELS.getOrDefault(s.optString("failure"),"Lỗi runtime")).append(".\n");
  if(exit!=null&&(exit.reason==ApplicationExitInfo.REASON_CRASH_NATIVE||exit.reason==ApplicationExitInfo.REASON_CRASH||exit.reason==ApplicationExitInfo.REASON_ANR||exit.reason==ApplicationExitInfo.REASON_SIGNALED||exit.reason==ApplicationExitInfo.REASON_LOW_MEMORY))out.append("Android ghi nhận phiên bị lỗi hoặc tiến trình bị dừng.\n");
  else if(exit!=null&&exit.reason==ApplicationExitInfo.REASON_EXIT_SELF&&exit.status!=0)out.append("Tiến trình tự kết thúc với mã khác 0; chưa đủ dữ liệu xác định nguyên nhân.\n");
  else if(s.has("returned")&&s.optInt("returnStatus")!=0)out.append("Engine kết thúc với mã khác 0.\n");
  else if(s.has("quit")&&(s.has("returned")||s.has("destroyed")))out.append("Đã ghi nhận thoát theo yêu cầu người dùng.\n");
  else if(s.has("returned")&&s.optInt("returnStatus")==0)out.append("Engine kết thúc với status=0.\n");
  else if(!s.has("failure")&&!s.has("destroyed")&&!s.has("cancelled")&&exit==null)out.append("Chưa xác nhận kết thúc phiên. Có thể phiên còn chạy hoặc tiến trình đã mất; không đủ dữ liệu kết luận crash.\n");
  out.append("Không thu thập hội thoại, đường dẫn game, API key hay nội dung save.\n");return out.toString();
 }
 private static String nativeReport(Context c,String game){
  if(!id(game))return "";StringBuilder out=new StringBuilder();
  synchronized(EasyRpgDiagnostics.class){File d=dir(c);JSONObject latest=read(d,latest(game)),previous=read(d,previous(game));
   if(latest!=null){out.append(describe(latest,matchExit(latest,exits(c,latest),android.os.Process.myUid(),c.getPackageName()+PROCESS)));}
   if(previous!=null){if(out.length()>0)out.append("\nPhiên native trước đó:\n");out.append(describe(previous,matchExit(previous,exits(c,previous),android.os.Process.myUid(),c.getPackageName()+PROCESS)));}
  }return out.toString();
 }
 static String report(Context c,String game){
  if(!id(game))return "";String nativeLog=nativeReport(c,game),web=WebGameDiagnostics.hasReport(c,game)?WebGameDiagnostics.report(c,game):"";
  if(nativeLog.isEmpty())return web;if(web.isEmpty())return nativeLog;return nativeLog+"\nPhiên WebAssembly (nhật ký riêng):\n"+web;
 }
 static boolean hasReport(Context c,String game){return id(game)&&(read(dir(c),latest(game))!=null||read(dir(c),previous(game))!=null||WebGameDiagnostics.hasReport(c,game));}
}
