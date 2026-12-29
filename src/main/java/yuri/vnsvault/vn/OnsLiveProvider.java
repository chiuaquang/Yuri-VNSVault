package yuri.vnsvault.vn;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.io.*;
import java.util.*;
import org.json.*;
import yuri.vnsvault.shared.LiveChoices;

/** The ONS interpreter lives in :ons, but dictionary writes and provider
 * reservations must stay in the main process with workshop/auto translation. */
public final class OnsLiveProvider extends ContentProvider {
 private static final Map<String,Session> sessions=new LinkedHashMap<>();
 private static final class Session {
  final String key,source,target,choice;final Game game;final LiveTranslationSession live;
  Session(Context c,Game game,String key,String source,String target,String choice)throws Exception{
   this.game=game;this.key=key;this.source=source;this.target=target;this.choice=choice;
   android.content.SharedPreferences p=c.getSharedPreferences("translate_settings",0);
   String provider=LiveChoices.provider(choice);
   live=new LiveTranslationSession(TranslationLanguage.dictionary(c.getFilesDir(),game.id,source,target),source,target,provider,LiveChoices.model(choice),TranslationPrompt.combine(c,p.getString(game.id+"-prompt","Xưng hô tự nhiên, giữ mã game.")),p.getString(game.id+"-glossary",""));
   boolean ready=false;
   try{
    live.configureOffline(c);
    if(LiveChoices.configuredService(provider))live.configurePaid(ModelSettings.get(c,provider));
    try{live.configureNativePatch(game,AssistConfig.downloads());}catch(Exception ignored){}
    ready=true;
   }finally{if(!ready)live.close();}
  }
 }
 @Override public boolean onCreate(){return true;}
 private Game game(String id)throws Exception{
  UUID.fromString(id);
  JSONArray library=new JSONArray(getContext().getSharedPreferences("library",0).getString("games","[]"));
  for(int i=0;i<library.length();i++){Game g=new Game(library.getJSONObject(i));if(g.id.equals(id)&&g.engine.equals("NScripter"))return g;}
  throw new IOException("Không tìm thấy game NScripter");
 }
 private static synchronized Session session(String id,String key){Session x=sessions.get(id);return x!=null&&x.key.equals(key)?x:null;}
 private static synchronized void put(Session x){
  Session old=sessions.put(x.game.id,x);if(old!=null)old.live.close();
  while(sessions.size()>3){Iterator<Session> it=sessions.values().iterator();Session next=it.next();it.remove();next.live.close();}
 }
 private static synchronized void close(String id,String key){
  Session x=session(id,key);if(x!=null){sessions.remove(id);x.live.close();}
 }
 private static boolean approved(Context c,Game g,String source,String target,String choice){
  SharedPreferences p=c.getSharedPreferences("translation",0);
  return source.equals(AssistConfig.source(c,g))&&target.equals(AssistConfig.target(c,g))&&choice.equals(ModelSettings.gameChoice(c,g))&&AssistConfig.translationEnabled(c,g,source,target)&&OnsLiveTranslation.requested(p,g.id)&&OnsLiveTranslation.consent(p,g.id,choice)&&!source.equals(target);
 }
 @Override public Bundle call(String method,String arg,Bundle extras){
  if(android.os.Binder.getCallingUid()!=android.os.Process.myUid())throw new SecurityException("Yuri only");
  Bundle out=new Bundle();
  try{
   if("close".equals(method)){UUID.fromString(arg);if(extras==null)throw new IOException("Thiếu phiên NScripter");String key=extras.getString("session","");UUID.fromString(key);close(arg,key);out.putBoolean("ok",true);return out;}
   Game g=game(arg);Context c=getContext();SharedPreferences p=c.getSharedPreferences("translation",0);
   if("prepare".equals(method)){
    String source=AssistConfig.source(c,g),target=AssistConfig.target(c,g),choice=ModelSettings.gameChoice(c,g);
    AssistConfig.restoreForLaunch(c,g,source,target);
    out.putString("source",source);out.putString("target",target);out.putString("choice",choice);
    out.putBoolean("translation",AssistConfig.translationEnabled(c,g,source,target));
    out.putBoolean("requested",OnsLiveTranslation.requested(p,g.id));
    out.putBoolean("approved",OnsLiveTranslation.consent(p,g.id,choice));
    out.putBoolean("ok",true);return out;
   }
   if(extras==null)throw new IOException("Thiếu phiên NScripter");
   String key=extras.getString("session","");UUID.fromString(key);
   if("open".equals(method)){
    String source=extras.getString("source",""),target=extras.getString("target",""),choice=extras.getString("choice","");
    if(!approved(c,g,source,target,choice))throw new IOException("Cặp ngôn ngữ / model chưa được bật hoặc xác nhận. Hãy mở lại game.");
    MlKitBridge.initialize(c);
    Session x=new Session(c,g,key,source,target,choice);put(x);out.putBoolean("ok",true);return out;
   }
   if(!"translate".equals(method))throw new IOException("Lệnh NScripter không hỗ trợ");
   Session x=session(g.id,key);
   if(x==null)throw new IOException("Phiên dịch NScripter đã đóng");
   if(!approved(c,g,x.source,x.target,x.choice)){
    close(g.id,key);out.putBoolean("stop",true);throw new IOException("Cấu hình dịch đã thay đổi, hãy mở lại game");
   }
   ArrayList<String> rows=extras.getStringArrayList("lines");if(rows==null||rows.isEmpty()||rows.size()>6)throw new IOException("Số câu NScripter không hợp lệ");
   int chars=0;JSONArray safe=new JSONArray();
   for(String row:rows){
    if(row==null||(chars+=row.length())>24000||!OnsScript.valid(row))throw new IOException("Văn bản NScripter không an toàn");
    safe.put(row);
   }
   JSONObject response=x.live.translate(safe,values->{},()->!approved(c,g,x.source,x.target,x.choice));
   JSONObject translations=response.optJSONObject("translations");
   out.putString("translations",translations==null?"{}":translations.toString());
   out.putString("error",response.optString("error",""));out.putBoolean("stop",!x.live.enabled);out.putBoolean("busy",response.optBoolean("busy"));out.putBoolean("ok",true);return out;
  }catch(SecurityException denied){throw denied;}catch(Exception e){out.putString("error",e.getMessage()!=null&&e instanceof IOException?ProviderFailure.safe(e.getMessage()):ProviderFailure.reason(ProviderFailure.unwrap(e)));return out;}
 }
 @Override public String getType(Uri u){return "application/json";}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
