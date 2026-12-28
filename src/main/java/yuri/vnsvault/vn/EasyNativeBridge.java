package yuri.vnsvault.vn;
import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import android.os.*;import android.database.Cursor;import java.io.*;import java.util.*;import java.util.zip.*;import org.json.*;

/** Same-UID EasyRPG process broker. Never exposes original game files or API keys. */
public final class EasyNativeBridge extends ContentProvider {
 static final String PACKAGE="yuri.vnsvault.vn",PERMISSION="yuri.vnsvault.permission.EASYRPG_BRIDGE";
 static final String AUTHORITY="yuri.vnsvault.easyrpg.bridge";
 static final Map<String,LiveTranslationSession> sessions=new HashMap<>();
 static String pref(String id){return id+"-token";}
 static boolean requested(SharedPreferences p,String id){return p.getBoolean(id+"-easy-live",false);}
 static boolean consent(SharedPreferences p,String id,String choice){return !yuri.vnsvault.shared.LiveChoices.online(choice)||choice.equals(p.getString(id+"-easy-approved",""));}
 static boolean approved(Context c,Game g,String token,String source,String target,String choice,long revision){
  SharedPreferences p=c.getSharedPreferences("translation",0),state=config(c);
  return yuri.vnsvault.shared.LiveChoices.valid(choice)&&token.equals(state.getString(pref(g.id),""))&&state.getBoolean(g.id+"-live",false)&&revision==state.getLong(g.id+"-revision",0)
   &&choice.equals(state.getString(g.id+"-choice",""))&&choice.equals(ModelSettings.gameChoice(c,g))
   &&source.equals(state.getString(g.id+"-source",AssistConfig.source(c,g)))&&target.equals(state.getString(g.id+"-target",AssistConfig.target(c,g)))
   &&state.getString(g.id+"-next-source",source).equals(AssistConfig.source(c,g))&&state.getString(g.id+"-next-target",target).equals(AssistConfig.target(c,g))
   &&AssistConfig.translationEnabled(c,g,source,target)&&requested(p,g.id)&&consent(p,g.id,choice)
   &&!p.getBoolean(g.id+"-dictionary-only",false)&&!source.equals(target);
 }
 static android.content.SharedPreferences config(Context c){return c.getSharedPreferences("easy_native",0);}
 static File stage(Context c,String id,String token){return new File(c.getCacheDir(),"easy-native/"+id+"/"+token);}
 static Game authorized(Context c,String id)throws Exception{
  UUID.fromString(id);JSONArray games=new JSONArray(c.getSharedPreferences("library",0).getString("games","[]"));
  for(int n=0;n<games.length();n++){Game g=new Game(games.getJSONObject(n));if(id.equals(g.id)&&g.engine.equals("RPG Maker 2000/2003"))return g;}
  throw new FileNotFoundException("Game unavailable");
 }
 Game checked(String id,String token,String from,String to)throws Exception{
  Context c=getContext();if(Binder.getCallingUid()!=android.os.Process.myUid())throw new SecurityException("EasyRPG same UID required");
  UUID.fromString(token);if(!token.equals(config(c).getString(pref(id),"")))throw new SecurityException("Game session expired");
  Game g=authorized(c,id);PortableTranslation.checkPair(from,to);SharedPreferences state=config(c);
  if(!from.equals(state.getString(id+"-source",AssistConfig.source(c,g)))||!to.equals(state.getString(id+"-target",AssistConfig.target(c,g))))throw new IOException("Language pair changed");
  return g;
 }
 @Override public boolean onCreate(){return true;}
 @Override public ParcelFileDescriptor openFile(Uri uri,String mode)throws FileNotFoundException{
  List<String> p=uri.getPathSegments();if(!"r".equals(mode)||p.size()!=5)throw new FileNotFoundException();
  try{Game g=checked(p.get(1),p.get(2),p.get(3),p.get(4));Context c=getContext();File f;
   switch(p.get(0)){
    case "dictionary":f=TranslationLanguage.dictionary(c.getFilesDir(),g.id,p.get(3),p.get(4));break;
    case "po":f=new File(stage(c,g.id,p.get(2)),"translation.zip");break;
    case "saves":f=new File(stage(c,g.id,p.get(2)),"saves.zip");break;
    case "font":String font=config(c).getString(g.id+"-font","");if("__game__".equals(font))throw new FileNotFoundException();YuriFonts.Entry e=YuriFonts.byId(c,font);f=YuriFonts.prepare(c,e==null?YuriFonts.BUILTIN[0]:e);break;
    default:throw new FileNotFoundException();
   }
   if(f!=null&&f.isFile())return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
  }catch(SecurityException ex){throw ex;}catch(Exception ignored){}
  throw new FileNotFoundException("EasyRPG session data unavailable");
 }
 private Game settingsGame(String id,Bundle extras)throws Exception{
  Context c=getContext();if(Binder.getCallingUid()!=android.os.Process.myUid())throw new SecurityException("EasyRPG same UID required");
  if(extras==null)throw new IOException("Missing session");String token=extras.getString("token","");UUID.fromString(token);
  if(!token.equals(config(c).getString(pref(id),"")))throw new SecurityException("Game session expired");
  return authorized(c,id);
 }
 private Bundle settings(Game g)throws Exception{
  Context c=getContext();SharedPreferences state=config(c),p=c.getSharedPreferences("translation",0);String id=g.id;
  Bundle out=new Bundle();out.putBoolean("ok",true);
  out.putString("source",state.getString(id+"-source",AssistConfig.source(c,g)));out.putString("target",state.getString(id+"-target",AssistConfig.target(c,g)));
  out.putString("nextSource",AssistConfig.source(c,g));out.putString("nextTarget",AssistConfig.target(c,g));
  out.putString("choice",state.getString(id+"-choice",ModelSettings.gameChoice(c,g)));out.putBoolean("live",state.getBoolean(id+"-live",false));
  out.putBoolean("display",state.getBoolean(id+"-display",AssistConfig.translationEnabled(c,g)));out.putBoolean("po",state.getBoolean(id+"-po",false));
  out.putBoolean("wrap",p.getBoolean(id+"-wrap",true));out.putString("font",state.getString(id+"-font",YuriFonts.SANS));out.putInt("fontSize",p.getInt(id+"-easy-font-size",12));
  out.putLong("revision",state.getLong(id+"-revision",0));
  ArrayList<String> sourceCodes=new ArrayList<>(),sourceLabels=new ArrayList<>();sourceCodes.add("auto");sourceLabels.add("Tự nhận diện");
  sourceCodes.addAll(Arrays.asList(TranslationLanguage.CODES));sourceLabels.addAll(Arrays.asList(TranslationLanguage.LABELS));
  out.putStringArrayList("sourceCodes",sourceCodes);out.putStringArrayList("sourceLabels",sourceLabels);
  out.putStringArrayList("targetCodes",new ArrayList<>(Arrays.asList(TranslationLanguage.CODES)));out.putStringArrayList("targetLabels",new ArrayList<>(Arrays.asList(TranslationLanguage.LABELS)));
  out.putStringArrayList("modelCodes",new ArrayList<>(Arrays.asList(yuri.vnsvault.shared.LiveChoices.IDS)));out.putStringArrayList("modelLabels",new ArrayList<>(Arrays.asList(yuri.vnsvault.shared.LiveChoices.LABELS)));
  ArrayList<String> ids=new ArrayList<>(),names=new ArrayList<>();ids.add("__game__");names.add("Font gốc của game (có thể thiếu dấu Việt)");
  for(YuriFonts.Entry entry:YuriFonts.entries(c)){if(ids.size()>=101)break;ids.add(entry.id);names.add(entry.label());}
  String selected=state.getString(id+"-font",YuriFonts.SANS);if(!ids.contains(selected)){YuriFonts.Entry entry=YuriFonts.byId(c,selected);if(entry!=null){ids.add(entry.id);names.add(entry.label());}}
  out.putStringArrayList("fontCodes",ids);out.putStringArrayList("fontLabels",names);return out;
 }
 private Bundle applySettings(Game g,Bundle in)throws Exception{
  Context c=getContext();String id=g.id;SharedPreferences p=c.getSharedPreferences("translation",0),state=config(c);
  String token=in.getString("token",""),source=state.getString(id+"-source",AssistConfig.source(c,g)),target=state.getString(id+"-target",AssistConfig.target(c,g));
  String nextSource=in.getString("nextSource",""),nextTarget=in.getString("nextTarget",""),choice=in.getString("choice","");
  PortableTranslation.checkPair(source,target);PortableTranslation.checkPair(nextSource,nextTarget);
  // Without a launch-time native PO, raw event text has not been rewritten;
  // changing dictionary/model pair only affects future rendered dialogue.
  if(!state.getBoolean(id+"-po",false)){source=nextSource;target=nextTarget;}
  if(!yuri.vnsvault.shared.LiveChoices.valid(choice))throw new IOException("Model không hợp lệ");
  long expected=in.getLong("revision",-1),revision=state.getLong(id+"-revision",0);if(expected!=revision)throw new IOException("Cấu hình đã đổi; hãy mở bảng lại");
  boolean display=in.getBoolean("display",false),live=in.getBoolean("live",false)&&display,wrap=in.getBoolean("wrap",true);
  boolean online=yuri.vnsvault.shared.LiveChoices.online(choice);
  if(live&&online&&!choice.equals(in.getString("approvedChoice","")))throw new SecurityException("Missing online consent");
  if(live&&"mlkit".equals(choice)&&(!TranslationLanguage.mlKitCompatible(source,target)||!TranslationLanguage.mlKitCompatible(nextSource,nextTarget)))throw new IOException("Cặp ngôn ngữ không hỗ trợ ML Kit");
  if(live&&yuri.vnsvault.shared.LiveChoices.localModel(choice)&&(!OfflineModels.supported(OfflineModels.get(choice),source,target)||!OfflineModels.supported(OfflineModels.get(choice),nextSource,nextTarget)))throw new IOException("Cặp ngôn ngữ không hỗ trợ model GGUF");
  String font=in.getString("font","");int size=in.getInt("fontSize",12);if(size<10||size>14)throw new IOException("Cỡ chữ ngoài phạm vi");
  String fontPath="__game__";
  if(!"__game__".equals(font)){YuriFonts.Entry entry=YuriFonts.byId(c,font);if(entry==null)throw new IOException("Font không còn trong thư viện");File file=YuriFonts.prepare(c,entry);if(!file.isFile())throw new IOException("Không đọc được font");fontPath=file.getCanonicalPath();}
  // Invalidate old requests before cancelling their model transport.
  if(!state.edit().putLong(id+"-revision",revision+1).putBoolean(id+"-live",false).commit())throw new IOException("Không dừng được phiên dịch cũ");
  reset(id);
  ModelSettings.setGameChoice(c,g,choice);
  SharedPreferences.Editor prefs=p.edit().putBoolean(id,display).putBoolean(id+"-easy-live",live).putBoolean(id+"-dictionary-only",!live)
    .putBoolean(id+"-wrap",wrap).putString(id+"-source-lang",nextSource).putString(id+"-target-lang",nextTarget).putInt(id+"-easy-font-size",size).putBoolean(id+"-easy-font-original","__game__".equals(font));
  if(live&&online)prefs.putString(id+"-easy-approved",choice);else prefs.remove(id+"-easy-approved");
  if("__game__".equals(font))prefs.remove(id+YuriFonts.KEY).remove(id+"-family");else prefs.putString(id+YuriFonts.KEY,font);
  if(!prefs.commit())throw new IOException("Không lưu được cài đặt");
  if(!token.equals(state.getString(pref(id),"")))throw new SecurityException("Game session expired");
  if(!state.edit().putLong(id+"-revision",revision+1).putString(id+"-source",source).putString(id+"-target",target).putString(id+"-next-source",nextSource).putString(id+"-next-target",nextTarget)
      .putString(id+"-choice",choice).putString(id+"-font",font).putBoolean(id+"-display",display).putBoolean(id+"-live",live).commit())throw new IOException("Không lưu được phiên dịch");
  Bundle out=settings(g);out.putString("fontPath",fontPath);return out;
 }
 @Override public Bundle call(String method,String id,Bundle extras){
  if("diagnostic".equals(method)){
   Bundle out=new Bundle();try{Game g=settingsGame(id,extras);
    out.putBoolean("ok",EasyRpgDiagnostics.fromNative(getContext(),g.id,extras.getString("token",""),extras.getString("event",""),extras.getInt("status",0),Binder.getCallingPid()));
   }catch(Exception ignored){out.putBoolean("ok",false);}return out;
  }
  if("settings".equals(method)||"applySettings".equals(method)){
   try{synchronized(EasyNativeBridge.class){Game g=settingsGame(id,extras);return "settings".equals(method)?settings(g):applySettings(g,extras);}}
   catch(Exception e){Bundle out=new Bundle();out.putString("error",e instanceof SecurityException?"Phiên hoặc quyền dịch không hợp lệ":ProviderFailure.reason(e));return out;}
  }
  if(!"translate".equals(method))return super.call(method,id,extras);Bundle out=new Bundle();out.putBoolean("enabled",false);
  try{
   if(extras==null)throw new IOException("Missing request");
   String token=extras.getString("token",""),s=extras.getString("source",""),t=extras.getString("target","");
   Game g=checked(id,token,s,t);Context c=getContext();SharedPreferences p=c.getSharedPreferences("translation",0);
   String choice=config(c).getString(id+"-choice","");long revision=extras.getLong("revision",0);
   if(!yuri.vnsvault.shared.LiveChoices.valid(choice)||!approved(c,g,token,s,t,choice,revision))return out;
   ArrayList<String> texts=extras.getStringArrayList("texts");if(texts==null||texts.isEmpty()||texts.size()>12)throw new IOException("Invalid batch");
   JSONArray lines=new JSONArray();int length=0;for(String row:texts){if(row==null||row.length()>4096||(length+=row.length())>24000)throw new IOException("Invalid batch");if(TranslationCore.useful(row))lines.put(row);}
   if(lines.length()==0){out.putBoolean("enabled",true);out.putString("translations","{}");return out;}
   String provider=yuri.vnsvault.shared.LiveChoices.provider(choice),model=yuri.vnsvault.shared.LiveChoices.model(choice);
   LiveTranslationSession x;
   synchronized(sessions){
    if(!approved(c,g,token,s,t,choice,revision))return out;
    x=sessions.get(id);
    if(x==null||!x.provider.equals(provider)||!x.model.equals(model)||!x.source.equals(s)||!x.target.equals(t)){
     if(x!=null)x.close();SharedPreferences opts=c.getSharedPreferences("translate_settings",0);
     File dict=TranslationLanguage.dictionary(c.getFilesDir(),g.id,s,t);
     x=new LiveTranslationSession(dict,s,t,provider,model,TranslationPrompt.combine(c,opts.getString(id+"-prompt","Xưng hô tự nhiên, giữ mã game.")),opts.getString(id+"-glossary",""));
     x.configureOffline(c);if(yuri.vnsvault.shared.LiveChoices.configuredService(provider))x.configurePaid(ModelSettings.get(c,provider));
     File downloads=null;try{downloads=android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);}catch(RuntimeException ignored){}
     x.configureNativePatch(g,downloads);sessions.put(id,x);
    }
   }
   if(!approved(c,g,token,s,t,choice,revision))return out;
   JSONObject response=x.translate(lines,values->{},()->!approved(c,g,token,s,t,choice,revision));out.putBoolean("enabled",response.optBoolean("enabled")&&approved(c,g,token,s,t,choice,revision));out.putString("translations",response.optJSONObject("translations")==null?"{}":response.optJSONObject("translations").toString());out.putString("error",response.optString("error"));
  }catch(SecurityException ex){throw ex;}catch(Exception e){out.putString("error",ProviderFailure.reason(e));}
  return out;
 }
 static void reset(String id){synchronized(sessions){LiveTranslationSession old=sessions.remove(id);if(old!=null)try{old.close();}catch(Exception ignored){}}}
 @Override public String getType(Uri u){return "application/octet-stream";}
 @Override public Cursor query(Uri u,String[] p,String s,String[] a,String o){return null;}
 @Override public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 @Override public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
 @Override public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
}
