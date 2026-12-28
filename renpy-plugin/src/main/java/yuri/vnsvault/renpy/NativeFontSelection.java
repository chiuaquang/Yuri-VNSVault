package yuri.vnsvault.renpy;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.widget.Toast;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import yuri.vnsvault.shared.FontFile;

/** Per-launch font selection. The signed broker exports only registered
 * fonts; the active process loads a private, content-addressed local copy.
 * No file access or IPC occurs on the Ren'Py rendering thread. */
public final class NativeFontSelection {
 private static final Uri BROKER=Uri.parse("content://yuri.vnsvault.renpy.dictionary");
 private static final String ORIGINAL="Font gốc của game";
 private static final ExecutorService WORKER=Executors.newSingleThreadExecutor(r->{Thread t=new Thread(r,"native-font");t.setDaemon(true);return t;});
 private static final class Session {
  final Context context;final String gameId;volatile String id,path,label;volatile int scale;
  Session(Context c,String g,String i,String p,String l,int size){context=c;gameId=g;id=i;path=p;label=l;scale=size;}
 }
 private static volatile Session session;
 private NativeFontSelection(){}
 static boolean validGame(String id){return id!=null&&id.matches("[a-fA-F0-9-]{36}");}
 static boolean validFont(String id){return id!=null&&(id.isEmpty()||"noto-sans".equals(id)||"noto-serif".equals(id)||id.matches("[a-f0-9]{64}"));}
 static File directory(Context c,String id)throws IOException{
  if(!validGame(id))throw new IOException("Game không hợp lệ");
  File base=new File(c.getFilesDir(),"yuri-fonts").getCanonicalFile(),dir=new File(base,id).getCanonicalFile();
  if(!base.equals(dir.getParentFile()))throw new IOException("Thư mục font không hợp lệ");
  return dir;
 }
 static String copyFont(Context c,String game,Uri uri)throws Exception{
  File dir=directory(c,game);if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Không tạo được thư mục font");
  File temp=File.createTempFile("font-",".tmp",dir);
  try(InputStream in=c.getContentResolver().openInputStream(uri)){
   FontFile.copy(in,temp);FontFile info=FontFile.inspect(temp);String hash=FontFile.hash(temp);
   File f=new File(dir,"YuriSelected-"+hash+"."+info.extension).getCanonicalFile();
   if(!dir.equals(f.getParentFile())||!f.getName().matches("YuriSelected-[a-f0-9]{64}\\.(ttf|otf)"))throw new IOException("Tệp font không hợp lệ");
   if(!f.isFile()||!hash.equals(FontFile.hash(f))){if(!temp.renameTo(f))throw new IOException("Không lưu được font");}
   return f.getAbsolutePath();
  }finally{temp.delete();}
 }
 static synchronized void configure(Context c,String id,Intent i){
  String fontPath="",fontId="",fontLabel=ORIGINAL;
  try{
   String supplied=i.getStringExtra("YURI_FONT_PATH");
   if(supplied!=null&&!supplied.isEmpty()){
    File f=new File(supplied).getCanonicalFile();
    if(directory(c,id).equals(f.getParentFile())&&f.isFile()&&f.getName().matches("YuriSelected-[a-f0-9]{64}\\.(ttf|otf)")){
     fontPath=f.getPath();String requested=i.getStringExtra("FONT_ID"),name=i.getStringExtra("FONT_LABEL");
     if(validFont(requested))fontId=requested;
     fontLabel=name!=null&&!name.trim().isEmpty()&&name.length()<=200?name:"Font đã chọn";
    }
   }
  }catch(Exception ignored){}
  session=new Session(c.getApplicationContext(),id,fontId,fontPath,fontLabel,Math.max(50,Math.min(150,i.getIntExtra("FONT_SCALE",100))));
 }
 static String path(){Session s=session;return s==null?"":s.path;}
 static int scale(){Session s=session;return s==null?100:s.scale;}
 public static String label(){Session s=session;return s==null?ORIGINAL:s.label+" • "+s.scale+"%";}
 private static void error(Activity a,Session s,String message){
  a.runOnUiThread(()->{if(session==s&&!a.isFinishing()&&!a.isDestroyed())Toast.makeText(a,message,Toast.LENGTH_LONG).show();});
 }
 public static void open(Activity a){
  Session s=session;if(s==null||!validGame(s.gameId)){Toast.makeText(a,"Chưa có game đang chạy",Toast.LENGTH_SHORT).show();return;}
  WORKER.execute(()->{
   try{
    Bundle reply=s.context.getContentResolver().call(BROKER,"fontOptions",s.gameId,new Bundle());
    if(reply==null||!reply.getBoolean("ok"))throw new IOException("Cần cập nhật ứng dụng Yuri VNSVault chính");
    ArrayList<String> ids=reply.getStringArrayList("fontIds"),labels=reply.getStringArrayList("fontLabels");
    if(ids==null||labels==null||ids.size()!=labels.size()||ids.size()<1||ids.size()>202||!ids.get(0).isEmpty())throw new IOException("Danh sách font không hợp lệ");
    for(String id:ids)if(!validFont(id))throw new IOException("Danh sách font không hợp lệ");
    int selected=ids.indexOf(s.id);
    a.runOnUiThread(()->{if(session!=s||a.isFinishing()||a.isDestroyed())return;
     RenpyOverlay.menu(a,"Font / cỡ chữ Ren’Py","Áp dụng ngay trong game",
      new RenpyOverlay.Action("edit","Chọn font",s.label,()->RenpyOverlay.select(a,"Font chữ Ren’Py",labels.toArray(new String[0]),selected,index->{if(index>=0&&index<ids.size())choose(a,s,ids.get(index),labels.get(index));})),
      new RenpyOverlay.Action("edit","Cỡ chữ",s.scale+"%",()->chooseScale(a,s)));
    });
   }catch(Exception e){error(a,s,e instanceof IOException?e.getMessage():"Không đọc được thư viện font. Cần cập nhật Yuri VNSVault chính.");}
  });
 }
 private static void choose(Activity a,Session s,String fontId,String fontLabel){
  Toast.makeText(a,"Đang áp dụng font…",Toast.LENGTH_SHORT).show();
  WORKER.execute(()->{
   try{
    if(session!=s)return;
    String path=fontId.isEmpty()?"":copyFont(s.context,s.gameId,BROKER.buildUpon().appendPath(s.gameId).appendPath("font").appendPath(fontId).build());
    if(session!=s)return;
    Bundle args=new Bundle();args.putString("fontId",fontId);
    Bundle reply=s.context.getContentResolver().call(BROKER,"fontSelect",s.gameId,args);
    if(reply==null||!reply.getBoolean("ok"))throw new IOException(reply==null?"Không lưu được font":reply.getString("error","Không lưu được font"));
    if(session!=s)return;
    s.id=fontId;s.label=fontId.isEmpty()?ORIGINAL:fontLabel;s.path=path;
    a.runOnUiThread(()->{if(session==s&&!a.isFinishing()&&!a.isDestroyed())Toast.makeText(a,"Đã đổi font cho toàn bộ chữ; biểu tượng và chữ dạng ảnh giữ nguyên.",Toast.LENGTH_LONG).show();});
   }catch(Exception e){error(a,s,e instanceof IOException?e.getMessage():"Không áp dụng được font");}
  });
 }
 private static void chooseScale(Activity a,Session s){
  String[] labels=new String[21];for(int i=0;i<labels.length;i++)labels[i]=(50+i*5)+"%";
  RenpyOverlay.select(a,"Cỡ chữ Ren’Py",labels,(s.scale-50)/5,index->{
   if(index<0||index>=labels.length)return;int value=50+index*5;
   WORKER.execute(()->{try{
    if(session!=s)return;Bundle args=new Bundle();args.putInt("fontScale",value);
    Bundle reply=s.context.getContentResolver().call(BROKER,"fontScale",s.gameId,args);
    if(reply==null||!reply.getBoolean("ok"))throw new IOException(reply==null?"Không lưu được cỡ chữ":reply.getString("error","Không lưu được cỡ chữ"));
    if(session!=s)return;s.scale=value;
    a.runOnUiThread(()->{if(session==s&&!a.isFinishing()&&!a.isDestroyed())Toast.makeText(a,"Cỡ chữ • "+value+"%",Toast.LENGTH_SHORT).show();});
   }catch(Exception e){error(a,s,e instanceof IOException?e.getMessage():"Không áp dụng được cỡ chữ");}});
  });
 }
}
