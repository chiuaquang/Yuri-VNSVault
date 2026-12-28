package yuri.vnsvault.vn;
import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import java.io.*;import java.util.*;import java.util.zip.*;

/** Explicit native companion launcher. Only trusted signed APK is eligible. */
final class EasyRpgNative {
 static boolean installed(Context c){
  try{return c.getPackageManager().getApplicationInfo(EasyNativeBridge.PACKAGE,0).enabled&&c.getPackageManager().checkSignatures(c.getPackageName(),EasyNativeBridge.PACKAGE)==PackageManager.SIGNATURE_MATCH;}catch(Exception e){return false;}
 }
 static String documentId(String canonical)throws IOException{
  final String prefix="/storage/";
  if(!canonical.startsWith(prefix))throw new IOException("Cần thư mục game trong bộ nhớ chung");
  String p=canonical.substring(prefix.length()),volume;
  if(p.startsWith("emulated/0/")){volume="primary";p=p.substring("emulated/0/".length());}
  else{int slash=p.indexOf('/');if(slash<0)throw new IOException("Thư mục không hợp lệ");volume=p.substring(0,slash);p=p.substring(slash+1);if(!volume.matches("[A-Fa-f0-9]{4}-[A-Fa-f0-9]{4}"))throw new IOException("Thẻ nhớ không hỗ trợ");}
  for(String part:p.split("/",-1))if(part.isEmpty()||part.equals(".")||part.equals("..")||part.contains("\\")||part.equalsIgnoreCase("Android"))throw new IOException("Đường dẫn không hợp lệ");
  return volume+":"+p;
 }
 static Intent prepare(Context c,Game g,boolean skipLive)throws Exception{
  if(!installed(c)||!g.engine.equals("RPG Maker 2000/2003"))throw new IOException("Plugin EasyRPG chưa được xác minh");
  EasyRpgFileIndex.checkProject(g.root());
  String doc=documentId(g.root().getCanonicalPath()),token=UUID.randomUUID().toString();
  String from=AssistConfig.source(c,g),to=AssistConfig.target(c,g);AssistConfig.restoreForLaunch(c,g,from,to);
  SharedPreferences p=c.getSharedPreferences("translation",0);
  boolean translated=AssistConfig.translationEnabled(c,g,from,to);
  boolean live=!skipLive&&translated&&p.getBoolean(g.id+"-live",false)&&!p.getBoolean(g.id+"-dictionary-only",false);
  File dir=EasyNativeBridge.stage(c,g.id,token);if(!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Không tạo được dữ liệu runtime");
  String lang="";
  if(translated){Map<String,String> rows=WorkshopCache.readDictionary(TranslationLanguage.dictionary(c.getFilesDir(),g.id,from,to));
   if(!rows.isEmpty()||live){EasyRpgTranslation.Plan plan=new EasyRpgTranslation.Plan(g.root(),rows,to,null);plan.writeZip(new File(dir,"translation.zip"));lang=plan.lang;}}
  File saves=new File(c.getFilesDir(),"saves/"+g.id);
  long saveBytes=0;try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(new File(dir,"saves.zip")))){
   File[] files=saves.listFiles();if(files!=null)for(File file:files){if(!file.isFile()||java.nio.file.Files.isSymbolicLink(file.toPath())||!file.getName().matches("(?i)Save[0-9]{1,4}\\.lsd")||file.length()>32*1024*1024)continue;
    saveBytes+=file.length();if(saveBytes>64L*1024*1024)throw new IOException("Gói lưu game quá lớn");zip.putNextEntry(new ZipEntry(file.getName()));try(InputStream in=new FileInputStream(file)){FilesUtil.copy(in,zip);}zip.closeEntry();}
  }
  EasyNativeBridge.reset(g.id);if(!EasyNativeBridge.config(c).edit().putString(EasyNativeBridge.pref(g.id),token).commit())throw new IOException("Không lưu được phiên runtime");
  return new Intent().setClassName(EasyNativeBridge.PACKAGE,"org.easyrpg.player.player.YuriLaunchActivity").putExtra("GAME_ID",g.id).putExtra("DOCUMENT_ID",doc).putExtra("SESSION_TOKEN",token).putExtra("SOURCE_LANG",from).putExtra("TARGET_LANG",to).putExtra("LANGUAGE_ID",lang).putExtra("LIVE",live);
 }
}
