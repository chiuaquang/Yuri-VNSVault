package com.hatkid.mkxpz;
import android.app.Activity;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class RgssDiagnosticsTest {
 @Test public void previousErrorIsScopedToGameAndExportableWithoutNativeLaunch()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  String id="game-a",other="game-b";
  RgssDiagnostics.markGame(a,id);
  File target=RgssDiagnostics.fileFor(a,id);assertNotNull(target);
  assertTrue(target.getParentFile().mkdirs()||target.getParentFile().isDirectory());
  Files.write(target.toPath(),"Example fatal battle error".getBytes(StandardCharsets.UTF_8));
  RgssDiagnostics.markGame(a,other);
  assertEquals("game-b",new String(Files.readAllBytes(new File(AppPaths.runtime(a),"rgss_error_game").toPath()),StandardCharsets.UTF_8));
  assertEquals("Example fatal battle error",new String(RgssDiagnostics.read(a,id),StandardCharsets.UTF_8));
  assertEquals(0,RgssDiagnostics.read(a,other).length);
  assertNull(RgssDiagnostics.fileFor(a,"../game-a"));
  ByteArrayOutputStream output=new ByteArrayOutputStream();
  RgssDiagnostics.append(a,id,output);
  assertTrue(output.toString("UTF-8").contains("Example fatal battle error"));
  RgssDiagnostics.show(a,id);
  android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(dialog);
  assertTrue(org.robolectric.Shadows.shadowOf(dialog).getMessage().toString().contains("Example fatal battle error"));
 }
 @Test public void androidAliasedPrivateRootRetainsSessionAndRejectsChildSymlinks()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  File base=Files.createTempDirectory("yuri-private-root").toFile();
  File real=new File(base,"real");assertTrue(real.mkdir());
  File alias=new File(base,"android-user0");Files.createSymbolicLink(alias.toPath(),real.toPath());
  android.content.Context c=new android.content.ContextWrapper(a){@Override public File getFilesDir(){return alias;}};
  // This is the old bug: the trusted system alias differs from canonical.
  assertNotEquals(alias.getAbsoluteFile(),alias.getCanonicalFile());
  RgssDiagnostics.markGame(c,"battle");
  RgssDiagnostics.config(c,"battle",3,false,false,true,true);
  RgssDiagnostics.event(c,"battle","nativeReturned",0);
  assertTrue(RgssDiagnostics.report(c,"battle").contains("Engine kết thúc"));
  File target=RgssDiagnostics.fileFor(c,"battle");assertNotNull(target);
  Files.write(target.toPath(),"Actual crash".getBytes(StandardCharsets.UTF_8));
  assertTrue(RgssDiagnostics.report(c,"battle").contains("Actual crash"));
  File report=RgssDiagnostics.sessionFile(c,"battle","report.txt");assertNotNull(report);
  assertTrue(com.hatkid.mkxpz.provider.FilesProvider.uriFor(c,report).toString().contains("root%2Fruntime%2Frgss-errors"));
  File bad=new File(target.getParentFile(),"evil.txt");
  Files.createSymbolicLink(bad.toPath(),new File(base,"outside.txt").toPath());
  assertNull(RgssDiagnostics.fileFor(c,"evil"));
 }
 @Test public void recoversOldBootLogWithoutReopeningGame()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  File rt=AppPaths.runtime(a);
  Files.write(new File(rt,"rgss_error_game").toPath(),"old-game".getBytes(StandardCharsets.UTF_8));
  Files.write(new File(rt,"rgss-boot.log").toPath(),"Old boot marker".getBytes(StandardCharsets.UTF_8));
  assertTrue(RgssDiagnostics.report(a,"old-game").contains("Khôi phục nhật ký cũ"));
  assertTrue(RgssDiagnostics.report(a,"old-game").contains("Old boot marker"));
  assertFalse(RgssDiagnostics.report(a,"other-game").contains("Old boot marker"));
 }
 @Test public void stalledBootCheckpointOnlyForMatchingGame()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  RgssDiagnostics.markGame(a,"stalled");
  File boot=new File(AppPaths.runtime(a),"rgss-boot.log");
  Files.write(boot.toPath(),"Preparing RGSS runtime".getBytes(StandardCharsets.UTF_8));
  assertTrue(RgssDiagnostics.report(a,"stalled").contains("Preparing RGSS runtime"));
  RgssDiagnostics.markGame(a,"different");
  assertFalse(RgssDiagnostics.report(a,"stalled").contains("Preparing RGSS runtime"));
 }
 @Test public void recordsExitWithoutScriptAndRetainsPriorSession()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  String id="battle-crash";
  RgssDiagnostics.markGame(a,id);assertEquals(0,RgssDiagnostics.read(a,id).length);
  RgssDiagnostics.config(a,id,3,true,false,true,true);
  RgssDiagnostics.event(a,id,"nativeReturned",0);
  RgssDiagnostics.event(a,id,"activityDestroyed",0);
  String body=RgssDiagnostics.report(a,id);
  assertTrue(body.contains("Engine kết thúc"));
  assertTrue(body.contains("status=0"));assertTrue(body.contains("pathCache=true"));
  assertTrue(body.contains("Không có lỗi script"));
  assertFalse(body.contains("Người dùng yêu cầu thoát"));
  RgssDiagnostics.markGame(a,id);
  body=RgssDiagnostics.report(a,id);
  assertTrue(body.contains("Phiên trước đó"));
  assertTrue(body.contains("Engine kết thúc"));
  assertEquals("",RgssDiagnostics.report(a,"not-my-game"));
  RgssDiagnostics.event(a,id,"userQuit",0);
  assertTrue(RgssDiagnostics.report(a,id).contains("Người dùng yêu cầu thoát"));
  RgssDiagnostics.show(a,id);
  android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();
  assertNotNull(dialog.getButton(android.content.DialogInterface.BUTTON_POSITIVE));
 }
}
