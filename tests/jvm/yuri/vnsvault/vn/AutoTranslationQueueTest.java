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
  s=new Store();c=new Control();
  ArrayList<String> pendingCatalog=new ArrayList<>();
  for(int i=0;i<1022;i++){String key="Saved text number "+i;pendingCatalog.add(key);s.values.put(key,"Đã lưu "+i);}
  for(int i=0;i<9;i++)pendingCatalog.add("Protected text "+i+" \\C[27]");
  pendingCatalog.add("Later text must translate");
  final Store saved=s;
  r=AutoTranslationQueue.run(pendingCatalog,1,b->{String source=b.get(0);if(saved.has(source))throw new AssertionError("Existing entry requested again");return Collections.singletonList(source.contains("Protected")?"Broken marker":"Văn bản sau");},s,c);
  ok(!r.stopped&&r.remaining==9&&s.values.size()==1023&&"Đã lưu 1021".equals(s.values.get("Saved text number 1021"))&&"Văn bản sau".equals(s.values.get("Later text must translate")),"1022 saved rows survive nine isolated protected failures and later valid text");
  s=new Store();c=new Control();batches.clear();
  ArrayList<String> isolated=new ArrayList<>();for(int i=0;i<10;i++)isolated.add("Isolated "+i+" [name]");isolated.add("Last retry [name]");
  r=AutoTranslationQueue.run(isolated,1,b->{batches.add(new ArrayList<>(b));return Collections.singletonList(b.get(0).startsWith("Last")?"Cuối cùng [name]":"Broken");},s,c,1);
  ok(!r.stopped&&r.remaining==10&&batches.size()==31&&"Cuối cùng [name]".equals(s.values.get("Last retry [name]")),"Retry phase exhausts individual bounds without blocking later row");
  s=new Store();c=new Control();attempt[0]=0;
  ArrayList<String> plainFailures=new ArrayList<>();for(int i=0;i<20;i++)plainFailures.add("Plain failed text "+i);
  r=AutoTranslationQueue.run(plainFailures,1,b->{attempt[0]++;return Collections.singletonList("");},s,c);
  ok(r.stopped&&attempt[0]==8,"Systematic malformed provider responses still trip circuit");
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
  final String protectedSource="Hello \\C[27]hero!\r\nChoose [name].";
  final int[] requests={0};List<String> spans=ProtectedTranslation.batch(Collections.singletonList(protectedSource),inputs->{
   requests[0]++;if(requests[0]==1)return Collections.singletonList("Lost placeholders");
   for(String input:inputs)ok(!input.contains("⟦YURI_PH")&&!input.contains("\\C[27]")&&!input.contains("[name]")&&!input.contains("\n"),"Segment fallback sends only natural text");
   return Arrays.asList("Xin chào","anh hùng!","Hãy chọn",".").subList(0,inputs.size());
  });
  ok(requests[0]==2&&TranslationCore.valid(protectedSource,spans.get(0))&&spans.get(0).contains("\\C[27]")&&spans.get(0).contains("\r\n"),"Fallback restores exact original control codes and CRLF");
  List<String> badSegments=ProtectedTranslation.batch(Collections.singletonList(protectedSource),inputs->{return new ArrayList<>(Collections.nCopies(inputs.size(),"Added [other]"));});
  ok(badSegments.get(0).isEmpty(),"Malformed segment result rejects whole sentence instead of saving damaged code");
  // Reproduce the screenshot's exact 11,259/11,268 count, with an
  // injected provider that echoes masked English and drops one segment.
  Store almost=new Store();Control finish=new Control();List<String> catalog=new ArrayList<>();
  for(int i=0;i<11259;i++){String row="Saved dialogue "+i;catalog.add(row);almost.values.put(row,"Bản dịch "+i);}
  for(int i=0;i<9;i++)catalog.add("Open the door. \\V["+i+"]\r\nChoose [name].");
  int[] fallbackCalls={0};
  r=AutoTranslationQueue.run(catalog,20,source->ProtectedTranslation.batch(source,inputs->{
   fallbackCalls[0]++;
   if(inputs.stream().anyMatch(x->x.contains("YURI_PH")))return new ArrayList<>(inputs);
   ArrayList<String> out=new ArrayList<>();
   for(String x:inputs)out.add(x.equals("Open the door.")?"Mở cửa.":x.equals("Choose")&&inputs.size()==1?"Chọn":x);
   return out;
  },"en","vi"),almost,finish);
  ok(r.remaining==0&&almost.values.size()==11268&&r.retries==9&&almost.values.get("Saved dialogue 11258").equals("Bản dịch 11258"),"Screenshot-count regression: nine rejected rows repaired, 11259 saved rows untouched");
  for(String original:catalog.subList(11259,11268))ok(TranslationCore.valid(original,almost.values.get(original))&&almost.values.get(original).contains("Chọn"),"Repair preserves exact newline, variable and natural-language result");
  // Exact last-row Princess Quest count, with an injected provider that
  // chooses the natural Vietnamese positional order. No saved row resent.
  Store last=new Store();Control lastControl=new Control();List<String> lastCatalog=new ArrayList<>();
  for(int i=0;i<11321;i++){String row="Saved text "+i;lastCatalog.add(row);last.values.put(row,"Đã lưu "+i);}
  String drain="Stole %3 of %1's %2!",drainVi="Đã lấy %3 %2 của %1!";lastCatalog.add(drain);int[] lastCalls={0};
  r=AutoTranslationQueue.run(lastCatalog,20,source->ProtectedTranslation.batch(source,inputs->{lastCalls[0]++;throw ProviderFailure.http(401,null);},"en","vi"),last,lastControl);
  ok(r.remaining==0&&r.retries==0&&lastCalls[0]==0&&last.values.size()==11322&&drainVi.equals(last.values.get(drain))&&"Đã lưu 11320".equals(last.values.get("Saved text 11320")),"Actual last-row HTTP 401 regression: completed without API, previous 11321 rows preserved");
  ok(ProtectedTranslation.missingStock(lastCatalog,Collections.singletonMap(drain,"Bản thủ công"),"en","vi").isEmpty(),"Stock repair never overwrites a user's translation");
  ok(ProtectedTranslation.missingStock(lastCatalog,Collections.emptyMap(),"ja","vi").isEmpty(),"Stock repair does not bypass explicit source language");
  List<String> providerMissing=ProtectedTranslation.batch(Collections.singletonList(drain),inputs->Collections.singletonList("Đã lấy trộm ⟦YURI_PH0_0_P3⟧ của ⟦YURI_PH0_1_P1⟧!"),"en","vi");
  ok(providerMissing.equals(Collections.singletonList(drainVi)),"Verified stock RPG Maker message is resolved before a relay can drop any ID");
  ok(ProtectedTranslation.batch(Collections.singletonList(drain),inputs->Collections.singletonList("Đã lấy trộm ⟦YURI_PH0_0_P3⟧ của ⟦YURI_PH0_1_P1⟧!"),"auto","vi").equals(Collections.singletonList(drainVi)),"Auto also recovers recognized English stock template");
  ok(!ProtectedTranslation.batch(Collections.singletonList(drain),inputs->Collections.singletonList("⟦YURI_PH0_0_P3⟧"),"en","fr").equals(Collections.singletonList(drainVi)),"Vietnamese stock fallback never changes another selected target language");
  ok(UntranslatedText.suspect("en","vi",drain,drain)&&!UntranslatedText.suspect("en","vi",drain,drainVi),"Exact English battle template echo not counted as completed");
  ok(!UntranslatedText.suspect("en","vi","HP %1 / %2","HP %1 / %2"),"Ambiguous numeric HUD label may remain unchanged");
  ok(String.format(Locale.US,"%.1f%%",WorkshopPage.percent(11321,11322,0)).equals("99.9%")&&WorkshopPage.percent(11322,11322,0)==100,"Workshop and notification never show 100.0% with one row pending");
  String longRow=String.join("\r\n",Collections.nCopies(18,"Open the door."));
  List<String> longAnswer=ProtectedTranslation.batch(Collections.singletonList(longRow),inputs->{
   if(inputs.get(0).contains("YURI_PH"))return Collections.singletonList("Lost markers");
   return new ArrayList<>(Collections.nCopies(inputs.size(),"Mở cửa."));
  },"en","vi");
  ok(TranslationCore.valid(longRow,longAnswer.get(0))&&longAnswer.get(0).equals(String.join("\r\n",Collections.nCopies(18,"Mở cửa."))),"More than twelve formatted spans repaired in bounded groups");
  List<String> cannotRepair=ProtectedTranslation.batch(Collections.singletonList("Choose [name]."),inputs->new ArrayList<>(inputs),"en","vi");
  ok(cannotRepair.get(0).isEmpty(),"Persistent untranslated response remains missing, not fake completion");
  JSONObject partial=new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",new JSONObject().put("2","Last").put("0","First").toString()))));
  ok(IndexTranslate.parse(partial.toString(),3).equals(Arrays.asList("First","","Last")),"Exact Index response IDs salvage valid rows without shifting missing row");
  boolean hardFallback=false;try{ProtectedTranslation.batch(Collections.singletonList(protectedSource),inputs->{throw ProviderFailure.http(401,null);});}catch(ProviderFailure ex){hardFallback=ex.stop;}
  ok(hardFallback,"Fatal auth failure escapes fallback without repeated provider call");
  final int[] indexCalls={0};
  try(LiveTranslationSession session=new LiveTranslationSession(null,"en","vi","index",IndexTranslate.MODELS[0],"","",new LiveTranslationSession.Transport(){
   public String http(String url,String body,String auth)throws Exception{
    indexCalls[0]++;String prompt=new JSONObject(body).getJSONArray("messages").getJSONObject(0).getString("content");JSONObject input=new JSONObject(prompt.substring(prompt.indexOf("【源文】")+4,prompt.indexOf("【约束要求】")).trim());JSONObject output=new JSONObject();
    for(Iterator<String> keys=input.keys();keys.hasNext();){String key=keys.next();String line=input.getString(key);output.put(key,indexCalls[0]==1?"Marker dropped":line.equals("Hello")?"Xin chào":line.equals("hero!")?"anh hùng!":"Hãy chọn");}
    if(indexCalls[0]>1)for(Iterator<String> keys=input.keys();keys.hasNext();)ok(!input.getString(keys.next()).contains("YURI_PH"),"Index provider fallback receives no markers");
    return new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",output.toString())))).toString();
   }
   public String mlkit(String text,String from,String to){throw new AssertionError();}public String offline(String p,String t,String f,String to){throw new AssertionError();}
  })){
   String result=session.translateIndex(Collections.singletonList(protectedSource)).get(0);
   ok(indexCalls[0]==2&&TranslationCore.valid(protectedSource,result),"Actual Index provider entry point retries isolated sentence using protected fallback");
  }
  try(LiveTranslationSession session=new LiveTranslationSession(null,"en","vi","index",IndexTranslate.MODELS[0],"","",new LiveTranslationSession.Transport(){
   public String http(String url,String body,String auth)throws Exception{
    String prompt=new JSONObject(body).getJSONArray("messages").getJSONObject(0).getString("content");JSONObject input=new JSONObject(prompt.substring(prompt.indexOf("【源文】")+4,prompt.indexOf("【约束要求】")).trim());JSONObject output=new JSONObject();
    for(Iterator<String> keys=input.keys();keys.hasNext();){String key=keys.next();String line=input.getString(key);output.put(key,line.contains("Later text")?"Dòng sau":"");}
    return new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content",output.toString())))).toString();
   }
   public String mlkit(String text,String from,String to){throw new AssertionError();}public String offline(String p,String t,String f,String to){throw new AssertionError();}
  })){
   for(int i=0;i<5;i++)session.translate(new JSONArray().put(protectedSource));
   JSONObject later=session.translate(new JSONArray().put("Later text"));
   ok(session.enabled&&session.invalidRows.get(protectedSource)==3&&"Dòng sau".equals(later.getJSONObject("translations").getString("Later text")),"Live caps one broken row and still translates unrelated later text");
  }
  // Regression: 0.2.60 broker returned an IOException for each visible
  // stat/counter and the bridge paused all translation at three failures.
  int[] calls={0};
  try(LiveTranslationSession session=new LiveTranslationSession(null,"en","vi","bing","","","",new LiveTranslationSession.Transport(){
   public String http(String u,String b,String a){throw new AssertionError("wrong transport");}
   public String mlkit(String text,String f,String t){throw new AssertionError("wrong transport");}
   public String offline(String p,String text,String f,String t){throw new AssertionError("wrong transport");}
   public String bing(String text,String f,String t)throws Exception{
    calls[0]++;
    if(text.equals("Mood"))return "Tâm trạng";
    if(text.startsWith("Broken"))return "[foreign]";
    if(text.equals("Service limit"))throw BingWeb.failure(429);
    return "Câu tiếp theo";
   }
  })){
   try{LiveTranslationSession.nativeRow("Mood (6/10)",()->session.translateGameText("Mood (6/10)"));throw new AssertionError("old unnormalized status");}
   catch(yuri.vnsvault.shared.LiveRowFailure e){ok(e.kind.equals("skip")&&calls[0]==0,"Broker rejects non-display code before calling Bing");}
   ok("Tâm trạng".equals(LiveTranslationSession.nativeRow("Mood",()->session.translateGameText("Mood")))&&calls[0]==1,"Bing translates normalized status label");
   for(String bad:Arrays.asList("Broken first","Broken second","Broken third","Broken fourth")){
    try{LiveTranslationSession.nativeRow(bad,()->session.translateGameText(bad));throw new AssertionError("bad output accepted");}
    catch(yuri.vnsvault.shared.LiveRowFailure e){ok(e.kind.equals("invalid"),"Broker classifies code mismatch as row failure");}
    JSONObject rejected=session.translate(new JSONArray().put(bad));ok(rejected.getBoolean("enabled")&&rejected.getJSONObject("translations").length()==0,"Live engine stays enabled after distinct malformed row");
   }
   JSONObject good=session.translate(new JSONArray().put("A normal line after the screen."));
   ok(session.enabled&&"Câu tiếp theo".equals(good.getJSONObject("translations").getString("A normal line after the screen.")),"Bing continues later dialogue after four invalid rows");
   try{LiveTranslationSession.nativeRow("Service limit",()->session.translateGameText("Service limit"));throw new AssertionError("service limit ignored");}
   catch(ProviderFailure e){ok(e.stop,"Actual HTTP 429 retains provider-wide pause");}
  }
  s=new Store();c=new Control();
  List<String> typedRows=new ArrayList<>();for(int i=0;i<10;i++)typedRows.add("Bad example "+i);typedRows.add("Later good dialogue");
  r=AutoTranslationQueue.run(typedRows,1,b->{if(b.get(0).startsWith("Bad"))throw yuri.vnsvault.shared.LiveRowFailure.skip();return Collections.singletonList("Câu sau");},s,c);
  ok(!r.stopped&&r.remaining==10&&"Câu sau".equals(s.values.get("Later good dialogue")),"Typed row skip never trips workshop provider circuit");
  // Zhiyi may preserve all markers but leave a trailing English segment.
  // Run the same production guard with a deterministic model transport.
  String zhiyiRaw="Open the door.\\nChoose [item].";
  int[] zhiyiCalls={0};
  String zhiyiOutput=OfflineTranslator.gameTextWithRequest("en","vi",zhiyiRaw,part->{
   zhiyiCalls[0]++;
   if(part.contains("YURI_PH"))return part.replace("Open the door.","Mở cửa.");
   return part.replace("Open the door.","Mở cửa.").replace("Choose","Chọn");
  });
  ok(zhiyiOutput.equals("Mở cửa.\\nChọn [item].")&&zhiyiCalls[0]==3,"Offline model retries only natural spans when a masked translation leaves English");
  ok(!OfflineTranslator.obviousUntranslated("en","vi","Prince Phobos","Prince Phobos"),"Proper names may remain unchanged");
  ok(OfflineTranslator.obviousUntranslated("en","vi","Choose","Choose"),"Known untranslated menu label is rejected");
  int beforeCode=zhiyiCalls[0];
  try{OfflineTranslator.gameTextWithRequest("en","vi","$ money = 7",part->{zhiyiCalls[0]++;return "not allowed";});throw new AssertionError("code went to model");}
  catch(yuri.vnsvault.shared.LiveRowFailure e){ok(e.kind.equals("skip")&&zhiyiCalls[0]==beforeCode,"Offline script assignment rejected before model call");}
  try{OfflineTranslator.parse(OfflineModels.ZHIYI,new JSONObject().put("stop_type","limit").put("content","partial"));throw new AssertionError("truncated output");}
  catch(yuri.vnsvault.shared.LiveRowFailure e){ok(e.kind.equals("invalid"),"Offline truncated result is a row error, not service outage");}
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
