package yuri.vnsvault.vn;
import org.junit.Test;
import static org.junit.Assert.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.json.*;
import yuri.vnsvault.shared.LiveChoices;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class OfflineModelsTest {
 @Test public void stableOfflineChoicesSharedWithCompanion(){
  for(String id:new String[]{"zhiyi","lingva"}){
   assertTrue(LiveChoices.valid(id));assertTrue(LiveChoices.localModel(id));assertFalse(LiveChoices.online(id));assertFalse(LiveChoices.configuredService(id));assertEquals(id,LiveChoices.provider(id));
   assertTrue(OfflineModels.supported(OfflineModels.get(id),"en","vi"));assertFalse(OfflineModels.supported(OfflineModels.get(id),"auto","vi"));assertFalse(OfflineModels.supported(OfflineModels.get(id),"en","en"));
  }
 }
 @Test public void officialPromptProtocols()throws Exception{
  JSONObject z=OfflineTranslator.payload(OfflineModels.ZHIYI,"en","vi","It is raining.");
  assertEquals("<|im_start|>system\nTranslate the input method candidate into Vietnamese. Use the context only to pick the meaning. Output only the translation.<|im_end|>\n<|im_start|>user\nEnglish: It is raining.<|im_end|>\n<|im_start|>assistant\n",z.getString("prompt"));
  JSONObject l=OfflineTranslator.payload(OfflineModels.LINGVA,"en","vi","It is raining.");
  assertEquals("[plamo-translate]\ntarget_lang=vi\nsource_lang=en\n---",l.getJSONArray("messages").getJSONObject(0).getString("content"));
  assertEquals("It is raining.",l.getJSONArray("messages").getJSONObject(1).getString("content"));
 }
 @Test public void rejectsTruncatedAndPreservesTokens()throws Exception{
  try{OfflineTranslator.parse(OfflineModels.ZHIYI,new JSONObject().put("content","test").put("stop_type","limit"));fail();}catch(java.io.IOException expected){}
  String original="[mc_name] wakes up {color=#ffffff}dizzy{/color}.";
  String trans=ProtectedTranslation.translate(original,s->s.replace("wakes up","tỉnh dậy").replace("dizzy","chóng mặt"));
  assertTrue(TranslationCore.valid(original,trans));assertTrue(trans.contains("[mc_name]"));assertTrue(trans.contains("{color=#ffffff}"));assertTrue(trans.contains("{/color}"));
 }
 @Test public void rejectUntranslatedLongEnglishButKeepShortProperNames() {
  assertTrue(OfflineTranslator.obviousUntranslated("en","vi","The shop is open for you.","The shop is open for you."));
  assertFalse(OfflineTranslator.obviousUntranslated("en","vi","Larissa Drummond","Larissa Drummond"));
  assertFalse(OfflineTranslator.obviousUntranslated("en","vi","The shop is open for you.","Cửa hàng đang mở cửa cho bạn."));
 }
 @Test public void cancelStopsBeforeReadOrDownload()throws Exception{
  try{OfflineModels.cancel(()->true);fail();}catch(java.io.InterruptedIOException expected){}
  OfflineModels.cancel(()->false);
 }
 @Test public void deleteOnlyExactModelFile()throws Exception{
  java.nio.file.Path dir=java.nio.file.Files.createTempDirectory("yuri-model-delete");
  java.io.File model=dir.resolve("model.gguf").toFile(),other=dir.resolve("other.gguf").toFile();
  try{java.nio.file.Files.write(model.toPath(),new byte[]{1});java.nio.file.Files.write(other.toPath(),new byte[]{2});OfflineModels.deleteFile(dir.toFile(),model);assertFalse(model.exists());assertTrue(other.exists());OfflineModels.deleteFile(dir.toFile(),model);java.nio.file.Files.createSymbolicLink(model.toPath(),other.toPath());try{OfflineModels.deleteFile(dir.toFile(),model);fail();}catch(java.io.IOException expected){}assertTrue(other.exists());}finally{java.nio.file.Files.deleteIfExists(model.toPath());java.nio.file.Files.deleteIfExists(other.toPath());java.nio.file.Files.deleteIfExists(dir);}
 }
 @Test public void modelSizesAndHashesPinned(){
  assertEquals(321517856L,OfflineModels.ZHIYI.bytes);assertEquals(547543232L,OfflineModels.LINGVA.bytes);
  assertEquals(64,OfflineModels.ZHIYI.sha.length());assertEquals(64,OfflineModels.LINGVA.sha.length());
  assertTrue(OfflineModels.ZHIYI.url().startsWith("https://huggingface.co/zhiyi-ime/"));assertTrue(OfflineModels.LINGVA.url().startsWith("https://huggingface.co/alekringtonnn-ai/"));
 }
}
