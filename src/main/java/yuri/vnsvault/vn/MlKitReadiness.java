package yuri.vnsvault.vn;

import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/** Short-lived process-only SDK readiness evidence; invalidated before deletion or client failure. */
final class MlKitReadiness {
 static final long TTL_MS=5*60*1000L;
 interface Clock {long millis();}
 private final Clock clock;private final long ttl;
 private final Map<String,Long> expires=new HashMap<>(),epochs=new HashMap<>();
 MlKitReadiness(){this(()->TimeUnit.NANOSECONDS.toMillis(System.nanoTime()),TTL_MS);}
 MlKitReadiness(Clock clock,long ttl){this.clock=clock;this.ttl=ttl;}
 synchronized long epoch(String code){Long val=epochs.get(code);return val==null?0:val;}
 synchronized boolean ready(String code){Long expiry=expires.get(code);return expiry!=null&&expiry>clock.millis();}
 synchronized boolean record(String code,long generation,boolean ready){
  // A completion after deletion/SDK failure may not resurrect stale model evidence.
  if(epoch(code)!=generation)return false;
  if(ready)expires.put(code,clock.millis()+ttl);else expires.remove(code);
  return ready;
 }
 synchronized void invalidate(String code){expires.remove(code);epochs.put(code,epoch(code)+1);}
}
