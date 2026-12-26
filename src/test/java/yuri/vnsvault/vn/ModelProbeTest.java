package yuri.vnsvault.vn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import yuri.vnsvault.shared.LiveChoices;

/** Actual endpoint request fixture, not a simulated UI success. No vendor/API keys needed. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class ModelProbeTest {
 @Test public void allChoicesAndInvalidOutput(){
  for(String id:LiveChoices.IDS)try{ModelProbe.validate(id,"en","vi",ModelProbe.SAMPLE);}catch(Exception e){fail(id+": "+e);}
  assertFalse(ModelProbe.classify(ModelProbe.SAMPLE,ModelProbe.SAMPLE,10,Collections.emptyList()).translated);
  assertFalse(ModelProbe.classify("[mc_name] says hello.","Xin chào.",10,Collections.emptyList()).translated);
  assertFalse(ModelProbe.classify("Hello","",10,Collections.emptyList()).translated);
  assertFalse(ModelProbe.classify("Hello","my-secret",10,Collections.singletonList("my-secret")).translated);
  assertEquals("",ModelProbe.classify("Hello","my-secret",10,Collections.singletonList("my-secret")).text);
  assertTrue(ModelProbe.classify("[mc_name] says hello.","[mc_name] nói xin chào.",10,Collections.emptyList()).translated);
 }
 @Test public void missingKeyAndCancellationReturnNoSuccess(){
  Context context=RuntimeEnvironment.getApplication();
  ModelProbe missing=new ModelProbe(context,"cloud","en","vi",ModelProbe.SAMPLE);
  ModelProbe.Result result=missing.execute();assertFalse(result.translated);assertTrue(result.message,result.message.contains("API key"));
  ModelProbe canceled=new ModelProbe(context,"google","en","vi",ModelProbe.SAMPLE);canceled.cancel();
  result=canceled.execute();assertFalse(result.translated);assertTrue(result.message,result.message.contains("hủy"));
 }
 @Test public void productionAiProbeReallyCallsEndpointAndDoesNotPersistDictionary()throws Exception{
  Context c=RuntimeEnvironment.getApplication();String source="[mc_name] says hello.",translation="[mc_name] nói xin chào.";
  try(Fixture endpoint=new Fixture(translation,false)){
   ModelSettings.save(c,"ai",endpoint.url(),"fixture-model","",false);
   ModelProbe.Result r=new ModelProbe(c,"ai","en","vi",source).execute();assertTrue(r.message,r.translated);assertEquals(translation,r.text);
   JSONObject request=endpoint.request();assertEquals("fixture-model",request.getString("model"));
   JSONArray messages=request.getJSONArray("messages");assertEquals("system",messages.getJSONObject(0).getString("role"));
   assertTrue(messages.getJSONObject(0).getString("content").contains("Vietnamese"));
   JSONArray items=new JSONArray(messages.getJSONObject(1).getString("content"));assertEquals(source,items.getJSONObject(0).getString("text"));
   assertEquals("/v1/chat/completions",endpoint.path.get());
   assertFalse(new File(c.getFilesDir(),"dict").exists());assertFalse(new File(c.getFilesDir(),"translations").exists());
  }
 }
 @Test public void endpointErrorAndUnchangedAreNeverSuccessful()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  try(Fixture endpoint=new Fixture(ModelProbe.SAMPLE,false)){
   ModelSettings.save(c,"ai",endpoint.url(),"fixture-model","",false);ModelProbe.Result r=new ModelProbe(c,"ai","en","vi",ModelProbe.SAMPLE).execute();
   assertFalse(r.translated);assertEquals(ModelProbe.SAMPLE,r.text);assertTrue(r.message.contains("giống"));
  }
  try(Fixture endpoint=new Fixture("",true)){
   ModelSettings.save(c,"ai",endpoint.url(),"fixture-model","",false);ModelProbe.Result r=new ModelProbe(c,"ai","en","vi",ModelProbe.SAMPLE).execute();
   assertFalse(r.translated);assertTrue(r.message,r.message.contains("401"));assertEquals("",r.text);
  }
 }
 @Test public void cancellationDuringRealRequestDoesNotShowSuccess()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  try(Fixture endpoint=new Fixture("Hôm nay trời mưa nhiều quá.",false,true)){
   ModelSettings.save(c,"ai",endpoint.url(),"fixture-model","",false);
   ModelProbe probe=new ModelProbe(c,"ai","en","vi",ModelProbe.SAMPLE);AtomicReference<ModelProbe.Result> result=new AtomicReference<>();CountDownLatch complete=new CountDownLatch(1);
   probe.start(r->{result.set(r);complete.countDown();});assertNotNull(endpoint.request());
   probe.cancel();endpoint.release.countDown();assertTrue("Canceled request should return",complete.await(5,TimeUnit.SECONDS));
   assertFalse(result.get().translated);assertTrue(result.get().message,result.get().message.contains("hủy"));
  }
 }
 @Test public void offlineDialogHasDirectProbeAndPreservesFileVerification(){
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;a.introFirst=false;
  OfflineModelUi.show(a,OfflineModels.ZHIYI,()->{});AlertDialog model=ShadowAlertDialog.getLatestAlertDialog();
  assertEquals("Dịch thử",model.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());assertNotNull(findText(model.getWindow().getDecorView(),"Kiểm tra file (SHA-256)"));
  model.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();
  ArrayList<Spinner> choices=new ArrayList<>();allSpinners(dialog.getWindow().getDecorView(),choices);
  assertEquals(LiveChoices.label("zhiyi"),choices.get(0).getSelectedItem());dialog.dismiss();
 }
 @Test public void actualSettingsEntryAndDialog()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;a.introFirst=false;
  a.tab="Cài đặt";a.render();
  View modelRow=findText(a.body,"Models");assertNotNull(modelRow);clickRow(modelRow);Shadows.shadowOf(Looper.getMainLooper()).idle();
  View row=findText(a.body,"Dịch thử / Kiểm tra model");assertNotNull("Settings entry",row);
  clickRow(row);Shadows.shadowOf(Looper.getMainLooper()).idle();
  AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);assertEquals("Dịch thử",dialog.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
  ArrayList<Spinner> options=new ArrayList<>();allSpinners(dialog.getWindow().getDecorView(),options);assertEquals(3,options.size());
  assertEquals(LiveChoices.IDS.length,options.get(0).getCount());assertEquals("Tiếng Anh",options.get(1).getSelectedItem());assertEquals("Tiếng Việt",options.get(2).getSelectedItem());
  try(Fixture endpoint=new Fixture("Hôm nay trời mưa nhiều quá.",false)){
   ModelSettings.save(a,"ai",endpoint.url(),"fixture-model","",false);options.get(0).setSelection(LiveChoices.index("ai"));
   Shadows.shadowOf(Looper.getMainLooper()).idle();dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   for(int i=0;i<150&&!dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled();i++){Thread.sleep(20);Shadows.shadowOf(Looper.getMainLooper()).idle();}
   assertTrue(dialog.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled());assertNotNull(findText(dialog.getWindow().getDecorView(),"Hôm nay trời mưa nhiều quá."));
   assertNotNull(findText(dialog.getWindow().getDecorView(),"Đã nhận bản dịch từ model."));
  }
  dialog.dismiss();
 }
 private static void clickRow(View view){View clickable=view;while(clickable!=null&&!clickable.isClickable()){ViewParent parent=clickable.getParent();clickable=parent instanceof View?(View)parent:null;}assertNotNull(clickable);clickable.performClick();}
 private static View findText(View view,String text){
  if(view instanceof TextView&&text.contentEquals(((TextView)view).getText()))return view;
  if(view instanceof ViewGroup){ViewGroup vg=(ViewGroup)view;for(int i=0;i<vg.getChildCount();i++){View found=findText(vg.getChildAt(i),text);if(found!=null)return found;}}
  return null;
 }
 private static void allSpinners(View view,List<Spinner> out){
  if(view instanceof Spinner)out.add((Spinner)view);
  if(view instanceof ViewGroup){ViewGroup g=(ViewGroup)view;for(int i=0;i<g.getChildCount();i++)allSpinners(g.getChildAt(i),out);}
 }
 private static final class Fixture implements AutoCloseable{
  final ServerSocket server;final AtomicReference<String> path=new AtomicReference<>();final AtomicReference<String> body=new AtomicReference<>();final Thread worker;final CountDownLatch received=new CountDownLatch(1),release=new CountDownLatch(1);
  Fixture(String output,boolean unauthorized)throws Exception{this(output,unauthorized,false);}
  Fixture(String output,boolean unauthorized,boolean delay)throws Exception{
   server=new ServerSocket(0,1,InetAddress.getByName("127.0.0.1"));worker=new Thread(()->{
    try(Socket socket=server.accept()){
     socket.setSoTimeout(5000);BufferedInputStream in=new BufferedInputStream(socket.getInputStream());String line=readLine(in);path.set(line.split(" ")[1]);int len=0;while(!(line=readLine(in)).isEmpty())if(line.toLowerCase(Locale.ROOT).startsWith("content-length:"))len=Integer.parseInt(line.substring(line.indexOf(':')+1).trim());
     byte[] buf=new byte[len];new DataInputStream(in).readFully(buf);body.set(new String(buf,StandardCharsets.UTF_8));received.countDown();if(delay&&!release.await(5,TimeUnit.SECONDS))return;
     String content=new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",new JSONArray().put(output).toString())))).toString();
     if(unauthorized)content="{\"error\":\"unauthorized\"}";
     byte[] data=content.getBytes(StandardCharsets.UTF_8);OutputStream out=socket.getOutputStream();out.write(("HTTP/1.1 "+(unauthorized?"401 Unauthorized":"200 OK")+"\r\nContent-Length: "+data.length+"\r\nContent-Type: application/json\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));out.write(data);out.flush();
    }catch(Exception ignored){received.countDown();}
   },"probe-test-local-server");worker.setDaemon(true);worker.start();
  }
  String url(){return "http://127.0.0.1:"+server.getLocalPort()+"/v1";}
  JSONObject request()throws Exception{assertTrue(received.await(3,TimeUnit.SECONDS));return new JSONObject(body.get());}
  public void close()throws Exception{release.countDown();server.close();worker.join(1000);}
  private static String readLine(InputStream in)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();for(int c;(c=in.read())!=-1;){if(c=='\n')break;if(c!='\r')b.write(c);}return b.toString("US-ASCII");}
 }
}
