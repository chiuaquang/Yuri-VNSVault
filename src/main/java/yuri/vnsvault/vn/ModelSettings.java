package yuri.vnsvault.vn;
import android.content.*;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.security.KeyStore;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.nio.charset.StandardCharsets;
import java.net.URL;
import java.util.*;
import org.json.*;

/** Per-provider model settings. Keys encrypted with Android Keystore and never logged, exported or shared. */
final class ModelSettings {
 private static final String PREF="translation_models", ALIAS="yuri_translation_keys_v1";
 static final class Profile {
  final String endpoint,model;final List<String> keys;
  Profile(String url,String m,List<String> k){endpoint=url;model=m;keys=Collections.unmodifiableList(new ArrayList<>(k));}
 }
 private static final Map<String,Profile> profiles=new HashMap<>();private static final Map<String,KeyPool> pools=new HashMap<>();
 /** The official free relay never requires a user's private API key.
  * Keep the private configuration on disk, but do not transmit it to the
  * public endpoint. Private endpoints keep their own credentials. */
 static Profile requestProfile(String provider,Profile profile){
  if("yuri-free".equals(provider)&&sameOrigin(profile.endpoint,defaultEndpoint(provider))&&!profile.keys.isEmpty())return new Profile(profile.endpoint,profile.model,Collections.emptyList());
  return profile;
 }
 static synchronized KeyPool pool(String provider,Profile profile){profile=requestProfile(provider,profile);Profile old=profiles.get(provider);if(old==null||!old.keys.equals(profile.keys)||!old.endpoint.equals(profile.endpoint)||!old.model.equals(profile.model)){profiles.put(provider,profile);pools.put(provider,new KeyPool(profile.keys));}return pools.get(provider);}
 static String defaultChoice(Context c,boolean renpy){return yuri.vnsvault.shared.LiveChoices.normalize(c.getSharedPreferences(PREF,0).getString(renpy?"renpy-default":"rpg-default",renpy?"mlkit":"index9"));}
 static void setDefault(Context c,boolean renpy,String choice){if(yuri.vnsvault.shared.LiveChoices.valid(choice))c.getSharedPreferences(PREF,0).edit().putString(renpy?"renpy-default":"rpg-default",choice).apply();}
 /** One per-game provider selection for workshop, help panel, and runtime.
  * Keep existing engine keys canonical for compatibility with old installations.
  * The global settings are defaults only when the game has no previous choice. */
 static String gameChoice(Context c,Game g){
  SharedPreferences p=c.getSharedPreferences("translation",0);
  boolean renpy=g.engine.equals("Ren'Py"),rgss=Game.rgss(g.engine);
  String fallback=defaultChoice(c,renpy);
  if(renpy&&p.contains(g.id+"-renpy-live-choice"))return yuri.vnsvault.shared.LiveChoices.normalize(p.getString(g.id+"-renpy-live-choice",fallback));
  if(!renpy&&(rgss?p.contains(g.id+"-rgss-live-choice"):p.contains(g.id+"-live-provider")||p.contains(g.id+"-live-model")))return yuri.vnsvault.shared.RpgAssistSettings.choice(p,g.id,rgss,fallback);
  SharedPreferences legacy=c.getSharedPreferences("translate_settings",0);
  return workshopChoice(legacy.getString(g.id+"-provider",""),legacy.getString("index-model",yuri.vnsvault.shared.LiveChoices.model(fallback)),fallback);
 }
 /** This never changes translation enabled, live enabled, language pair, or display. */
 static void setGameChoice(Context c,Game g,String selected){
  if(!yuri.vnsvault.shared.LiveChoices.valid(selected))return;
  stageGameChoice(c.getSharedPreferences("translation",0).edit(),g,selected).apply();
 }
 static SharedPreferences.Editor stageGameChoice(SharedPreferences.Editor editor,Game g,String selected){
  if(!yuri.vnsvault.shared.LiveChoices.valid(selected))return editor;
  if(g.engine.equals("Ren'Py"))editor.putString(g.id+"-renpy-live-choice",selected);
  else if(Game.rgss(g.engine))editor.putString(g.id+"-rgss-live-choice",selected);
  else editor.putString(g.id+"-live-provider",yuri.vnsvault.shared.LiveChoices.provider(selected)).putString(g.id+"-live-model",yuri.vnsvault.shared.LiveChoices.model(selected));
  return editor;
 }
 static String workshopChoice(String label,String indexModel,String fallback){
  if(label.startsWith("Index"))return "Index-Translate-2B".equals(indexModel)?"index2":"Index-Translate-35B-A3B".equals(indexModel)?"index35":"index9";
  if(label.startsWith("Yuri DeepSeek"))return "yuri-free";
  if(label.startsWith("AI"))return "ai";
  if(label.startsWith("Google ML Kit"))return "mlkit";
  if(label.startsWith("Google Cloud"))return "cloud";
  if(label.startsWith("Google Translate"))return "google";
  if(label.startsWith("DeepLX"))return "deeplx";
  if(label.startsWith("DeepL"))return "deepl";
  if(label.startsWith("Zhiyi"))return "zhiyi";
  if(label.startsWith("Lingva"))return "lingva";
  if(label.startsWith("Bing"))return "bing";
  return yuri.vnsvault.shared.LiveChoices.normalize(fallback);
 }
 static String workshopLabel(String choice){
  switch(yuri.vnsvault.shared.LiveChoices.provider(choice)){
   case "index":return "Index-Translate (API miễn phí)";
   case "google":return "Google Translate Free (thử nghiệm)";
   case "cloud":return "Google Cloud Translation v2 (API key)";
   case "ai":return "AI (OpenAI compatible)";
   default:return yuri.vnsvault.shared.LiveChoices.label(choice);
  }
 }

 static String defaultEndpoint(String provider){switch(provider){case "ai":return "https://api.openai.com/v1";case "yuri-free":return "https://yuri-deepseek-free-relay.contentmetal512.chatgpt.site/v1";case "deepl":return "https://api-free.deepl.com/v2/translate";case "deeplx":return "http://127.0.0.1:1188/translate";case "cloud":return "https://translation.googleapis.com/language/translate/v2";default:return "";}}
 static Profile get(Context c,String provider)throws Exception{
  SharedPreferences p=c.getSharedPreferences(PREF,0);
  String ep=p.getString(provider+".endpoint",defaultEndpoint(provider)),m=p.getString(provider+".model","yuri-free".equals(provider)?"deepseek/deepseek-v4.1-flash-1214-jb":"ai".equals(provider)?"gpt-4o-mini":"");
  String encoded=p.getString(provider+".keys","");List<String> keys=new ArrayList<>();
  if(!encoded.isEmpty()){String[] parts=encoded.split(":",2);if(parts.length!=2)throw new IOException("Không đọc được API key đã lưu");Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.DECRYPT_MODE,secret(),new GCMParameterSpec(128,Base64.decode(parts[0],Base64.NO_WRAP)));JSONArray array=new JSONArray(new String(cipher.doFinal(Base64.decode(parts[1],Base64.NO_WRAP)),StandardCharsets.UTF_8));for(int i=0;i<array.length();i++)keys.add(array.getString(i));}
  return new Profile(migrateFreeEndpoint(provider,ep,keys),m,keys);
 }
 static String migrateFreeEndpoint(String provider,String endpoint,List<String> keys){
  // Old trial installs without their own key now use the public relay. Never move a saved private key.
  if("yuri-free".equals(provider)&&keys.isEmpty()&&endpoint!=null&&"https://api.meoai.top/v1".equals(endpoint.replaceAll("/+$","")))return defaultEndpoint(provider);
  return endpoint;
 }
 static java.util.List<String> parseKeys(String raw){
  LinkedHashSet<String> result=new LinkedHashSet<>();if(raw!=null)for(String line:raw.split("\\r?\\n")){String k=line.trim();if(!k.isEmpty()&&k.length()<=4096){result.add(k);if(result.size()>=20)break;}}
  return new ArrayList<>(result);
 }
 static boolean validEndpoint(String raw){try{URL u=new URL(raw);return u.getUserInfo()==null&&u.getHost()!=null&&!u.getHost().isEmpty()&&("https".equals(u.getProtocol())||"http".equals(u.getProtocol())&&(u.getHost().equals("127.0.0.1")||u.getHost().equals("localhost")));}catch(Exception e){return false;}}
 static boolean sameOrigin(String first,String second){try{if(!validEndpoint(first)||!validEndpoint(second))return false;URL a=new URL(first),b=new URL(second);return a.getProtocol().equalsIgnoreCase(b.getProtocol())&&a.getHost().equalsIgnoreCase(b.getHost())&&(a.getPort()==-1?a.getDefaultPort():a.getPort())==(b.getPort()==-1?b.getDefaultPort():b.getPort());}catch(Exception e){return false;}}
 static void save(Context c,String provider,String endpoint,String model,String rawKeys,boolean clear)throws Exception{
  if(!yuri.vnsvault.shared.LiveChoices.configuredService(provider))throw new IllegalArgumentException("Dịch vụ không hợp lệ");
  if("yuri-free".equals(provider)&&!"deepseek/deepseek-v4.1-flash-1214-jb".equals(model.trim()))throw new IllegalArgumentException("Yuri DeepSeek Free dùng model cố định");
  if(!validEndpoint(endpoint))throw new IllegalArgumentException("Chỉ cho phép HTTPS hoặc localhost; không chứa thông tin đăng nhập trong URL");
  SharedPreferences saved=c.getSharedPreferences(PREF,0);if(!clear&&!saved.getString(provider+".keys","").isEmpty()&&!sameOrigin(saved.getString(provider+".endpoint",defaultEndpoint(provider)),endpoint)&&(rawKeys==null||rawKeys.trim().isEmpty()))throw new IllegalArgumentException("Đổi nhà cung cấp cần nhập lại API key");SharedPreferences.Editor e=saved.edit().putString(provider+".endpoint",endpoint.trim()).putString(provider+".model",model.trim());
  if(clear)e.remove(provider+".keys");else if(rawKeys!=null&&!rawKeys.trim().isEmpty()){List<String> keys=parseKeys(rawKeys);if(keys.isEmpty())throw new IllegalArgumentException("Không có API key hợp lệ");Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");cipher.init(Cipher.ENCRYPT_MODE,secret());String encoded=Base64.encodeToString(cipher.getIV(),Base64.NO_WRAP)+":"+Base64.encodeToString(cipher.doFinal(new JSONArray(keys).toString().getBytes(StandardCharsets.UTF_8)),Base64.NO_WRAP);e.putString(provider+".keys",encoded);}
  if(!e.commit())throw new IOException("Không lưu được cấu hình");synchronized(ModelSettings.class){profiles.remove(provider);pools.remove(provider);}
 }
 private static synchronized SecretKey secret()throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore");ks.load(null);if(ks.containsAlias(ALIAS))return (SecretKey)ks.getKey(ALIAS,null);
  KeyGenerator kg=KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore");kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build());return kg.generateKey();
 }
 private static final class IOException extends java.io.IOException{IOException(String message){super(message);}}
}
