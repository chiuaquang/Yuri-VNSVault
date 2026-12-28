package yuri.vnsvault.shared;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.*;

/** Small durable, game-scoped startup record. Never modifies game files. */
public final class RenpySessionReport {
 private static final int STATE_LIMIT=32*1024, TRACE_LIMIT=48*1024;
 private static final String[] TRACES={"traceback.txt","errors.txt","game/traceback.txt","game/errors.txt"};
 private RenpySessionReport(){}
 public static boolean validId(String id){
  if(id==null)return false;
  try{return UUID.fromString(id).toString().equalsIgnoreCase(id);}catch(IllegalArgumentException e){return false;}
 }
 private static File file(File files,String id)throws IOException{
  if(!validId(id))throw new IOException("Game không hợp lệ");
  File base=new File(files,"renpy-diagnostics").getCanonicalFile();
  File out=new File(base,id.toLowerCase(Locale.ROOT)+".properties").getCanonicalFile();
  if(!base.equals(out.getParentFile()))throw new IOException("Đường dẫn không hợp lệ");
  return out;
 }
 private static Properties read(File files,String id)throws IOException{
  File f=file(files,id);Properties p=new Properties();
  if(!f.isFile()||f.length()>STATE_LIMIT)return p;
  try(InputStream in=new FileInputStream(f)){p.load(in);}
  if(!id.equalsIgnoreCase(p.getProperty("game",""))||!validId(p.getProperty("session","")))p.clear();
  return p;
 }
 private static void save(File files,String id,Properties p)throws IOException{
  File f=file(files,id),dir=f.getParentFile();
  if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục");
  File temp=File.createTempFile("session-",".tmp",dir);
  try{
   try(FileOutputStream out=new FileOutputStream(temp)){p.store(out,null);out.getFD().sync();}
   if(temp.length()>STATE_LIMIT)throw new IOException("Nhật ký quá lớn");
   try{Files.move(temp.toPath(),f.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);}
   catch(AtomicMoveNotSupportedException e){Files.move(temp.toPath(),f.toPath(),StandardCopyOption.REPLACE_EXISTING);}
  }finally{temp.delete();}
 }
 private static File trace(File root,String rel)throws IOException{
  File canonical=root.getCanonicalFile(),f=new File(canonical,rel);
  if(Files.isSymbolicLink(f.toPath())||!f.getCanonicalPath().equals(f.getAbsolutePath()))return null;
  return f.isFile()&&f.getCanonicalPath().startsWith(canonical.getPath()+File.separator)?f:null;
 }
 private static byte[] first(File f,int max)throws IOException{
  try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   byte[] buf=new byte[4096];int n;
   while(out.size()<max&&(n=in.read(buf,0,Math.min(buf.length,max-out.size())))>0)out.write(buf,0,n);
   return out.toByteArray();
  }
 }
 private static String stamp(File root,String rel){
  try{File f=trace(root,rel);if(f==null)return "";
   byte[] digest=MessageDigest.getInstance("SHA-256").digest(first(f,TRACE_LIMIT));StringBuilder s=new StringBuilder();
   for(byte b:digest)s.append(String.format(Locale.ROOT,"%02x",b&255));
   return f.lastModified()+":"+f.length()+":"+s;
  }catch(Exception e){return "";}
 }
 public static synchronized String begin(File files,String id,File root,String runtime,String version,int api,int pid,String process,long now)throws IOException{
  if(!validId(id)||pid<=0||now<=0||root==null)throw new IOException("Phiên không hợp lệ");
  Properties p=new Properties();String token=UUID.randomUUID().toString();
  p.setProperty("game",id);p.setProperty("session",token);p.setProperty("root",root.getCanonicalPath());
  p.setProperty("runtime",runtime==null?"":runtime);p.setProperty("version",version==null?"":version);
  p.setProperty("api",Integer.toString(api));p.setProperty("pid",Integer.toString(pid));p.setProperty("process",process==null?"":process);
  p.setProperty("started",Long.toString(now));p.setProperty("stages","");
  for(int i=0;i<TRACES.length;i++)p.setProperty("baseline."+i,stamp(root,TRACES[i]));
  save(files,id,p);return token;
 }
 private static boolean same(Properties p,String token){return token!=null&&token.equals(p.getProperty("session"));}
 public static synchronized void checkpoint(File files,String id,String token,String stage,long now)throws IOException{
  Properties p=read(files,id);if(!same(p,token)||stage==null||!stage.matches("[A-Za-z0-9 ._:/()=,-]{1,160}"))return;
  String old=p.getProperty("stages",""),next=old+time(now)+" "+stage+"\n";
  if(next.length()>8000)next=next.substring(next.length()-8000);
  p.setProperty("stages",next);save(files,id,p);
 }
 public static synchronized void mark(File files,String id,String token,String event,long now,Integer status)throws IOException{
  if(!Arrays.asList("requested","returned","closed").contains(event))return;
  Properties p=read(files,id);if(!same(p,token))return;
  p.setProperty(event,Long.toString(now));
  if("returned".equals(event)&&status!=null)p.setProperty("status",String.valueOf(status));
  save(files,id,p);
 }
 private static long number(Properties p,String key){try{return Long.parseLong(p.getProperty(key,"0"));}catch(NumberFormatException e){return 0;}}
 private static String time(long ms){return ms<=0?"chưa ghi":new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.ROOT).format(new Date(ms));}
 public static final class Snapshot{
  final Properties p;
  Snapshot(Properties p){this.p=p;}
  public int pid(){return (int)number(p,"pid");}
  public long started(){return number(p,"started");}
  public String process(){return p.getProperty("process","");}
  public String token(){return p.getProperty("session","");}
  public String processSummary(){return "yuri-renpy:"+token();}
  public boolean empty(){return token().isEmpty();}
 }
 public static Snapshot snapshot(File files,String id)throws IOException{return new Snapshot(read(files,id));}
 public static final class Exit{
  public final int pid,status;public final long at,rss;public final String process,reason,summary;
  public Exit(int pid,String process,long at,String reason,int status,long rss,String summary){this.pid=pid;this.process=process;this.at=at;this.reason=reason;this.status=status;this.rss=rss;this.summary=summary;}
  public boolean matches(Snapshot s){
   if(s.empty()||pid<=0||pid!=s.pid()||process==null||!process.equals(s.process())||at<s.started())return false;
   if(summary!=null&&!summary.isEmpty())return summary.equals(s.processSummary());
   long closed=number(s.p,"closed"),returned=number(s.p,"returned"),end=Math.max(closed,returned);
   return end==0||at<=end+10000;
  }
 }
 /** Only render an exit record that matches the precise process/session evidence. */
 public static String format(Snapshot s,Exit candidate,boolean exitApi){
  if(s.empty())return "";
  Properties p=s.p;Exit exit=candidate!=null&&candidate.matches(s)?candidate:null;
  StringBuilder out=new StringBuilder("Phiên chơi Ren’Py: ").append(time(s.started())).append(" (PID ").append(s.pid()).append(")\n");
  out.append("Plugin Yuri ").append(p.getProperty("version","?")).append(" · Android API ").append(p.getProperty("api","?")).append(" · Runtime ").append(p.getProperty("runtime","?")).append('\n');
  long requested=number(p,"requested"),returned=number(p,"returned"),closed=number(p,"closed");
  if(requested>0)out.append("Người dùng yêu cầu thoát: ").append(time(requested)).append('\n');
  if(returned>0)out.append("Engine kết thúc: ").append(time(returned)).append(" · status=").append(p.getProperty("status","không rõ")).append('\n');
  if(closed>0)out.append("Activity bị đóng: ").append(time(closed)).append('\n');
  if(exit!=null)out.append("Android: ").append(exit.reason).append(" · status=").append(exit.status).append(" · ").append(time(exit.at)).append(" · RSS KB=").append(exit.rss).append('\n');
  else out.append(exitApi?"Android: chưa có bản ghi thoát khớp phiên này.\n":"Android: không hỗ trợ lịch sử thoát trên phiên bản này.\n");
  if(requested>0&&returned>0&&"0".equals(p.getProperty("status"))&&exit!=null&&"EXIT_SELF".equals(exit.reason)&&exit.status==0)out.append("Thoát do người dùng yêu cầu; engine trả về bình thường.\n");
  else if(returned==0&&exit==null)out.append("Chưa ghi nhận engine kết thúc; không thể kết luận crash.\n");
  String checkpoints=p.getProperty("stages","");
  if(!checkpoints.isEmpty())out.append("\nCheckpoint khởi động/chạy Ren’Py:\n").append(checkpoints);
  boolean found=false;
  try{
   File root=new File(p.getProperty("root",""));long end=exit==null?Math.max(closed,returned):exit.at;
   int remaining=TRACE_LIMIT;
   for(int i=0;i<TRACES.length&&remaining>0;i++){
    File f=trace(root,TRACES[i]);
    if(f==null||f.lastModified()+1000<s.started()||end>0&&f.lastModified()>end+2000||f.length()==0)continue;
    String current=stamp(root,TRACES[i]);if(current.isEmpty()||current.equals(p.getProperty("baseline."+i,"")))continue;
    byte[] raw=first(f,remaining);remaining-=raw.length;if(raw.length==0)continue;
    found=true;out.append("\nTệp lỗi game cập nhật trong phiên (").append(TRACES[i]).append("):\n").append(new String(raw,StandardCharsets.UTF_8));
    if(f.length()>raw.length)out.append("\n[Nhật ký đã giới hạn dung lượng]");
    out.append('\n');
   }
  }catch(Exception ignored){}
  if(!found)out.append("\nKhông có traceback mới được ghi nhận.\n");
  out.append("Lý do thoát không nhất thiết là nguyên nhân gốc. Kiểm tra nội dung trước khi chia sẻ nhật ký.");
  return out.toString();
 }
}
