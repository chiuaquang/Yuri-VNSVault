package yuri.vnsvault.vn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.database.Cursor;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.net.Uri;
import android.os.Looper;
import android.view.*;
import android.widget.TextView;
import java.io.*;
import java.nio.file.Files;
import java.util.UUID;
import java.util.zip.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class GameSaveExportUiTest {
 private View find(View v,String title){
  if(v instanceof TextView&&title.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),title);if(x!=null)return x;}}
  return null;
 }
 private void await(MainActivity a)throws Exception{
  for(int i=0;i<400;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();if(!a.busy)return;Thread.sleep(20);}
  fail("Save export timed out");
 }
 private View exportButton(MainActivity a,Game g){
  a.detail(g);a.detailTab="Lưu game";a.detail(g);
  View b=find(a.findViewById(android.R.id.content),"Xuất file save game (ZIP)");assertNotNull(b);return b;
 }
 @Test public void detailButtonStagesExactSnapshotBeforePickerAndReportsCounts()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.introShowing=false;
  File root=new File(a.getCacheDir(),"save-export-ui-"+UUID.randomUUID());root.mkdirs();
  Game g=new Game("Kỳ nghỉ hè đặc biệt của tôi 2 v1.02","RPG Maker MV",root,"index.html");
  File save=new File(a.getFilesDir(),"saves/"+g.id+"/file1.rpgsave");save.getParentFile().mkdirs();
  Files.write(save.toPath(),new byte[]{1,2,3});
  Files.write(new File(save.getParentFile(),"secret.json").toPath(),new byte[]{9});
  exportButton(a,g).performClick();await(a);
  ShadowActivity.IntentForResult request=Shadows.shadowOf(a).getNextStartedActivityForResult();
  assertNotNull(request);assertEquals(Intent.ACTION_CREATE_DOCUMENT,request.intent.getAction());assertEquals(a.BACKUP,request.requestCode);
  assertEquals("Kỳ nghỉ hè đặc biệt của tôi 2 v1.02-save.zip",request.intent.getStringExtra(Intent.EXTRA_TITLE));
  assertNotNull(a.pendingSaveExport());assertTrue(a.pendingSaveExport().isFile());
  // While the picker is open, the game/library choice may change. The
  // already staged snapshot, not current mutable chosen Game, is exported.
  Files.write(save.toPath(),new byte[]{4,5});
  a.chosen=new Game("Other","NScripter",root,"");
  File dest=new File(a.getCacheDir(),"save-out-"+UUID.randomUUID()+".zip");
  a.onActivityResult(request.requestCode,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(dest)));await(a);
  try(ZipFile z=new ZipFile(dest)){
   assertEquals(1,z.size());assertArrayEquals(new byte[]{1,2,3},z.getInputStream(z.getEntry("file1.rpgsave")).readAllBytes());
  }
  assertArrayEquals(new byte[]{4,5},Files.readAllBytes(save.toPath()));assertNull(a.pendingSaveExport());
  AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(d);assertTrue(Shadows.shadowOf(d).getMessage().toString().contains("1 tệp save"));
  a.finish();
 }
 @Test public void runningGameAndEmptySavesDoNotOpenDestinationPicker()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;
  File root=new File(a.getCacheDir(),"empty-save-ui-"+UUID.randomUUID());root.mkdirs();
  Game g=new Game("Empty fixture","RPG Maker MV",root,"index.html");
  View b=exportButton(a,g);b.performClick();await(a);
  assertNull(a.pendingSaveExport());
  AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(Shadows.shadowOf(d).getMessage().toString().contains("Chưa tìm thấy save"));d.dismiss();
  try(com.hatkid.mkxpz.RgssGameLock lock=com.hatkid.mkxpz.RgssGameLock.acquire(a,g.id)){
   b.performClick();await(a);assertNull(a.pendingSaveExport());
   d=ShadowAlertDialog.getLatestAlertDialog();assertTrue(Shadows.shadowOf(d).getMessage().toString().contains("đang chạy"));
  }
  a.finish();
 }
 @Test public void existingDestinationRequiresExtraConfirmationAndCancelKeepsBytes()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;
  File root=new File(a.getCacheDir(),"save-collision-ui-"+UUID.randomUUID());root.mkdirs();
  Game g=new Game("Fixture","RPG Maker MZ",root,"index.html");
  File save=new File(a.getFilesDir(),"saves/"+g.id+"/file1.rmmzsave");save.getParentFile().mkdirs();Files.write(save.toPath(),new byte[]{1,2,3});
  exportButton(a,g).performClick();await(a);
  ShadowActivity.IntentForResult request=Shadows.shadowOf(a).getNextStartedActivityForResult();assertNotNull(request);assertEquals("Fixture-save.zip",request.intent.getStringExtra(Intent.EXTRA_TITLE));
  File dest=new File(a.getCacheDir(),"save-existing-"+UUID.randomUUID()+".zip");Files.write(dest.toPath(),new byte[]{7,8,9});
  File staged=a.pendingSaveExport();a.onActivityResult(request.requestCode,Activity.RESULT_OK,new Intent().setData(Uri.fromFile(dest)));await(a);
  AlertDialog warning=ShadowAlertDialog.getLatestAlertDialog();assertTrue(Shadows.shadowOf(warning).getMessage().toString().contains("ghi đè"));
  assertArrayEquals(new byte[]{7,8,9},Files.readAllBytes(dest.toPath()));warning.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();Shadows.shadowOf(Looper.getMainLooper()).idle();
  assertFalse(staged.exists());assertArrayEquals(new byte[]{7,8,9},Files.readAllBytes(dest.toPath()));a.finish();
 }

 @Test public void godotSaveButtonsArePresentAndNoSilentSandboxFallback()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;
  File root=new File(a.getCacheDir(),"godot-save-ui-"+UUID.randomUUID());assertTrue(root.mkdir());
  for(String engine:new String[]{Game.GODOT3,Game.GODOT,Game.GODOT47}){
   Game g=new Game("Fixture",engine,root,"sample.pck");
   View b=exportButton(a,g);
   assertNotNull(find(a.findViewById(android.R.id.content),"Khôi phục từ ZIP"));
   b.performClick();AlertDialog alert=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(alert);
   if(Game.GODOT47.equals(engine))assertEquals(2,GodotSaveBridge.choices(a,g).size());
   else assertEquals(1,GodotSaveBridge.choices(a,g).size());
   assertNull(a.pendingSaveExport());assertFalse("No extra runtime picker",alert.getButton(AlertDialog.BUTTON_NEGATIVE)!=null&&alert.getButton(AlertDialog.BUTTON_NEGATIVE).isShown());assertTrue(Shadows.shadowOf(alert).getMessage().toString().contains("Godot save: NOT_INSTALLED"));alert.dismiss();
  }
  a.finish();
 }

 private static void installSavePlugin(MainActivity a,String pkg,Signature signer,int code){
  PackageInfo info=new PackageInfo();info.packageName=pkg;info.versionName="0.2.74";info.versionCode=code;
  info.signatures=new Signature[]{signer};info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=pkg;info.applicationInfo.enabled=true;
  ProviderInfo provider=new ProviderInfo();provider.packageName=pkg;provider.name=pkg+".GodotSaveProvider";provider.authority=pkg+".saves";provider.enabled=true;provider.exported=true;provider.applicationInfo=info.applicationInfo;provider.readPermission=GodotNative.PERMISSION;provider.writePermission=GodotNative.PERMISSION;
  info.providers=new ProviderInfo[]{provider};Shadows.shadowOf(a.getPackageManager()).installPackage(info);
 }
 private static final class SaveProvider extends ContentProvider {
  final File zip;final String gameId;int calls;
  SaveProvider(File zip,String gameId){this.zip=zip;this.gameId=gameId;}
  @Override public boolean onCreate(){return true;}
  @Override public Bundle call(String method,String arg,Bundle extras){
   assertEquals("export",method);assertEquals(gameId,arg);calls++;
   Bundle out=new Bundle();out.putBoolean("ok",true);out.putInt("files",1);out.putLong("bytes",1L);out.putString("scope","USERDATA");
   try{out.putParcelable("zip",ParcelFileDescriptor.open(zip,ParcelFileDescriptor.MODE_READ_ONLY));}catch(FileNotFoundException e){throw new AssertionError(e);}
   return out;
  }
  public Cursor query(Uri u,String[] p,String s,String[] args,String sort){return null;}
  public String getType(Uri u){return null;}
  public Uri insert(Uri u,ContentValues v){return null;}
  public int delete(Uri u,String s,String[] args){return 0;}
  public int update(Uri u,ContentValues v,String s,String[] args){return 0;}
 }
 @Test public void godotExportUsesLastStoreDirectlyAndKeepsOtherStoreUntouched()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;
  File root=Files.createTempDirectory("godot-export-route").toFile();Game g=new Game("Godot fixture",Game.GODOT47,root,"sample.pck");
  Signature signer=new Signature("01112233");PackageInfo main=a.getPackageManager().getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES);main.signatures=new Signature[]{signer};Shadows.shadowOf(a.getPackageManager()).installPackage(main);
  installSavePlugin(a,GodotNative.PKG47NET,signer,9);installSavePlugin(a,GodotNative.PKG47,signer,5);
  File zip=new File(root,"fixture.zip");
  try(ZipOutputStream out=new ZipOutputStream(new FileOutputStream(zip))){out.putNextEntry(new ZipEntry("save1.sav"));out.write(7);out.closeEntry();}
  SaveProvider net=new SaveProvider(zip,g.id),off=new SaveProvider(zip,g.id);
  ShadowContentResolver.registerProviderInternal(GodotNative.PKG47NET+".saves",net);
  ShadowContentResolver.registerProviderInternal(GodotNative.PKG47+".saves",off);
  try{
   GodotNative.markLaunched(a,g,GodotNative.PKG47NET);
   exportButton(a,g).performClick();await(a);
   ShadowActivity.IntentForResult request=Shadows.shadowOf(a).getNextStartedActivityForResult();
   assertNotNull("One tap reaches ZIP destination without a store chooser",request);
   assertEquals(Intent.ACTION_CREATE_DOCUMENT,request.intent.getAction());assertEquals("Godot fixture-save.zip",request.intent.getStringExtra(Intent.EXTRA_TITLE));assertEquals(1,net.calls);assertEquals(0,off.calls);
   assertArrayEquals(Files.readAllBytes(zip.toPath()),Files.readAllBytes(a.pendingSaveExport().toPath()));
   a.onActivityResult(request.requestCode,Activity.RESULT_CANCELED,null);
   // A previously used old offline plugin is not silently replaced by Internet.
   GodotNative.markLaunched(a,g,GodotNative.PKG47);
   exportButton(a,g).performClick();await(a);
   assertNull(a.pendingSaveExport());assertNull(Shadows.shadowOf(a).getNextStartedActivityForResult());
   AlertDialog error=ShadowAlertDialog.getLatestAlertDialog();assertTrue(Shadows.shadowOf(error).getMessage().toString().contains("UPDATE_REQUIRED"));assertTrue(Shadows.shadowOf(error).getMessage().toString().contains(GodotNative.PKG47));
   assertEquals(1,net.calls);assertEquals(0,off.calls);error.dismiss();
   installSavePlugin(a,GodotNative.PKG47,signer,9);
   exportButton(a,g).performClick();await(a);request=Shadows.shadowOf(a).getNextStartedActivityForResult();
   assertNotNull(request);assertEquals(1,net.calls);assertEquals(1,off.calls);
   a.onActivityResult(request.requestCode,Activity.RESULT_CANCELED,null);
  }finally{a.finish();zip.delete();root.delete();}
 }
}
