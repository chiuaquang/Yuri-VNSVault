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
  System.out.println("PASS saved runtime full paragraph, whitespace/formatting aliases, unique source safety, exact edited keys and English capture filter");
 }
}
