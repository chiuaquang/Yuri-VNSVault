package yuri.vnsvault.vn;

import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.view.*;
import android.widget.TextView;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class GodotPlayOnlyUiTest {
 private static View find(View v,String text){
  if(text.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View found=find(group.getChildAt(i),text);if(found!=null)return found;}}
  return null;
 }
 private static View content(MainActivity a){return a.findViewById(android.R.id.content);}
 @Test public void godotDetailAndHelpArePlayOnlyAndKeepSaveAndDiagnostics()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;
  File root=Files.createTempDirectory("godot-play-only").toFile();
  try{
   for(String engine:new String[]{Game.GODOT3,Game.GODOT,Game.GODOT47}){
    Game g=new Game("Fixture "+engine,engine,root,"fixture.pck");
    a.detail(g);View v=content(a);
    assertNull(find(v,"Xưởng Việt hóa"));assertNull(find(v,"Dịch trò chơi"));
    assertNotNull(find(v,"Trợ giúp Godot"));assertNotNull(find(v,"Thư mục"));
    a.assistMenu(g);
    AlertDialog help=ShadowAlertDialog.getLatestAlertDialog();
    assertTrue(Shadows.shadowOf(help).getMessage().toString().contains("chỉ hỗ trợ chơi game"));
    assertEquals("Đóng",help.getButton(AlertDialog.BUTTON_POSITIVE).getText().toString());
    assertEquals("Nhật ký lỗi lần trước",help.getButton(AlertDialog.BUTTON_NEUTRAL).getText().toString());
    help.dismiss();
    a.detailTab="Lưu game";a.detail(g);v=content(a);
    assertNotNull(find(v,"Xuất file save game (ZIP)"));assertNotNull(find(v,"Khôi phục từ ZIP"));
    assertNull(find(v,"Dịch trò chơi"));
    a.detailTab="Cấu hình";a.detail(g);v=content(a);
    assertNotNull(find(v,"Nhật ký lỗi lần trước"));assertNull(find(v,"Dịch trò chơi"));
    assertFalse(TranslationCore.supports(g));a.openTranslator(g);
    assertNull(Shadows.shadowOf(a).getNextStartedActivity());
   }
   try{a.getPackageManager().getActivityInfo(new ComponentName(a.getPackageName(),a.getPackageName()+".GodotPoActivity"),0);fail("PO editor must not be registered");}catch(PackageManager.NameNotFoundException expected){}
  }finally{a.finish();root.delete();}
 }
 @Test public void translationTabStillListsOtherEnginesButNeverGodot()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();a.introShowing=false;a.privacy=false;
  File root=Files.createTempDirectory("translation-tab").toFile();
  try{
   a.games.clear();
   for(String engine:new String[]{Game.GODOT3,Game.GODOT,Game.GODOT47})a.games.add(new Game("Only "+engine,engine,root,"fixture.pck"));
   Game renpy=new Game("Renpy fixture","Ren'Py",root,"fixture.exe");
   Game mv=new Game("MV fixture","RPG Maker MV",root,"index.html");
   a.games.add(renpy);a.games.add(mv);
   a.tab="Việt hóa";a.render();
   View v=content(a);
   for(String engine:new String[]{Game.GODOT3,Game.GODOT,Game.GODOT47})assertNull(find(v,"Only "+engine));
   assertNotNull(find(v,renpy.title));assertNotNull(find(v,mv.title));
   assertTrue(TranslationCore.supports(renpy));assertTrue(TranslationCore.supports(mv));
   a.detail(renpy);assertNotNull(find(content(a),"Dịch trò chơi"));
   a.openTranslator(renpy);
   Intent intent=Shadows.shadowOf(a).getNextStartedActivity();
   assertNotNull(intent);assertEquals(new ComponentName(a,TranslatorActivity.class),intent.getComponent());
  }finally{a.finish();root.delete();}
 }
}
