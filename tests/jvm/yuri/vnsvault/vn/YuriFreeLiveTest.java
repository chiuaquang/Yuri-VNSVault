package yuri.vnsvault.vn;
import java.util.*;
import yuri.vnsvault.shared.LiveChoices;

public final class YuriFreeLiveTest {
 static void check(boolean b,String msg){if(!b)throw new AssertionError(msg);System.out.println("PASS "+msg);}
 public static void main(String[] args)throws Exception{
  check(!LiveChoices.valid("yuri-free")&&!LiveChoices.validProvider("yuri-free")&&!LiveChoices.configuredService("yuri-free"),"Retired provider is not selectable or dispatchable");
  check(LiveChoices.IDS.length==LiveChoices.LABELS.length&&Arrays.asList(LiveChoices.IDS).containsAll(Arrays.asList("ai","bing","google","cloud","deepl","deeplx","mlkit","index2","index9","index35","zhiyi","lingva")),"All remaining models retained");
  LiveTranslationSession.Transport fail=new LiveTranslationSession.Transport(){
   public String http(String url,String body,String auth){throw new AssertionError("retired provider network request");}
   public String mlkit(String t,String f,String to){throw new AssertionError("retired provider fallback");}
   public String offline(String p,String t,String f,String to){throw new AssertionError("retired provider fallback");}
  };
  try(LiveTranslationSession s=new LiveTranslationSession(null,"en","vi","yuri-free","","","",fail)){throw new AssertionError("retired session accepted");}
  catch(ProviderFailure expected){check(expected.stop,"Retired request stopped before provider access");}
  check(ModelSettings.defaultEndpoint("yuri-free").isEmpty(),"No default relay endpoint");
 }
}
