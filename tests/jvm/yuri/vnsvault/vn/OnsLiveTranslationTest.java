package yuri.vnsvault.vn;
import java.io.*;import java.nio.file.*;import java.nio.charset.*;import java.util.*;import java.util.concurrent.*;import java.util.concurrent.atomic.*;
public final class OnsLiveTranslationTest{
 static int n;
 static void ok(boolean b,String s){if(!b)throw new AssertionError(s);n++;System.out.println("PASS "+s);}
 static void waitFor(java.util.function.BooleanSupplier done)throws Exception{long end=System.nanoTime()+TimeUnit.SECONDS.toNanos(4);while(!done.getAsBoolean()&&System.nanoTime()<end)Thread.sleep(10);if(!done.getAsBoolean())throw new AssertionError("Timed out");}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("ons-live").toFile(),script=new File(root,"0.txt");
  String raw="*define\ngame\n*start\n`Saved sentence@\n`New visible line\\\n`A nearby line@\nselect \"A choice\",*yes,\"No thanks\",*no\nmov $0,\"secret filename\"\n`Skip variable $2@\n*yes\nend\n";
  Files.write(script.toPath(),raw.getBytes(StandardCharsets.UTF_8));
  OnsScript.Catalog cat=OnsScript.catalog(Game.detect(root));
  ok(cat.byKey.containsKey("DSaved sentence@")&&cat.byKey.containsKey("DNew visible line\\")&&cat.byKey.containsKey("CA choice")&&!cat.byBody.containsKey("secret filename")&&!cat.byBody.containsKey("Skip variable $2"),"Live whitelist is exact display/choice tokens; command strings and unsafe controls excluded");
  Map<String,String> saved=Collections.singletonMap("Saved sentence","Câu đã lưu");
  ok(cat.saved(saved).get("DSaved sentence@").equals("Câu đã lưu@"),"Static/native dictionary derives saved token from same catalog");
  CountDownLatch entered=new CountDownLatch(1),unblock=new CountDownLatch(1);
  AtomicReference<List<String>> sent=new AtomicReference<>();
  AtomicInteger calls=new AtomicInteger();AtomicBoolean closed=new AtomicBoolean();
  OnsLiveTranslation.Backend backend=new OnsLiveTranslation.Backend(){
   public Map<String,String> translate(List<String> rows,java.util.function.BooleanSupplier changed)throws Exception{
    if(calls.incrementAndGet()==1){sent.set(new ArrayList<>(rows));entered.countDown();unblock.await(3,TimeUnit.SECONDS);}
    Map<String,String> result=new LinkedHashMap<>();
    for(String line:rows){if(line.equals("New visible line"))result.put(line,"Câu trực tiếp");else if(line.equals("A nearby line"))result.put(line,"Câu kế tiếp");else if(line.equals("A choice"))result.put(line,"Lựa chọn");else if(line.equals("No thanks"))result.put(line,"Không, cảm ơn");}
    return result;
   }
   public boolean enabled(){return !closed.get();}
   public String status(){return "";}
   public int ahead(){return 4;}
   public void close(){closed.set(true);}
  };
  try(OnsLiveTranslation live=new OnsLiveTranslation(cat,saved,backend)){
   ExecutorService caller=Executors.newSingleThreadExecutor();
   try{
    ok(live.lookup('D',"Saved sentence@").equals("Câu đã lưu@"),"Saved translation is available before provider completion and preserves wait marker");
    ok(entered.await(2,TimeUnit.SECONDS),"Observation triggers asynchronous adjacent prefetch");
    ok(sent.get().get(0).equals("New visible line")&&!sent.get().contains("Saved sentence")&&sent.get().contains("A nearby line")&&sent.get().contains("A choice"),"Current-nearby requests are bounded and never retranslate a saved body");
    Future<String> unknown=caller.submit(()->live.lookup('D',"New visible line\\"));
    ok(unknown.get(500,TimeUnit.MILLISECONDS)==null,"Native callback returns without waiting for blocked provider");
    ok(live.lookup('D',"secret filename")==null,"Unknown token cannot reach provider");
    unblock.countDown();
    waitFor(()->"Câu trực tiếp\\".equals(live.lookup('D',"New visible line\\")));
    // The worker publishes each translated body independently; the first row can be
    // visible before the adjacent/choice rows. Await batch publication without
    // imposing an artificial atomic-display requirement on the renderer.
    waitFor(()->live.count()>=5);
    ok("Câu kế tiếp@".equals(live.lookup('D',"A nearby line@"))&&"Lựa chọn".equals(live.lookup('C',"A choice")),"Returned translations ready for exact subsequent display/choice with original markers");
    int after=calls.get();for(int i=0;i<500;i++)live.lookup('D',"New visible line\\");
    Thread.sleep(100);ok(calls.get()==after,"Repeated display hits do not issue provider requests");
    live.pause(true);live.lookup('D',"No new token");ok(live.count()>=4,"Paused live keeps saved/translated rows");
   }finally{caller.shutdownNow();unblock.countDown();}
  }
  waitFor(closed::get);
  ok(Files.readString(script.toPath()).equals(raw),"Live never changes original script");
  // Start directly on an untranslated token. The backend deliberately
  // blocks its next speculative request after delivering the visible row.
  CountDownLatch prefetchBlocked=new CountDownLatch(1),finishPrefetch=new CountDownLatch(1);
  AtomicInteger priorityCalls=new AtomicInteger();AtomicReference<List<String>> firstRows=new AtomicReference<>();
  OnsLiveTranslation.Backend priority=new OnsLiveTranslation.Backend(){
   public Map<String,String> translate(List<String> rows,java.util.function.BooleanSupplier changed)throws Exception{
    if(priorityCalls.incrementAndGet()==1){firstRows.set(new ArrayList<>(rows));return Collections.singletonMap("New visible line","Thoại đã có");}
    prefetchBlocked.countDown();finishPrefetch.await(3,TimeUnit.SECONDS);return Collections.emptyMap();
   }
   public boolean enabled(){return true;}public String status(){return "";}public int ahead(){return 4;}public void close(){}
  };
  try(OnsLiveTranslation live=new OnsLiveTranslation(cat,saved,priority)){
   live.lookup('D',"New visible line\\");
   ok(prefetchBlocked.await(2,TimeUnit.SECONDS),"Visible ONS row returned before speculative prefetch completes");
   ok(firstRows.get().equals(Collections.singletonList("New visible line")),"Only current visible ONS row sent first");
   ok("Thoại đã có\\".equals(live.lookup('D',"New visible line\\")),"A translated ONS row is available immediately while model processes other rows");
  }finally{finishPrefetch.countDown();}
  // A provider cannot introduce ONS control characters.
  OnsScript.Token token=cat.byKey.get("DNew visible line\\");
  ok(token.render("Sai @goto *start")==null&&token.render("Thử #000000")==null,"Unsafe provider results cannot enter the render table");
  System.out.println("OnsLiveTranslationTest: "+n+" checks passed");
 }
}
