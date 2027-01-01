package com.onscripter;
/** EGL access is exclusively on the renderer thread. A window can be lost
 * without the EGL context being lost. Re-use context (and SDL texture IDs)
 * across ordinary Android Home/surface recreation; recreate only on actual
 * EGL context loss. Driver is abstract so lifecycle is exercised without a GPU. */
final class OnsEglLifecycle {
 interface Driver {
  boolean startContext();
  boolean createWindow();
  void releaseWindow();
  void finishContext();
 }
 private final Driver driver;
 private boolean context,window;
 OnsEglLifecycle(Driver driver){this.driver=driver;}
 /** Called with the renderer monitor held, including the event queue. */
 static boolean shouldAwaitSignal(boolean blocked,boolean done,boolean queued){return blocked&&!done&&!queued;}
 boolean hasContext(){return context;}
 boolean ready(){return context&&window;}
 boolean bind(boolean available,boolean changed){
  if(!available){releaseWindow();return false;}
  if(!context){
   if(!driver.startContext())return false;
   context=true;
  }
  if(changed)releaseWindow();
  if(!window)window=driver.createWindow();
  return window;
 }
 void releaseWindow(){
  if(window){driver.releaseWindow();window=false;}
 }
 void contextLost(){
  releaseWindow();if(context){driver.finishContext();context=false;}
 }
 void close(){contextLost();}
}
