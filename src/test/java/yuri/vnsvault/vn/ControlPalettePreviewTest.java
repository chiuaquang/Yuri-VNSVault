package yuri.vnsvault.vn;

import android.app.Activity;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import com.hatkid.mkxpz.touch.TouchOverlay;
import com.hatkid.mkxpz.touch.TouchLayout;
import com.hatkid.mkxpz.touch.TouchControl;
import com.hatkid.mkxpz.ui.QuickGameMenu;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.io.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

/** Actual Android Views on a synthetic tile map (not gameplay footage). */
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w780dp-h360dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ControlPalettePreviewTest {
 private static final int W=780,H=360;
 private static FrameLayout.LayoutParams full(){return new FrameLayout.LayoutParams(-1,-1);}
 private static void layout(View v){Shadows.shadowOf(Looper.getMainLooper()).idle();v.measure(View.MeasureSpec.makeMeasureSpec(W,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(H,View.MeasureSpec.EXACTLY));v.layout(0,0,W,H);Shadows.shadowOf(Looper.getMainLooper()).idle();v.measure(View.MeasureSpec.makeMeasureSpec(W,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(H,View.MeasureSpec.EXACTLY));v.layout(0,0,W,H);}
 private static View find(View v,String label){if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View r=find(g.getChildAt(i),label);if(r!=null)return r;}}return null;}
 private static void render(View root,String name)throws Exception{layout(root);Bitmap b=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);root.draw(new Canvas(b));File directory=new File("build/controls-preview");assertTrue(directory.isDirectory()||directory.mkdirs());try(FileOutputStream o=new FileOutputStream(new File(directory,name+".png"))){assertTrue(b.compress(Bitmap.CompressFormat.PNG,100,o));}}
 private static class MapDemo extends View {
  Paint p=new Paint();MapDemo(Activity a){super(a);}
  private void rect(Canvas c,int x,int y,int w,int h,int color){p.setColor(color);c.drawRect(x,y,x+w,y+h,p);}
  @Override protected void onDraw(Canvas c){c.drawColor(Color.BLACK);int left=154,right=626;rect(c,left,14,right-left,326,0xff496a4e);for(int x=left;x<right;x+=16)for(int y=14;y<340;y+=16){int k=((x/16)*17+(y/16)*31)%4;rect(c,x,y,16,16,new int[]{0xff4b7052,0xff567a59,0xff49694e,0xff557151}[k]);rect(c,x+6,y+8,2,4,0xff365e40);}for(int y=14;y<340;y+=16){rect(c,338,y,104,16,0xffbcb39b);rect(c,338,y+15,104,1,0xff98927f);for(int x=348+(y/16%2)*18;x<438;x+=34)rect(c,x,y,1,15,0xff98927f);}for(int j=0;j<4;j++){int x=177+j*37;rect(c,x,50,21,33,0xff253d34);rect(c,x-5,42,31,22,0xff355841);rect(c,x+2,74,6,15,0xff836044);}rect(c,484,45,113,83,0xff8e7761);rect(c,474,32,132,38,0xff5e4342);rect(c,512,86,20,42,0xff593a31);rect(c,548,86,30,18,0xffb8cad1);rect(c,382,176,16,27,0xff26343c);rect(c,384,164,12,14,0xffe2c7a1);rect(c,381,161,18,9,0xff80584a);rect(c,202,267,376,56,0xc722252d);p.setColor(Color.WHITE);p.setTextSize(16);p.setAntiAlias(true);c.drawText("Bản xem trước điều khiển Yuri",221,290,p);p.setTextSize(13);c.drawText("Màn thử nghiệm • không phải game thật",221,310,p);}
 }
 @Test public void renderAndUsePaletteAndEditor()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout root=new FrameLayout(a);a.setContentView(root);MapDemo game=new MapDemo(a);root.addView(game,full());AtomicInteger touches=new AtomicInteger();game.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN)touches.incrementAndGet();return true;});
  TouchOverlay touch=new TouchOverlay(a,"palette-preview-v42",false,(k,d)->{});touch.setGlobal(68,100,true);touch.setVisibility(View.GONE);root.addView(touch,full());
  ImageButton launcher=QuickGameMenu.iconButton(a,QuickGameMenu.PAD,"Mở điều khiển game",false);FrameLayout.LayoutParams m=new FrameLayout.LayoutParams(32,32,Gravity.TOP|Gravity.RIGHT);m.setMargins(0,14,14,0);root.addView(launcher,m);
  QuickGameMenu menu=new QuickGameMenu(a);root.addView(menu,full());menu.setOnVisibility(open->launcher.setVisibility(open||touch.isEditing()?View.GONE:View.VISIBLE));menu.setOnToolsVisibility(open->touch.setVisibility(open?View.GONE:View.VISIBLE));
  touch.setListener(new TouchOverlay.Listener(){public void onLayoutSaved(TouchLayout l){}public void onEditorClosed(){launcher.setVisibility(View.VISIBLE);}});
  Runnable noop=()->{};List<QuickGameMenu.Action> quick=Arrays.asList(new QuickGameMenu.Action(QuickGameMenu.CURSOR,"Bật con trỏ",noop),new QuickGameMenu.Action(QuickGameMenu.STAR,"Công cụ trò chơi",null),new QuickGameMenu.Action(QuickGameMenu.PAD_HIDDEN,"Ẩn phím ảo",()->touch.setVisibility(View.GONE)),new QuickGameMenu.Action(QuickGameMenu.DIAGONAL,"Chuyển 4 hướng",()->touch.setDiagonal(!touch.isDiagonal())),new QuickGameMenu.Action(QuickGameMenu.EDIT,"Tạo / chỉnh phím ảo",()->{launcher.setVisibility(View.GONE);touch.startEditor();}),new QuickGameMenu.Action(QuickGameMenu.KEYBOARD,"Bàn phím",touch::toggleKeyboard),new QuickGameMenu.Action(QuickGameMenu.RESET,"Tải lại game",noop));
  List<QuickGameMenu.Action> tools=Arrays.asList(new QuickGameMenu.Action(QuickGameMenu.TRANSLATE,"Việt hóa",noop),new QuickGameMenu.Action(QuickGameMenu.LIVE,"Dịch trực tiếp",noop),new QuickGameMenu.Action(QuickGameMenu.TRAINER,"Trainer",noop),new QuickGameMenu.Action(QuickGameMenu.ROTATE,"Xoay màn hình",noop),new QuickGameMenu.Action(QuickGameMenu.RESET,"Tải lại game",noop),new QuickGameMenu.Action(QuickGameMenu.AUDIO,"Âm thanh",noop),new QuickGameMenu.Action(QuickGameMenu.EDIT,"Chỉnh bản dịch",noop),new QuickGameMenu.Action(QuickGameMenu.EXIT,"Thoát game",noop));menu.setControls(quick,tools);
  launcher.setOnClickListener(v->{touch.setVisibility(View.VISIBLE);menu.setAnchor(launcher);menu.open();});render(root,"01-thu-gon");launcher.performClick();render(root,"02-dieu-khien");assertTrue(menu.isOpen());assertEquals(View.GONE,launcher.getVisibility());assertNotNull(find(menu,"Tạo / chỉnh phím ảo"));assertNotNull(find(menu,"Tải lại game"));
  long now=android.os.SystemClock.uptimeMillis();MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,390,115,0),up=MotionEvent.obtain(now,now+20,MotionEvent.ACTION_UP,390,115,0);root.dispatchTouchEvent(down);root.dispatchTouchEvent(up);down.recycle();up.recycle();assertEquals("quick palette does not swallow gameplay taps",1,touches.get());
  find(menu,"Công cụ trò chơi").performClick();render(root,"03-cong-cu");assertNotNull(find(menu,"Trainer"));assertEquals(View.GONE,touch.getVisibility());assertTrue(menu.back());assertEquals(View.VISIBLE,touch.getVisibility());layout(root);find(menu,"Tạo / chỉnh phím ảo").performClick();render(root,"04-tao-phim");assertTrue(touch.isEditing());assertNotNull(find(touch,"Lưu phím ảo"));assertNotNull(find(touch,"Hủy thay đổi"));assertNotNull(find(touch,"Tạo phím ảo"));touch.stopEditor(false);assertFalse(touch.isEditing());touch.toggleKeyboard();render(root,"05-ban-phim-abc");View toggle=find(touch,"Đổi bàn phím sang 123");assertNotNull(toggle);toggle.performClick();render(root,"06-ban-phim-ky-tu");assertNotNull(find(touch,"@"));assertNotNull(find(touch,"#"));touch.closeKeyboard();assertFalse(touch.isKeyboardOpen());a.finish();
 }
 @Test public void upgradeSavedLayoutsOnRealAndroidStorage()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  for(boolean web:new boolean[]{true,false}){
   String gameId=web?TouchLayout.webId("upgrade-web"):"upgrade-rgss";
   TouchLayout old=web?TouchLayout.classicWebDefault():TouchLayout.classicRgssDefault();old.mouseMode=true;
   File file=TouchLayout.fileFor(a,gameId);file.getParentFile().mkdirs();
   java.nio.file.Files.write(file.toPath(),old.toJson().put("version",1).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
   TouchLayout loaded=TouchLayout.load(a,gameId,false,web);assertEquals(7,loaded.controls.size());assertTrue(loaded.mouseMode);
   assertEquals(2,new org.json.JSONObject(new String(java.nio.file.Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8)).getInt("version"));
   old.controls.get(0).x+=.11f;old.controls.get(0).size=101;String custom=old.toJson().put("version",1).toString();java.nio.file.Files.write(file.toPath(),custom.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   loaded=TouchLayout.load(a,gameId,false,web);assertEquals(old.controls.size(),loaded.controls.size());assertEquals(101,loaded.controls.get(0).size,.001f);assertEquals(custom,new String(java.nio.file.Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8));
   String empty=new TouchLayout().toJson().put("version",1).toString();java.nio.file.Files.write(file.toPath(),empty.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   assertTrue(TouchLayout.load(a,gameId,false,web).controls.isEmpty());assertEquals(empty,new String(java.nio.file.Files.readAllBytes(file.toPath()),java.nio.charset.StandardCharsets.UTF_8));
   assertTrue((web?TouchLayout.classicWebDefault():TouchLayout.classicRgssDefault()).save(a,gameId));assertEquals(web?5:12,TouchLayout.load(a,gameId,false,web).controls.size());
   TouchLayout customShape=web?TouchLayout.webDefault():TouchLayout.genericDefault();
   TouchControl button=customShape.controls.get(1);button.shape=TouchControl.ROUNDED;button.width=120;button.size=44;button.haptic=true;
   assertTrue(customShape.save(a,gameId));TouchControl restored=TouchLayout.load(a,gameId,false,web).controls.get(1);
   assertEquals(TouchControl.ROUNDED,restored.shape);assertEquals(120,restored.widthDp(),.001f);assertEquals(44,restored.size,.001f);assertTrue(restored.haptic);
  }a.finish();
 }

 private static View findText(View v,String label){
  if(v instanceof TextView&&label.contentEquals(((TextView)v).getText()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View found=findText(group.getChildAt(i),label);if(found!=null)return found;}}
  return null;
 }
 private static ScrollView findScroll(View v){
  if(v instanceof ScrollView)return (ScrollView)v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){ScrollView found=findScroll(group.getChildAt(i));if(found!=null)return found;}}
  return null;
 }
 private static class NovelDemo extends View{
  final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);NovelDemo(Activity a){super(a);}
  @Override protected void onDraw(Canvas c){
   c.drawColor(0xff182039);p.setShader(new LinearGradient(0,0,W,H,new int[]{0xff34466e,0xff27304d,0xff151a2e},null,Shader.TileMode.CLAMP));
   c.drawRect(0,0,W,H,p);p.setShader(null);p.setColor(0xff566990);c.drawCircle(155,85,60,p);p.setColor(0xff252e4b);c.drawRect(0,210,W,H,p);
   p.setColor(0xd9161929);c.drawRoundRect(52,240,728,338,12,12,p);p.setColor(Color.WHITE);p.setTextSize(18);c.drawText("Bản xem trước giao diện TyranoScript",72,270,p);
   p.setTextSize(14);c.drawText("Màn thử nghiệm • không phải game thật",72,295,p);
  }
 }
 @Test public void tyranoLabelledMenuUsesExistingActionsAndScope()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout root=new FrameLayout(a);a.setContentView(root);
  NovelDemo game=new NovelDemo(a);root.addView(game,full());AtomicInteger gameTouches=new AtomicInteger();game.setOnTouchListener((v,e)->{if(e.getAction()==MotionEvent.ACTION_DOWN)gameTouches.incrementAndGet();return true;});
  QuickGameMenu menu=new QuickGameMenu(a);root.addView(menu,full());List<Boolean> toolsVisibility=new ArrayList<>();menu.setOnToolsVisibility(toolsVisibility::add);
  List<String> calls=new ArrayList<>();Runnable noop=()->{};
  List<QuickGameMenu.Action> primary=Arrays.asList(new QuickGameMenu.Action(QuickGameMenu.CURSOR,"Bật con trỏ",noop),new QuickGameMenu.Action(QuickGameMenu.MENU,"Công cụ trò chơi",null),new QuickGameMenu.Action(QuickGameMenu.PAD,"Hiện phím ảo",noop),new QuickGameMenu.Action(QuickGameMenu.FOUR,"Chuyển 8 hướng",noop),new QuickGameMenu.Action(QuickGameMenu.EDIT,"Tạo / chỉnh phím ảo",noop),new QuickGameMenu.Action(QuickGameMenu.KEYBOARD,"Bàn phím",noop));
  String[] names={"Bản dịch & chế độ hiển thị","Dịch trực tiếp · Đang bật","Chỉnh bản dịch","Font / cỡ chữ / xuống dòng","Trainer","Âm thanh","Xoay màn hình","Tải lại game","Thoát game"};
  String[] icons={QuickGameMenu.TRANSLATE,QuickGameMenu.LIVE,QuickGameMenu.EDIT,QuickGameMenu.SETTINGS,QuickGameMenu.TRAINER,QuickGameMenu.AUDIO,QuickGameMenu.ROTATE,QuickGameMenu.RESET,QuickGameMenu.EXIT};
  List<QuickGameMenu.Action> actions=new ArrayList<>();for(int i=0;i<names.length;i++){final String name=names[i];actions.add(new QuickGameMenu.Action(icons[i],name,()->{assertFalse(menu.isOpen());calls.add(name);},i==1).section(i<4?"VIỆT HÓA":i==4?"TRỢ GIÚP":"TRÒ CHƠI"));}
  menu.setControls(primary,actions);menu.setToolDrawer("Yuri · TyranoScript","Tiếng Anh → Tiếng Việt • Dịch trực tiếp đang bật","Lưu tiến độ bằng menu gốc của game trước khi tải lại hoặc thoát.");
  menu.open();layout(root);assertNotNull(find(menu,"Công cụ trò chơi"));assertNull(findText(menu,"VIỆT HÓA"));
  find(menu,"Công cụ trò chơi").performClick();layout(root);assertTrue(menu.isOpen());assertEquals(Boolean.TRUE,toolsVisibility.get(toolsVisibility.size()-1));
  assertNotNull(findText(menu,"Yuri · TyranoScript"));assertNotNull(findText(menu,"VIỆT HÓA"));assertNotNull(findText(menu,"TRỢ GIÚP"));assertNotNull(findText(menu,"TRÒ CHƠI"));
  for(String n:names)assertNotNull("Missing actionable row "+n,find(menu,n));
  ScrollView scroll=findScroll(menu);assertNotNull(scroll);assertTrue("Landscape list scrolls",scroll.getChildAt(0).getMeasuredHeight()>scroll.getMeasuredHeight());
  render(root,"07-tyrano-menu");scroll.scrollTo(0,scroll.getChildAt(0).getMeasuredHeight());render(root,"08-tyrano-menu-scroll");
  assertTrue(menu.back());layout(root);assertNull(findText(menu,"VIỆT HÓA"));assertEquals(Boolean.FALSE,toolsVisibility.get(toolsVisibility.size()-1));
  for(String name:names){menu.showTools();layout(root);View row=find(menu,name);assertNotNull(row);assertTrue(row.performClick());assertFalse(menu.isOpen());}
  assertEquals(Arrays.asList(names),calls);
  menu.showTools();layout(root);long now=android.os.SystemClock.uptimeMillis();
  MotionEvent down=MotionEvent.obtain(now,now,MotionEvent.ACTION_DOWN,80,120,0),up=MotionEvent.obtain(now,now+20,MotionEvent.ACTION_UP,80,120,0);
  assertTrue(root.dispatchTouchEvent(down));assertTrue(root.dispatchTouchEvent(up));down.recycle();up.recycle();Shadows.shadowOf(Looper.getMainLooper()).idle();assertFalse(menu.isOpen());assertEquals("Outside drawer closes instead of advancing dialogue",0,gameTouches.get());
  // The legacy icon-only mode never inherits Tyrano grouping/scrim.
  menu.setToolDrawer("","","");menu.showTools();layout(root);assertNull(findText(menu,"VIỆT HÓA"));assertNull(find(menu,"Chạm ngoài để đóng menu"));assertNotNull(find(menu,"Trainer"));menu.close();a.finish();
 }

}
