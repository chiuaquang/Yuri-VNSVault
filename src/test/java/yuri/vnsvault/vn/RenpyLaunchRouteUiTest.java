package yuri.vnsvault.vn;

import android.content.Intent;
import android.content.pm.*;
import android.os.Looper;
import android.view.*;
import android.widget.TextView;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class RenpyLaunchRouteUiTest {
 private View find(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View x=find(g.getChildAt(i),text);if(x!=null)return x;}}
  return null;
 }
 private static void installSignedCompanion(MainActivity a)throws Exception{
  PackageManager pm=a.getPackageManager();
  Signature signer=new Signature("01112233");
  PackageInfo main=pm.getPackageInfo(a.getPackageName(),PackageManager.GET_SIGNATURES|PackageManager.GET_PERMISSIONS);
  main.signatures=new Signature[]{signer};Shadows.shadowOf(pm).installPackage(main);
  PackageInfo info=new PackageInfo();info.packageName=RenpyNative.PACKAGE;info.versionName=a.versionName();info.versionCode=1;info.signatures=new Signature[]{signer};
  info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=info.packageName;info.applicationInfo.enabled=true;
  ActivityInfo activity=new ActivityInfo();activity.packageName=info.packageName;activity.name=info.packageName+".LaunchActivity";activity.enabled=true;activity.exported=true;activity.permission=RenpyNative.PERMISSION;activity.applicationInfo=info.applicationInfo;
  info.activities=new ActivityInfo[]{activity};Shadows.shadowOf(pm).installPackage(info);
 }
 @Test public void actualLibraryLaunchButtonMarksOnlyTheRegisteredSignedHandoff()throws Exception{
  File base=new File("/storage/yuri-renpy-ci");
  // CI provisions a writable synthetic shared-storage directory; no real device data.
  org.junit.Assume.assumeTrue("CI shared-storage fixture required",base.isDirectory()&&base.canWrite());
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.introShowing=false;
  installSignedCompanion(a);
  assertTrue(RenpyNative.installed(a));assertEquals(a.versionName(),RenpyNative.installedVersion(a));
  File root=Files.createTempDirectory(base.toPath(),"renpy-loader-").toFile();
  try{
   assertTrue(new File(root,"game").mkdir());assertTrue(new File(root,"renpy").mkdir());
   Files.write(new File(root,"renpy/vc_version.py").toPath(),"version = '8.3.4.24120703'\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Files.write(new File(root,"renpy/__init__.py").toPath(),"".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Files.write(new File(root,"renpy/loader.py").toPath(),"# harmless synthetic fixture\nclass TestArchiveHandler:\n    archive_extension = '.g1t'\narchive_handlers.append(TestArchiveHandler)\ndef index_archives():\n    pass\ndef load(name):\n    return None\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Files.write(new File(root,"game/archive.g1t").toPath(),"synthetic archive metadata 12345678".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   assertNotNull(yuri.vnsvault.shared.RenpyGameLoader.inspect(root));
   Game game=new Game("Synthetic RenPy launch","Ren'Py",root,"");game.linked=true;a.games.add(game);a.save();
   String key=yuri.vnsvault.shared.RenpyGameLoader.EXPLICIT_LAUNCH_EXTRA;
   assertFalse("Preparing data alone must not authorize direct launch",RenpyNative.prepareLaunch(a,game).hasExtra(key));
   a.detailTab="Tổng quan";a.detail(game);
   View launch=find(a.findViewById(android.R.id.content),"Khởi chạy");
   assertNotNull(launch);
   while(!launch.isClickable()&&launch.getParent() instanceof View)launch=(View)launch.getParent();
   assertTrue(launch.performClick());
   for(int i=0;i<400&&a.busy;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();Thread.sleep(20);}
   Shadows.shadowOf(Looper.getMainLooper()).idle();
   assertFalse("Launch worker finished",a.busy);
   Intent handed=null;
   for(Intent it;(it=Shadows.shadowOf(a).getNextStartedActivity())!=null;)if(it.getComponent()!=null&&RenpyNative.PACKAGE.equals(it.getComponent().getPackageName()))handed=it;
   assertNotNull("Actual signed plugin handoff",handed);
   assertEquals(RenpyNative.PACKAGE+".LaunchActivity",handed.getComponent().getClassName());
   assertTrue(handed.getBooleanExtra(key,false));assertEquals(game.id,handed.getStringExtra("GAME_ID"));
   assertEquals(root.getCanonicalFile(),new File(handed.getStringExtra("GAME_PATH")).getCanonicalFile());
   assertEquals(PermissionInfo.PROTECTION_SIGNATURE,a.getPackageManager().getPermissionInfo(RenpyNative.PERMISSION,0).protectionLevel&PermissionInfo.PROTECTION_MASK_BASE);
  }finally{a.finish();FilesUtil.remove(root);}
 }
}
