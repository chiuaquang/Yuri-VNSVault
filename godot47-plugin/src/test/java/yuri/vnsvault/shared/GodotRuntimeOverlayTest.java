package yuri.vnsvault.shared;
import static org.junit.Assert.*;
import android.app.Activity;
import android.view.*;
import android.widget.FrameLayout;
import java.util.*;
import java.util.function.Consumer;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35)
public class GodotRuntimeOverlayTest {
 static final class Capture implements GodotRuntimeOverlay.Host {
  final List<KeyEvent> events=new ArrayList<>();
  public boolean key(KeyEvent e){events.add(e);return true;}
  public void sampleFrames(Consumer<GodotRuntimeOverlay.FrameSample> r){r.accept(new GodotRuntimeOverlay.FrameSample(-1,0));}
 }
 @Test public void actualKeyEventsAndIndependentHoldsReleaseOnCancel(){
  Capture h=new Capture();GodotRuntimeOverlay.Keys keys=new GodotRuntimeOverlay.Keys(h);
  assertFalse(keys.press(KeyEvent.KEYCODE_HOME));
  assertTrue(keys.press(KeyEvent.KEYCODE_DPAD_UP));assertTrue(keys.press(KeyEvent.KEYCODE_Z));
  assertTrue(keys.press(KeyEvent.KEYCODE_DPAD_UP));assertEquals(2,h.events.size());
  keys.release(KeyEvent.KEYCODE_DPAD_UP);assertEquals(2,h.events.size());
  keys.releaseAll();assertEquals(4,h.events.size());
  assertEquals(KeyEvent.ACTION_UP,h.events.get(2).getAction());
  assertEquals(KeyEvent.ACTION_UP,h.events.get(3).getAction());
  for(KeyEvent e:h.events)assertEquals(InputDevice.SOURCE_KEYBOARD,e.getSource());
  assertEquals(0,keys.heldCount());
 }
 static void layout(FrameLayout p){int w=View.MeasureSpec.makeMeasureSpec(1000,View.MeasureSpec.EXACTLY),h=View.MeasureSpec.makeMeasureSpec(600,View.MeasureSpec.EXACTLY);p.measure(w,h);p.layout(0,0,1000,600);p.measure(w,h);p.layout(0,0,1000,600);}
 static View find(View v,String description){
  if(description.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;
  if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){View c=find(g.getChildAt(i),description);if(c!=null)return c;}}
  return null;
 }
 static void touch(FrameLayout p,int action,float x,float y,long down){
  MotionEvent e=MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,x,y,0);p.dispatchTouchEvent(e);e.recycle();
 }
 @Test public void defaultOffTouchPassthroughAndPauseReleaseRealView(){
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout parent=new FrameLayout(a);
  View game=new View(a);int[] ordinary={0};game.setOnTouchListener((v,e)->{ordinary[0]++;return true;});parent.addView(game,new FrameLayout.LayoutParams(-1,-1));a.setContentView(parent);layout(parent);
  Capture h=new Capture();String id=UUID.randomUUID().toString();GodotRuntimeOverlay overlay=new GodotRuntimeOverlay(a,parent,id,h);
  assertFalse(overlay.controlsEnabled());assertFalse(overlay.fpsEnabled());assertEquals(1,parent.getChildCount());
  overlay.setControlsEnabled(true);overlay.setActive(true);layout(parent);assertTrue(parent.getChildCount()>1);
  View up=find(parent,"Phím ↑");assertNotNull(up);assertTrue(up.getWidth()>0);
  // A touch away from controls must still target the original game.
  long t=android.os.SystemClock.uptimeMillis();touch(parent,MotionEvent.ACTION_DOWN,500,100,t);touch(parent,MotionEvent.ACTION_UP,500,100,t);
  assertTrue(ordinary[0]>=2);assertTrue(h.events.isEmpty());
  float x=up.getLeft()+up.getWidth()/2f,y=up.getTop()+up.getHeight()/2f;
  touch(parent,MotionEvent.ACTION_DOWN,x,y,t);assertEquals(1,h.events.size());assertEquals(KeyEvent.KEYCODE_DPAD_UP,h.events.get(0).getKeyCode());
  overlay.setActive(false);assertEquals(2,h.events.size());assertEquals(KeyEvent.ACTION_UP,h.events.get(1).getAction());
  touch(parent,MotionEvent.ACTION_UP,x,y,t);assertEquals(2,h.events.size());
  overlay.close();assertEquals(1,parent.getChildCount());
  GodotRuntimeOverlay restored=new GodotRuntimeOverlay(a,parent,id,h);assertTrue(restored.controlsEnabled());restored.setControlsEnabled(false);assertEquals(1,parent.getChildCount());restored.close();
  GodotRuntimeOverlay other=new GodotRuntimeOverlay(a,parent,UUID.randomUUID().toString(),h);assertFalse(other.controlsEnabled());other.close();
 }
 static void multi(FrameLayout p,int action,int[] ids,float[] xs,float[] ys,long down){
  MotionEvent.PointerProperties[] props=new MotionEvent.PointerProperties[ids.length];
  MotionEvent.PointerCoords[] coords=new MotionEvent.PointerCoords[ids.length];
  for(int i=0;i<ids.length;i++){props[i]=new MotionEvent.PointerProperties();props[i].id=ids[i];props[i].toolType=MotionEvent.TOOL_TYPE_FINGER;
   coords[i]=new MotionEvent.PointerCoords();coords[i].x=xs[i];coords[i].y=ys[i];coords[i].pressure=1;coords[i].size=1;}
  MotionEvent e=MotionEvent.obtain(down,android.os.SystemClock.uptimeMillis(),action,ids.length,props,coords,0,0,1,1,0,0,InputDevice.SOURCE_TOUCHSCREEN,0);
  p.dispatchTouchEvent(e);e.recycle();
 }
 @Test public void virtualHoldAndSecondOrdinaryPointerUseSeparateSiblingTargets(){
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();FrameLayout p=new FrameLayout(a);
  View game=new View(a);List<String> touches=new ArrayList<>();game.setOnTouchListener((v,e)->{touches.add(e.getActionMasked()+":"+e.getPointerId(0));return true;});
  p.addView(game,new FrameLayout.LayoutParams(-1,-1));a.setContentView(p);layout(p);
  Capture h=new Capture();GodotRuntimeOverlay overlay=new GodotRuntimeOverlay(a,p,UUID.randomUUID().toString(),h);
  overlay.setControlsEnabled(true);overlay.setActive(true);layout(p);
  View up=find(p,"Phím ↑"),z=find(p,"Phím Z");assertNotNull("Up button",up);assertNotNull("Z button",z);
  float ux=up.getLeft()+up.getWidth()/2f,uy=up.getTop()+up.getHeight()/2f;
  float zx=z.getLeft()+z.getWidth()/2f,zy=z.getTop()+z.getHeight()/2f;
  long t=android.os.SystemClock.uptimeMillis();int pd=MotionEvent.ACTION_POINTER_DOWN|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT),pu=MotionEvent.ACTION_POINTER_UP|(1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT);
  multi(p,MotionEvent.ACTION_DOWN,new int[]{0},new float[]{ux},new float[]{uy},t);
  assertEquals(1,h.events.size());assertTrue(touches.isEmpty());
  multi(p,pd,new int[]{0,1},new float[]{ux,500},new float[]{uy,100},t);
  assertTrue("ordinary second pointer must reach the game",touches.contains(MotionEvent.ACTION_DOWN+":1"));assertEquals(1,h.events.size());
  multi(p,pu,new int[]{0,1},new float[]{ux,500},new float[]{uy,100},t);
  assertTrue(touches.contains(MotionEvent.ACTION_UP+":1"));
  multi(p,MotionEvent.ACTION_UP,new int[]{0},new float[]{ux},new float[]{uy},t);
  assertEquals(2,h.events.size());assertEquals(KeyEvent.ACTION_UP,h.events.get(1).getAction());
  // Two simultaneous virtual controls must also remain independent.
  multi(p,MotionEvent.ACTION_DOWN,new int[]{0},new float[]{ux},new float[]{uy},t);
  multi(p,pd,new int[]{0,1},new float[]{ux,zx},new float[]{uy,zy},t);
  assertEquals(4,h.events.size());assertEquals(KeyEvent.KEYCODE_Z,h.events.get(3).getKeyCode());
  overlay.setActive(false);assertEquals(6,h.events.size());assertEquals(KeyEvent.ACTION_UP,h.events.get(4).getAction());assertEquals(KeyEvent.ACTION_UP,h.events.get(5).getAction());
  multi(p,MotionEvent.ACTION_CANCEL,new int[]{0,1},new float[]{ux,zx},new float[]{uy,zy},t);
  assertEquals(6,h.events.size());
  overlay.close();assertEquals(1,p.getChildCount());
 }
 @Test public void actualFrameDeltasNeverUseDisplayRefresh(){
  GodotRuntimeOverlay.FpsMeter m=new GodotRuntimeOverlay.FpsMeter();
  assertNull(m.update(new GodotRuntimeOverlay.FrameSample(100,1_000_000_000L)));
  assertEquals(30.0,m.update(new GodotRuntimeOverlay.FrameSample(130,2_000_000_000L)),.001);
  assertEquals(0.0,m.update(new GodotRuntimeOverlay.FrameSample(130,3_000_000_000L)),.001);
  assertNull(m.update(new GodotRuntimeOverlay.FrameSample(139,9_000_000_000L)));
  assertNull(m.update(new GodotRuntimeOverlay.FrameSample(-1,10_000_000_000L)));
  assertNull(m.update(new GodotRuntimeOverlay.FrameSample(2,11_000_000_000L)));
  m.reset();assertNull(m.update(new GodotRuntimeOverlay.FrameSample(5,12_000_000_000L)));
 }
}
