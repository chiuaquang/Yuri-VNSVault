package com.onscripter;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * The native ONS bridge exposes one mouse, not touch IDs. Keep the mouse
 * owned by the finger that started the gesture until that exact finger
 * leaves. No secondary finger can move or release it.
 * All methods are called on the Android view/UI thread.
 */
final class OnsInputState {
 interface Sink {
  void mouse(int x,int y,int action);
  void key(int code,int action);
 }
 static final int DOWN=0,UP=1,MOVE=2;
 private final Sink sink;
 private final Set<Integer> pressed=new LinkedHashSet<>();
 private int pointer=-1,lastX,lastY;
 OnsInputState(Sink sink){this.sink=sink;}
 int pointer(){return pointer;}
 void begin(int id,int x,int y){
  if(id<0)return;
  // A new DOWN means Android delivered a genuinely new gesture.
  // Defensively balance a stale button first if a CANCEL was missed.
  cancelPointer();
  pointer=id;lastX=x;lastY=y;sink.mouse(x,y,DOWN);
 }
 void move(int id,int x,int y){
  if(id!=pointer||pointer<0)return;
  lastX=x;lastY=y;sink.mouse(x,y,MOVE);
 }
 void end(int id,int x,int y){
  if(id!=pointer||pointer<0)return;
  pointer=-1;lastX=x;lastY=y;sink.mouse(x,y,UP);
 }
 void cancelPointer(){if(pointer>=0)end(pointer,lastX,lastY);}
 void keyDown(int code){
  // Deliver Android repeats as before; only need a single matching UP
  // during focus loss (SDL itself owns keyboard repeat semantics).
  pressed.add(code);sink.key(code,1);
 }
 void keyUp(int code){if(pressed.remove(code))sink.key(code,0);}
 void releaseAll(){
  cancelPointer();for(Integer code:pressed)sink.key(code,0);pressed.clear();
 }
}
