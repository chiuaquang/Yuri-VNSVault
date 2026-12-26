package yuri.vnsvault.vn;
import java.io.File;
import java.util.*;

/** Process-local shared claims for auto/live translation; staged values bridge durable checkpoints. */
final class TranslationReservation {
 static final class Slot { final Object owner;String value;Slot(Object owner){this.owner=owner;} }
 private static final Map<String,Slot> claims=new HashMap<>(),staged=new HashMap<>();
 private static String key(File f,String text){return f.getAbsolutePath()+"\u0000"+text;}
 static synchronized boolean claim(File file,Collection<String> text,Object owner,long wait)throws InterruptedException{
  long end=System.nanoTime()+Math.max(0,wait)*1000000L;
  for(;;){
   boolean free=true;for(String s:text){Slot slot=claims.get(key(file,s));if(slot!=null&&slot.owner!=owner){free=false;break;}}
   if(free){for(String s:text)claims.put(key(file,s),new Slot(owner));return true;}
   long remaining=end-System.nanoTime();if(remaining<=0)return false;
   TranslationReservation.class.wait(Math.max(1,Math.min(500,remaining/1000000L)));
  }
 }
 static synchronized String value(File file,String text){Slot s=staged.get(key(file,text));return s==null?null:s.value;}
 static synchronized void stage(File file,Map<String,String> values,Object owner){for(Map.Entry<String,String> e:values.entrySet()){Slot slot=new Slot(owner);slot.value=e.getValue();staged.put(key(file,e.getKey()),slot);}}
 static synchronized void committed(File file,Collection<String> text,Object owner){for(String s:text){String k=key(file,s);Slot slot=staged.get(k);if(slot!=null&&slot.owner==owner)staged.remove(k);}}
 static synchronized void release(File file,Collection<String> text,Object owner){for(String s:text){String k=key(file,s);Slot slot=claims.get(k);if(slot!=null&&slot.owner==owner)claims.remove(k);}TranslationReservation.class.notifyAll();}
 static synchronized void clear(Object owner){claims.values().removeIf(x->x.owner==owner);staged.values().removeIf(x->x.owner==owner);TranslationReservation.class.notifyAll();}
 private TranslationReservation(){}
}
