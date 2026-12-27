package yuri.vnsvault.vn;
import android.app.Activity;
import android.graphics.*;
import android.os.Looper;
import android.os.SystemClock;
import android.view.*;
import android.widget.FrameLayout;
import com.hatkid.mkxpz.touch.*;
import com.hatkid.mkxpz.ui.QuickGameMenu;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import java.util.*;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w780dp-h360dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class PointerOverlayEventTest {
 static final int W=780,H=360;
 static void layout(View v){
  Shadows.shadowOf(Looper.getMainLooper()).idle();
  v.measure(View.MeasureSpec.makeMeasureSpec(W,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(H,View.MeasureSpec.EXACTLY));v.layout(0,0,W,H);
 }
 static void idle(long ms){Shadows.shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);}
 static void touch(View v,int action,float x,float y,long down){
  MotionEvent e=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);v.dispatchTouchEvent(e);e.recycle();
 }
 static void tap(View v,float x,float y){long d=SystemClock.uptimeMillis();touch(v,MotionEvent.ACTION_DOWN,x,y,d);touch(v,MotionEvent.ACTION_UP,x,y,d);idle(60);}
 static View find(View v,String label){
  if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
  if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View out=find(group.getChildAt(i),label);if(out!=null)return out;}}
  return null;
 }
 static boolean drawn(VirtualPointerView pointer){
  Bitmap b=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);pointer.draw(new Canvas(b));
  int x=(int)pointer.cursorX(),y=(int)pointer.cursorY();
  for(int i=x;i<Math.min(W,x+25);i++)for(int j=y;j<Math.min(H,y+25);j++)if(Color.alpha(b.getPixel(i,j))!=0)return true;
  return false;
 }
 @Test public void actualMenuControllerAndPersistentPointerEventFlow(){
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout root=new FrameLayout(a);a.setContentView(root);
  View game=new View(a);game.setClickable(true);root.addView(game,new FrameLayout.LayoutParams(-1,-1));
  ArrayList<String> mouse=new ArrayList<>(),keys=new ArrayList<>();
  VirtualPointerView pointer=new VirtualPointerView(a,(action,button,x,y)->mouse.add(action+":"+button));
  root.addView(pointer,new FrameLayout.LayoutParams(-1,-1));
  TouchOverlay touch=new TouchOverlay(a,"pointer-web-test",false,(k,d)->keys.add(k+":"+d));
  touch.setGlobal(68,100,true);touch.setPointerView(pointer);root.addView(touch,new FrameLayout.LayoutParams(-1,-1));
  QuickGameMenu menu=new QuickGameMenu(a);root.addView(menu,new FrameLayout.LayoutParams(-1,-1));
  menu.setControls(Arrays.asList(new QuickGameMenu.Action(QuickGameMenu.CURSOR,"Bật con trỏ",()->pointer.enable(true))),Collections.emptyList());
  menu.open();layout(root);View toggle=find(menu,"Bật con trỏ");assertNotNull(toggle);toggle.performClick();layout(root);
  assertTrue(pointer.isPointerEnabled());assertTrue("cursor visible immediately after actual menu toggle",drawn(pointer));
  tap(root,390,155);assertTrue(mouse.contains("0:0"));assertFalse(mouse.contains("1:1"));
  assertTrue("cursor remains visible after finger lift",drawn(pointer));assertEquals(390,pointer.cursorX(),.01f);
  mouse.clear();long t=SystemClock.uptimeMillis();touch(root,MotionEvent.ACTION_DOWN,380,130,t);idle(600);touch(root,MotionEvent.ACTION_UP,380,130,t);idle(60);
  assertTrue(mouse.contains("0:0"));assertFalse(mouse.contains("1:2"));assertFalse(mouse.contains("4:2"));assertFalse(mouse.contains("1:1"));
  menu.close();layout(root);mouse.clear();
  TouchControl key=touch.getLayout().controls.stream().filter(c->TouchControl.BUTTON.equals(c.type)).findFirst().get();
  float cx=Math.max(key.widthDp()/2f,Math.min(W-key.widthDp()/2f,key.x*W)),cy=Math.max(key.size/2f,Math.min(H-key.size/2f,key.y*H));
  tap(root,cx,cy);assertTrue("virtual key still receives its own touch",keys.contains(key.key+":true"));assertTrue(keys.contains(key.key+":false"));assertTrue(mouse.isEmpty());
  touch.setVisibility(View.GONE);layout(root);tap(root,410,140);assertTrue("hidden gamepad leaves cursor active",mouse.contains("0:0"));assertTrue(drawn(pointer));
  mouse.clear();pointer.enable(false);assertEquals(View.GONE,pointer.getVisibility());tap(root,400,140);assertTrue(mouse.isEmpty());a.finish();
 }
 @Test public void nativeMouseModeCanOutliveHiddenGamepad(){
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout root=new FrameLayout(a);a.setContentView(root);
  List<String> events=new ArrayList<>();VirtualPointerView pointer=new VirtualPointerView(a,(action,button,x,y)->events.add(action+":"+button));
  root.addView(pointer,new FrameLayout.LayoutParams(-1,-1));TouchOverlay touch=new TouchOverlay(a,"pointer-rgss-test",false);touch.setPointerView(pointer);
  root.addView(touch,new FrameLayout.LayoutParams(-1,-1));touch.setMouseMode(true);layout(root);
  assertTrue(pointer.isPointerEnabled());assertTrue(drawn(pointer));
  tap(root,400,160);assertTrue(events.contains("0:0"));
  touch.setVisibility(View.GONE);layout(root);events.clear();tap(root,410,170);assertTrue(events.contains("0:0"));
  touch.setMouseMode(false);assertFalse(pointer.isPointerEnabled());a.finish();
 }
 @Test public void explicitMouseButtonsStayAtCursorAndReleaseSafely(){
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout root=new FrameLayout(a);a.setContentView(root);
  List<String> events=new ArrayList<>();
  VirtualPointerView pointer=new VirtualPointerView(a,(action,button,x,y)->events.add(action+":"+button+":"+(int)x+":"+(int)y));
  root.addView(pointer,new FrameLayout.LayoutParams(-1,-1));TouchOverlay touch=new TouchOverlay(a,"pointer-bar-rgss-test",false);
  touch.setPointerView(pointer);root.addView(touch,new FrameLayout.LayoutParams(-1,-1));
  touch.setMouseMode(true);touch.setVisibility(View.GONE);layout(root);
  tap(root,390,150);events.clear();
  float radius=20*a.getResources().getDisplayMetrics().density,by=H-radius-10*a.getResources().getDisplayMetrics().density;
  float step=radius*2+8*a.getResources().getDisplayMetrics().density;
  Bitmap b=Bitmap.createBitmap(W,H,Bitmap.Config.ARGB_8888);pointer.draw(new Canvas(b));
  for(int i=-1;i<=1;i++)assertTrue("button bar drawn when gamepad is hidden",Color.alpha(b.getPixel((int)(W/2f+step*i),(int)by))!=0);
  tap(root,W/2f-step,by);tap(root,W/2f,by);tap(root,W/2f+step,by);
  for(int button:new int[]{VirtualPointerView.LEFT,VirtualPointerView.MIDDLE,VirtualPointerView.RIGHT}){
   assertTrue(events.contains("1:"+button+":390:150"));assertTrue(events.contains("2:"+button+":390:150"));
  }
  assertTrue(events.contains("3:4:390:150"));assertTrue(events.contains("4:2:390:150"));
  assertEquals(390,pointer.cursorX(),.01f);assertEquals(150,pointer.cursorY(),.01f);
  events.clear();assertTrue(pointer.begin(1,W/2f,by));assertTrue(pointer.begin(2,430,170));
  pointer.move(2,450,175);pointer.finish(2,450,175);pointer.finish(1,W/2f,by);idle(60);
  assertTrue(events.contains("0:4:450:175"));assertTrue(events.contains("2:4:450:175"));
  assertFalse(events.contains("3:4:450:175")); // drag is not a click
  events.clear();assertTrue(pointer.begin(3,W/2f+step,by));pointer.release();
  assertTrue(events.contains("2:2:450:175"));assertFalse(events.contains("4:2:450:175"));
  pointer.enable(false);assertEquals(View.GONE,pointer.getVisibility());assertFalse(pointer.begin(4,W/2f,by));
  a.finish();
 }
 @Test public void cursorIdleTimerAndMovementDoNotClick(){
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout root=new FrameLayout(a);a.setContentView(root);
  List<String> events=new ArrayList<>();VirtualPointerView pointer=new VirtualPointerView(a,(action,button,x,y)->events.add(action+":"+button));
  root.addView(pointer,new FrameLayout.LayoutParams(-1,-1));pointer.enable(true);layout(root);
  assertTrue(pointer.isCursorShown());assertTrue(drawn(pointer));idle(2999);assertTrue(pointer.isCursorShown());
  idle(1);assertFalse(pointer.isCursorShown());assertFalse(drawn(pointer));assertTrue(pointer.isPointerEnabled());
  tap(root,400,150);assertTrue(pointer.isCursorShown());assertTrue(drawn(pointer));
  assertTrue(events.contains("0:0"));assertTrue(events.stream().allMatch("0:0"::equals));
  idle(3000);assertFalse(pointer.isCursorShown());events.clear();
  float r=20*a.getResources().getDisplayMetrics().density,by=H-r-10*a.getResources().getDisplayMetrics().density,step=r*2+8*a.getResources().getDisplayMetrics().density;
  assertTrue(pointer.begin(1,W/2f-step,by));assertTrue(pointer.isCursorShown());idle(3100);
  assertTrue("held button keeps cursor visible",pointer.isCursorShown());
  assertTrue(pointer.begin(2,480,180));pointer.move(2,500,200);idle(3100);
  assertTrue("held drag keeps cursor visible",pointer.isCursorShown());
  pointer.finish(2,500,200);pointer.finish(1,W/2f-step,by);idle(2999);assertTrue(pointer.isCursorShown());idle(1);assertFalse(pointer.isCursorShown());
  assertTrue(events.contains("1:1"));assertTrue(events.contains("0:1"));assertTrue(events.contains("2:1"));assertFalse(events.contains("3:1"));
  pointer.enable(false);idle(3000);assertFalse(pointer.isPointerEnabled());assertEquals(View.GONE,pointer.getVisibility());
  pointer.enable(true);assertTrue(pointer.isCursorShown());assertEquals(W/2f,pointer.cursorX(),.01f);
  a.finish();
 }
 @Test public void webAdapterUsesBothMouseAndPointerEventsWithCorrectButtonState(){
  String down=WebPointerView.script(VirtualPointerView.DOWN,VirtualPointerView.RIGHT,200,100,800,400);
  assertTrue(down.contains("innerWidth*0.25"));assertTrue(down.contains("mousedown"));assertTrue(down.contains("pointerdown"));assertTrue(down.contains("button:2,buttons:2"));
  String move=WebPointerView.script(VirtualPointerView.MOVE,VirtualPointerView.LEFT,200,100,800,400);
  assertTrue(move.contains("mousemove"));assertTrue(move.contains("pointermove"));assertTrue(move.contains("button:0,buttons:1"));
  String up=WebPointerView.script(VirtualPointerView.UP,VirtualPointerView.RIGHT,200,100,800,400);
  assertTrue(up.contains("button:2,buttons:0"));
  assertTrue(WebPointerView.script(VirtualPointerView.CLICK,VirtualPointerView.LEFT,1,1,10,10).contains("detail:1"));
  assertTrue(WebPointerView.script(VirtualPointerView.DOWN,VirtualPointerView.MIDDLE,1,1,10,10).contains("button:1,buttons:4"));
  assertTrue(WebPointerView.script(VirtualPointerView.UP,VirtualPointerView.MIDDLE,1,1,10,10).contains("button:1,buttons:0"));
  assertTrue(WebPointerView.script(VirtualPointerView.MOVE,VirtualPointerView.MIDDLE,1,1,10,10).contains("button:0,buttons:4"));
  assertTrue(WebPointerView.script(VirtualPointerView.CLICK,VirtualPointerView.MIDDLE,1,1,10,10).contains("auxclick"));
 }
}
