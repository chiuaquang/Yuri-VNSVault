package com.onscripter;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
public final class OnsRuntimeLifecycleTest {
 static int passed;
 static void check(boolean ok,String what){if(!ok)throw new AssertionError(what);passed++;System.out.println("PASS "+what);}
 static final class Fake implements OnsEglLifecycle.Driver{
  int starts,windows,release,finish;boolean failStart,failWindow;
  public boolean startContext(){starts++;return !failStart;}
  public boolean createWindow(){windows++;return !failWindow;}
  public void releaseWindow(){release++;}
  public void finishContext(){finish++;}
 }
 public static void main(String[] args)throws Exception{
  Fake f=new Fake();OnsEglLifecycle gl=new OnsEglLifecycle(f);
  check(!gl.bind(false,false)&&f.starts==0,"No context or native rendering for absent surface");
  check(gl.bind(true,true)&&gl.ready()&&f.starts==1&&f.windows==1,"First valid window binds before interpreter");
  gl.bind(false,false);gl.bind(false,false);
  check(f.release==1&&f.finish==0&&gl.hasContext()&&!gl.ready(),"Background destroys only window, retains texture context");
  check(gl.bind(true,false)&&f.starts==1&&f.windows==2,"Resume recreates valid window using original context");
  check(gl.bind(true,true)&&f.release==2&&f.windows==3&&f.starts==1,"Same-size new surface rebinds, no context churn");
  f.failWindow=true;check(!gl.bind(true,true)&&gl.hasContext()&&!gl.ready(),"Invalid window does not falsely report readiness");
  f.failWindow=false;check(gl.bind(true,false)&&f.starts==1,"Retry valid surface without native restart");
  gl.contextLost();check(f.finish==1&&!gl.hasContext(),"Actual context loss releases old context");
  check(gl.bind(true,false)&&f.starts==2&&gl.ready(),"Context loss gets a fresh context only once");
  gl.close();gl.close();check(f.finish==2&&!gl.ready(),"Cleanup idempotent");
  OnsAudioGate gate=new OnsAudioGate();gate.pause();
  ExecutorService thread=Executors.newSingleThreadExecutor();
  try{
   CountDownLatch start=new CountDownLatch(1);
   Future<Boolean> paused=thread.submit(()->{start.countDown();return gate.awaitWritable();});
   start.await(1,TimeUnit.SECONDS);
   check(!gate.writable()&&!paused.isDone(),"Paused mixer waits instead of advancing voice or busy polling");
   gate.resume();check(paused.get(1,TimeUnit.SECONDS)&&gate.writable(),"Resume wakes mixer immediately");
   gate.pause();Future<Boolean> quit=thread.submit(gate::awaitWritable);gate.stop();
   check(!quit.get(1,TimeUnit.SECONDS)&&gate.stopped(),"User exit unblocks paused mixer for native SDL join");
   gate.resume();check(!gate.writable(),"Resume after exit cannot revive audio");
  }finally{thread.shutdownNow();}
  System.out.println("OnsRuntimeLifecycleTest: "+passed+" checks passed");
 }
}
