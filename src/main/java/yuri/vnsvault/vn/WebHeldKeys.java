package yuri.vnsvault.vn;

import java.util.*;

/**
 * One effective DOM key can be held by both the overlay and one or more
 * physical controllers. Key-up belongs to the last owner, not the first.
 * The overlay already counts multiple touches for an Android key; the
 * physical source is identified by Android device ID + key code.
 * Called only on the Activity/UI thread.
 */
final class WebHeldKeys {
 interface Sink { void emit(String key,String code,int number,boolean down,boolean shift,boolean ctrl,boolean alt); }
 private static final class Active {
  final String key,code;final int number;int owners=1;
  Active(String key,String code,int number){this.key=key;this.code=code;this.number=number;}
 }
 private final Sink sink;
 private final Map<Long,Integer> virtual=new LinkedHashMap<>(),physical=new LinkedHashMap<>();
 private final Map<Integer,Active> active=new LinkedHashMap<>();
 WebHeldKeys(Sink sink){this.sink=sink;}
 void virtual(int androidCode,String key,String code,int number,boolean down){
  set(virtual,androidCode,key,code,number,down,false);
 }
 void physical(int device,int androidCode,String key,String code,int number,boolean down){
  long id=((long)device<<32)|(androidCode&0xffffffffL);
  set(physical,id,key,code,number,down,true);
 }
 private void set(Map<Long,Integer> source,long id,String key,String code,int number,boolean down,boolean repeat){
  Integer old=source.get(id);
  if(!down){if(old!=null){source.remove(id);removeOwner(old);}return;}
  if(old!=null){
   // Preserve repeated hardware DOWN events without adding owners. A
   // repeated virtual callback is ignored; TouchOverlay owns its repeats.
   if(repeat){Active a=active.get(old);if(a!=null)emit(a,true);}
   return;
  }
  source.put(id,number);
  Active a=active.get(number);
  if(a==null){a=new Active(key,code,number);active.put(number,a);emit(a,true);}
  else a.owners++;
 }
 private void removeOwner(int number){
  Active a=active.get(number);if(a==null)return;
  if(--a.owners==0){active.remove(number);emit(a,false);}
 }
 private void emit(Active a,boolean down){
  boolean shift=active.containsKey(16),ctrl=active.containsKey(17),alt=active.containsKey(18);
  String key=a.key;
  if(shift&&a.number>=65&&a.number<=90)key=key.toUpperCase(Locale.ROOT);
  sink.emit(key,a.code,a.number,down,shift,ctrl,alt);
 }
 /** Release only hardware owners; an overlapped virtual key stays down. */
 void releasePhysical(){for(Integer n:new ArrayList<>(physical.values()))removeOwner(n);physical.clear();}
 /** Release all held state once, ordinary keys before modifier keys. */
 void releaseAll(){
  virtual.clear();physical.clear();
  ArrayList<Active> held=new ArrayList<>(active.values());
  for(Active a:held)if(a.number!=16&&a.number!=17&&a.number!=18){active.remove(a.number);emit(a,false);}
  for(Active a:held)if(a.number==16||a.number==17||a.number==18){active.remove(a.number);emit(a,false);}
 }
 /** Renderer no longer exists; never send input to a destroyed WebView. */
 void discard(){virtual.clear();physical.clear();active.clear();}
}
