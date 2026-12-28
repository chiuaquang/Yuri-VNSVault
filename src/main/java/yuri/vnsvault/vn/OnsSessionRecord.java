package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Private, bounded ONS session records. No game text, paths, save contents or keys. */
final class OnsSessionRecord {
 static final int LIMIT=12*1024;
 static final String[] STAGES={"prepare","translation","configuration","view","native-entry","ready","native-return","engine-finished"};
 static final String[] EVENTS={"requested","finished","closed","cancelled","error","boundary"};
 private OnsSessionRecord(){}
 static boolean validId(String id){try{return id!=null&&UUID.fromString(id).toString().equalsIgnoreCase(id);}catch(IllegalArgumentException e){return false;}}
 static String time(long ms){return ms<=0?"chưa ghi":new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT).format(new Date(ms));}
 static long number(Properties p,String key){try{return Long.parseLong(p.getProperty(key,"0"));}catch(NumberFormatException e){return 0;}}
 static boolean known(String s,String[] values){return s!=null&&Arrays.asList(values).contains(s);}
 private static File file(File files,String name)throws IOException{
  if(!"active.properties".equals(name)&&!name.matches("[a-f0-9-]{36}\\.(?:current|previous)\\.properties"))throw new IOException("Invalid record");
  File root=files.getCanonicalFile(),dir=new File(root,"ons-diagnostics");
  if(Files.isSymbolicLink(dir.toPath())||!dir.getCanonicalFile().equals(dir))throw new IOException("Invalid directory");
  File f=new File(dir,name);
  if(Files.isSymbolicLink(f.toPath())||!f.getCanonicalFile().equals(f))throw new IOException("Invalid record");
  return f;
 }
 private static File data(File files,String id,boolean previous)throws IOException{
  if(!validId(id))throw new IOException("Invalid game");
  return file(files,id.toLowerCase(Locale.ROOT)+(previous?".previous.properties":".current.properties"));
 }
 private static Properties read(File f)throws IOException{
  Properties p=new Properties();if(!f.isFile()||f.length()>LIMIT)return p;
  try(InputStream in=new FileInputStream(f)){byte[] raw=new byte[LIMIT+1];int n=0,k;while(n<raw.length&&(k=in.read(raw,n,raw.length-n))>0)n+=k;if(n>LIMIT)return p;p.load(new ByteArrayInputStream(raw,0,n));}
  catch(IllegalArgumentException e){p.clear();}return p;
 }
 private static void save(File f,Properties p)throws IOException{
  File dir=f.getParentFile();if(!dir.isDirectory()&&!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Cannot create diagnostic folder");
  File tmp=File.createTempFile("record-",".tmp",dir);
  try{
   try(FileOutputStream o=new FileOutputStream(tmp)){p.store(o,null);o.getFD().sync();}
   if(tmp.length()>LIMIT)throw new IOException("Record exceeds bound");
   try{Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
   catch(AtomicMoveNotSupportedException e){Files.move(tmp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING);}
  }finally{tmp.delete();}
 }
 static final class Session {
  final Properties p;
  Session(Properties p){this.p=p;}
  String id(){return p.getProperty("id","");}
  String token(){return p.getProperty("token","");}
  boolean valid(){return validId(id())&&validId(token())&&started()>0&&pid()>0&&uid()>0&&process().endsWith(":ons");}
  int pid(){return (int)number(p,"pid");}
  int uid(){return (int)number(p,"uid");}
  String process(){return p.getProperty("process","");}
  long started(){return number(p,"started");}
  long boundary(){return number(p,"boundary");}
  boolean terminal(){return number(p,"finished")>0||number(p,"closed")>0||number(p,"cancelled")>0;}
  boolean same(String id,String token){return valid()&&id.equalsIgnoreCase(id())&&token.equals(token());}
 }
 static Session load(File files,String id,boolean previous)throws IOException{
  Session s=new Session(read(data(files,id,previous)));
  return s.valid()&&id.equalsIgnoreCase(s.id())?s:new Session(new Properties());
 }
 static Session active(File files)throws IOException{
  Properties p=read(file(files,"active.properties"));String id=p.getProperty("id",""),token=p.getProperty("token","");
  if(!validId(id)||!validId(token))return new Session(new Properties());
  Session s=load(files,id,false);return s.same(id,token)?s:new Session(new Properties());
 }
 static final class Exit {
  final int pid,uid,reason,status;final long at,rss;final String process;
  Exit(int pid,int uid,String process,long at,int reason,int status,long rss){this.pid=pid;this.uid=uid;this.process=process;this.at=at;this.reason=reason;this.status=status;this.rss=rss;}
  boolean matches(Session s,long upper){return s.valid()&&!s.terminal()&&pid==s.pid()&&uid==s.uid()&&s.process().equals(process)&&at>=s.started()&&(upper<=0||at<upper)&&(s.boundary()<=0||at<s.boundary());}
 }
 interface Resolver {Exit resolve(Session s,long upper);}
 static synchronized String begin(File files,String id,String version,int api,int pid,int uid,String process,long now,Resolver resolver)throws IOException{
  if(!validId(id)||pid<=0||uid<=0||now<=0||process==null||!process.matches("[A-Za-z0-9_.]{1,180}:ons"))throw new IOException("Invalid session");
  Session old=active(files);
  if(old.valid()){
   Exit e=resolver==null?null:resolver.resolve(old,now);
   if(e!=null&&e.matches(old,now))cache(old,e);
   old.p.setProperty("boundary",Long.toString(now));save(data(files,old.id(),false),old.p);
  }
  Session previous=load(files,id,false);if(previous.valid())save(data(files,id,true),previous.p);
  Properties p=new Properties();String token=UUID.randomUUID().toString();
  p.setProperty("id",id);p.setProperty("token",token);p.setProperty("pid",Integer.toString(pid));p.setProperty("uid",Integer.toString(uid));p.setProperty("process",process);
  p.setProperty("started",Long.toString(now));p.setProperty("api",Integer.toString(api));
  p.setProperty("version",version!=null&&version.matches("[A-Za-z0-9._-]{1,32}")?version:"?");
  p.setProperty("stage.prepare",Long.toString(now));save(data(files,id,false),p);
  Properties marker=new Properties();marker.setProperty("id",id);marker.setProperty("token",token);save(file(files,"active.properties"),marker);
  return token;
 }
 static synchronized void checkpoint(File files,String id,String token,String stage,long now)throws IOException{
  if(!known(stage,STAGES))return;Session s=load(files,id,false);
  if(!s.same(id,token)||s.terminal()||s.boundary()>0||now<s.started()||s.p.containsKey("stage."+stage))return;
  s.p.setProperty("stage."+stage,Long.toString(now));save(data(files,id,false),s.p);
 }
 static synchronized void mark(File files,String id,String token,String event,long now)throws IOException{
  if(!known(event,EVENTS)||"boundary".equals(event))return;Session s=load(files,id,false);
  if(!s.same(id,token)||s.boundary()>0||now<s.started()||s.p.containsKey(event))return;
  if(s.terminal()&&!"closed".equals(event))return;
  s.p.setProperty(event,Long.toString(now));save(data(files,id,false),s.p);
 }
 /** Return only known error categories, never raw native message or script/backtrace. */
 static String category(String message){
  if(message==null)return "native-error";
  String s=message.substring(0,Math.min(message.length(),512)).toLowerCase(Locale.ROOT);
  if(s.contains("open font")||s.contains("load font")||s.contains("font file"))return "font";
  if(s.contains("script")&&(s.contains("open")||s.contains("read")||s.contains("load")))return "script-load";
  if(s.contains("cannot open")||s.contains("can't open")||s.contains("unable to open")||s.contains("not found")||s.contains("cannot find"))return "resource";
  if(s.contains("out of memory")||s.contains("allocat"))return "memory";
  if(s.contains("unknown command")||s.contains("unsupported command"))return "command";
  return "native-error";
 }
 static synchronized void error(File files,String id,String token,String kind,String message,long now)throws IOException{
  Session s=load(files,id,false);if(!s.same(id,token)||s.boundary()>0||s.terminal()||now<s.started())return;
  String cat;
  if("native".equals(kind))cat=category(message);
  else if("save".equals(kind))cat="save";
  else if("launch".equals(kind))cat="launch";
  else return;
  if(s.p.containsKey("error")&&(!"save".equals(s.p.getProperty("errorCategory"))||"save".equals(cat)))return;
  s.p.setProperty("error",Long.toString(now));s.p.setProperty("errorCategory",cat);save(data(files,id,false),s.p);
 }
 private static void cache(Session s,Exit e){
  s.p.setProperty("exitAt",Long.toString(e.at));s.p.setProperty("exitReason",Integer.toString(e.reason));s.p.setProperty("exitStatus",Integer.toString(e.status));s.p.setProperty("exitRss",Long.toString(e.rss));
 }
 static Exit cached(Session s){long at=number(s.p,"exitAt");if(at<=0)return null;return new Exit(s.pid(),s.uid(),s.process(),at,(int)number(s.p,"exitReason"),(int)number(s.p,"exitStatus"),number(s.p,"exitRss"));}
 static boolean isActive(File files,Session s)throws IOException{Session a=active(files);return a.valid()&&s.same(a.id(),a.token())&&s.boundary()==0;}
 static String reason(int r){switch(r){case 1:return "EXIT_SELF";case 2:return "SIGNALED";case 3:return "LOW_MEMORY";case 4:return "JAVA_CRASH";case 5:return "NATIVE_CRASH";case 6:return "ANR";case 10:return "USER_REQUESTED";case 15:return "PACKAGE_STATE_CHANGE";case 16:return "PACKAGE_UPDATED";default:return "Android reason="+r;}}
 static String detail(String c){switch(c){case "font":return "ONScripter báo lỗi liên quan font.";case "script-load":return "ONScripter báo lỗi đọc/mở script.";case "resource":return "ONScripter báo lỗi mở hoặc thiếu tài nguyên.";case "memory":return "ONScripter báo lỗi cấp phát bộ nhớ.";case "command":return "ONScripter báo lệnh script không được hỗ trợ.";case "save":return "Runtime cảnh báo save có thể bị lỗi.";case "launch":return "Lỗi Java trong lúc chuẩn bị/khởi chạy.";default:return "ONScripter gửi thông báo lỗi native.";}}
 static String format(Session s,Exit candidate,boolean exitApi){
  if(!s.valid())return "";
  Properties p=s.p;StringBuilder b=new StringBuilder("Phiên chơi ONScripter: ").append(time(s.started())).append(" (PID ").append(s.pid()).append(")\n");
  String ver=p.getProperty("version","?");b.append("Yuri ").append(ver.matches("[A-Za-z0-9._?-]{1,32}")?ver:"?").append(" · Android API ").append(number(p,"api")).append(" · Runtime NScripter/ONScripter native\n");
  long req=number(p,"requested"),done=number(p,"finished"),closed=number(p,"closed"),cancel=number(p,"cancelled"),err=number(p,"error");
  if(req>0)b.append("Người dùng yêu cầu thoát: ").append(time(req)).append('\n');
  if(done>0)b.append("Runtime báo đã kết thúc: ").append(time(done)).append(" · mã thoát không có\n");
  if(closed>0)b.append("Activity bị đóng: ").append(time(closed)).append('\n');
  if(cancel>0)b.append("Người dùng hủy khởi chạy: ").append(time(cancel)).append('\n');
  Exit e=cached(s);if(e==null)e=candidate;if(e!=null&&!e.matches(s,s.boundary()))e=null;
  if(e!=null)b.append("Android: ").append(reason(e.reason)).append(" · status=").append(e.status).append(" · ").append(time(e.at)).append(" · RSS KB=").append(Math.max(0,e.rss)).append('\n');
  else if(s.terminal())b.append("Android: không gán bản ghi thoát tiến trình cho phiên đã kết thúc/đóng.\n");
  else b.append(exitApi?"Android: chưa có bản ghi thoát khớp phiên này.\n":"Android: chưa hỗ trợ lịch sử thoát trên phiên bản này.\n");
  if(req>0&&done>0&&err==0)b.append("Thoát theo yêu cầu; runtime đã báo kết thúc. Không có mã thoát để xác nhận thêm.\n");
  else if(req==0&&done>0&&err==0)b.append("Runtime tự báo kết thúc; không có mã thoát để kết luận nguyên nhân.\n");
  else if(done==0&&e==null&&cancel==0)b.append("Chưa ghi nhận runtime kết thúc; không thể kết luận crash.\n");
  b.append("\nCheckpoint khởi động/chạy ONScripter:\n");
  String[] names={"Chuẩn bị runtime","Đọc cấu hình/từ điển","Cấu hình khởi chạy sẵn sàng","Tạo game view","Bắt đầu native SDL/ONScripter","Runtime báo sẵn sàng","Hàm native trả về","Runtime báo kết thúc"};
  for(int i=0;i<STAGES.length;i++){long at=number(p,"stage."+STAGES[i]);if(at>0)b.append(time(at)).append(" · ").append(names[i]).append('\n');}
  if(err>0)b.append("\nThông báo lỗi ghi nhận: ").append(time(err)).append(" · ").append(detail(p.getProperty("errorCategory",""))).append("\nChỉ lưu loại lỗi, không lưu đường dẫn, câu thoại hay backtrace script.\n");
  else b.append("\nKhông có thông báo lỗi từ engine được ghi nhận.\n");
  b.append("Lý do thoát không nhất thiết là nguyên nhân gốc.");
  return b.toString();
 }
}
