package yuri.vnsvault.godot47;
import static org.junit.Assert.*;
import android.content.Context;
import android.content.pm.*;
import android.Manifest;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.*;

/** Distinct network APK, no storage grants; Android OS permissions verified again by aapt on output APK. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class NetworkManifestTest {
 @Test public void separateRuntimeIdentityAndInternetOnlyPermission()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  assertEquals("yuri.vnsvault.godot47net",c.getPackageName());
  PackageManager pm=c.getPackageManager();
  PackageInfo info=pm.getPackageInfo(c.getPackageName(),PackageManager.GET_PERMISSIONS);
  Set<String> permissions=new HashSet<>(Arrays.asList(info.requestedPermissions));
  assertTrue(permissions.contains(Manifest.permission.INTERNET));
  assertTrue(permissions.contains("yuri.vnsvault.permission.GODOT_BRIDGE"));
  for(String permission:permissions)assertTrue(permission,permission.equals(Manifest.permission.INTERNET)||permission.equals("yuri.vnsvault.permission.GODOT_BRIDGE")||permission.equals("yuri.vnsvault.godot47net.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"));
  assertEquals("yuri.vnsvault.godot47net.direct",DirectPackProvider.AUTHORITY);
  assertEquals("yuri.vnsvault.godot47net.lastlog",LastLogProvider.AUTHORITY);
  ProviderInfo direct=pm.resolveContentProvider(DirectPackProvider.AUTHORITY,0);
  ProviderInfo logs=pm.resolveContentProvider(LastLogProvider.AUTHORITY,0);
  assertNotNull(direct);assertNotNull(logs);
  assertFalse(direct.exported);assertTrue(logs.exported);
  assertEquals("yuri.vnsvault.permission.GODOT_BRIDGE",logs.readPermission);
 }
}
