package yuri.vnsvault.vn;
import com.google.mlkit.nl.translate.*;
import com.google.mlkit.nl.languageid.LanguageIdentification;
import com.google.mlkit.nl.languageid.LanguageIdentifier;
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions;
import com.google.mlkit.common.model.DownloadConditions;
import com.google.android.gms.tasks.Tasks;
import java.util.concurrent.TimeUnit;
public final class MlKitBridge {
 public static String[] models()throws Exception{java.util.Set<TranslateRemoteModel> models=Tasks.await(com.google.mlkit.common.model.RemoteModelManager.getInstance().getDownloadedModels(TranslateRemoteModel.class),30,TimeUnit.SECONDS);java.util.ArrayList<String> out=new java.util.ArrayList<>();for(TranslateRemoteModel m:models)out.add(m.getLanguage());return out.toArray(new String[0]);}
 public static synchronized void manageModel(String code,boolean remove)throws Exception{TranslateRemoteModel model=new TranslateRemoteModel.Builder(code).build();com.google.mlkit.common.model.RemoteModelManager rm=com.google.mlkit.common.model.RemoteModelManager.getInstance();if(remove){if(client!=null){client.close();client=null;ready=false;}Tasks.await(rm.deleteDownloadedModel(model),60,TimeUnit.SECONDS);}else Tasks.await(rm.download(model,new DownloadConditions.Builder().requireWifi().build()),15,TimeUnit.MINUTES);}
 private static Translator client;
 private static String source,target;
 private static boolean ready;
 public static String detect(String text)throws Exception{LanguageIdentifier identifier=LanguageIdentification.getClient();try{return Tasks.await(identifier.identifyLanguage(text),30,TimeUnit.SECONDS);}finally{identifier.close();}}
 public static java.util.ArrayList<String> englishLines(java.util.List<String> lines)throws Exception{
  java.util.ArrayList<String> accepted=new java.util.ArrayList<>();LanguageIdentifier identifier=LanguageIdentification.getClient(new LanguageIdentificationOptions.Builder().setConfidenceThreshold(.60f).build());
  try{for(String line:lines){if(Thread.currentThread().isInterrupted())throw new InterruptedException();if(RenpySourceFilter.acceptEnglish(line,text->Tasks.await(identifier.identifyLanguage(text),4,TimeUnit.SECONDS)))accepted.add(line);}}finally{identifier.close();}return accepted;
 }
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
