package yuri.vnsvault.vn;

import android.content.*;
import android.content.pm.*;
import android.view.*;
import android.widget.TextView;
import java.io.File;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class GodotPoUiTest {
 private View find(View v,String text){
  if(v instanceof TextView&&text.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View found=find(group.getChildAt(i),text);if(found!=null)return found;}}
  return null;
 }
 @Test public void realGodotEntryOpensPrivateCatalogEditorWithoutGamePath()throws Exception{
  MainActivity main=Robolectric.buildActivity(MainActivity.class).setup().get();main.introShowing=false;
  File folder=Files.createTempDirectory("godot-po-ui").toFile();
  try{
   for(String engine:new String[]{Game.GODOT3,Game.GODOT,Game.GODOT47}){
    Game game=new Game("Fixture",engine,folder,"fixture.pck");
    main.openTranslator(game);
    Intent open=Shadows.shadowOf(main).getNextStartedActivity();
    assertNotNull(open);assertEquals(new ComponentName(main,GodotPoActivity.class),open.getComponent());
    assertNull(open.getData());assertTrue(open.getExtras()==null||open.getExtras().isEmpty());
   }
   ActivityInfo manifest=main.getPackageManager().getActivityInfo(new ComponentName(main,GodotPoActivity.class),0);
   assertFalse(manifest.exported);
  }finally{main.finish();folder.delete();}
  GodotPoActivity editor=Robolectric.buildActivity(GodotPoActivity.class).setup().get();
  try{
   View content=editor.findViewById(android.R.id.content);
   assertNotNull(find(content,"Việt hóa Godot PO/POT · Beta"));
   assertNotNull(find(content,"Xuất PO ngôn ngữ đích"));
   View open=find(content,"Mở catalog PO/POT");assertNotNull(open);open.performClick();
   org.robolectric.shadows.ShadowActivity.IntentForResult picker=Shadows.shadowOf(editor).getNextStartedActivityForResult();
   assertNotNull(picker);assertEquals(Intent.ACTION_OPEN_DOCUMENT,picker.intent.getAction());
   assertTrue(picker.intent.hasCategory(Intent.CATEGORY_OPENABLE));
  }finally{editor.finish();}
 }
}
