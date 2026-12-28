package yuri.vnsvault.vn;
import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import android.os.*;import android.database.Cursor;import java.io.*;import java.util.*;import java.util.zip.*;import org.json.*;

/** Signature-only EasyRPG companion broker. Never exposes original game files or API keys. */
public final class EasyNativeBridge extends ContentProvider {
 static final String PACKAGE="yuri.vnsvault.easyrpg",PERMISSION="yuri.vnsvault.permission.EASYRPG_BRIDGE";
 static final String AUTHORITY="yuri.vnsvault.easyrpg.bridge";
 static final Map<String,LiveTranslationSession> sessions=new HashMap<>();
 static String pref(String id){return id+"-token";}
 static boolean requested(SharedPreferences p,String id){return p.getBoolean(id+"-easy-live",false);}
 static boolean consent(SharedPreferences p,String id,String choice){return !yuri.vnsvault.shared.LiveChoices.online(choice)||choice.equals(p.getString(id+"-easy-approved",""));}
 static boolean approved(Context c,Game g,String token,String source,String target,String choice){
  SharedPreferences p=c.getSharedPreferences("translation",0),state=config(c);
  return token.equals(state.getString(pref(g.id),""))&&state.getBoolean(g.id+"-live",false)
   &&choice.equals(state.getString(g.id+"-choice",""))&&choice.equals(ModelSettings.gameChoice(c,g))
   &&source.equals(AssistConfig.source(c,g))&&target.equals(AssistConfig.target(c,g))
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
  Context c=getContext();c.enforceCallingPermission(PERMISSION,"EasyRPG companion only");
  String pkg=getCallingPackage();if(!PACKAGE.equals(pkg)||c.getPackageManager().checkSignatures(c.getPackageName(),pkg)!=PackageManager.SIGNATURE_MATCH)throw new SecurityException("Companion signature required");
  UUID.fromString(token);if(!token.equals(config(c).getString(pref(id),"")))throw new SecurityException("Game session expired");
  Game g=authorized(c,id);PortableTranslation.checkPair(from,to);
  if(!from.equals(AssistConfig.source(c,g))||!to.equals(AssistConfig.target(c,g)))throw new IOException("Language pair changed");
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
    case "font":YuriFonts.Entry e=YuriFonts.byId(c,config(c).getString(g.id+"-font",""));f=YuriFonts.prepare(c,e==null?YuriFonts.BUILTIN[0]:e);break;
    default:throw new FileNotFoundException();
   }
   if(f!=null&&f.isFile())return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
  }catch(SecurityException ex){throw ex;}catch(Exception ignored){}
  throw new FileNotFoundException("EasyRPG session data unavailable");
 }
 @Override public Bundle call(String method,String id,Bundle extras){
  if(!"translate".equals(method))return super.call(method,id,extras);Bundle out=new Bundle();out.putBoolean("enabled",false);
  try{
   if(extras==null)throw new IOException("Missing request");
   String token=extras.getString("token",""),s=extras.getString("source",""),t=extras.getString("target","");
   Game g=checked(id,token,s,t);Context c=getContext();SharedPreferences p=c.getSharedPreferences("translation",0);
   String choice=config(c).getString(id+"-choice","");
   if(!yuri.vnsvault.shared.LiveChoices.valid(choice)||!approved(c,g,token,s,t,choice)){reset(id);return out;}
   ArrayList<String> texts=extras.getStringArrayList("texts");if(texts==null||texts.isEmpty()||texts.size()>12)throw new IOException("Invalid batch");
   JSONArray lines=new JSONArray();int length=0;for(String row:texts){if(row==null||row.length()>4096||(length+=row.length())>24000)throw new IOException("Invalid batch");if(TranslationCore.useful(row))lines.put(row);}
   if(lines.length()==0){out.putBoolean("enabled",true);out.putString("translations","{}");return out;}
   String provider=yuri.vnsvault.shared.LiveChoices.provider(choice),model=yuri.vnsvault.shared.LiveChoices.model(choice);
   LiveTranslationSession x;
   synchronized(sessions){
    x=sessions.get(id);
    if(x==null||!x.provider.equals(provider)||!x.model.equals(model)||!x.source.equals(s)||!x.target.equals(t)){
     if(x!=null)x.close();SharedPreferences opts=c.getSharedPreferences("translate_settings",0);
     File dict=TranslationLanguage.dictionary(c.getFilesDir(),g.id,s,t);
     x=new LiveTranslationSession(dict,s,t,provider,model,TranslationPrompt.combine(c,opts.getString(id+"-prompt","Xưng hô tự nhiên, giữ mã game.")),opts.getString(id+"-glossary",""));
     x.configureOffline(c);if(yuri.vnsvault.shared.LiveChoices.configuredService(provider))x.configurePaid(ModelSettings.get(c,provider));
     x.backupFile=AssistConfig.backupFile(c,g);sessions.put(id,x);
    }
   }
   if(!approved(c,g,token,s,t,choice)){reset(id);return out;}
   JSONObject response=x.translate(lines,values->{},()->!approved(c,g,token,s,t,choice));out.putBoolean("enabled",response.optBoolean("enabled")&&approved(c,g,token,s,t,choice));out.putString("translations",response.optJSONObject("translations")==null?"{}":response.optJSONObject("translations").toString());out.putString("error",response.optString("error"));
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
