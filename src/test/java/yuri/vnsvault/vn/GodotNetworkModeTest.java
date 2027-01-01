package yuri.vnsvault.vn;
import static org.junit.Assert.*;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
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
}
