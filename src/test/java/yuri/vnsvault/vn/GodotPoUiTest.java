package yuri.vnsvault.vn;

import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.os.Looper;
import java.io.*;
import java.nio.charset.StandardCharsets;
import org.robolectric.shadows.ShadowActivity;
import android.view.*;
import android.widget.TextView;
import java.nio.file.Files;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class GodotPoUiTest {
 private static View find(View v,String text){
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
    assertNull(open.getData());assertNull(open.getStringExtra("game"));assertEquals(engine,open.getStringExtra("godot_engine"));assertFalse(open.hasExtra("path"));
   }
   ActivityInfo manifest=main.getPackageManager().getActivityInfo(new ComponentName(main,GodotPoActivity.class),0);
   assertFalse(manifest.exported);
  }finally{main.finish();folder.delete();}
  GodotPoActivity editor=Robolectric.buildActivity(GodotPoActivity.class).setup().get();
  try{
   View content=editor.findViewById(android.R.id.content);
   assertNotNull(find(content,"Xưởng Việt hóa"));assertNotNull(find(content,"PO/POT · Beta"));
   assertNotNull(find(content,"Xuất file .po Việt hóa"));
   View open=find(content,"Trích xuất PO/POT");assertNotNull(open);open.performClick();
   org.robolectric.shadows.ShadowActivity.IntentForResult picker=Shadows.shadowOf(editor).getNextStartedActivityForResult();
   assertNotNull(picker);assertEquals(Intent.ACTION_OPEN_DOCUMENT,picker.intent.getAction());
   assertTrue(picker.intent.hasCategory(Intent.CATEGORY_OPENABLE));
  }finally{editor.finish();}
 }
 private static boolean has(View v,String text){return find(v,text)!=null;}
 private static View content(android.app.Activity a){return a.findViewById(android.R.id.content);}
 @Test public void detailOpensRealWorkshopWithGameIdentityAndPrivacy()throws Exception{
  Context c=RuntimeEnvironment.getApplication();File root=new File(c.getCacheDir(),"godot-workshop-fixture");root.mkdirs();
  Game g=new Game("Godot fixture",Game.GODOT47,root,"sample.exe");
  org.robolectric.android.controller.ActivityController<MainActivity> parent=Robolectric.buildActivity(MainActivity.class).setup();
  MainActivity main=parent.get();main.introShowing=false;main.introFirst=false;main.privacy=true;main.detail(g);
  View open=find(content(main),"Xưởng Việt hóa");assertNotNull("visible overview action",open);open.performClick();
  Intent launch=Shadows.shadowOf(main).getNextStartedActivity();
  assertEquals(GodotPoActivity.class.getName(),launch.getComponent().getClassName());assertTrue(launch.getBooleanExtra("privacy",false));
  assertEquals(g.engine,launch.getStringExtra("godot_engine"));assertEquals("",launch.getStringExtra("godot_title"));assertNull(launch.getStringExtra("game"));
  org.robolectric.android.controller.ActivityController<GodotPoActivity> child=Robolectric.buildActivity(GodotPoActivity.class,launch).setup();
  View v=content(child.get());assertTrue(has(v,"Xưởng Việt hóa"));assertTrue(has(v,"Game riêng tư"));assertFalse(has(v,"Godot fixture"));
  assertTrue(has(v,"Chuẩn bị văn bản"));assertTrue(has(v,"Dịch và hiệu đính"));assertTrue(has(v,"Xuất bản dịch"));
  assertNotNull(find(v,"Trích xuất PO/POT"));assertFalse(find(v,"Nhập bản dịch").isEnabled());assertFalse(find(v,"Xuất file .po Việt hóa").isEnabled());
  assertFalse(has(v,"Bật bản dịch khi chơi"));assertFalse(has(v,"Bật Trainer"));
  child.pause().stop().destroy();parent.pause().stop().destroy();
 }
 @Test public void selectedPoPickerAndPagingUseRealCatalog()throws Exception{
  Context c=RuntimeEnvironment.getApplication();
  Game g=new Game("Catalog fixture",Game.GODOT3,new File(c.getCacheDir(),"sample-godot"),"sample.pck");
  Intent intent=new Intent(c,GodotPoActivity.class).putExtra("godot_title",g.title).putExtra("godot_engine",g.engine);
  org.robolectric.android.controller.ActivityController<GodotPoActivity> controller=Robolectric.buildActivity(GodotPoActivity.class,intent).setup();
  GodotPoActivity a=controller.get();View v=content(a);
  find(v,"Trích xuất PO/POT").performClick();
  ShadowActivity.IntentForResult picker=Shadows.shadowOf(a).getNextStartedActivityForResult();assertEquals(Intent.ACTION_OPEN_DOCUMENT,picker.intent.getAction());
  File po=new File(c.getCacheDir(),"godot-test-catalog.po");
  StringBuilder text=new StringBuilder("msgid \"\"\nmsgstr \"\"\n\"Language: en\\n\"\n\n");
  for(int i=0;i<23;i++)text.append("msgid \"Visible dialogue ").append(i).append("\"\nmsgstr \"Localized dialogue ").append(i).append("\"\n\n");
  try(FileOutputStream out=new FileOutputStream(po)){out.write(text.toString().getBytes(StandardCharsets.UTF_8));}
  a.onActivityResult(picker.requestCode,android.app.Activity.RESULT_OK,new Intent().setData(Uri.fromFile(po)));
  for(int i=0;i<100&&!has(v,"Trang 1 / 2");i++){Thread.sleep(20);Shadows.shadowOf(Looper.getMainLooper()).idle();}
  assertTrue("actual picker result parsed",has(v,"Trang 1 / 2"));assertTrue(has(v,"Visible dialogue 0"));assertTrue(find(v,"Nhập bản dịch").isEnabled());
  assertFalse(find(v,"Xuất file .po Việt hóa").isEnabled());assertTrue(find(v,"Xuất từ điển JSON").isEnabled());
  find(v,"Trang sau ›").performClick();assertTrue(has(v,"Trang 2 / 2"));assertTrue(has(v,"Visible dialogue 20"));assertFalse(has(v,"Visible dialogue 0"));
  find(v,"‹ Trang trước").performClick();assertTrue(has(v,"Trang 1 / 2"));
  assertEquals("en",GodotPoActivity.declaredLocale(GodotPo.read(new ByteArrayInputStream(text.toString().getBytes(StandardCharsets.UTF_8)))));
  assertEquals("zh_CN",GodotPoActivity.godotLocale("zh-CN"));assertTrue(GodotPo.validLocale("zh_CN"));assertFalse(GodotPo.validLocale("../vi"));
  controller.pause().stop().destroy();po.delete();
 }
}
