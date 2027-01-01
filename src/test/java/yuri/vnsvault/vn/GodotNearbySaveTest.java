package yuri.vnsvault.vn;
import android.content.Context;
import android.content.pm.*;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.zip.ZipFile;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class GodotNearbySaveTest{
 private static void install(Context c,int version,Signature signer)throws Exception{
  PackageInfo info=new PackageInfo();info.packageName=GodotNative.PKG;info.versionName="0.2.74";info.versionCode=version;info.signatures=new Signature[]{signer};info.applicationInfo=new ApplicationInfo();info.applicationInfo.packageName=GodotNative.PKG;info.applicationInfo.enabled=true;
  Shadows.shadowOf(c.getPackageManager()).installPackage(info);
 }
 private static Signature mainSigner(Context c)throws Exception{Signature signer=new Signature("01112233");PackageInfo main=c.getPackageManager().getPackageInfo(c.getPackageName(),PackageManager.GET_SIGNATURES);main.signatures=new Signature[]{signer};Shadows.shadowOf(c.getPackageManager()).installPackage(main);return signer;}
 private static void send(Context c,Game g,String token,String scope,String rel,File src)throws Exception{try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(src,ParcelFileDescriptor.MODE_READ_ONLY)){GodotNearbySave.accept(c,g.id,token,scope,rel,src.length(),fd);}}
 @Test public void signedCode10MirrorCapabilityAndVerifiedPrimaryFallback()throws Exception{
  Context c=RuntimeEnvironment.getApplication();Signature signer=mainSigner(c);install(c,10,signer);
  File root=Files.createTempDirectory("nearby-game").toFile();Game g=new Game("Fixture",Game.GODOT,root,"sample.pck");
  File original=new File(root,"sample.pck");Files.write(original.toPath(),new byte[]{9,9,9});File src=File.createTempFile("nearby-native-",".sav",c.getCacheDir());Files.write(src.toPath(),new byte[]{1,2,3});
  String token=GodotNearbySave.prepare(c,g,GodotNative.PKG);assertNotNull(token);assertTrue(new File(root,"Yuri Saves").isDirectory());
  try{send(c,g,UUID.randomUUID().toString(),"USERDATA","Saves/Saves1",src);fail("Wrong per-game token");}catch(IOException expected){assertEquals("INVALID_SESSION",expected.getMessage());}
  send(c,g,token,"USERDATA","Saves/Saves1",src);
  File copy=new File(root,"Yuri Saves/userdata/Saves/Saves1");assertArrayEquals(new byte[]{1,2,3},Files.readAllBytes(copy.toPath()));assertArrayEquals(new byte[]{9,9,9},Files.readAllBytes(original.toPath()));
  File zip=File.createTempFile("nearby-zip-",".zip",c.getCacheDir());GameSaveExport.Result result=GodotNearbySave.verifiedFallback(c,g,zip);assertEquals("NEARBY_USERDATA",result.scope);
  try(ZipFile z=new ZipFile(zip)){assertArrayEquals(new byte[]{1,2,3},z.getInputStream(z.getEntry("Saves/Saves1")).readAllBytes());assertNull(z.getEntry("sample.pck"));}
  send(c,g,token,"PACK_ADJACENT","Saves/Saves2",src);
  try{GodotNearbySave.verifiedFallback(c,g,zip);fail("Multiple nearby scopes must not silently merge");}catch(IOException expected){assertTrue(expected.getMessage().contains("nhiều kho"));}
  assertTrue(new File(root,"Yuri Saves/pack-adjacent/Saves/Saves2").delete());
  Files.write(copy.toPath(),new byte[]{4,5,6});
  try{GodotNearbySave.verifiedFallback(c,g,zip);fail("External edit must not be fallback");}catch(IOException expected){assertFalse(zip.exists());}
  try{send(c,g,token,"USERDATA","Saves/Saves1",src);fail("External file must not be overwritten");}catch(IOException expected){assertEquals("MIRROR_CONFLICT",expected.getMessage());}
  assertArrayEquals(new byte[]{4,5,6},Files.readAllBytes(copy.toPath()));
  assertTrue(GodotNearbySave.status(c,g).contains("không ghi đè"));
 }
 @Test public void olderOrWrongPluginCannotCreateNearbyFolderAndProviderRequiresCaller()throws Exception{
  Context c=RuntimeEnvironment.getApplication();Signature signer=mainSigner(c);File root=Files.createTempDirectory("nearby-old").toFile();Game g=new Game("Fixture",Game.GODOT,root,"sample.pck");
  install(c,9,signer);assertNull(GodotNearbySave.prepare(c,g,GodotNative.PKG));assertFalse(new File(root,"Yuri Saves").exists());
  install(c,10,new Signature("ffaa2211"));assertNull(GodotNearbySave.prepare(c,g,GodotNative.PKG));assertFalse(new File(root,"Yuri Saves").exists());
  GodotNearbySaveProvider p=new GodotNearbySaveProvider();ProviderInfo info=new ProviderInfo();info.packageName=c.getPackageName();info.name=GodotNearbySaveProvider.class.getName();info.applicationInfo=c.getApplicationInfo();info.authority=GodotNearbySave.AUTHORITY;info.exported=true;info.readPermission=GodotNative.PERMISSION;info.writePermission=GodotNative.PERMISSION;p.attachInfo(c,info);
  try{p.call("write",UUID.randomUUID().toString(),new Bundle());fail("Unauthorized caller");}catch(SecurityException expected){}
 }
}
