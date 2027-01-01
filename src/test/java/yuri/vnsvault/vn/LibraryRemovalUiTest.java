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

 private void awaitMissing(MainActivity a)throws Exception{
  for(int i=0;i<400;i++){idle();if(!a.missingGamesChecking)return;Thread.sleep(20);}
  fail("Missing library path check timed out");
 }
 @Test public void returningFromFileManagerRemovesOnlyConfirmedMissingGameTargets()throws Exception{
  org.robolectric.android.controller.ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup();
  MainActivity a=controller.get();a.introShowing=false;a.privacy=false;
  Game copied=fixture(a,"Deleted imported copy",false),linked=fixture(a,"Deleted linked game",true),intact=fixture(a,"Existing game",true);
  File common=new File(a.getFilesDir(),"games/shared-"+UUID.randomUUID());assertTrue(common.mkdirs());
  Game exe=new Game("Deleted original EXE",Game.GODOT47,common,"Sample.exe"),pck=new Game("Deleted main PCK",Game.GODOT,common,"main.pck"),asar=new Game("Deleted ASAR","TyranoScript",common,"index.html");asar.asar="app.asar";
  exe.linked=true;pck.linked=true;asar.linked=true;
  for(String name:new String[]{"Sample.exe","main.pck","app.asar","untouched.txt"})Files.write(new File(common,name).toPath(),new byte[]{3});
  a.games.addAll(Arrays.asList(exe,pck,asar));
  File publicRoot=new File(android.os.Environment.getExternalStorageDirectory(),"YuriDenied-"+UUID.randomUUID());
  Game denied=new Game("Unavailable public storage","RPG Maker MV",publicRoot,"index.html");denied.linked=true;a.games.add(denied);
  File save=new File(a.getFilesDir(),"saves/"+copied.id+"/file1.rpgsave");save.getParentFile().mkdirs();Files.write(save.toPath(),new byte[]{4,5});
  File dict=AssistConfig.dictionaryFile(a,copied);dict.getParentFile().mkdirs();Files.write(dict.toPath(),new byte[]{6,7});
  a.save();a.tab="Thư viện";a.render();awaitMissing(a);
  controller.pause();
  // The user deletes the actual targets with a file manager while Yuri is paused.
  FilesUtil.remove(copied.root());FilesUtil.remove(linked.root());
  Files.delete(new File(common,"Sample.exe").toPath());Files.delete(new File(common,"main.pck").toPath());Files.delete(new File(common,"app.asar").toPath());
  controller.resume();awaitMissing(a);
  for(Game g:Arrays.asList(copied,linked,exe,pck,asar)){
   assertNull(g.title,a.find(g.id));assertTrue(a.removedGames().stream().anyMatch(x->x.id.equals(g.id)));
   assertNull(find(a.findViewById(android.R.id.content),g.title));
  }
  assertNotNull(find(a.findViewById(android.R.id.content),intact.title));assertNotNull(a.find(denied.id));
  assertTrue(new File(common,"untouched.txt").isFile());assertArrayEquals(new byte[]{4,5},Files.readAllBytes(save.toPath()));assertArrayEquals(new byte[]{6,7},Files.readAllBytes(dict.toPath()));
  a.load();assertNull(a.find(copied.id));assertNotNull(a.find(intact.id));
  // Reimporting the same path preserves the removed game's identity.
  copied.root().mkdirs();Files.write(new File(copied.root(),"index.html").toPath(),new byte[]{1});
  a.registerReviewedGames(Collections.singletonList(new Game("Restored copy","RPG Maker MV",copied.root(),"index.html")));assertNotNull(a.find(copied.id));assertEquals(copied.port,a.find(copied.id).port);
  controller.pause().stop().destroy();
 }
 @Test public void absenceProofRequiresVisibleParentAndNeverTreatsUnavailableRootsAsDeleted()throws Exception{
  File root=Files.createTempDirectory("missing-path-proof").toFile();
  try{
   Game absent=new Game("Absent","RPG Maker MV",new File(root,"Deleted/Folder"),"index.html");
   LibraryPresence.Target target=new LibraryPresence.Target(absent);
   assertTrue(LibraryPresence.confirmedAbsent(target,Collections.singletonList(new LibraryPresence.Root(root,false))));
   assertFalse(LibraryPresence.confirmedAbsent(target,Collections.emptyList()));
   assertFalse(LibraryPresence.confirmedAbsent(target,Collections.singletonList(new LibraryPresence.Root(new File(root,"Deleted"),false))));
   File android=new File(root,"Android");assertTrue(android.mkdir());
   Game restricted=new Game("Restricted","RPG Maker MV",new File(android,"data/game"),"index.html");
   assertFalse(LibraryPresence.confirmedAbsent(new LibraryPresence.Target(restricted),Collections.singletonList(new LibraryPresence.Root(root,true))));
   File existing=new File(root,"CaseGame");assertTrue(existing.mkdir());
   Game spelling=new Game("Alternate case","RPG Maker MV",new File(root,"casegame"),"index.html");
   assertFalse(LibraryPresence.confirmedAbsent(new LibraryPresence.Target(spelling),Collections.singletonList(new LibraryPresence.Root(root,false))));
   Game folder=new Game("Incomplete folder","RPG Maker MV",existing,"index.html");
   assertFalse(LibraryPresence.confirmedAbsent(new LibraryPresence.Target(folder),Collections.singletonList(new LibraryPresence.Root(root,false))));
   java.nio.file.Path alias=new File(root,"alias").toPath();Files.createSymbolicLink(alias,new File(root,"unmounted").toPath());
   try{Game notSure=new Game("Alias","RPG Maker MV",new File(alias.toFile(),"game"),"index.html");assertFalse(LibraryPresence.confirmedAbsent(new LibraryPresence.Target(notSure),Collections.singletonList(new LibraryPresence.Root(root,false))));}finally{Files.deleteIfExists(alias);}
  }finally{FilesUtil.remove(root);}
 }

}
