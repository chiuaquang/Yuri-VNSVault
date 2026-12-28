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
  NativeSavedText index=new NativeSavedText();index.reset(saved);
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
 }
}
