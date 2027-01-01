package yuri.vnsvault.vn;
import static org.junit.Assert.*;
import android.content.*;
import android.content.pm.*;
import org.robolectric.Shadows;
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
 @Test public void networkChoiceIsExplicitPerGameAndBoundToOriginalFile()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  File root=Files.createTempDirectory("godot-net-test").toFile(),original=new File(root,"sample.exe");
  Files.write(original.toPath(),new byte[]{1});
  Game g=new Game("Fixture",Game.GODOT47,root,"sample.exe"),other=new Game("Second",Game.GODOT47,root,"sample.exe");
  Game old=new Game("Old",Game.GODOT,root,"sample.exe");
  assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,g));
  assertEquals("Tự động · Offline",GodotNative.networkModeLabel(c,g));
  assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,other));
  GodotNative.setNetworkEnabled(c,g,true);
  assertEquals(GodotNative.PKG47NET,GodotNative.packageFor(c,g));
  assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,other));
  assertEquals(GodotNative.PKG,GodotNative.packageFor(c,old));
  assertFalse(g.json().has("networkEnabled"));
  try{GodotNative.setNetworkEnabled(c,old,true);fail();}catch(IllegalArgumentException expected){}
  assertEquals("yuri.vnsvault.godot47.ImportActivity",GodotNative.importActivity(GodotNative.PKG47NET));
  // Last log refers to actually launched sandbox, not the newly selected mode.
  GodotNative.markLaunched(c,g,GodotNative.PKG47NET);
  GodotNative.setNetworkEnabled(c,g,false);
  assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,g));
  assertEquals(GodotNative.PKG47NET,GodotNative.lastPackage(c,g));
  GodotNative.setNetworkEnabled(c,g,true);
  Files.write(original.toPath(),new byte[]{1,2});
  assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,g));
  assertEquals(2L,original.length());
  original.delete();root.delete();
 }
 /** Install the exact component from the verified network APK manifest, deliberately not package-derived. */
 private static void installImporter(Context c,String pkg,String cls,Signature signature)throws Exception{
  ShadowPackageManager shadow=Shadows.shadowOf(c.getPackageManager());
  PackageInfo info=new PackageInfo();info.packageName=pkg;info.versionName="0.2.74";info.versionCode=5;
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
  installImporter(c,GodotNative.PKG47NET,"yuri.vnsvault.godot47.ImportActivity",signer);
  installImporter(c,GodotNative.PKG47,"yuri.vnsvault.godot47.ImportActivity",signer);
  File root=Files.createTempDirectory("godot-network-launch").toFile(),exe=new File(root,"fixture.exe"),pckDir=new File(root,"pck");
  assertTrue(pckDir.mkdir());File pck=new File(pckDir,"fixture.pck");
  try{
   makeExe(exe);try(RandomAccessFile r=new RandomAccessFile(pck,"rw")){makePck(r,0);}
   Game direct=new Game("EXE",Game.GODOT47,root,exe.getName()),separate=new Game("PCK",Game.GODOT47,pckDir,pck.getName());
   for(Game g:Arrays.asList(direct,separate)){
    assertEquals("Automatic prefers verified installed Internet companion",GodotNative.PKG47NET,GodotNative.packageFor(c,g));
    assertEquals("Tự động · Internet",GodotNative.networkModeLabel(c,g));
    GodotNative.setNetworkEnabled(c,g,true);
    assertTrue("Verified installed network importer",GodotNative.installed(c,g));
    Intent launch=GodotNative.prepare(c,g);
    assertEquals(new ComponentName("yuri.vnsvault.godot47net","yuri.vnsvault.godot47.ImportActivity"),launch.getComponent());
    assertNotNull(pm.resolveActivity(launch,0));
    assertEquals(GodotNative.PKG47NET,GodotNative.get(launch.getStringExtra("token")).pkg);
    assertEquals(g.embeddedExe(),launch.getBooleanExtra("embedded_exe",false));
    assertNull(pm.resolveActivity(new Intent().setClassName("yuri.vnsvault.godot47net","yuri.vnsvault.godot47net.ImportActivity"),0));
    GodotNative.setNetworkEnabled(c,g,false);
    Intent offline=GodotNative.prepare(c,g);
    assertEquals(new ComponentName("yuri.vnsvault.godot47","yuri.vnsvault.godot47.ImportActivity"),offline.getComponent());
    assertNotNull(pm.resolveActivity(offline,0));
    assertEquals(GodotNative.PKG47,GodotNative.get(offline.getStringExtra("token")).pkg);
    assertEquals("Offline · đã chọn",GodotNative.networkModeLabel(c,g));
    GodotNative.setNetworkAutomatic(c,g);
    assertEquals(GodotNative.PKG47NET,GodotNative.packageFor(c,g));
   }
   assertTrue(GodotNative.networkNoticeRequired(c));GodotNative.acceptNetworkNotice(c);assertFalse(GodotNative.networkNoticeRequired(c));
   // An installed unrelated signer must never activate the automatic network route.
   installImporter(c,GodotNative.PKG47NET,"yuri.vnsvault.godot47.ImportActivity",new Signature("ffaa2211"));
   assertEquals(GodotNative.PKG47,GodotNative.packageFor(c,direct));
   assertEquals(GodotNative.PKG47,GodotNative.prepare(c,direct).getComponent().getPackageName());
  }finally{exe.delete();pck.delete();pckDir.delete();root.delete();}
 }
}
