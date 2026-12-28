package yuri.vnsvault.vn;

import java.io.File;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import org.json.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import yuri.vnsvault.shared.LiveChoices;
import static org.junit.Assert.*;

/** Exercises the production live session dispatcher with an entirely injected local transport. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class LiveProviderDispatchTest {
 private static final String INPUT="The weather is nice today.",OUTPUT="Thời tiết hôm nay rất đẹp.";
 private static class Fixture implements LiveTranslationSession.Transport {
  final String choice,from,input;final List<String> calls=new ArrayList<>();int failAt=0;boolean busy=false;
  Fixture(String choice){this(choice,"en",INPUT);}
  Fixture(String choice,String from,String input){this.choice=choice;this.from=from;this.input=input;}
  public String detect(String sample){return sample.contains("今天天气")?"zh":sample.contains("The weather")?"en":"und";}
  private void hit(String label)throws Exception{calls.add(label);if(failAt==calls.size()){if(busy)throw ProviderFailure.busy("fixture busy");throw new ProviderFailure("fixture provider error",false);}}
  public String http(String url,String body,String auth)throws Exception{
   String provider=LiveChoices.provider(choice);
   hit(provider);JSONObject response=new JSONObject();
   if(provider.equals("index")){
    assertEquals(IndexTranslate.ENDPOINT,url);JSONObject req=new JSONObject(body);assertEquals(LiveChoices.model(choice),req.getString("model"));
    return new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",new JSONObject().put("0",OUTPUT).toString())))).toString();
   }
   if(provider.equals("ai")){
    assertTrue(url.endsWith("/chat/completions"));assertEquals("fixture-model",new JSONObject(body).getString("model"));assertEquals("Bearer fixture-key",auth);
    return new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",new JSONArray().put(OUTPUT).toString())))).toString();
   }
   if(provider.equals("google")){assertTrue(url.startsWith(GoogleFree.ENDPOINT));assertTrue(url.contains("sl="+from));assertTrue(url.contains("tl=vi"));assertNull(auth);return new JSONArray().put(new JSONArray().put(new JSONArray().put(OUTPUT).put(input))).toString();}
   JSONObject request=new JSONObject(body);assertEquals("fixture-key",provider.equals("cloud")?url.substring(url.lastIndexOf("key=")+4):provider.equals("deepl")?auth.substring("DeepL-Auth-Key ".length()):auth.substring("Bearer ".length()));
   if(provider.equals("cloud"))return response.put("data",new JSONObject().put("translations",new JSONArray().put(new JSONObject().put("translatedText",OUTPUT)))).toString();
   if(provider.equals("deepl"))return response.put("translations",new JSONArray().put(new JSONObject().put("text",OUTPUT))).toString();
   if(provider.equals("deeplx"))return response.put("data",OUTPUT).toString();
   throw new AssertionError("Unexpected route: "+provider);
  }
  public String bing(String text,String from,String to)throws Exception{assertEquals(this.from,from);assertEquals("vi",to);hit("bing");return OUTPUT;}
  public String mlkit(String text,String from,String to)throws Exception{assertEquals(input.equals(INPUT)?"en":"zh",from);assertEquals("vi",to);hit("mlkit");return OUTPUT;}
  public String offline(String provider,String text,String from,String to)throws Exception{assertEquals(choice,provider);assertEquals(this.from,from);assertEquals("vi",to);hit(provider);return OUTPUT;}
 }
 @Test public void allChoicesActuallyDispatchThroughLiveSession()throws Exception{
  for(String choice:LiveChoices.IDS){
   String provider=LiveChoices.provider(choice);Fixture fixture=new Fixture(choice);
   try(LiveTranslationSession session=new LiveTranslationSession(null,"en","vi",provider,LiveChoices.model(choice),"","",fixture)){
    if(LiveChoices.configuredService(provider))session.configurePaid(new ModelSettings.Profile("http://127.0.0.1:8777/v1","fixture-model",Collections.singletonList("fixture-key")));
    JSONObject result=session.translate(new JSONArray().put(INPUT));
    assertEquals(choice+" "+result.toString(),OUTPUT,result.getJSONObject("translations").optString(INPUT));
    assertEquals(choice,Collections.singletonList(provider),fixture.calls);
    assertTrue(result.getBoolean("enabled"));
   }
  }
 }
 @Test public void allSupportedChinesePairsActuallyDispatch()throws Exception{
  String chinese="今天天气很好，我们一起散步。";
  for(String from:Arrays.asList("zh-CN","zh-TW","auto"))for(String choice:LiveChoices.IDS){
   String provider=LiveChoices.provider(choice);
   if(LiveChoices.localModel(choice)&&from.equals("auto")){assertFalse(OfflineModels.supported(OfflineModels.get(choice),from,"vi"));continue;}
   Fixture fixture=new Fixture(choice,from,chinese);
   try(LiveTranslationSession session=new LiveTranslationSession(null,from,"vi",provider,LiveChoices.model(choice),"","",fixture)){
    if(LiveChoices.configuredService(provider))session.configurePaid(new ModelSettings.Profile("http://127.0.0.1:8777/v1","fixture-model",Collections.singletonList("fixture-key")));
    JSONObject result=session.translate(new JSONArray().put(chinese));
    assertEquals(choice+" "+from+" "+result,OUTPUT,result.getJSONObject("translations").optString(chinese));
    assertEquals(choice+" "+from,Collections.singletonList(provider),fixture.calls);
    assertTrue(result.getBoolean("enabled"));
   }
  }
 }
 @Test public void busyDoesNotStopAndCompletedEarlierLineIsRetained()throws Exception{
  Fixture fixture=new Fixture("mlkit");fixture.failAt=2;fixture.busy=true;
  try(LiveTranslationSession session=new LiveTranslationSession(null,"en","vi","mlkit","","","",fixture)){
   String next="Please open the door.";
   JSONObject result=session.translate(new JSONArray().put(INPUT).put(next));
   assertEquals(OUTPUT,result.getJSONObject("translations").getString(INPUT));assertFalse(result.getJSONObject("translations").has(next));
   assertTrue(result.getBoolean("busy"));assertTrue(result.getBoolean("enabled"));assertEquals(0,session.consecutiveFailures);
   // Repeated busy is a scheduling signal, not a provider-stop failure.
   for(int i=0;i<4;i++){fixture.failAt=fixture.calls.size()+1;JSONObject r=session.translate(new JSONArray().put(next));assertTrue(r.getBoolean("busy"));assertTrue(r.getBoolean("enabled"));}
  }
 }
 @Test public void reflectedStopFailureActuallyStopsAndDoesNotDiscardEarlierLine()throws Exception{
  Fixture fixture=new Fixture("mlkit"){
   @Override public String mlkit(String text,String from,String to)throws Exception{
    if(text.equals("Please open the door."))throw new java.lang.reflect.InvocationTargetException(new ProviderFailure("Chưa tải đủ model",true));return OUTPUT;
   }
  };
  try(LiveTranslationSession session=new LiveTranslationSession(null,"en","vi","mlkit","","","",fixture)){
   JSONObject r=session.translate(new JSONArray().put(INPUT).put("Please open the door."));
   assertEquals(OUTPUT,r.getJSONObject("translations").getString(INPUT));assertFalse(r.getBoolean("enabled"));assertTrue(r.optString("error").contains("Chưa tải"));
  }
 }
 @Test public void currentLinePublishedBeforeDurableMergeAndNextProviderCall()throws Exception{
  File dir=java.nio.file.Files.createTempDirectory("current-fast").toFile(),file=new File(dir,"dict.json");
  String next="Please open the door.";List<Map<String,String>> visible=new ArrayList<>();
  Fixture fixture=new Fixture("mlkit"){
   @Override public String mlkit(String text,String from,String to)throws Exception{
    if(text.equals(next)){assertEquals(1,visible.size());assertEquals(OUTPUT,visible.get(0).get(INPUT));assertFalse(file.exists());}
    return super.mlkit(text,from,to);
   }
  };
  try(LiveTranslationSession session=new LiveTranslationSession(file,"en","vi","mlkit","","","",fixture)){
   JSONObject r=session.translate(new JSONArray().put(INPUT).put(next),values->{assertFalse(file.exists());visible.add(new LinkedHashMap<>(values));});
   assertEquals(2,visible.size());assertEquals(2,r.getJSONObject("translations").length());assertEquals(2,ManualDictionary.read(file).size());
  }
 }
 @Test public void foregroundDoesNotWaitForOtherClaimedLine()throws Exception{
  File dir=java.nio.file.Files.createTempDirectory("current-claim").toFile(),file=new File(dir,"dict.json");
  String next="Please open the door.";Object auto=new Object();assertTrue(TranslationReservation.claim(file,Collections.singleton(INPUT),auto,0));
  try(LiveTranslationSession session=new LiveTranslationSession(file,"en","vi","mlkit","","","",new Fixture("mlkit"))){
   JSONObject r=session.translate(new JSONArray().put(INPUT).put(next),values->{assertEquals(OUTPUT,values.get(next));assertFalse(values.containsKey(INPUT));});
   assertEquals(OUTPUT,r.getJSONObject("translations").getString(next));assertFalse(r.getJSONObject("translations").has(INPUT));
  }finally{TranslationReservation.clear(auto);}
 }
 @Test public void readinessExpiryDeletionAndStaleCompletion(){
  AtomicLong time=new AtomicLong(0);MlKitReadiness cache=new MlKitReadiness(time::get,300000);
  long gen=cache.epoch("vi");assertTrue(cache.record("vi",gen,true));time.set(31000);assertTrue(cache.ready("vi"));
  cache.invalidate("vi");assertFalse(cache.ready("vi"));assertFalse(cache.record("vi",gen,true));
  assertTrue(cache.record("vi",cache.epoch("vi"),true));time.set(331001);assertFalse(cache.ready("vi"));
 }
}
