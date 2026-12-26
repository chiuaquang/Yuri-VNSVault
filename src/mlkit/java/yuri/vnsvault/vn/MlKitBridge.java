package yuri.vnsvault.vn;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.android.gms.tasks.Tasks;
import java.util.concurrent.TimeUnit;
public final class MlKitBridge {
 private static Translator client;
 private static String source,target;
 private static boolean ready;
 public static String detect(String text)throws Exception{LanguageIdentifier identifier=LanguageIdentification.getClient();try{return Tasks.await(identifier.identifyLanguage(text),30,TimeUnit.SECONDS);}finally{identifier.close();}}
 public static synchronized void prepare(String lang,String dest,boolean wifiOnly)throws Exception{
  if(client==null||!lang.equals(source)||!dest.equals(target)){
   if(client!=null)client.close();client=null;ready=false;
   if(TranslateLanguage.fromLanguageTag(lang)==null||TranslateLanguage.fromLanguageTag(dest)==null)throw new IllegalArgumentException("ML Kit không hỗ trợ cặp ngôn ngữ này");
   source=lang;target=dest;
   client=Translation.getClient(new TranslatorOptions.Builder().setSourceLanguage(lang).setTargetLanguage(dest).build());
  }
  if(!ready){
   DownloadConditions.Builder b=new DownloadConditions.Builder();if(wifiOnly)b.requireWifi();
   Tasks.await(client.downloadModelIfNeeded(b.build()),15,TimeUnit.MINUTES);
   ready=true;
  }
 }
 public static synchronized String translate(String text,String lang,String dest,boolean wifiOnly)throws Exception{
  prepare(lang,dest,wifiOnly);
  return Tasks.await(client.translate(text),60,TimeUnit.SECONDS);
 }
}
