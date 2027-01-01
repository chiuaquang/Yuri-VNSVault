package yuri.vnsvault.renpy;
public class NativeTextTest{
 public static void main(String[] a)throws Exception{
  String old="{b}Hello [name]!{/b}\nChoose %s \\n";
  String out=NativeText.translate(old,s->s.replace("Hello","Xin chào").replace("Choose","Chọn"));
  if(!out.contains("Xin chào")||!out.contains("Chọn")||!NativeText.compatible(old,out))throw new AssertionError(out);
  if(NativeText.compatible(old,out.replace("[name]","[bad]")))throw new AssertionError("tag mutation");
  if(NativeText.useful("images/menu.png")||NativeText.useful("battle_back")||NativeText.useful("https://example.invalid")||!NativeText.useful("Hello, hero!"))throw new AssertionError("filter");
  System.out.println("PASS native translation preserves substitutions, tags, escapes, line breaks and skips code/paths");
  java.util.Map<String,String> saved=new java.util.LinkedHashMap<>();
  saved.put("A long sentence continues over two lines.","Một câu dài tiếp tục qua hai dòng.");
  saved.put("First sentence.","Câu đầu tiên.");saved.put("Second sentence.","Câu thứ hai.");
  saved.put("{b}History label{/b}","{b}Nhãn lịch sử{/b}");
  saved.put("Open [name] {w}now.","Mở [name] {w}ngay.");
  String bracket="Open [[지도] now.", bracketVi="Mở [[Bản đồ] ngay.";
  if(!NativeText.compatible(bracket,bracketVi)||NativeText.compatible(bracket,"Mở [지도] ngay."))throw new AssertionError("literal bracket escape");
  saved.put(bracket,bracketVi);
  NativeSavedText index=new NativeSavedText();index.reset(saved);
  if(!"Mở [Bản đồ] ngay.".equals(index.lookup(saved,"Open [지도] now.")))throw new AssertionError("literal bracket saved display alias");
  if(!"Một câu dài tiếp tục qua hai dòng.".equals(index.lookup(saved,"A long sentence continues\nover two lines.")))throw new AssertionError("line wrap alias");
  if(!"Câu đầu tiên.\nCâu thứ hai.".equals(index.lookup(saved,"First sentence.\nSecond sentence.")))throw new AssertionError("split paragraph");
  if(index.lookup(saved,"First sentence.\nUnknown sentence.")!=null)throw new AssertionError("partial paragraph cannot mix languages");
  if(!"Nhãn lịch sử".equals(index.lookup(saved,"History label")))throw new AssertionError("history removes formatting");
  if(index.lookup(saved,"Open [other] {w}now.")!=null||index.lookup(saved,"Open [name] now.")!=null)throw new AssertionError("unsafe alias");
  saved.put("A long sentence continues  over two lines.","Bản dịch khác.");index.add("A long sentence continues  over two lines.");
  if(index.lookup(saved,"A long sentence continues\nover two lines.")!=null||!"Bản dịch khác.".equals(index.lookup(saved,"A long sentence continues  over two lines.")))throw new AssertionError("ambiguous aliases / exact edit");
  if(NativeText.usefulSource("Đây là tiếng Việt", "en")||NativeText.usefulSource("こんにちは", "en")||!NativeText.usefulSource("A new dialogue.","en"))throw new AssertionError("runtime source language filter");
  // Regression from WitchHunter: script-level percentages are escaped
  // in workshop entries, whereas the game renders literal percentages.
  String script="People spend 80%% of their time working for the other 20%%.";
  String rendered="People spend 80% of their time working for the other 20%.";
  String tr="Mọi người dành 80%% thời gian làm việc vì 20%% còn lại.";
  String reported="But mainly the people just spend 80%% of their time working for the world currency so they can stay warm and fed for the other 20%%.";
  String reportedVi="Nhưng chủ yếu mọi người chỉ tiêu 80%% dành thời gian của họ làm việc cho đồng tiền thế giới để họ có thể giữ ấm và no cho 20 phần còn lại%%.";
  if(!NativeText.compatible(reported,reportedVi))throw new AssertionError("reported workshop row must be loadable");
  saved.put(reported,reportedVi);index.add(reported);
  if(!reportedVi.replace("%%","%").equals(index.lookup(saved,reported.replace("%%","%"))))throw new AssertionError("reported WitchHunter row");
  saved.put(script,tr);index.add(script);
  if(!tr.replace("%%","%").equals(index.lookup(saved,rendered)))throw new AssertionError("stored escaped percentages must appear immediately");
  if(!tr.equals(index.lookup(saved,script)))throw new AssertionError("script-level export must retain escapes");
  if(!tr.replace("%%","%").equals(index.lookup(saved,rendered.replace(" time ","\n time "))))throw new AssertionError("escaped percentage and wrapped text");
  saved.put("{b}Chance 25%% [name]{/b}","{b}Cơ hội 25%% [name]{/b}");index.add("{b}Chance 25%% [name]{/b}");
  if(!"Cơ hội 25% [name]".equals(index.lookup(saved,"Chance 25% [name]")))throw new AssertionError("cosmetic tags and literal percent");
  if(index.lookup(saved,"Chance 25% [other]")!=null)throw new AssertionError("variable mismatch");
  saved.put("Risk 30%% {w}now","Rủi ro 30%% ngay");index.add("Risk 30%% {w}now");
  if(index.lookup(saved,"Risk 30% {w}now")!=null)throw new AssertionError("reject changed control tag");
  saved.put(rendered,"Bản sửa trực tiếp.");index.add(rendered);
  if(!"Bản sửa trực tiếp.".equals(index.lookup(saved,rendered))||index.lookup(saved,rendered.replace(" time ","  time "))!=null)throw new AssertionError("exact display edit wins; ambiguous alias rejected");
  System.out.println("PASS stored escaped percent lookup, exact edits, layout, control tokens and ambiguity");
  System.out.println("PASS saved runtime full paragraph, whitespace/formatting aliases, unique source safety, exact edited keys and English capture filter");
  // The actual screen which stopped translation in 0.2.60 displays
  // several dynamically changing stats; the general script guard treats
  // one-word function-like text as code. Only translate the literal label.
  java.util.Map<String,String> names=new java.util.HashMap<>();
  names.put("Mood","Tâm trạng");names.put("Trust","Tin tưởng");names.put("Reputation","Danh tiếng");
  for(String label:names.keySet()){
   String shown=label+" (6/10)";
   if(yuri.vnsvault.shared.GameTextSafety.useful(shown))throw new AssertionError("fixture must hit old guard "+label);
   if(!NativeText.usefulSource(shown,"en")||!label.equals(NativeText.requestSource(shown)))throw new AssertionError("label extraction");
   if(!(names.get(label)+" (6/10)").equals(NativeText.displayValue(shown,names::get)))throw new AssertionError("display correct suffix");
   if(!(names.get(label)+" (10/10)").equals(NativeText.displayValue(label+" (10/10)",names::get)))throw new AssertionError("reuse same label without a provider");
  }
  for(String internal:new String[]{"jump label_first_meet","call do_something","label test_scene:","if(x)","$ money = 7","some_file.png","foo_bar","\\C[1]"})
   if(NativeText.usefulSource(internal,"en"))throw new AssertionError("unsafe runtime code accepted: "+internal);
  java.util.ArrayList<String> requested=new java.util.ArrayList<>();
  String protectedLine="Read {b}[name]{/b} from images/book.png\nOpen the door.";
  String protectedResult=NativeText.translate(protectedLine,chunk->{requested.add(chunk);return chunk.replace("Read","Đọc").replace("Open the door.","Mở cửa.");});
  if(!NativeText.compatible(protectedLine,protectedResult)||requested.stream().anyMatch(x->x.contains("[name]")||x.contains("images/book.png")||x.contains("{b}")))throw new AssertionError("do not send code to provider");
  NativeRowRetry rows=new NativeRowRetry();
  for(String key:new String[]{"Bad row one","Bad row two","Bad row three","Bad row four"}){
   rows.record(key,yuri.vnsvault.shared.LiveRowFailure.INVALID,1000);
   if(rows.canTry(key,1001)||!rows.shouldRetry(key)||!rows.canTry("Next normal dialogue",1001))throw new AssertionError("isolated failure");
   rows.record(key,yuri.vnsvault.shared.LiveRowFailure.INVALID,16000);
   if(rows.shouldRetry(key)||rows.canTry(key,100000))throw new AssertionError("bound invalid retries");
  }
  rows.record("unsafe row",yuri.vnsvault.shared.LiveRowFailure.SKIP,0);
  if(rows.shouldRetry("unsafe row")||!rows.canTry("Following dialogue",0))throw new AssertionError("skip only unsafe text");
  rows.record("pending row",yuri.vnsvault.shared.LiveRowFailure.DEFERRED,0);
  if(rows.canTry("pending row",1)||!rows.canTry("pending row",3500))throw new AssertionError("temporary row retry");
  rows.clear();
  if(!rows.canTry("Bad row one",0)||rows.size()!=0)throw new AssertionError("retry reset");
  if(!"invalid".equals(yuri.vnsvault.shared.LiveRowFailure.legacyKind("IOException: Dịch vụ không giữ đúng mã game"))||!yuri.vnsvault.shared.LiveRowFailure.legacyKind("HTTP 429").isEmpty())throw new AssertionError("legacy classification");
  // A custom screen reusing already translated text should not cause
  // a new provider request; manual edits invalidate old target aliases.
  java.util.Map<String,String> repeated=new java.util.HashMap<>();
  repeated.put("A quick line","Một câu nhanh");repeated.put("Another line","Một câu nhanh");
  NativeSavedText targets=new NativeSavedText();targets.reset(repeated);
  if(!targets.isTarget("Một câu nhanh"))throw new AssertionError("saved target recognition");
  repeated.put("A quick line","Câu đã sửa");targets.add("A quick line","Câu đã sửa");
  if(!targets.isTarget("Một câu nhanh")||!targets.isTarget("Câu đã sửa"))throw new AssertionError("target shared by two keys");
  repeated.put("Another line","Câu khác");targets.add("Another line","Câu khác");
  if(targets.isTarget("Một câu nhanh")||!targets.isTarget("Câu khác"))throw new AssertionError("obsolete target removed");
  System.out.println("PASS real-screen counter labels, no code in provider spans, isolated bounded row retries and legacy compatibility");
 }
}
