package yuri.vnsvault.vn;
import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import java.io.*;import java.util.*;import java.util.zip.*;

/** Embedded EasyRPG launcher inside Yuri VNSVault. Launches only an Activity in the current APK and requires the private SDL3/player native libraries. The legacy v0.2.53 identifier below is used solely to migrate existing save data from an already-installed, identically signed old version; it is never launched, installed, downloaded or required. */
final class EasyRpgNative {
 static final String ACTIVITY="org.easyrpg.player.player.YuriLaunchActivity";
 static final String SAVES="content://yuri.vnsvault.vn.easyrpg.saves";
 static final String OLD_PACKAGE="yuri.vnsvault.easyrpg",OLD_SAVES="content://yuri.vnsvault.easyrpg.saves";
 static boolean installed(Context c){
  try{
   Intent launch=new Intent().setClassName(c.getPackageName(),ACTIVITY);
   File nativeDir=new File(c.getApplicationInfo().nativeLibraryDir);
   return launch.resolveActivity(c.getPackageManager())!=null&&new File(nativeDir,"libeasyrpg_android.so").isFile()&&new File(nativeDir,"libSDL3.so").isFile();
  }catch(Exception e){return false;}
 }
 static boolean hasLegacySaveProvider(Context c){
  try{return "0.2.53".equals(c.getPackageManager().getPackageInfo(OLD_PACKAGE,0).versionName)&&c.getPackageManager().checkSignatures(c.getPackageName(),OLD_PACKAGE)==PackageManager.SIGNATURE_MATCH;}catch(Exception e){return false;}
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
 static boolean saveSlot(String name){return name!=null&&name.matches("(?i)Save[0-9]{1,4}\\.lsd");}
 static String digest(InputStream source)throws Exception{
  java.security.MessageDigest digest=java.security.MessageDigest.getInstance("SHA-256");byte[] b=new byte[65536];int n;long count=0;
  while((n=source.read(b))!=-1){count+=n;if(count>32L*1024*1024)throw new IOException("Save too large");digest.update(b,0,n);}
  StringBuilder out=new StringBuilder();for(byte x:digest.digest())out.append(String.format(java.util.Locale.ROOT,"%02x",x&255));return out.toString();
 }
 static String digest(File file)throws Exception{if(!file.isFile())return "";if(java.nio.file.Files.isSymbolicLink(file.toPath()))throw new IOException("Symbolic save");try(InputStream in=new FileInputStream(file)){return digest(in);}}
 static boolean saveHeader(File file)throws IOException {
  if(file.length()<13||file.length()>32L*1024*1024)return false;
  try(InputStream in=new FileInputStream(file)){byte[] b=new byte[12];int off=0,n;while(off<b.length&&(n=in.read(b,off,b.length-off))>0)off+=n;return off==12&&b[0]==11&&"LcfSaveData".equals(new String(b,1,11,java.nio.charset.StandardCharsets.US_ASCII));}
 }
 static int varint(InputStream in)throws IOException{
  long n=0;for(int i=0;i<5;i++){int b=in.read();if(b<0)throw new EOFException();n=(n<<7)|(b&127);if(n>Integer.MAX_VALUE)throw new IOException("LCF size");if((b&128)==0)return(int)n;}throw new IOException("LCF varint");
 }
 static boolean validNativeSave(File f){
  // Native liblcf writes top-level length-delimited chunks to EOF without a final zero.
  // Reject truncation and require core system/party/inventory/map chunks before replacement.
  try{if(!saveHeader(f))return false;try(InputStream in=new BufferedInputStream(new FileInputStream(f))){
   if(in.skip(12)!=12)return false;long remaining=f.length()-12;int chunks=0;Set<Integer> ids=new HashSet<>();
   while(remaining>0){int before=in.available(),id=varint(in);if(id==0||!ids.add(id)||++chunks>10000)return false;int len=varint(in);remaining-=before-in.available();if(len<0||len>remaining)return false;
    int pending=len;while(pending>0){long skipped=in.skip(pending);if(skipped<=0){if(in.read()==-1)return false;skipped=1;}pending-=skipped;}remaining-=len;}
   return ids.containsAll(Arrays.asList(101,104,109,111))&&in.read()==-1;
  }}catch(IOException ex){return false;}
 }
 static Map<String,String> baseline(File zipFile)throws Exception{
  Map<String,String> baseline=new HashMap<>();if(!zipFile.isFile())throw new IOException("Missing save baseline");
  try(ZipInputStream zip=new ZipInputStream(new FileInputStream(zipFile))){ZipEntry entry;int count=0;
   while((entry=zip.getNextEntry())!=null){String name=entry.getName();if(++count>100||entry.isDirectory()||!saveSlot(name))throw new IOException("Invalid save baseline");String key=name.toLowerCase(Locale.ROOT);if(baseline.put(key,digest(zip))!=null)throw new IOException("Ambiguous save baseline");zip.closeEntry();}}
  return baseline;
 }
 /** Copy only stable, newer private runtime slots (read-only migration of a preexisting v0.2.53 save provider when applicable); retain existing main save when
  * it diverged from launch baseline, leave originals untouched on failure. */
 static synchronized int mergeSaves(Context c,Game g)throws Exception{return mergeSaves(c,g,null);}
 /** Export only: copy private slots into a scratch directory, then apply the
  * same conflict-aware native session merge to that copy, never the live saves. */
 static synchronized void snapshotSavesForExport(Context c,Game g,File stage)throws Exception{
  if(!stage.isDirectory()&&!stage.mkdirs())throw new IOException("Không tạo được bản sao save tạm");
  long bytes=0;
  for(File f:saveFiles(new File(c.getFilesDir(),"saves/"+g.id)).values()){
   bytes+=f.length();if(bytes>64L*1024*1024)throw new IOException("Gói lưu game quá lớn");
   try(InputStream in=new FileInputStream(f);OutputStream out=new FileOutputStream(new File(stage,f.getName()))){FilesUtil.copy(in,out);}
  }
  mergeSaves(c,g,stage);
 }
 private static int mergeSaves(Context c,Game g,File exportDir)throws Exception{
  if(!installed(c)||!g.engine.equals("RPG Maker 2000/2003"))return 0;
  SharedPreferences state=EasyNativeBridge.config(c);String token=state.getString(EasyNativeBridge.pref(g.id),"");if(token.isEmpty())return 0;UUID.fromString(token);
  long started=state.getLong(g.id+"-started",Long.MAX_VALUE);
  boolean embedded=state.getBoolean(g.id+"-embedded",false);
  if(!embedded&&!hasLegacySaveProvider(c))return 0;
  android.net.Uri provider=android.net.Uri.parse(embedded?SAVES:OLD_SAVES);android.os.Bundle req=new android.os.Bundle();req.putString("token",token);
  android.os.Bundle response=c.getContentResolver().call(provider,"list",g.id,req);
  if(response==null||!response.getBoolean("ok",false)){
   if(exportDir!=null)throw new IOException("Không đọc được phiên save EasyRPG mới nhất. Hãy thoát game trước rồi thử lại.");
   return 0; // includes active/paused game; retry on actual later return
  }
  ArrayList<String> names=response.getStringArrayList("names");long[] stamps=response.getLongArray("stamps");if(names==null||stamps==null||names.size()!=stamps.length||names.size()>100)throw new IOException("Invalid save list");
  Map<String,String> base=baseline(new File(EasyNativeBridge.stage(c,g.id,token),"baseline.zip"));
  File dir=exportDir!=null?exportDir:new File(c.getFilesDir(),"saves/"+g.id);if(!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Cannot create saves");int copied=0;long total=0;
  for(int i=0;i<names.size();i++){
   String name=names.get(i);if(!saveSlot(name)||stamps[i]<started-2000)continue;
   File[] matches=dir.listFiles(f->f.getName().equalsIgnoreCase(name));if(matches!=null&&matches.length>1)continue;
   File dest=matches!=null&&matches.length==1?matches[0]:new File(dir,name);
   if(!dest.getCanonicalPath().startsWith(dir.getCanonicalPath()+File.separator)||java.nio.file.Files.isSymbolicLink(dest.toPath()))continue;
   String expected=base.getOrDefault(name.toLowerCase(Locale.ROOT),""),previous=digest(dest);
   if(!expected.equals(previous))continue; // concurrent/independent edit wins
   File tmp=File.createTempFile("native-save-", ".tmp",dir);
   try{
    android.net.Uri u=provider.buildUpon().appendPath(g.id).appendPath(token).appendPath(name).build();
    try(InputStream in=c.getContentResolver().openInputStream(u);FileOutputStream out=new FileOutputStream(tmp)){
     if(in==null)continue;byte[] b=new byte[65536];int n;long count=0;while((n=in.read(b))!=-1){count+=n;total+=n;if(count>32L*1024*1024||total>64L*1024*1024)throw new IOException("Save too large");out.write(b,0,n);}}
    if(!validNativeSave(tmp)||previous.equals(digest(tmp))||!previous.equals(digest(dest)))continue;
    // Atomic same-directory replace; if unsupported leave old save unchanged.
    java.nio.file.Files.move(tmp.toPath(),dest.toPath(),java.nio.file.StandardCopyOption.ATOMIC_MOVE,java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    dest.setLastModified(stamps[i]);copied++;
   }finally{tmp.delete();}
  }
  if(exportDir==null)EasyNativeBridge.reset(g.id);return copied;
 }
 static LinkedHashMap<String,File> saveFiles(File dir)throws Exception{
  LinkedHashMap<String,File> rows=new LinkedHashMap<>();File[] files=dir.listFiles();if(files==null)return rows;
  Arrays.sort(files,Comparator.comparing(File::getName));
  for(File file:files){if(rows.size()>=100)throw new IOException("Too many save files");if(!file.isFile()||!saveSlot(file.getName())||java.nio.file.Files.isSymbolicLink(file.toPath())||!file.getCanonicalPath().startsWith(dir.getCanonicalPath()+File.separator)||!saveHeader(file))continue;
   if(rows.put(file.getName().toLowerCase(Locale.ROOT),file)!=null)throw new IOException("Ambiguous save slot");}
  return rows;
 }
 static void zipSaves(File dest,Collection<File> files)throws IOException{
  long bytes=0;try(ZipOutputStream zip=new ZipOutputStream(new FileOutputStream(dest))){
   for(File file:files){bytes+=file.length();if(bytes>64L*1024*1024)throw new IOException("Gói lưu game quá lớn");zip.putNextEntry(new ZipEntry(file.getName()));try(InputStream in=new FileInputStream(file)){FilesUtil.copy(in,zip);}zip.closeEntry();}}
 }
 static Intent prepare(Context c,Game g,boolean skipLive)throws Exception{
  String token=UUID.randomUUID().toString();
  EasyRpgDiagnostics.begin(c,g.id,token);
  try{return prepare(c,g,skipLive,token);}catch(Exception e){EasyRpgDiagnostics.main(c,g.id,token,"prepare-error");throw e;}
 }
 private static Intent prepare(Context c,Game g,boolean skipLive,String token)throws Exception{
  if(!installed(c)||!g.engine.equals("RPG Maker 2000/2003"))throw new IOException("Runtime EasyRPG tích hợp chưa được xác minh");
  android.os.Bundle state=c.getContentResolver().call(android.net.Uri.parse(SAVES),"status",null,null);
  if(state==null||!state.containsKey("active")||state.getBoolean("active"))throw new IOException("Yuri EasyRPG đang chơi. Quay lại runtime và thoát game trước khi mở phiên mới.");
  if(hasLegacySaveProvider(c)){
   android.os.Bundle oldState=c.getContentResolver().call(android.net.Uri.parse(OLD_SAVES),"status",null,null);
   if(oldState!=null&&oldState.getBoolean("active",false))throw new IOException("Hãy thoát game đang chơi bằng Yuri EasyRPG cũ trước.");
  }
  EasyRpgFileIndex.checkProject(g.root());
  String project=g.root().getCanonicalPath();EasyRpgDiagnostics.main(c,g.id,token,"project-checked");
  String from=AssistConfig.source(c,g),to=AssistConfig.target(c,g);AssistConfig.restoreForLaunch(c,g,from,to);
  SharedPreferences p=c.getSharedPreferences("translation",0);
  boolean translated=AssistConfig.translationEnabled(c,g,from,to);
  String choice=ModelSettings.gameChoice(c,g);
  YuriFonts.Entry font=YuriFonts.selected(c,g);if(font==null)font=YuriFonts.BUILTIN[0];
  boolean originalFont=p.getBoolean(g.id+"-easy-font-original",false)&&YuriFonts.selected(c,g)==null;String fontId=originalFont?"__game__":font.id;
  String fontPath=originalFont?"__game__":null;if(!originalFont)try{fontPath=YuriFonts.prepare(c,font).getCanonicalPath();}catch(Exception ignored){/* Font is optional; keep gameplay working. */}int fontSize=Math.max(10,Math.min(14,p.getInt(g.id+"-easy-font-size",12)));
  boolean live=!skipLive&&translated&&yuri.vnsvault.shared.LiveChoices.valid(choice)&&EasyNativeBridge.requested(p,g.id)&&EasyNativeBridge.consent(p,g.id,choice)&&!p.getBoolean(g.id+"-dictionary-only",false);
  File dir=EasyNativeBridge.stage(c,g.id,token);if(!dir.mkdirs()&&!dir.isDirectory())throw new IOException("Không tạo được dữ liệu runtime");
  String lang="";
  if(translated){Map<String,String> rows=WorkshopCache.readDictionary(TranslationLanguage.dictionary(c.getFilesDir(),g.id,from,to));
   if(!rows.isEmpty()||live){EasyRpgTranslation.Plan plan=new EasyRpgTranslation.Plan(g.root(),rows,to,null);plan.writeZip(new File(dir,"translation.zip"));lang=plan.lang;}}
  File saves=new File(c.getFilesDir(),"saves/"+g.id);
  LinkedHashMap<String,File> main=saveFiles(saves);
  zipSaves(new File(dir,"baseline.zip"),main.values());
  LinkedHashMap<String,File> seed=new LinkedHashMap<>(main);
  // Import existing original game slots only when a main-app slot does not exist.
  // All files are read-only here; the game directory is never changed.
  saveFiles(g.root()).forEach(seed::putIfAbsent);
  File originalSave=new File(g.root(),"Save");if(originalSave.isDirectory()&&!java.nio.file.Files.isSymbolicLink(originalSave.toPath())&&originalSave.getCanonicalPath().startsWith(g.root().getCanonicalPath()+File.separator))saveFiles(originalSave).forEach(seed::putIfAbsent);
  zipSaves(new File(dir,"saves.zip"),seed.values());
  EasyNativeBridge.reset(g.id);if(!EasyNativeBridge.config(c).edit().putString(EasyNativeBridge.pref(g.id),token).putString(g.id+"-choice",choice).putBoolean(g.id+"-embedded",true).putString(g.id+"-font",fontId).putString(g.id+"-source",from).putString(g.id+"-target",to).putString(g.id+"-next-source",from).putString(g.id+"-next-target",to).putLong(g.id+"-revision",0).putBoolean(g.id+"-po",!lang.isEmpty()).putBoolean(g.id+"-display",translated).putBoolean(g.id+"-live",live).putLong(g.id+"-started",System.currentTimeMillis()).commit())throw new IOException("Không lưu được phiên runtime");
  EasyRpgDiagnostics.main(c,g.id,token,"stage-ready");
  return new Intent().setClassName(c.getPackageName(),ACTIVITY).putExtra("GAME_ID",g.id).putExtra("GAME_PATH",project).putExtra("SESSION_TOKEN",token).putExtra("SOURCE_LANG",from).putExtra("TARGET_LANG",to).putExtra("LANGUAGE_ID",lang).putExtra("LIVE",live).putExtra("WORD_WRAP",translated&&p.getBoolean(g.id+"-wrap",true)).putExtra("FONT_EXT",font.extension).putExtra("FONT_PATH",fontPath).putExtra("FONT_SIZE",fontSize).putExtra("FONT_APPLY",translated||originalFont||p.contains(g.id+YuriFonts.KEY)||p.contains(g.id+"-easy-font-size")).putExtra("DISPLAY",translated);
 }
}
