package com.onscripter;
import java.util.*;
/** Exercise the production JNI-input state and paused renderer wait predicate
 * without executing a game or requiring an Android/GPU runtime. */
public final class OnsTouchLifecycleTest {
 private static int passed;
 private static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);passed++;System.out.println("PASS "+what);}
 static final class Sink implements OnsInputState.Sink{
  final List<String> events=new ArrayList<>();
  public void mouse(int x,int y,int action){events.add("M"+action+":"+x+","+y);}
  public void key(int code,int action){events.add("K"+action+":"+code);}
 }
 public static void main(String[] args){
  Sink s=new Sink();OnsInputState input=new OnsInputState(s);
  input.begin(13,20,30);check(input.pointer()==13,"Primary Android pointer owns native mouse");
  input.move(21,200,300);input.end(21,200,300);
  check(s.events.equals(Arrays.asList("M0:20,30")),"Secondary finger cannot change native mouse");
  input.move(13,22,32);input.end(13,23,33);input.move(21,220,320);input.end(21,221,321);
  check(s.events.equals(Arrays.asList("M0:20,30","M2:22,32","M1:23,33"))&&input.pointer()==-1,"Active pointer lifts even if other finger remains");
  s.events.clear();input.begin(3,10,20);input.move(3,11,21);input.cancelPointer();input.cancelPointer();
  check(s.events.equals(Arrays.asList("M0:10,20","M2:11,21","M1:11,21")),"ACTION_CANCEL balances native DOWN with exactly one UP");
  s.events.clear();input.begin(5,1,2);input.begin(8,3,4);input.end(8,5,6);
  check(s.events.equals(Arrays.asList("M0:1,2","M1:1,2","M0:3,4","M1:5,6")),"New touch after missed CANCEL cannot inherit a held button");
  s.events.clear();input.keyDown(19);input.keyDown(19);input.keyDown(59);input.begin(9,10,11);input.releaseAll();input.releaseAll();input.keyUp(19);input.keyUp(59);
  check(s.events.equals(Arrays.asList("K1:19","K1:19","K1:59","M0:10,11","M1:10,11","K0:19","K0:59")),"Focus loss and pause release mouse/modifiers exactly once; stale key-up ignored");
  s.events.clear();input.keyDown(66);input.keyUp(66);input.begin(20,12,13);input.end(20,12,13);
  check(s.events.equals(Arrays.asList("K1:66","K0:66","M0:12,13","M1:12,13")),"Input works normally after resume");
  check(OnsEglLifecycle.shouldAwaitSignal(true,false,false),"Paused renderer sleeps only with no pending task");
  check(!OnsEglLifecycle.shouldAwaitSignal(true,false,true),"Save event arriving before wait prevents lost wakeup");
  check(!OnsEglLifecycle.shouldAwaitSignal(false,false,false)&&!OnsEglLifecycle.shouldAwaitSignal(true,true,false),"Renderer cannot sleep when runnable or exiting");
  System.out.println("OnsTouchLifecycleTest: "+passed+" checks passed");
 }
}
