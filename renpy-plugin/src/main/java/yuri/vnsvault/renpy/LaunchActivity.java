package yuri.vnsvault.renpy;
import android.app.*;import android.os.*;import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import android.widget.*;import java.io.*;
/** Signature-protected handoff from Yuri VNSVault. Never runs a web loader. */
public class LaunchActivity extends Activity{
 File root;String title;String customLoaderDigest="";boolean requested,working;
 @Override public void onCreate(Bundle b){super.onCreate(b);TextView status=new TextView(this);status.setGravity(17);status.setText("Đang chuẩn bị Ren’Py native…");setContentView(status);try{String p=getIntent().getStringExtra("GAME_PATH");if(p==null)throw new IOException("Thiếu đường dẫn game");root=new File(p).getCanonicalFile();title=getIntent().getStringExtra("GAME_NAME");if(title==null)title=root.getName();}catch(Exception e){error(e.getMessage());return;}if(hasAccess())start();else askPermission();}
 boolean hasAccess(){if(Build.VERSION.SDK_INT>=30)return Environment.isExternalStorageManager();return checkSelfPermission(android.Manifest.permission.READ_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED&&checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
 void askPermission(){new AlertDialog.Builder(this).setTitle("Quyền đọc trò chơi").setMessage("Plugin cần đọc game trực tiếp từ bộ nhớ. Chỉ mở thư mục game được truyền từ Yuri VNSVault.").setNegativeButton("Hủy",(d,w)->finish()).setPositiveButton("Cấp quyền",(d,w)->{requested=true;if(Build.VERSION.SDK_INT>=30){try{startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())),1);}catch(Exception e){startActivityForResult(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),1);}}else requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.WRITE_EXTERNAL_STORAGE},1);}).setCancelable(false).show();}
 @Override protected void onActivityResult(int r,int c,Intent d){super.onActivityResult(r,c,d);if(r==1&&requested){requested=false;if(hasAccess())start();else error("Chưa cấp quyền truy cập thư mục game.");}}
 @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);requested=false;if(hasAccess())start();else error("Chưa cấp quyền truy cập thư mục game.");}
 void start(){if(working)return;if(root==null||!root.isDirectory()||!new File(root,"game").isDirectory()||!new File(root,"game").canRead()){error("Không đọc được thư mục game. Hãy liên kết game đã giải nén trong bộ nhớ chung, không phải bộ nhớ riêng của Yuri.");return;}
  String forced=yuri.vnsvault.shared.RenpyRuntimeVersion.override(getIntent().getStringExtra("RUNTIME_OVERRIDE"));
  String engine=EnginePack.engineVersion(root),script=EnginePack.scriptVersion(root),detected=engine.isEmpty()?script:engine;
  String version=forced.isEmpty()?yuri.vnsvault.shared.RenpyRuntimeVersion.autoVersion(root,engine,script):forced;
  android.util.Log.i("YuriRenpy","Runtime detection: engine="+engine+", script="+script+", override="+(forced.isEmpty()?"auto":forced)+", selected="+version);
  if(!forced.isEmpty()){confirmExperimental(forced);return;}
  if(detected.isEmpty()&&version==null){chooseEngine();return;}
  if(version==null&&detected.startsWith("7.1.")){
   new AlertDialog.Builder(this).setTitle("Ren’Py "+detected+" chưa có ARM64").setMessage("Bản 7.1.x Android gốc chỉ có ARM 32-bit. Có thể thử engine 7.3.5 ARM64, nhưng không phải đúng runtime gốc và không đảm bảo tương thích; hãy sao lưu save trước khi thử.").setPositiveButton("Thử 7.3.5",(d,w)->confirmExperimental("7.3.5")).setNeutralButton("Tự chọn",(d,w)->chooseEngine()).setNegativeButton("Đóng",(d,w)->finish()).show();return;
  }
  if(version==null){new AlertDialog.Builder(this).setTitle("Chưa có engine "+detected).setMessage("Các runtime có trong plugin: "+String.join(", ",EnginePack.VERSIONS)+". Không tự ép phiên bản khác vì có thể không tương thích. Anh có thể tự chọn engine để thử sau khi sao lưu save.").setPositiveButton("Tự chọn engine",(d,w)->chooseEngine()).setNegativeButton("Đóng",(d,w)->finish()).show();return;}
  confirmExperimental(version);
 }
 void chooseEngine(){new AlertDialog.Builder(this).setTitle("Chọn engine đúng với phiên bản game").setItems(EnginePack.VERSIONS,(d,w)->confirmExperimental(EnginePack.VERSIONS[w])).setNegativeButton("Hủy",(d,w)->finish()).show();}
 void confirmExperimental(String version){
  customLoaderDigest="";
  yuri.vnsvault.shared.RenpyGameLoader.Candidate custom=yuri.vnsvault.shared.RenpyGameLoader.inspect(root);
  if(custom!=null){
   if(!custom.compatible(version)){error("Game có loader archive riêng ("+custom.extension+") nhưng runtime "+version+" chưa được kiểm tra với loader này. Không tự chạy để tránh lỗi hoặc sửa save.");return;}
   String gameId=getIntent().getStringExtra("GAME_ID");
   String token=custom.approvalToken(gameId,version);
   SharedPreferences trusted=getSharedPreferences("renpy-original-loader-trust",MODE_PRIVATE);
   String remembered=null;
   if(token!=null)try{remembered=trusted.getString(gameId,null);}catch(ClassCastException ignored){}
   if(custom.approved(gameId,version,remembered)){
    // Upgrade valid v1 consent in place, without prompting again when the
    // same loader runs in a verified runtime. A failed migration is harmless:
    // the legacy token remains valid, and installOriginal rechecks the digest.
    if(!token.equals(remembered))trusted.edit().putString(gameId,token).commit();
    customLoaderDigest=custom.sha256;prepare(version);return;
   }
   // This activity requires Yuri's signature permission. The explicit
   // user-launch marker is emitted only after a registered game handoff.
   // Re-evaluate the candidate on each launch; never persist a direct grant.
   if(custom.directLaunchApproval(gameId,version,getIntent().getBooleanExtra(yuri.vnsvault.shared.RenpyGameLoader.EXPLICIT_LAUNCH_EXTRA,false))){
    customLoaderDigest=custom.sha256;prepare(version);return;
   }
   new AlertDialog.Builder(this).setTitle("Loader Ren’Py gốc của game")
    .setMessage("Game cung cấp loader Python riêng để đọc "+custom.extension+". Chỉ thử khi bạn tin cậy bộ game. Yuri dùng loader gốc không chỉnh sửa trong runtime riêng của phiên chơi; không tự can thiệp lớp đọc archive, không đóng gói loader vào APK và không thay đổi file game. Chưa xác minh toàn bộ trên Android; hãy sao lưu save trước khi thử."+(token==null?"":"\n\nYuri sẽ ghi nhớ xác nhận cho game này. Yuri chỉ yêu cầu xác nhận lại khi nội dung loader thay đổi. Mỗi lần chạy vẫn kiểm tra runtime tương thích."))
    .setPositiveButton("Thử loader gốc",(d,w)->{
     if(token!=null&&!trusted.edit().putString(gameId,token).commit())
      Toast.makeText(this,"Không lưu được xác nhận loader cho lần sau.",Toast.LENGTH_SHORT).show();
     customLoaderDigest=custom.sha256;prepare(version);
    })
    .setNegativeButton("Hủy",(d,w)->finish()).setOnCancelListener(d->finish()).show();return;
  }
  if(!EnginePack.splitLegacy(version)){prepare(version);return;}
  new AlertDialog.Builder(this).setTitle("Ren’Py 7.3.5 thử nghiệm").setMessage("Runtime ARM64 gốc dùng SDL cũ. Chưa xác minh đầy đủ trên điện thoại thật. Hãy sao lưu save trước khi thử.").setPositiveButton("Chạy thử",(d,w)->prepare(version)).setNegativeButton("Hủy",(d,w)->finish()).show();
 }
 void prepare(String version){
  Intent in=getIntent();
  String choice=in.getStringExtra("LIVE_CHOICE"),source=in.getStringExtra("SOURCE_LANG"),target=in.getStringExtra("TARGET_LANG"),game=in.getStringExtra("GAME_ID");
  if(yuri.vnsvault.shared.LiveChoices.requiresOfflineLaunch(in.getBooleanExtra("USE_TRANSLATION",false),!in.getBooleanExtra("DICTIONARY_ONLY",false),choice))
   RenpyModelGate.ensureForLaunch(this,game,yuri.vnsvault.shared.LiveChoices.normalize(choice),source==null?"auto":source,target==null?"vi":target,()->prepareEngine(version),()->{in.putExtra("DICTIONARY_ONLY",true);prepareEngine(version);},this::finish);
  else prepareEngine(version);
 }
 void prepareEngine(String version){if(working)return;working=true;CubismDiscoveryDialog.beforeLaunch(this,root,version,()->prepareEngineNow(version));}
 void prepareEngineNow(String version){working=true;TextView t=new TextView(this);t.setGravity(17);t.setText(EnginePack.ready(EnginePack.dir(this,version))?"Đang mở "+title+" · Ren’Py "+version+"…":"Chuẩn bị engine "+version+" lần đầu (ngoại tuyến)…");setContentView(t);new Thread(()->{try{File e=EnginePack.prepare(this,version);boolean hasDictionary=prepareDictionary();String font=prepareFont();runOnUiThread(()->{if(isFinishing())return;Intent i=new Intent(this,EnginePack.splitLegacy(version)?org.renpy.android.LegacyPythonSDLActivity.class:org.renpy.android.PythonSDLActivity.class).putExtra("GAME_PATH",root.getAbsolutePath()).putExtra("GAME_NAME",title).putExtra("ENGINE_PATH",e.getAbsolutePath()).putExtra("ENGINE_VERSION",version).putExtra("ORIGINAL_LOADER_DIGEST",customLoaderDigest).putExtra("ENGINE_ZIP",new File(e,"plugin.zip").getPath()).putExtra("ENGINE_LIB",new File(e,"lib").getPath()).putExtra("USE_DICTIONARY",hasDictionary).putExtra("YURI_FONT_PATH",font).putExtra("FONT_ID",getIntent().getStringExtra("FONT_ID")).putExtra("FONT_LABEL",getIntent().getStringExtra("FONT_LABEL")).putExtra("FONT_SCALE",getIntent().getIntExtra("FONT_SCALE",100)).putExtra("GAME_ID",getIntent().getStringExtra("GAME_ID")).putExtra("SOURCE_LANG",getIntent().getStringExtra("SOURCE_LANG")).putExtra("TARGET_LANG",getIntent().getStringExtra("TARGET_LANG")).putExtra("LIVE_CHOICE",getIntent().getStringExtra("LIVE_CHOICE")).putExtra("USE_TRANSLATION",getIntent().getBooleanExtra("USE_TRANSLATION",false)).putExtra("DICTIONARY_ONLY",getIntent().getBooleanExtra("DICTIONARY_ONLY",false)).putExtra("HAS_TRANSLATION_PREF",getIntent().getBooleanExtra("HAS_TRANSLATION_PREF",false)).putExtra("USE_TRAINER",getIntent().getBooleanExtra("USE_TRAINER",false));startActivity(i);finish();});}catch(Exception ex){runOnUiThread(()->error(ex.getMessage()));}},"native-renpy-prepare").start();}
 String prepareFont(){
  String uri=getIntent().getStringExtra("FONT_URI"),id=getIntent().getStringExtra("GAME_ID");
  if(id==null||!id.matches("[a-fA-F0-9-]{36}")||uri==null||!uri.equals("content://yuri.vnsvault.renpy.dictionary/"+id+"/font"))return "";
  try{return NativeFontSelection.copyFont(this,id,Uri.parse(uri));}catch(Exception ignored){return "";}
 }
 boolean prepareDictionary(){File dest=new File(getFilesDir(),"active-dictionary.json");dest.delete();String uri=getIntent().getStringExtra("DICTIONARY_URI");if(uri==null||!uri.startsWith("content://yuri.vnsvault.renpy.dictionary/"))return false;try(InputStream in=getContentResolver().openInputStream(Uri.parse(uri));FileOutputStream out=new FileOutputStream(dest)){if(in==null)return false;int n,total=0;byte[] b=new byte[65536];while((n=in.read(b))!=-1){total+=n;if(total>32*1024*1024)throw new IOException("Từ điển quá lớn");out.write(b,0,n);}return total>2;}catch(Exception e){dest.delete();return false;}}
 void error(String e){if(isFinishing())return;new AlertDialog.Builder(this).setTitle("Không mở được Ren’Py").setMessage(e==null?"Lỗi runtime":e).setPositiveButton("Quay lại",(d,w)->finish()).setCancelable(false).show();}
}
