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
 private Game fixture(MainActivity a,String title,boolean linked)throws Exception{
  File root=new File(a.getCacheDir(),"remove-game-ui-"+UUID.randomUUID());root.mkdirs();
  Files.write(new File(root,"Game.exe").toPath(),new byte[]{1,2,3});
  Game g=new Game(title,"RPG Maker MV",root,"index.html");g.linked=linked;a.games.add(g);a.save();return g;
 }
 @Test public void detailShowsWarningCancelThenRemoveAndRestoreSameIdentity()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;
  Game g=fixture(a,"Remove fixture",true);
  File data=new File(a.getFilesDir(),"saves/"+g.id+"/file1.rpgsave");data.getParentFile().mkdirs();Files.write(data.toPath(),new byte[]{4,5});
  File dict=AssistConfig.dictionaryFile(a,g);dict.getParentFile().mkdirs();Files.write(dict.toPath(),new byte[]{6,7});
  a.detail(g);View b=find(a.findViewById(android.R.id.content),"Xóa game");assertNotNull(b);b.performClick();
  AlertDialog warning=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(warning);
  String message=Shadows.shadowOf(warning).getMessage().toString();assertTrue(message.contains(g.title)&&message.contains("không giải phóng dung lượng")&&message.contains("bản dịch"));
  warning.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();idle();assertNotNull(a.find(g.id));assertTrue(a.removedGames().isEmpty());
  b.performClick();warning=ShadowAlertDialog.getLatestAlertDialog();warning.getButton(AlertDialog.BUTTON_POSITIVE).performClick();idle();
  assertNull(a.find(g.id));assertEquals(g.id,a.removedGames().get(0).id);
  assertArrayEquals(new byte[]{1,2,3},Files.readAllBytes(new File(g.root(),"Game.exe").toPath()));
  assertArrayEquals(new byte[]{4,5},Files.readAllBytes(data.toPath()));assertArrayEquals(new byte[]{6,7},Files.readAllBytes(dict.toPath()));
  a.load();assertNull(a.find(g.id));
  a.showRemovedGames();AlertDialog restore=ShadowAlertDialog.getLatestAlertDialog();restore.getListView().performItemClick(null,0,0);idle();
  Game restored=a.find(g.id);assertNotNull(restored);assertEquals(g.port,restored.port);assertTrue(a.removedGames().isEmpty());a.finish();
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
}
