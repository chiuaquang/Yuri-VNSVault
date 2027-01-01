package yuri.vnsvault.vn;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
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
   assertNull(a.pendingSaveExport());alert.dismiss();
  }
  a.finish();
 }

}
