package yuri.vnsvault.vn;

import android.content.Context;
import android.content.pm.*;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowPackageManager;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class GodotSaveBridgeTest {
 private static void install(Context c,String pkg,String authority,Signature signer,String permission)throws Exception{install(c,pkg,authority,signer,permission,7,true,true);}
 private static void install(Context c,String pkg,String authority,Signature signer,String permission,int version,boolean enabled,boolean exported)throws Exception{
  PackageInfo info=new PackageInfo();info.packageName=pkg;info.versionName="0.2.74";info.versionCode=version;
  info.signatures=new Signature[]{signer};info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=pkg;info.applicationInfo.enabled=true;
  if(authority!=null){ProviderInfo provider=new ProviderInfo();provider.packageName=pkg;provider.name=pkg+".GodotSaveProvider";provider.authority=authority;provider.enabled=enabled;provider.exported=exported;provider.applicationInfo=info.applicationInfo;provider.readPermission=permission;provider.writePermission=permission;info.providers=new ProviderInfo[]{provider};}
  Shadows.shadowOf(c.getPackageManager()).installPackage(info);
 }
 @Test public void exactSignedProviderAndSandboxAreRequired()throws Exception{
  Context c=RuntimeEnvironment.getApplication();PackageManager pm=c.getPackageManager();Signature signer=new Signature("01112233");
  PackageInfo main=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);main.signatures=new Signature[]{signer};Shadows.shadowOf(pm).installPackage(main);
  File root=Files.createTempDirectory("godot-save-bridge").toFile();
  try{
   Game game=new Game("Fixture",Game.GODOT47,root,"sample.pck"),old=new Game("Old",Game.GODOT3,root,"old.pck");
   install(c,GodotNative.PKG47,GodotNative.PKG47+".saves",signer,GodotNative.PERMISSION);
   install(c,GodotNative.PKG47NET,GodotNative.PKG47NET+".saves",signer,GodotNative.PERMISSION);
   assertTrue(GodotSaveBridge.ready(c,game,GodotNative.PKG47));assertTrue(GodotSaveBridge.ready(c,game,GodotNative.PKG47NET));assertFalse(GodotSaveBridge.ready(c,old,GodotNative.PKG47NET));
   GodotNative.markLaunched(c,game,GodotNative.PKG47NET);
   assertEquals(Arrays.asList(GodotNative.PKG47NET,GodotNative.PKG47),GodotSaveBridge.choices(c,game));
   install(c,GodotNative.PKG47NET,GodotNative.PKG47NET+".saves",new Signature("ffaa2211"),GodotNative.PERMISSION);
   assertFalse("Different signer must not be accepted",GodotSaveBridge.ready(c,game,GodotNative.PKG47NET));assertTrue(GodotSaveBridge.ready(c,game,GodotNative.PKG47));
   assertEquals("Still identifies the requested private store; no automatic data switch",GodotNative.PKG47NET,GodotSaveBridge.choices(c,game).get(0));
   install(c,GodotNative.PKG47,GodotNative.PKG47+".saves",signer,null);
   assertFalse("A provider without signature permission must not be accepted",GodotSaveBridge.ready(c,game,GodotNative.PKG47));
  }finally{root.delete();}
 }
 @Test public void oldPluginAndProviderErrorsAreDistinguishedBeforeAnySaveIO()throws Exception{
  Context c=RuntimeEnvironment.getApplication();PackageManager pm=c.getPackageManager();Signature signer=new Signature("01112233");
  PackageInfo main=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);main.signatures=new Signature[]{signer};Shadows.shadowOf(pm).installPackage(main);
  File root=Files.createTempDirectory("godot-save-readiness").toFile();
  try{
   String pkg=GodotNative.PKG;Game game=new Game("Fixture",Game.GODOT,root,"sample.pck");
   assertEquals("NOT_INSTALLED",GodotSaveBridge.diagnose(c,game,pkg).code);
   install(c,pkg,null,signer,GodotNative.PERMISSION,6,true,true);
   GodotSaveBridge.Readiness old=GodotSaveBridge.diagnose(c,game,pkg);assertEquals("UPDATE_REQUIRED",old.code);assertEquals(6,old.versionCode);assertTrue(old.help(pkg).contains("Không gỡ plugin cũ"));assertTrue(old.diagnostic(pkg).contains("code 6"));
   install(c,pkg,pkg+".saves",new Signature("ffaa2211"),GodotNative.PERMISSION,7,true,true);
   assertEquals("WRONG_SIGNATURE",GodotSaveBridge.diagnose(c,game,pkg).code);
   install(c,pkg,pkg+".other",signer,GodotNative.PERMISSION,7,true,true);
   assertEquals("PROVIDER_MISSING",GodotSaveBridge.diagnose(c,game,pkg).code);
   install(c,pkg,pkg+".saves",signer,GodotNative.PERMISSION,7,true,false);
   assertEquals("PROVIDER_DISABLED",GodotSaveBridge.diagnose(c,game,pkg).code);
   install(c,pkg,pkg+".saves",signer,null,7,true,true);
   assertEquals("PROVIDER_PERMISSION",GodotSaveBridge.diagnose(c,game,pkg).code);
   install(c,pkg,pkg+".saves",signer,GodotNative.PERMISSION,7,true,true);
   GodotSaveBridge.Readiness ready=GodotSaveBridge.diagnose(c,game,pkg);assertEquals("READY",ready.code);assertEquals(7,ready.versionCode);assertTrue(ready.ready());
   install(c,pkg,pkg+".saves",signer,GodotNative.PERMISSION,9,true,true);
   assertEquals("READY",GodotSaveBridge.diagnose(c,game,pkg).code);assertEquals(9,GodotSaveBridge.diagnose(c,game,pkg).versionCode);
   assertEquals("INVALID_GAME",GodotSaveBridge.diagnose(c,game,GodotNative.PKG47).code);
  }finally{root.delete();}
 }

 @Test public void noSavesScanCountsAreBoundedAndNeverIncludeRawFields(){
  android.os.Bundle old=new android.os.Bundle();old.putString("error","NO_SAVES");
  assertFalse(GodotSaveBridge.responseError(old).contains("tệp kiểm tra"));
  android.os.Bundle scan=new android.os.Bundle();scan.putString("error","NO_SAVES");scan.putInt("scan_files",24501);scan.putInt("scan_groups",7);scan.putInt("scan_ignored",-1);scan.putInt("scan_previews",3000);
  scan.putString("private_path","/data/private/save.txt");
  String message=GodotSaveBridge.responseError(scan);assertTrue(message.contains("tệp kiểm tra 20000"));assertTrue(message.contains("nhóm save 7"));assertTrue(message.contains("mục bỏ qua 0"));assertTrue(message.contains("ảnh ứng viên 2048"));assertFalse(message.contains("/data/private"));
  scan.putString("error","GAME_ACTIVE");assertFalse(GodotSaveBridge.responseError(scan).contains("tệp kiểm tra"));
 }
 @Test public void code9CacheDiagnosticsAndAlternateOriginAreTruthful(){
  android.os.Bundle scan=new android.os.Bundle();scan.putString("error","NO_SAVES");scan.putInt("scan_files",0);scan.putInt("scan_groups",0);scan.putInt("scan_ignored",2);scan.putInt("scan_previews",0);
  scan.putInt("scan_cache_candidates",99);scan.putInt("scan_cache_roots",1);scan.putInt("scan_cache_groups",3);scan.putInt("scan_cache_files",-1);scan.putString("path","/data/private/example.pck");
  String message=GodotSaveBridge.responseError(scan);assertTrue(message.contains("ứng viên 64"));assertTrue(message.contains("đã xác minh 1"));assertTrue(message.contains("nhóm save 3"));assertTrue(message.contains("tệp save 0"));assertFalse(message.contains("/data/private"));
  scan.putString("error","ADJACENT_RESTORE_UNSUPPORTED");assertTrue(GodotSaveBridge.responseError(scan).contains("chưa hỗ trợ khôi phục"));assertFalse(GodotSaveBridge.responseError(scan).contains("ứng viên"));
  scan.putString("error","AMBIGUOUS_SAVE_ROOTS");assertTrue(GodotSaveBridge.responseError(scan).contains("không tự gộp"));
  assertEquals("PACK_ADJACENT",GodotSaveBridge.normalizedScope("PACK_ADJACENT"));assertEquals("DIRECT_ADJACENT",GodotSaveBridge.normalizedScope("DIRECT_ADJACENT"));assertEquals("",GodotSaveBridge.normalizedScope("/private/path"));
  String adjacent=MainActivity.saveExportMessage(2,100,"PACK_ADJACENT");assertTrue(adjacent.contains("2 tệp save"));assertTrue(adjacent.contains("chưa hỗ trợ khôi phục"));assertFalse(adjacent.contains("khôi phục trên Yuri"));
  assertTrue(MainActivity.saveExportMessage(2,100,"USERDATA").contains("khôi phục trên Yuri"));
 }

 @Test public void code10TraceAndVerifiedMirrorSourceAreSafeAndExplicit(){
  android.os.Bundle scan=new android.os.Bundle();scan.putString("error","NO_SAVES");scan.putInt("scan_files",0);scan.putInt("scan_cache_candidates",1);scan.putInt("write_user",7);scan.putInt("write_pack",2);scan.putInt("write_private_other",8);scan.putInt("write_shared_other",3);scan.putInt("write_failed",99);scan.putString("raw_path","/secret/native/path");
  String message=GodotSaveBridge.responseError(scan);assertTrue(message.contains("Mẫu ghi native: user:// 7"));assertTrue(message.contains("riêng plugin ngoài game 8"));assertTrue(message.contains("bộ nhớ chung 3"));assertFalse(message.contains("/secret/native/path"));
  assertEquals("NEARBY_USERDATA",GodotSaveBridge.normalizedScope("NEARBY_USERDATA"));assertEquals("NEARBY_PACK_ADJACENT",GodotSaveBridge.normalizedScope("NEARBY_PACK_ADJACENT"));
  assertTrue(MainActivity.saveExportMessage(1,12,"NEARBY_USERDATA").contains("bản đồng bộ trước đó"));
  assertTrue(MainActivity.saveExportMessage(1,12,"NEARBY_PACK_ADJACENT").contains("chưa hỗ trợ khôi phục"));
 }

}
