package yuri.vnsvault.vn;
import java.util.*;
/** Production DOM-key ownership tests, without Android or JavaScript VM. */
public final class WebHeldKeysTest {
 static int checks;
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);checks++;System.out.println("PASS "+label);}
 static final class Log implements WebHeldKeys.Sink{
  final List<String> events=new ArrayList<>();
  public void emit(String key,String code,int number,boolean down,boolean shift,boolean ctrl,boolean alt){
   events.add((down?"D":"U")+number+":"+key+":"+code+":"+(shift?"S":"-")+(ctrl?"C":"-")+(alt?"A":"-"));
  }
  int count(String prefix){int n=0;for(String e:events)if(e.startsWith(prefix))n++;return n;}
  void clear(){events.clear();}
 }
 static void v(WebHeldKeys s,int id,int n,String key,String code,boolean down){s.virtual(id,key,code,n,down);}
 static void p(WebHeldKeys s,int device,int id,int n,String key,String code,boolean down){s.physical(device,id,key,code,n,down);}
 public static void main(String[] args){
  Log l=new Log();WebHeldKeys s=new WebHeldKeys(l);
  v(s,19,38,"ArrowUp","ArrowUp",true);p(s,1,19,38,"ArrowUp","ArrowUp",true);
  v(s,19,38,"ArrowUp","ArrowUp",false);
  check(l.events.equals(Arrays.asList("D38:ArrowUp:ArrowUp:---")),"Virtual release cannot lift hardware-owned DOM arrow");
  p(s,1,19,38,"ArrowUp","ArrowUp",false);
  check(l.events.equals(Arrays.asList("D38:ArrowUp:ArrowUp:---","U38:ArrowUp:ArrowUp:---")),"Last physical owner releases exactly once");
  l.clear();p(s,2,96,13,"Enter","Enter",true);v(s,66,13,"Enter","Enter",true);s.releasePhysical();
  check(l.count("D13")==1&&l.count("U13")==0,"Release hardware alone retains overlapping virtual Enter");
  v(s,66,13,"Enter","Enter",false);check(l.count("U13")==1,"Virtual owner releases when all physical owners gone");
  l.clear();p(s,1,22,39,"ArrowRight","ArrowRight",true);p(s,2,22,39,"ArrowRight","ArrowRight",true);p(s,1,22,39,"ArrowRight","ArrowRight",false);
  check(l.count("D39")==1&&l.count("U39")==0,"Two controller device IDs have separate ownership");
  p(s,2,22,39,"ArrowRight","ArrowRight",false);check(l.count("U39")==1,"Second controller release balances one DOM DOWN");
  l.clear();p(s,1,96,13,"Enter","Enter",true);p(s,1,96,13,"Enter","Enter",true);p(s,1,96,13,"Enter","Enter",true);p(s,1,96,13,"Enter","Enter",false);
  check(l.count("D13")==3&&l.count("U13")==1,"Hardware auto-repeat remains visible without extra owners");
  l.clear();v(s,66,13,"Enter","Enter",true);v(s,66,13,"Enter","Enter",true);v(s,66,13,"Enter","Enter",false);v(s,66,13,"Enter","Enter",false);
  check(l.count("D13")==1&&l.count("U13")==1,"Duplicate virtual callback and stale up cannot corrupt ownership");
  l.clear();v(s,59,16,"Shift","ShiftLeft",true);v(s,113,17,"Control","ControlLeft",true);v(s,57,18,"Alt","AltLeft",true);v(s,29,65,"a","KeyA",true);
  check(l.events.contains("D65:A:KeyA:SCA"),"Letters and modifier flags follow existing shift/control/alt behavior");
  p(s,8,21,37,"ArrowLeft","ArrowLeft",true);v(s,21,37,"ArrowLeft","ArrowLeft",true);
  s.releaseAll();s.releaseAll();p(s,8,21,37,"ArrowLeft","ArrowLeft",false);v(s,21,37,"ArrowLeft","ArrowLeft",false);
  check(l.events.contains("U65:A:KeyA:SCA")&&l.events.contains("U37:ArrowLeft:ArrowLeft:SCA")&&l.count("U37")==1&&l.count("U16")==1&&l.count("U17")==1&&l.count("U18")==1,"Pause/focus releases mixed ownership and modifiers exactly once");
  l.clear();v(s,29,65,"a","KeyA",true);v(s,29,65,"a","KeyA",false);
  check(l.events.equals(Arrays.asList("D65:a:KeyA:---","U65:a:KeyA:---")),"Resume starts with clean modifier state");
  l.clear();p(s,4,97,27,"Escape","Escape",true);s.discard();p(s,4,97,27,"Escape","Escape",false);
  check(l.count("U27")==0,"Renderer loss discards ownership without sending to destroyed WebView");
  p(s,4,97,27,"Escape","Escape",true);p(s,4,97,27,"Escape","Escape",false);
  check(l.count("D27")==2&&l.count("U27")==1,"New renderer can accept mapped keys normally");
  l.clear();v(s,9,50,"2","Digit2",true);v(s,77,50,"@","Digit2",true);v(s,9,50,"2","Digit2",false);v(s,77,50,"@","Digit2",false);
  check(l.events.equals(Arrays.asList("D50:2:Digit2:---","U50:2:Digit2:---")),"Equivalent legacy codes leave the first effective DOM key balanced");
  System.out.println("WebHeldKeysTest: "+checks+" checks passed");
 }
}
