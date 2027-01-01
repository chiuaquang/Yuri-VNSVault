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
 private static void install(Context c,String pkg,String authority,Signature signer,String permission)throws Exception{
  PackageInfo info=new PackageInfo();info.packageName=pkg;info.versionName="0.2.74";info.versionCode=7;
  info.signatures=new Signature[]{signer};info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=pkg;info.applicationInfo.enabled=true;
  ProviderInfo provider=new ProviderInfo();provider.packageName=pkg;provider.name=pkg+".GodotSaveProvider";provider.authority=authority;provider.enabled=true;provider.exported=true;provider.applicationInfo=info.applicationInfo;provider.readPermission=permission;provider.writePermission=permission;info.providers=new ProviderInfo[]{provider};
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
}
