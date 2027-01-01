package yuri.vnsvault.vn;
import static org.junit.Assert.*;
import android.content.*;
import android.content.pm.*;
import org.robolectric.Shadows;
import org.robolectric.Robolectric;
import android.view.*;
import android.widget.TextView;
import org.robolectric.shadows.ShadowPackageManager;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class GodotNetworkModeTest {
 @Test public void missingNetworkFallsBackAndOldPreferencesDoNotChangeOriginalFile()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  File root=Files.createTempDirectory("godot-net-test").toFile(),original=new File(root,"sample.exe");
  Files.write(original.toPath(),new byte[]{1});
  Game g=new Game("Fixture",Game.GODOT47,root,"sample.exe"),other=new Game("Second",Game.GODOT47,root,"sample.exe");
  Game old=new Game("Old",Game.GODOT,root,"sample.exe");
  c.getSharedPreferences("godot-network-mode",0).edit().putString(g.id,"OFFLINE").putString(other.id,"old-file-grant").apply();
  assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,g));
  assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,other));
  assertEquals(GodotNative.PKG,GodotNative.packageFor(c,old));
  assertFalse(g.json().has("networkEnabled"));
  assertEquals("yuri.vnsvault.godot47.ImportActivity",GodotNative.importActivity(GodotNative.PKG47NET));
  // Previous logs remain attached to actual launched sandbox, not the next selected runtime.
  GodotNative.markLaunched(c,g,GodotNative.PKG47NET);
  assertEquals(GodotNative.PKG47NET,GodotNative.lastPackage(c,g));
  assertArrayEquals(new byte[]{1},Files.readAllBytes(original.toPath()));
  original.delete();root.delete();
 }
 /** Install the exact component from the verified network APK manifest, deliberately not package-derived. */
 private static void installImporter(Context c,String pkg,String cls,Signature signature)throws Exception{
  installImporter(c,pkg,cls,signature,6);
 }
 private static void installImporter(Context c,String pkg,String cls,Signature signature,int version)throws Exception{
  ShadowPackageManager shadow=Shadows.shadowOf(c.getPackageManager());
  PackageInfo info=new PackageInfo();info.packageName=pkg;info.versionName="0.2.74";info.versionCode=version;
  info.signatures=new Signature[]{signature};
  info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=pkg;info.applicationInfo.enabled=true;
  ActivityInfo activity=new ActivityInfo();activity.packageName=pkg;activity.name=cls;activity.enabled=true;activity.exported=true;
  activity.permission=GodotNative.PERMISSION;activity.applicationInfo=info.applicationInfo;info.activities=new ActivityInfo[]{activity};
  shadow.installPackage(info);
 }
 static void u16(RandomAccessFile r,int n)throws IOException{r.writeShort(Short.reverseBytes((short)n));}
 static void u32(RandomAccessFile r,long n)throws IOException{r.writeInt(Integer.reverseBytes((int)n));}
 static void u64(RandomAccessFile r,long n)throws IOException{r.writeLong(Long.reverseBytes(n));}
 static void makePck(RandomAccessFile r,long start)throws IOException{
  r.seek(start);u32(r,0x43504447L);u32(r,4);u32(r,4);u32(r,7);u32(r,2);u32(r,2);u64(r,112);u64(r,128);
  r.seek(start+112);r.write(new byte[]{'E','C','F','G'});
  r.seek(start+128);u32(r,1);byte[] name="project.binary".getBytes(java.nio.charset.StandardCharsets.UTF_8);
  u32(r,name.length);r.write(name);u64(r,0);u64(r,4);r.write(new byte[16]);u32(r,0);
 }
 static void makeExe(File f)throws IOException{
  try(RandomAccessFile r=new RandomAccessFile(f,"rw")){
   long start=1536;makePck(r,start);long length=r.getFilePointer()-start;u64(r,length);u32(r,0x43504447L);
   r.seek(0);u16(r,0x5a4d);r.seek(60);u32(r,128);
   r.seek(128);u32(r,0x4550);u16(r,0x8664);u16(r,2);r.write(new byte[12]);u16(r,240);u16(r,0);u16(r,0x20b);
   r.seek(128+24+240);r.write(new byte[]{'.','t','e','x','t',0,0,0});u32(r,512);u32(r,4096);u32(r,512);u32(r,1024);r.write(new byte[16]);
   r.write(new byte[]{'p','c','k',0,0,0,0,0});u32(r,8);u32(r,8192);u32(r,length+12);u32(r,start);r.write(new byte[16]);
  }
 }
 @Test public void actualPreparedIntentResolvesRealImporterForNetworkExeAndPack()throws Exception{
  Context c=RuntimeEnvironment.getApplication();PackageManager pm=c.getPackageManager();
  Signature signer=new Signature("01112233");
  PackageInfo main=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);
  main.signatures=new Signature[]{signer};Shadows.shadowOf(pm).installPackage(main);
  installImporter(c,GodotNative.PKG47NET,"yuri.vnsvault.godot47.ImportActivity",signer,5);
  installImporter(c,GodotNative.PKG47,"yuri.vnsvault.godot47.ImportActivity",signer);
  File root=Files.createTempDirectory("godot-network-launch").toFile(),exe=new File(root,"fixture.exe"),pckDir=new File(root,"pck");
  assertTrue(pckDir.mkdir());File pck=new File(pckDir,"fixture.pck");
  try{
   makeExe(exe);try(RandomAccessFile r=new RandomAccessFile(pck,"rw")){makePck(r,0);}
   Game direct=new Game("EXE",Game.GODOT47,root,exe.getName()),separate=new Game("PCK",Game.GODOT47,pckDir,pck.getName());
   File preservedSave=new File(root,"old-save.dat");Files.write(preservedSave.toPath(),new byte[]{7,8,9});
   byte[] original=Files.readAllBytes(exe.toPath()),packOriginal=Files.readAllBytes(pck.toPath());
   // Older explicit modes must not suppress the automatic network route.
   c.getSharedPreferences("godot-network-mode",0).edit().putString(direct.id,"OFFLINE").putString(separate.id,"old-file-grant").apply();
   assertEquals(GodotNative.PKG47NET,GodotNative.packageFor(c,direct)); // code5
   installImporter(c,GodotNative.PKG47NET,"yuri.vnsvault.godot47.ImportActivity",signer,6);
   for(Game g:Arrays.asList(direct,separate)){
    assertEquals("Automatic prefers verified installed Internet companion",GodotNative.PKG47NET,GodotNative.packageFor(c,g));
    assertTrue("Verified installed network importer",GodotNative.installed(c,g));
    Intent launch=GodotNative.prepare(c,g);
    assertEquals(new ComponentName("yuri.vnsvault.godot47net","yuri.vnsvault.godot47.ImportActivity"),launch.getComponent());
    assertNotNull(pm.resolveActivity(launch,0));
    assertEquals(GodotNative.PKG47NET,GodotNative.get(launch.getStringExtra("token")).pkg);
    assertEquals(g.embeddedExe(),launch.getBooleanExtra("embedded_exe",false));
    assertNull(pm.resolveActivity(new Intent().setClassName("yuri.vnsvault.godot47net","yuri.vnsvault.godot47net.ImportActivity"),0));
    assertEquals(1,GodotNative.get(launch.getStringExtra("token")).files.size());
    assertEquals(g.embeddedExe()?exe:pck,GodotNative.get(launch.getStringExtra("token")).files.get(0));
    assertTrue(GodotNative.networkNoticeRequired(c,g));
    GodotNative.markLaunched(c,g,GodotNative.PKG47NET);
    assertFalse(GodotNative.networkNoticeRequired(c,g));
   }
   assertArrayEquals(original,Files.readAllBytes(exe.toPath()));
   assertArrayEquals(packOriginal,Files.readAllBytes(pck.toPath()));
   assertArrayEquals(new byte[]{7,8,9},Files.readAllBytes(preservedSave.toPath()));
   preservedSave.delete();
   // An installed unrelated signer must never activate the automatic network route.
   installImporter(c,GodotNative.PKG47NET,"yuri.vnsvault.godot47.ImportActivity",new Signature("ffaa2211"));
   assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,direct));
   Intent offline=GodotNative.prepare(c,direct);
   assertEquals(new ComponentName("yuri.vnsvault.godot47","yuri.vnsvault.godot47.ImportActivity"),offline.getComponent());
   assertNotNull(pm.resolveActivity(offline,0));
   assertEquals(GodotNative.PKG47,GodotNative.get(offline.getStringExtra("token")).pkg);
   assertEquals(GodotNative.PKG47NET,GodotNative.lastPackage(c,direct));
   GodotNative.markLaunched(c,direct,GodotNative.PKG47);
   assertTrue(GodotNative.networkNoticeRequired(c,direct));
  }finally{exe.delete();pck.delete();pckDir.delete();root.delete();}
 }
 private static boolean textContains(View v,String text){
  if(v instanceof TextView&&((TextView)v).getText()!=null&&((TextView)v).getText().toString().contains(text))return true;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++)if(textContains(group.getChildAt(i),text))return true;}
  return false;
 }
 @Test @Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
 public void realGameConfigurationHasNoNetworkModeControl()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  a.introShowing=false;a.privacy=false;
  File root=Files.createTempDirectory("godot-config").toFile(),exe=new File(root,"fixture.exe");makeExe(exe);
  try{
   Game game=new Game("Fixture",Game.GODOT47,root,exe.getName());
   a.detailId=game.id;a.detailTab="Cấu hình";a.detail(game);
   View panel=a.findViewById(android.R.id.content);
   assertTrue(textContains(panel,"Cấu hình khởi chạy"));
   assertTrue(textContains(panel,"Nhật ký lỗi lần trước"));
   assertTrue(textContains(panel,"Đổi tệp EXE gốc"));
   assertFalse("No game-network selector row",textContains(panel,"Mạng game"));
   assertFalse(textContains(panel,"Internet · đã chọn"));
   assertFalse(textContains(panel,"Mạng Godot"));
  }finally{a.finish();exe.delete();root.delete();}
 }
}
