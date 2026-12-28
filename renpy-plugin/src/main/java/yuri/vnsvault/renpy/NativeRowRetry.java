package yuri.vnsvault.renpy;
import java.util.*;
import yuri.vnsvault.shared.LiveRowFailure;

/** Bounded session-local row rejection bookkeeping, independent of network
 * pause. Bad rows never consume the service failure budget. */
final class NativeRowRetry {
 private static final int LIMIT=2048;
 private static final long INVALID_WAIT=15000,DEFERRED_WAIT=3500;
 private static final class Entry {final int failures;final long until;Entry(int failures,long until){this.failures=failures;this.until=until;}}
 private final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>();
 synchronized boolean canTry(String row,long now){Entry v=entries.get(row);return v==null||v.until<=now;}
 synchronized boolean shouldRetry(String row){Entry v=entries.get(row);return v==null||v.until!=Long.MAX_VALUE;}
 synchronized void record(String row,String kind,long now){
  Entry prev=entries.get(row);int count=prev==null?0:prev.failures;
  long until;
  if(LiveRowFailure.SKIP.equals(kind)){until=Long.MAX_VALUE;}
  else if(LiveRowFailure.INVALID.equals(kind)){count++;until=count>=2?Long.MAX_VALUE:now+INVALID_WAIT;}
  else {until=now+DEFERRED_WAIT;}
  entries.put(row,new Entry(count,until));
  while(entries.size()>LIMIT)entries.remove(entries.keySet().iterator().next());
 }
 synchronized void success(String row){entries.remove(row);}
 synchronized void clear(){entries.clear();}
 synchronized int size(){return entries.size();}
}
