package yuri.vnsvault.vn;
import android.app.Activity;import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import java.io.*;import java.util.*;import org.json.*;
/** The native companion uses a process/package separate from mkxp/ONS SDL2. */
final class RenpyNative {
 static final String PACKAGE="yuri.vnsvault.renpy", PERMISSION="yuri.vnsvault.permission.RENPY_BRIDGE";
 static final String DOWNLOAD="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest";
 static boolean installed(Context c){try{return c.getPackageManager().getApplicationInfo(PACKAGE,0).enabled&&c.getPackageManager().checkSignatures(c.getPackageName(),PACKAGE)==PackageManager.SIGNATURE_MATCH;}catch(Exception e){return false;}}
 static String installedVersion(Context c){if(!installed(c))return "";try{return c.getPackageManager().getPackageInfo(PACKAGE,0).versionName;}catch(Exception ignored){return "";}}
 static String runtimeOverride(Context c,Game g){return yuri.vnsvault.shared.RenpyRuntimeVersion.override(c.getSharedPreferences("renpy_runtime",0).getString(g.id,""));}
 static void setRuntimeOverride(Context c,Game g,String version){String selected=yuri.vnsvault.shared.RenpyRuntimeVersion.override(version);SharedPreferences.Editor e=c.getSharedPreferences("renpy_runtime",0).edit();if(selected.isEmpty())e.remove(g.id);else e.putString(g.id,selected);e.apply();}
 static final class RuntimeInfo{
  final String engine,script,override,selected,auto;final boolean compatibilityFallback;final int family;
  RuntimeInfo(Context c,Game g){engine=yuri.vnsvault.shared.RenpyRuntimeVersion.engineVersion(g.root());script=yuri.vnsvault.shared.RenpyRuntimeVersion.scriptVersion(g.root());override=runtimeOverride(c,g);family=engine.isEmpty()&&script.isEmpty()?yuri.vnsvault.shared.RenpyRuntimeVersion.pythonFamily(g.root()):0;auto=yuri.vnsvault.shared.RenpyRuntimeVersion.autoVersion(g.root(),engine,script);compatibilityFallback=yuri.vnsvault.shared.RenpyRuntimeVersion.isCompatibilityFallback(engine,script);selected=override.isEmpty()?auto:override;}
  String detected(){return engine.isEmpty()?script:engine;}
  String autoLabel(){return "Tự nhận diện"+(auto==null?" (chưa xác định)":" · "+auto+(compatibilityFallback?" (tương thích "+detected()+")":family!=0?" (theo họ Python "+(family==7?"2":"3")+")":""));}
  String summary(){return override.isEmpty()?autoLabel():"Đã chọn thủ công · Ren’Py "+selected;}
  String detail(){String out="Engine trong game: "+(engine.isEmpty()?"Không có thông tin":engine)+"\nPhiên bản script: "+(script.isEmpty()?"Không có thông tin":script)+"\nRuntime dùng: "+(selected==null?"Chưa xác định":selected);if(!engine.isEmpty()&&!script.isEmpty()&&!engine.equals(script))out+="\nỨng dụng ưu tiên engine đi kèm thay vì phiên bản script cũ.";if(override.isEmpty()&&family!=0)out+="\nChưa có phiên bản chính xác; chọn runtime cùng họ Python để thử.";if(override.isEmpty()&&compatibilityFallback)out+="\nKhông có đúng bản engine; sử dụng runtime cùng nhánh tương thích. Khả năng chạy tùy từng game.";return out;}

 }
 static boolean shared(File f){try{String p=f.getCanonicalPath();return (p.startsWith("/storage/")||p.startsWith("/mnt/media_rw/")||p.startsWith("/sdcard/"))&&!p.contains("/Android/data/")&&!p.contains("/Android/obb/");}catch(IOException e){return false;}}
 static String liveChoice(Context c,Game g){return ModelSettings.gameChoice(c,g);}
 /** Called on the launch worker before starting the signed companion.
  * Restore only the selected pair. Existing private edits remain authoritative. */
 static final class LaunchState {
  final String source,target,uri;final boolean enabled,only,hasPref;
  LaunchState(String s,String t,String u,boolean on,boolean d,boolean h){source=s;target=t;uri=u;enabled=on;only=d;hasPref=h;}
 }
 static LaunchState prepareLaunchState(Context c,Game g)throws Exception{
  String source=AssistConfig.source(c,g),target=AssistConfig.target(c,g);
  AssistConfig.restoreForLaunch(c,g,source,target);
  File dictionary=TranslationLanguage.dictionary(c.getFilesDir(),g.id,source,target);
  if(!dictionary.isFile()){
   // A companion from an older version may have translated locally before
   // the main app persisted a copy. Read its cache, not a model/API.
   mergeCached(c,g,source,target);
   if(!dictionary.isFile()&&"vi".equals(target)&&new File(g.root(),"game/tl/vietnamese").isDirectory()){
    try{Map<String,String> nativeRows=RenpyLocalization.readVietnamese(g,source);if(!nativeRows.isEmpty())ManualDictionary.mergeMissing(dictionary,nativeRows);}catch(Exception ignored){}
   }
  }
  if("vi".equals(target))RenpyLocalization.reconcileBeforeLaunch(g,dictionary,source);
  SharedPreferences p=c.getSharedPreferences("translation",0);
  boolean saved=dictionary.isFile()&&dictionary.length()>2,explicit=p.contains(g.id),enabled=explicit?p.getBoolean(g.id,false):saved;
  // Inferred enablement with an existing dictionary must never start a paid
  // or offline model for missing text without an explicit live preference.
  boolean only=p.getBoolean(g.id+"-dictionary-only",!explicit&&saved);
  return new LaunchState(source,target,saved?"content://yuri.vnsvault.renpy.dictionary/"+g.id+"/"+source+"/"+target:null,enabled,only,explicit||saved);
 }
 static Intent prepareLaunch(Context c,Game g)throws Exception{
  LaunchState state=prepareLaunchState(c,g);SharedPreferences p=c.getSharedPreferences("translation",0);
  Intent i=new Intent().setClassName(PACKAGE,PACKAGE+".LaunchActivity").putExtra("GAME_PATH",g.path).putExtra("GAME_NAME",g.title).putExtra("GAME_ID",g.id).putExtra("RUNTIME_OVERRIDE",runtimeOverride(c,g)).putExtra("SOURCE_LANG",state.source).putExtra("TARGET_LANG",state.target).putExtra("LIVE_CHOICE",liveChoice(c,g)).putExtra("USE_TRANSLATION",state.enabled).putExtra("DICTIONARY_ONLY",state.only).putExtra("HAS_TRANSLATION_PREF",state.hasPref).putExtra("USE_TRAINER",p.getBoolean(g.id+"-trainer",false)).putExtra("FONT_SCALE",Math.max(50,Math.min(150,p.getInt(g.id+"-renpy-font-scale",100))));
  if(state.uri!=null)i.putExtra("DICTIONARY_URI",state.uri);YuriFonts.Entry font=YuriFonts.selected(c,g);if(font!=null)i.putExtra("FONT_URI","content://yuri.vnsvault.renpy.dictionary/"+g.id+"/font").putExtra("FONT_ID",font.id).putExtra("FONT_LABEL",font.family);
  return i;
 }
 static synchronized int mergeCached(Context c,Game g){return mergeCached(c,g,AssistConfig.source(c,g),AssistConfig.target(c,g));}
 static synchronized int mergeCached(Context c,Game g,String source,String target){
  if(!installed(c))return 0;
  Uri u=Uri.parse("content://yuri.vnsvault.renpy.cache/"+g.id+"/"+source+"/"+target);
  try(InputStream in=c.getContentResolver().openInputStream(u);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   if(in==null)return 0;byte[] buf=new byte[65536];int n,total=0;while((n=in.read(buf))!=-1){total+=n;if(total>32*1024*1024)return 0;out.write(buf,0,n);}JSONObject incoming=new JSONObject(out.toString("UTF-8"));File dest=TranslationLanguage.dictionary(c.getFilesDir(),g.id,source,target);
   synchronized(ManualDictionary.class){
    Map<String,String> existing=ManualDictionary.read(dest);Map<String,String> added=new LinkedHashMap<>();Iterator<String> keys=incoming.keys();
    while(keys.hasNext()){String k=keys.next(),v=incoming.optString(k,"");if(!k.isEmpty()&&!v.isEmpty()&&!k.equals(v)&&!existing.containsKey(k)&&TranslationCore.valid(k,v))added.put(k,v);}
    if(added.isEmpty())return 0;Map<String,String> merged=ManualDictionary.mergeMissing(dest,added);if(source.equals(AssistConfig.source(c,g))&&target.equals(AssistConfig.target(c,g)))try{AssistConfig.mirrorDictionary(c,g);}catch(Exception ignored){}
    if("vi".equals(target)&&source.equals(AssistConfig.source(c,g))&&target.equals(AssistConfig.target(c,g)))try{RenpyLocalization.schedule(c,g,merged,source);}catch(Exception ignored){}return added.size();
   }
  }catch(Exception ignored){}return 0;
 }
 static void live2dSettings(Activity c){c.startActivity(new Intent().setClassName(PACKAGE,PACKAGE+".CubismCoreActivity"));}
 static void download(Activity c){c.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(DOWNLOAD)));}
 /** Copy a private managed game into the shared Games folder only after the owner's explicit selection. */
 static void copyTree(File root,File dir,File dest,int depth)throws IOException{
  ImportProgress.check();if(depth>60)throw new IOException("Thư mục quá sâu");
  File canonical=dir.getCanonicalFile();if(!canonical.equals(root)&&!canonical.getPath().startsWith(root.getPath()+File.separator))throw new IOException("Liên kết tệp nằm ngoài game");
  if(canonical.isDirectory()){if(!dest.mkdirs()&&!dest.isDirectory())throw new IOException("Không tạo được thư mục");File[] a=canonical.listFiles();if(a==null)throw new IOException("Không đọc được thư mục game");for(File f:a)copyTree(root,f,new File(dest,f.getName()),depth+1);}
  else if(canonical.isFile()){ImportProgress.file(canonical.getName());try(InputStream in=new FileInputStream(canonical);OutputStream out=new FileOutputStream(dest)){FilesUtil.copy(in,out);}}
 }
}
