package yuri.vnsvault.vn;
import android.app.Activity;import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import java.io.*;import java.util.*;import org.json.*;
/** The native companion uses a process/package separate from mkxp/ONS SDL2. */
final class RenpyNative {
 static final String PACKAGE="yuri.vnsvault.renpy", PERMISSION="yuri.vnsvault.permission.RENPY_BRIDGE";
 static final String DOWNLOAD="https://github.com/chiuaquang/Yuri-VNSVault/releases/latest";
 static boolean installed(Context c){try{return c.getPackageManager().getApplicationInfo(PACKAGE,0).enabled&&c.getPackageManager().checkSignatures(c.getPackageName(),PACKAGE)==PackageManager.SIGNATURE_MATCH;}catch(Exception e){return false;}}
 static boolean shared(File f){try{String p=f.getCanonicalPath();return (p.startsWith("/storage/")||p.startsWith("/mnt/media_rw/")||p.startsWith("/sdcard/"))&&!p.contains("/Android/data/")&&!p.contains("/Android/obb/");}catch(IOException e){return false;}}
 static String liveChoice(Context c,Game g){return yuri.vnsvault.shared.LiveChoices.normalize(c.getSharedPreferences("translation",0).getString(g.id+"-renpy-live-choice",ModelSettings.defaultChoice(c,true)));}
 static void launch(Activity c,Game g){
  Intent i=new Intent().setClassName(PACKAGE,PACKAGE+".LaunchActivity").putExtra("GAME_PATH",g.path).putExtra("GAME_NAME",g.title).putExtra("GAME_ID",g.id).putExtra("SOURCE_LANG",AssistConfig.source(c,g)).putExtra("TARGET_LANG",AssistConfig.target(c,g)).putExtra("LIVE_CHOICE",liveChoice(c,g)).putExtra("USE_TRANSLATION",c.getSharedPreferences("translation",0).getBoolean(g.id,false)).putExtra("HAS_TRANSLATION_PREF",c.getSharedPreferences("translation",0).contains(g.id)).putExtra("USE_TRAINER",c.getSharedPreferences("translation",0).getBoolean(g.id+"-trainer",false));
  if(AssistConfig.dictionaryFile(c,g).isFile())i.putExtra("DICTIONARY_URI","content://yuri.vnsvault.renpy.dictionary/"+g.id);
  c.startActivity(i);
 }
 static synchronized int mergeCached(Context c,Game g){
  if(!installed(c))return 0;
  String source=AssistConfig.source(c,g),target=AssistConfig.target(c,g);Uri u=Uri.parse("content://yuri.vnsvault.renpy.cache/"+g.id+"/"+source+"/"+target);
  try(InputStream in=c.getContentResolver().openInputStream(u);ByteArrayOutputStream out=new ByteArrayOutputStream()){
   if(in==null)return 0;byte[] buf=new byte[65536];int n,total=0;while((n=in.read(buf))!=-1){total+=n;if(total>32*1024*1024)return 0;out.write(buf,0,n);}JSONObject incoming=new JSONObject(out.toString("UTF-8"));File dest=AssistConfig.dictionaryFile(c,g);
   for(int attempt=0;attempt<2;attempt++){
    long modified=dest.lastModified();JSONObject existing=dest.isFile()?new JSONObject(TranslationCore.read(dest)):new JSONObject();int added=0;Iterator<String> keys=incoming.keys();
    while(keys.hasNext()){String k=keys.next(),v=incoming.optString(k,"");if(!k.isEmpty()&&!v.isEmpty()&&!k.equals(v)&&!existing.has(k)&&TranslationCore.valid(k,v)){existing.put(k,v);added++;}}
    if(added==0)return 0;if(dest.lastModified()!=modified)continue;dest.getParentFile().mkdirs();File temp=new File(dest.getPath()+".native-"+UUID.randomUUID()+".tmp");
    try(FileOutputStream write=new FileOutputStream(temp)){write.write(existing.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));write.getFD().sync();}
    if(dest.lastModified()!=modified){temp.delete();continue;}if(!temp.renameTo(dest)){temp.delete();return 0;}try{AssistConfig.mirrorDictionary(c,g);}catch(Exception ignored){}if("en".equals(source)&&"vi".equals(target))try{Map<String,String> dict=new LinkedHashMap<>();Iterator<String> it=existing.keys();while(it.hasNext()){String k=it.next();dict.put(k,existing.optString(k));}RenpyLocalization.write(g,dict);}catch(Exception ignored){}return added;
   }
  }catch(Exception ignored){}return 0;
 }
 static void download(Activity c){c.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(DOWNLOAD)));}
 /** Copy a private managed game into the shared Games folder only after the owner's explicit selection. */
 static void copyTree(File root,File dir,File dest,int depth)throws IOException{
  ImportProgress.check();if(depth>60)throw new IOException("Thư mục quá sâu");
  File canonical=dir.getCanonicalFile();if(!canonical.equals(root)&&!canonical.getPath().startsWith(root.getPath()+File.separator))throw new IOException("Liên kết tệp nằm ngoài game");
  if(canonical.isDirectory()){if(!dest.mkdirs()&&!dest.isDirectory())throw new IOException("Không tạo được thư mục");File[] a=canonical.listFiles();if(a==null)throw new IOException("Không đọc được thư mục game");for(File f:a)copyTree(root,f,new File(dest,f.getName()),depth+1);}
  else if(canonical.isFile()){ImportProgress.file(canonical.getName());try(InputStream in=new FileInputStream(canonical);OutputStream out=new FileOutputStream(dest)){FilesUtil.copy(in,out);}}
 }
}
