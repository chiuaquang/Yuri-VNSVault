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
  try(Fixture endpoint=new Fixture("⟦YURI_PH0_0⟧ nói xin chào.",false)){
   ModelSettings.save(c,"ai",endpoint.url(),"fixture-model","",false);
   ModelProbe.Result r=new ModelProbe(c,"ai","en","vi",source).execute();assertTrue(r.message,r.translated);assertEquals(translation,r.text);
   JSONObject request=endpoint.request();assertEquals("fixture-model",request.getString("model"));
   JSONArray messages=request.getJSONArray("messages");assertEquals("system",messages.getJSONObject(0).getString("role"));
   assertTrue(messages.getJSONObject(0).getString("content").contains("Vietnamese"));
   JSONArray items=new JSONArray(messages.getJSONObject(1).getString("content"));assertEquals("⟦YURI_PH0_0⟧ says hello.",items.getJSONObject(0).getString("text"));assertFalse(items.getJSONObject(0).getString("text").contains("[mc_name]"));
   assertEquals("/v1/chat/completions",endpoint.path.get());
   assertFalse(new File(c.getFilesDir(),"dict").exists());assertFalse(new File(c.getFilesDir(),"translations").exists());
  }
 }
 @Test public void probeRejectsProviderThatDiscardsMaskedToken()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  try(Fixture endpoint=new Fixture("nói xin chào.",false)){
   ModelSettings.save(c,"ai",endpoint.url(),"fixture-model","",false);
   ModelProbe.Result r=new ModelProbe(c,"ai","en","vi","[mc_name] says hello.").execute();
   assertFalse(r.translated);
   JSONArray items=new JSONArray(endpoint.request().getJSONArray("messages").getJSONObject(1).getString("content"));
   assertTrue(items.getJSONObject(0).getString("text").contains("⟦YURI_PH0_0⟧"));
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
 @Test public void allProviderConfigurationDialogsHaveDirectProbe()throws Exception{
  MainActivity a=openModels();
  // Offline services and the Google Free information dialog.
  clickProvider(a,"Google ML Kit");AlertDialog ml=latest();
  assertEquals("Quản lý model",ml.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());
  assertEquals("Dịch thử",ml.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());ml.getButton(AlertDialog.BUTTON_POSITIVE).performClick();assertProbe("mlkit").dismiss();
  a.showOfflineModelList(new String[]{"en","vi"});AlertDialog languages=latest();
  assertEquals("Kiểm tra lại",languages.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());
  languages.getButton(AlertDialog.BUTTON_POSITIVE).performClick();assertProbe("mlkit").dismiss();
  clickProvider(a,"Google Free");AlertDialog google=latest();google.getButton(AlertDialog.BUTTON_POSITIVE).performClick();assertProbe("google").dismiss();
  // Every exact Index submodel, not merely the recommended default.
  String before=ModelSettings.defaultChoice(a,false);
  String[] ids={"index2","index9","index35"};
  for(int i=0;i<ids.length;i++){
   clickProvider(a,"Index-Translate");AlertDialog picker=latest();clickItem(picker,i);AlertDialog info=latest();
   assertEquals("Đặt mặc định",info.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());
   info.getButton(AlertDialog.BUTTON_POSITIVE).performClick();assertProbe(ids[i]).dismiss();
   assertEquals(before,ModelSettings.defaultChoice(a,false));
  }
  // Existing default-setting action is still available from the same model detail.
  clickProvider(a,"Index-Translate");clickItem(latest(),2);latest().getButton(AlertDialog.BUTTON_NEUTRAL).performClick();clickItem(latest(),0);
  assertEquals("index35",ModelSettings.defaultChoice(a,false));
  // Direct buttons in both downloaded-model info pages.
  String[] names={"Zhiyi Translator 0.5B Q4","Lingva Buslik 0.8B Q4"};String[] offline={"zhiyi","lingva"};
  for(int i=0;i<names.length;i++){
   clickProvider(a,names[i]);AlertDialog model=latest();assertNotNull(findText(model.getWindow().getDecorView(),"Kiểm tra file (SHA-256)"));
   model.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();assertProbe(offline[i]).dismiss();
  }
  // Paid/custom config forms remain open, retaining their save and delete actions.
  String[] paidNames={"AI / LLM","Google Cloud Translation","DeepL API","DeepLX"};String[] paidIds={"ai","cloud","deepl","deeplx"};
  for(int i=0;i<paidNames.length;i++){
   clickProvider(a,paidNames[i]);AlertDialog config=latest();
   assertEquals("Lưu",config.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
   assertEquals("Xóa key",config.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());
   View test=findText(config.getWindow().getDecorView(),"Dịch thử");assertNotNull(paidNames[i],test);clickRow(test);assertProbe(paidIds[i]).dismiss();
   assertTrue(config.isShowing());config.dismiss();
  }
 }
 @Test public void directPaidProbeWarnsAboutUnsavedDraftAndActuallyUsesSavedEndpoint()throws Exception{
  MainActivity a=openModels();
  try(Fixture endpoint=new Fixture("Hôm nay trời mưa nhiều quá.",false)){
   ModelSettings.save(a,"ai",endpoint.url(),"saved-fixture","",false);a.showModels();clickProvider(a,"AI / LLM");
   AlertDialog config=latest();ArrayList<EditText> fields=new ArrayList<>();allEdits(config.getWindow().getDecorView(),fields);assertEquals(3,fields.size());
   fields.get(0).setText("http://127.0.0.1:1/v1");fields.get(1).setText("unsaved-model");fields.get(2).setText("unsaved-secret-fixture");
   clickRow(findText(config.getWindow().getDecorView(),"Dịch thử"));AlertDialog warning=latest();
   assertEquals("Thử bản đã lưu",warning.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());warning.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();assertTrue(config.isShowing());
   clickRow(findText(config.getWindow().getDecorView(),"Dịch thử"));latest().getButton(AlertDialog.BUTTON_POSITIVE).performClick();AlertDialog probe=assertProbe("ai");
   assertNull(findText(probe.getWindow().getDecorView(),"unsaved-secret-fixture"));
   probe.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   for(int i=0;i<150&&!probe.getButton(AlertDialog.BUTTON_POSITIVE).isEnabled();i++){Thread.sleep(20);Shadows.shadowOf(Looper.getMainLooper()).idle();}
   assertNotNull(findText(probe.getWindow().getDecorView(),"Hôm nay trời mưa nhiều quá."));
   assertEquals("saved-fixture",endpoint.request().getString("model"));assertEquals(endpoint.url(),ModelSettings.get(a,"ai").endpoint);
   assertEquals("saved-fixture",ModelSettings.get(a,"ai").model);assertTrue(ModelSettings.get(a,"ai").keys.isEmpty());probe.dismiss();
   assertTrue(config.isShowing());assertEquals("unsaved-model",fields.get(1).getText().toString());config.dismiss();
  }
 }
 private static MainActivity openModels(){
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;a.introFirst=false;a.tab="Cài đặt";a.render();
  clickRow(findText(a.body,"Models"));return a;
 }
 private static void clickProvider(MainActivity a,String name){View row=findText(a.body,name);assertNotNull(name,row);clickRow(row);Shadows.shadowOf(Looper.getMainLooper()).idle();}
 private static AlertDialog latest(){Shadows.shadowOf(Looper.getMainLooper()).idle();AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);return d;}
 private static AlertDialog assertProbe(String expected){
  AlertDialog dialog=latest();ArrayList<Spinner> choices=new ArrayList<>();allSpinners(dialog.getWindow().getDecorView(),choices);
  assertEquals(expected,3,choices.size());assertEquals(LiveChoices.label(expected),choices.get(0).getSelectedItem());return dialog;
 }
 private static void clickItem(AlertDialog d,int index){ListView list=d.getListView();list.performItemClick(list.getAdapter().getView(index,null,list),index,index);Shadows.shadowOf(Looper.getMainLooper()).idle();}
 private static void allEdits(View v,List<EditText> out){if(v instanceof EditText)out.add((EditText)v);if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++)allEdits(g.getChildAt(i),out);}}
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
