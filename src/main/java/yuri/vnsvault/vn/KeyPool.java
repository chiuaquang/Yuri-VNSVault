package yuri.vnsvault.vn;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
/** A session rotates only after a provider explicitly reports exhausted billing/token quota. */
final class KeyPool {
 interface Request<T>{T send(String key)throws Exception;}
 private final List<String> keys;private final AtomicInteger cursor=new AtomicInteger();
 KeyPool(List<String> input){keys=new ArrayList<>(input);if(keys.isEmpty())keys.add("");}
 <T> T run(Request<T> request)throws Exception{
  while(true){int i=cursor.get();if(i>=keys.size())throw new ProviderFailure("Tất cả API key đã hết hạn mức. Thêm key hợp lệ trong Models.",true);
   try{return request.send(keys.get(i));}catch(ProviderFailure e){if(!e.quota)throw e;cursor.compareAndSet(i,i+1);}
  }
 }
 int current(){return Math.min(cursor.get()+1,keys.size());}
 int size(){return keys.size();}
}
