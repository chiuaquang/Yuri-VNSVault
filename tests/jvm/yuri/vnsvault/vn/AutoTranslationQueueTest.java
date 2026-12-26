package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;
import org.json.*;
public final class AutoTranslationQueueTest {
 static int count;
 static void ok(boolean v,String s){if(!v)throw new AssertionError(s);count++;System.out.println("PASS "+s);}
 static class Store implements AutoTranslationQueue.Store{
  final Map<String,String> values=new LinkedHashMap<>();
  public boolean has(String s){return values.containsKey(s);}
  public void accept(Map<String,String> m){m.forEach(values::putIfAbsent);}
 }
 static class Control implements AutoTranslationQueue.Control{
  int retries,failed;boolean stopped;final List<Long> delays=new ArrayList<>();
  public void await()throws InterruptedException{if(stopped)throw new InterruptedException();}
  public void backoff(long millis,String reason)throws InterruptedException{await();delays.add(millis);}
  public void report(int retry,int invalid,String reason){retries=retry;failed=invalid;}
 }
 public static void main(String[] args)throws Exception{
  Store s=new Store();Control c=new Control();s.values.put("A","Đã dịch");
  List<List<String>> batches=new ArrayList<>();
  AutoTranslationQueue.Result r=AutoTranslationQueue.run(Arrays.asList("A","B","C","D"),2,b->{batches.add(new ArrayList<>(b));return Arrays.asList(b.toArray(new String[0]));},s,c);
  ok(r.remaining==0&&batches.size()==2&&!batches.get(0).contains("A")&&"Đã dịch".equals(s.values.get("A")),"All extracted items processed; existing translations not resent");
  s=new Store();c=new Control();batches.clear();
  final int[] attempt={0};
  r=AutoTranslationQueue.run(Arrays.asList("Hello [name]","Another [id]","Third"),2,b->{batches.add(new ArrayList<>(b));if(attempt[0]++==0)return Arrays.asList("Xin chào [name]","Mất mã");return new ArrayList<>(b);},s,c);
  ok(r.remaining==0&&r.retries==1&&batches.get(batches.size()-1).equals(Collections.singletonList("Another [id]")),"Retain partial successes; retry malformed text alone");
  s=new Store();c=new Control();attempt[0]=0;
  r=AutoTranslationQueue.run(Arrays.asList("A","B"),2,b->{if(attempt[0]++==0)throw ProviderFailure.http(429,null);return new ArrayList<>(b);},s,c);
  ok(r.remaining==0&&c.delays.size()==1&&c.delays.get(0)>=15000,"HTTP 429 retries only after rate-limit backoff");
  s=new Store();c=new Control();attempt[0]=0;
  r=AutoTranslationQueue.run(Arrays.asList("A","B","C"),2,b->{attempt[0]++;throw ProviderFailure.http(401,null);},s,c);
  ok(r.stopped&&r.remaining==3&&attempt[0]==1&&s.values.isEmpty(),"Authentication failure stops safely without false success");
  s=new Store();c=new Control();
  r=AutoTranslationQueue.run(Collections.singletonList("A [id]"),4,b->Collections.singletonList("Invalid"),s,c);
  ok(r.remaining==1&&r.retries==3&&!s.values.containsKey("A [id]"),"Bounded invalid responses remain incomplete after four tries");
  s=new Store();c=new Control();attempt[0]=0;
  r=AutoTranslationQueue.run(Collections.singletonList("Pending"),2,b->{attempt[0]++;throw new java.net.ConnectException();},s,c);
  ok(r.remaining==1&&r.stopped&&attempt[0]==4&&c.delays.size()==3,"Transient network failure circuit breaker");
  s=new Store();c=new Control();c.stopped=true;
  boolean canceled=false;try{AutoTranslationQueue.run(Collections.singletonList("A"),1,b->{throw new AssertionError("Canceled job sent network request");},s,c);}catch(InterruptedException expected){canceled=true;}
  ok(canceled&&s.values.isEmpty(),"Stop prevents new translation requests");
  s=new Store();batches.clear();
  Control priority=new Control(){public Collection<String> priorities(){return Arrays.asList("Title menu","Third line");}};
  r=AutoTranslationQueue.run(Arrays.asList("First line","Second line","Third line"),1,b->{batches.add(new ArrayList<>(b));return new ArrayList<>(b);},s,priority);
  ok(r.remaining==0&&batches.size()==4&&batches.get(0).equals(Collections.singletonList("Title menu"))&&batches.get(1).equals(Collections.singletonList("Third line")),"Dynamic title text and existing visible lines use one prioritized auto queue");
  s=new Store();attempt[0]=0;
  Control repeating=new Control(){public Collection<String> priorities(){return Collections.singletonList("Visible [id]");}};
  r=AutoTranslationQueue.run(Collections.singletonList("Visible [id]"),1,b->{attempt[0]++;return Collections.singletonList("Invalid");},s,repeating);
  ok(r.remaining==1&&attempt[0]==4,"Repeated visible priorities do not bypass retry limit or keep a completed job alive");
  File temp=File.createTempFile("auto-dict-test-",".json");temp.delete();
  try{
   ManualDictionary.mergeMissing(temp,Collections.singletonMap("A","Bản đã duyệt"));
   LinkedHashMap<String,String> incoming=new LinkedHashMap<>();incoming.put("A","Không ghi đè");incoming.put("B","Bản dịch mới");
   Map<String,String> merged=ManualDictionary.mergeMissing(temp,incoming);
   ok(merged.size()==2&&"Bản đã duyệt".equals(merged.get("A")),"Atomic dictionary merge preserves manual/live result");
   Object auto=new Object(),live=new Object();List<String> same=Collections.singletonList("Concurrent");
   ok(TranslationReservation.claim(temp,same,auto,0)&&!TranslationReservation.claim(temp,same,live,0),"Same source cannot be requested twice while a provider runs");
   try(LiveTranslationSession session=new LiveTranslationSession(temp,"en","vi","google","","","")){
    JSONObject pending=session.translate(new JSONArray().put("Concurrent"));
    ok(pending.optBoolean("busy")&&pending.getJSONObject("translations").length()==0,"Live caller yields while auto owns same source");
    TranslationReservation.stage(temp,Collections.singletonMap("Concurrent","Đã dịch"),auto);TranslationReservation.release(temp,same,auto);
    JSONObject staged=session.translate(new JSONArray().put("Concurrent"));
    ok("Đã dịch".equals(staged.getJSONObject("translations").getString("Concurrent")),"Live consumes staged auto result before disk checkpoint");
    ManualDictionary.mergeMissing(temp,Collections.singletonMap("Concurrent","Đã dịch"));
    TranslationReservation.committed(temp,same,auto);
    ok(TranslationReservation.value(temp,"Concurrent")==null&&"Đã dịch".equals(session.translate(new JSONArray().put("Concurrent")).getJSONObject("translations").getString("Concurrent")),"Live reloads completed checkpoint without a provider request");
    ok("Đã dịch".equals(ManualDictionary.lookup(temp,"Concurrent")),"Broker uses persisted dictionary lookup");
    ManualDictionary.update(temp,"Concurrent","Đã hiệu đính");
    ok("Đã hiệu đính".equals(ManualDictionary.lookup(temp,"Concurrent")),"Manual edit invalidates cached lookup");
   }finally{TranslationReservation.clear(auto);TranslationReservation.clear(live);}

  }finally{temp.delete();}
  System.out.println("TOTAL AUTO TRANSLATION PASS: "+count);
 }
}
