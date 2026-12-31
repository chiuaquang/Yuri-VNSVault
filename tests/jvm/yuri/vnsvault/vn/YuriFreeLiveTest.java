package yuri.vnsvault.vn;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.LiveChoices;

public final class YuriFreeLiveTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 public static void main(String[] args)throws Exception{
  int[] calls={0};
  LiveTranslationSession.Transport transport=new LiveTranslationSession.Transport(){
   public String http(String url,String body,String auth)throws Exception{
    calls[0]++;check(url.equals(ModelSettings.defaultEndpoint("yuri-free")+"/chat/completions"),"relay route");
    check(auth==null||auth.isEmpty(),"free relay without API key");
    JSONObject req=new JSONObject(body);check(req.getString("model").equals("deepseek/deepseek-v4.1-flash-1214-jb"),"exact model");
    JSONArray rows=new JSONArray(req.getJSONArray("messages").getJSONObject(1).getString("content"));JSONArray answers=new JSONArray();
    for(int i=0;i<rows.length();i++)answers.put(rows.getJSONObject(i).getString("text").replace("Hello","Xin chào").replace("Continue","Tiếp tục"));
    return new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",answers.toString())))).toString();
   }
   public String mlkit(String t,String f,String to){throw new AssertionError("model fallback");}
   public String offline(String p,String t,String f,String to){throw new AssertionError("model fallback");}
  };
  check(LiveChoices.validProvider("yuri-free")&&!LiveChoices.validProvider("not-a-provider"),"strict free provider routing");
  try(LiveTranslationSession s=new LiveTranslationSession(null,"en","vi","yuri-free","","","",transport)){
   s.configurePaid(new ModelSettings.Profile(ModelSettings.defaultEndpoint("yuri-free"),"deepseek/deepseek-v4.1-flash-1214-jb",Collections.singletonList("synthetic-stale-key")));
   check(ModelSettings.requestProfile("yuri-free",new ModelSettings.Profile("https://api.example.test/v1","m",Collections.singletonList("synthetic-private-key"))).keys.size()==1,"custom endpoint retains private key");
   String original="Hello \\V[1]";String translated=s.translateGameText(original);
   check(translated.equals("Xin chào \\V[1]")&&TranslationCore.valid(original,translated),"native one-row translation preserves control code");
   JSONObject result=s.translate(new JSONArray(Arrays.asList(original,"Continue","voice_id123.ogg")));
   check(result.getJSONObject("translations").optString("Continue").equals("Tiếp tục"),"live batch translated");
   check(!result.getJSONObject("translations").has("voice_id123.ogg"),"asset path excluded");
   JSONObject echoed=s.translate(new JSONArray().put("I want to go home."));
   check(!echoed.getJSONObject("translations").has("I want to go home.")&&s.enabled,"unchanged English response not saved or counted");
   int prior=calls[0];s.keyPool.freeBackoff(60000);
   check(s.translateGameText("Stole %3 of %1's %2!").equals("Đã lấy %3 %2 của %1!")&&calls[0]==prior,"known stock template still works during public relay cooldown");
   check(ProviderFailure.yuriFreeAuth(false).getMessage().contains("Relay mặc định")&&ProviderFailure.yuriFreeAuth(true).getMessage().contains("relay từ chối"),"401 distinguishes configured private endpoint from the public relay");

   JSONObject deferred=s.translate(new JSONArray().put("Hello again"));
   check(deferred.optBoolean("busy")&&deferred.optBoolean("enabled")&&calls[0]==prior,"cooldown keeps live enabled without new request");
  }
 }
}
