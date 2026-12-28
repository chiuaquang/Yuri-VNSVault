package org.easyrpg.player.player;
import android.content.*;import android.os.*;import android.net.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
public final class YuriLiveBridgeTest {
 static int n;
 static byte[] bytes(String x){return x.getBytes(StandardCharsets.UTF_8);}
 static String get(String x){byte[] b=YuriLiveBridge.lookup(bytes(x));return b==null?null:new String(b,StandardCharsets.UTF_8);}
 static void check(boolean ok){if(!ok)throw new AssertionError("check "+n);n++;}
 public static void main(String[] args)throws Exception {
  CountDownLatch called=new CountDownLatch(1),release=new CountDownLatch(1);
  AtomicInteger calls=new AtomicInteger();
  Context c=new Context(new ContentResolver(){
   public InputStream openInputStream(Uri u){return new ByteArrayInputStream(bytes("{\"Hello\":\"Xin chào\"}"));}
   public Bundle call(Uri u,String method,String id,Bundle a){calls.incrementAndGet();called.countDown();try{release.await(2,TimeUnit.SECONDS);}catch(Exception ignored){}Bundle b=new Bundle();b.putBoolean("enabled",true);b.putString("translations","{\"World\":\"Thế giới\"}");return b;}
  });
  YuriLiveBridge.start(c,"id","en","vi","tok",true);
  check("Xin chào".equals(get("Hello")));check("".equals(get("Xin chào")));
  check(get("World")==null);check(called.await(2,TimeUnit.SECONDS));check(get("World")==null);
  SystemClock.now+=1900;check("".equals(get("World"))); // bounded fallback; native event resumes
  release.countDown();for(int i=0;i<100&&!"Thế giới".equals(get("World"));i++)Thread.sleep(5);
  check("Thế giới".equals(get("World")));check(calls.get()==1);
  YuriLiveBridge.stop();check("".equals(get("World")));
  YuriLiveBridge.start(c,"id","en","vi","tok",false,true,true,0);
  check("Xin chào".equals(get("Hello")));check("".equals(get("Unknown line")));check(calls.get()==1);YuriLiveBridge.stop();
  System.out.println("EasyRPG native async bridge: "+n+" checks");
  System.exit(0);
 }
}
