package yuri.vnsvault.vn;

import android.app.AlertDialog;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class LibraryRemovalUiTest {
 private View find(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View match=find(g.getChildAt(i),text);if(match!=null)return match;}}
  return null;
 }
 private static void idle(){Shadows.shadowOf(Looper.getMainLooper()).idle();}
 private void await(MainActivity a)throws Exception{
  for(int i=0;i<400;i++){idle();if(!a.busy)return;Thread.sleep(20);}
  fail("Delete game task timed out");
 }
 private Game fixture(MainActivity a,String title,boolean linked)throws Exception{
  File root=new File(new File(a.getFilesDir(),"games"),"remove-game-ui-"+UUID.randomUUID());root.mkdirs();
  Files.write(new File(root,"Game.exe").toPath(),new byte[]{1,2,3});
  Files.write(new File(root,"index.html").toPath(),new byte[]{1});
  File script=new File(root,"js/rpg_core.js");script.getParentFile().mkdirs();Files.write(script.toPath(),new byte[]{2});
  Game g=new Game(title,"RPG Maker MV",root,"index.html");g.linked=linked;a.games.add(g);a.save();return g;
 }
 private AlertDialog menu(MainActivity a,Game g){
  a.detailId=null;a.tab="Thư viện";a.query="";a.category="Tất cả";a.render();
  View title=find(a.findViewById(android.R.id.content),g.title);assertNotNull(title);
  while(title!=null&&!title.isLongClickable()){ViewParent p=title.getParent();title=p instanceof View?(View)p:null;}
  assertNotNull("Actual library card long-press target",title);assertTrue(title.performLongClick());idle();
  AlertDialog menu=ShadowAlertDialog.getLatestAlertDialog();
  assertEquals("Xóa khỏi thư viện",menu.getListView().getAdapter().getItem(6).toString());
  assertEquals("Xóa game",menu.getListView().getAdapter().getItem(7).toString());
  assertEquals("No chat in library menu",8,menu.getListView().getAdapter().getCount());
  return menu;
 }
 private AlertDialog physicalWarning(MainActivity a,Game g)throws Exception{
  AlertDialog menu=menu(a,g);menu.getListView().performItemClick(null,7,7);await(a);
  AlertDialog warning=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(warning);
  String message=Shadows.shadowOf(warning).getMessage().toString();
  assertTrue(message.contains(g.root().getCanonicalPath())&&message.contains("Không thể hoàn tác")&&message.contains("xuất save"));
  return warning;
 }
 @Test public void longPressSoftRemovalWarningCancelThenRestoreSameIdentity()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;a.privacy=false;
  Game g=fixture(a,"Remove fixture",true);
  File data=new File(a.getFilesDir(),"saves/"+g.id+"/file1.rpgsave");data.getParentFile().mkdirs();Files.write(data.toPath(),new byte[]{4,5});
  File dict=AssistConfig.dictionaryFile(a,g);dict.getParentFile().mkdirs();Files.write(dict.toPath(),new byte[]{6,7});
  a.detail(g);assertNull("Deletion is not in the Overview panel",find(a.findViewById(android.R.id.content),"Xóa game"));
  AlertDialog menu=menu(a,g);menu.getListView().performItemClick(null,6,6);idle();
  AlertDialog warning=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(warning);
  String message=Shadows.shadowOf(warning).getMessage().toString();assertTrue(message.contains(g.title)&&message.contains("không giải phóng dung lượng")&&message.contains("bản dịch"));
  warning.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();idle();assertNotNull(a.find(g.id));assertTrue(a.removedGames().isEmpty());
  menu=menu(a,g);menu.getListView().performItemClick(null,6,6);idle();warning=ShadowAlertDialog.getLatestAlertDialog();warning.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();
  assertNull(a.find(g.id));assertEquals(g.id,a.removedGames().get(0).id);
  assertArrayEquals(new byte[]{1,2,3},Files.readAllBytes(new File(g.root(),"Game.exe").toPath()));
  assertArrayEquals(new byte[]{4,5},Files.readAllBytes(data.toPath()));assertArrayEquals(new byte[]{6,7},Files.readAllBytes(dict.toPath()));
  a.load();assertNull(a.find(g.id));
  a.showRemovedGames();AlertDialog restore=ShadowAlertDialog.getLatestAlertDialog();restore.getListView().performItemClick(null,0,0);idle();
  Game restored=a.find(g.id);assertNotNull(restored);assertEquals(g.port,restored.port);assertTrue(a.removedGames().isEmpty());a.finish();
 }
 @Test public void physicalDeletionCancelRunningLockAndSuccessfulDeleteUseSeparateMenu()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;a.privacy=false;
  Game g=fixture(a,"Physical deletion fixture",false);
  File data=new File(a.getFilesDir(),"saves/"+g.id+"/file1.rpgsave");data.getParentFile().mkdirs();Files.write(data.toPath(),new byte[]{4,5});
  AlertDialog warning=physicalWarning(a,g);
  warning.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();idle();assertNotNull(a.find(g.id));assertTrue(g.root().isDirectory());
  warning=physicalWarning(a,g);
  try(com.hatkid.mkxpz.RgssGameLock lock=com.hatkid.mkxpz.RgssGameLock.acquire(a,g.id)){
   warning.getButton(AlertDialog.BUTTON_POSITIVE).performClick();await(a);
   AlertDialog blocked=ShadowAlertDialog.getLatestAlertDialog();
   assertTrue(Shadows.shadowOf(blocked).getMessage().toString().contains("Game đang chạy"));assertTrue(g.root().isDirectory());assertNotNull(a.find(g.id));blocked.dismiss();
  }
  warning=physicalWarning(a,g);warning.getButton(AlertDialog.BUTTON_POSITIVE).performClick();await(a);
  assertFalse(g.root().exists());assertNull(a.find(g.id));assertTrue(a.removedGames().isEmpty());
  assertArrayEquals(new byte[]{4,5},Files.readAllBytes(data.toPath()));a.finish();
 }
 @Test public void gameMenuWarningRespectsPrivacyAndReimportRestoresSameId()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;
  Game g=fixture(a,"Sensitive fixture name",false);a.privacy=true;a.gameMenu(g);
  AlertDialog menu=ShadowAlertDialog.getLatestAlertDialog();menu.getListView().performItemClick(null,6,6);idle();
  AlertDialog warning=ShadowAlertDialog.getLatestAlertDialog();String message=Shadows.shadowOf(warning).getMessage().toString();
  assertTrue(message.contains("Game riêng tư"));assertFalse(message.contains(g.title));
  warning.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();assertNull(a.find(g.id));
  Game again=new Game("New detection","RPG Maker MV",g.root(),"index.html");a.registerReviewedGames(Collections.singletonList(again));assertNotNull(a.find(g.id));assertNull(a.find(again.id));assertTrue(a.removedGames().isEmpty());a.finish();
 }
 @Test public void wolfBetaLabelDoesNotChangeStoredEngineOrOtherGames()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;a.privacy=false;
  Game wolf=fixture(a,"Wolf beta fixture",false);wolf.engine=Game.WOLF;wolf.creator="Fixture creator";a.save();
  assertEquals("WOLF RPG Editor",wolf.json().getString("engine"));
  assertEquals(Game.WOLF,new Game(wolf.json()).engine);
  assertEquals("WOLF RPG · Beta",a.shortEngine(wolf));
  assertNotNull(find(a.card(wolf),"WOLF RPG · Beta"));
  assertNotNull(find(a.listCard(wolf),"WOLF RPG · Beta"));
  a.detail(wolf);assertNotNull(find(a.findViewById(android.R.id.content),"WOLF RPG Editor · Beta"));
  a.detailId=null;a.tab="Engine";a.render();assertNotNull(find(a.findViewById(android.R.id.content),"WOLF RPG Editor · Beta"));
  assertEquals("RPG Maker MV",Game.engineDisplay("RPG Maker MV"));a.finish();
 }

}
