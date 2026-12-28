package org.easyrpg.player.player;
import android.content.*;import android.os.*;import android.net.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
public final class YuriLiveReconfigureTest {
 static int n;static byte[] bytes(String x){return x.getBytes(StandardCharsets.UTF_8);}
 static String get(String x){byte[] b=YuriLiveBridge.lookup(bytes(x));return b==null?null:new String(b,StandardCharsets.UTF_8);}
 static void check(boolean ok){if(!ok)throw new AssertionError("check "+n);n++;}
 static boolean await(String x,String v)throws Exception{for(int i=0;i<200;i++){if(v.equals(get(x)))return true;Thread.sleep(5);}return false;}
 public static void main(String[] args)throws Exception {
  CountDownLatch called=new CountDownLatch(1),release=new CountDownLatch(1);
  AtomicInteger calls=new AtomicInteger();AtomicLong lastRevision=new AtomicLong(-1);
  Context c=new Context(new ContentResolver(){
   public InputStream openInputStream(Uri u){return new ByteArrayInputStream(bytes("{\"Hello\":\"Xin chào\"}"));}
   public Bundle call(Uri u,String method,String id,Bundle a){calls.incrementAndGet();long revision=a.getLong("revision",-1);lastRevision.set(revision);
    if(revision==0){called.countDown();try{release.await(2,TimeUnit.SECONDS);}catch(Exception ignored){}}
    Bundle b=new Bundle();b.putBoolean("enabled",true);b.putString("translations",revision==0?"{\"World\":\"OLD MODEL\"}":"{\"World\":\"NEW MODEL\"}");return b;}
  });
  YuriLiveBridge.start(c,"id","en","vi","tok",true,true,true,0);
  check(await("Hello","Xin chào"));check(YuriLiveBridge.wordWrap());check(get("World")==null);check(called.await(2,TimeUnit.SECONDS));
  YuriLiveBridge.reconfigure(c,"id","en","vi","tok",1,true,false,true);
  check("Xin chào".equals(get("Hello")));check(!YuriLiveBridge.wordWrap());check(get("World")==null);
  release.countDown();check(await("World","NEW MODEL"));check(lastRevision.get()==1);
  YuriLiveBridge.reconfigure(c,"id","en","vi","tok",2,false,true,true);
  check("NEW MODEL".equals(get("World")));check("".equals(get("Uncached")));check(YuriLiveBridge.wordWrap());
  YuriLiveBridge.reconfigure(c,"id","en","ja","tok",3,false,true,true);
  check("".equals(get("World"))); // old pair result must not leak
  check(YuriLiveBridge.currentSession("id","tok"));
  YuriLiveBridge.requestFont("/data/local/yuri-fonts/F.ttf",13,true);String r=YuriLiveBridge.fontRequest();check(r!=null&&r.endsWith("\n13\n/data/local/yuri-fonts/F.ttf"));long rev=Long.parseLong(r.split("\n")[0]);
  check(YuriLiveBridge.fontHookSeen());YuriLiveBridge.requestFont("__game__",12,true);YuriLiveBridge.fontApplied(rev,true);String r2=YuriLiveBridge.fontRequest();
  check(r2!=null&&r2.endsWith("\n12\n__game__"));long second=Long.parseLong(r2.split("\n")[0]);YuriLiveBridge.fontApplied(second,true);check(YuriLiveBridge.fontRequest()==null);check(YuriLiveBridge.fontStatus().startsWith("Đã nạp"));
  YuriLiveBridge.requestFont("bad",18,true);check(YuriLiveBridge.fontRequest()==null);
  YuriLiveBridge.reconfigure(c,"id","en","ja","tok",4,false,true,false);check("".equals(get("Hello")));check(!YuriLiveBridge.wordWrap());
  YuriLiveBridge.stop();YuriLiveBridge.reconfigure(c,"id","en","ja","tok",5,true,true,true);check(!YuriLiveBridge.currentSession("id","tok"));check("".equals(get("Hello")));
  System.out.println("EasyRPG in-game reconfigure/font protocol: "+n+" checks");System.exit(0);
 }
}
