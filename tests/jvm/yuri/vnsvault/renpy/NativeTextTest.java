package yuri.vnsvault.renpy;
public class NativeTextTest{
 public static void main(String[] a)throws Exception{
  String old="{b}Hello [name]!{/b}\nChoose %s \\n";
  String out=NativeText.translate(old,s->s.replace("Hello","Xin chào").replace("Choose","Chọn"));
  if(!out.contains("Xin chào")||!out.contains("Chọn")||!NativeText.compatible(old,out))throw new AssertionError(out);
  if(NativeText.compatible(old,out.replace("[name]","[bad]")))throw new AssertionError("tag mutation");
  if(NativeText.useful("images/menu.png")||NativeText.useful("battle_back")||NativeText.useful("https://example.invalid")||!NativeText.useful("Hello, hero!"))throw new AssertionError("filter");
  System.out.println("PASS native translation preserves substitutions, tags, escapes, line breaks and skips code/paths");
 }
}
