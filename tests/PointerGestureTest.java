package com.hatkid.mkxpz.touch;
import java.util.*;

public final class PointerGestureTest {
 static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);System.out.println("PASS "+what);}
 public static void main(String[] args){
  List<String> events=new ArrayList<>();
  PointerGesture p=new PointerGesture(8,(action,button,x,y)->events.add(action+":"+button+":"+x+":"+y));
  check(p.begin(0,100,100)&&p.pending(),"pointer begin only moves cursor");
  check(events.equals(Arrays.asList("0:0:100.0:100.0")),"no speculative left click");
  p.finish(0,100,100);check(events.get(1).equals("3:1:100.0:100.0")&&!p.active(),"short tap produces one left tap");
  events.clear();p.begin(1,10,20);p.move(1,30,40);p.finish(1,50,60);
  check(events.equals(Arrays.asList("0:0:10.0:20.0","1:1:10.0:20.0","0:1:30.0:40.0","0:1:50.0:60.0","2:1:50.0:60.0")),"drag down at origin then move and release at destination");
  events.clear();p.begin(2,20,20);p.move(2,22,22);p.longPress();p.finish(2,22,22);
  check(events.equals(Arrays.asList("0:0:20.0:20.0","0:0:22.0:22.0","1:2:22.0:22.0","4:2:22.0:22.0","2:2:22.0:22.0")),"long press sends right down/context/up without left action");
  events.clear();p.begin(3,0,0);p.cancel();p.longPress();
  check(events.equals(Arrays.asList("0:0:0.0:0.0"))&&!p.active(),"cancel pending tap sends no click");
  events.clear();p.begin(4,1,1);p.move(4,30,30);p.cancel();
  check(events.get(events.size()-1).equals("2:1:30.0:30.0")&&!p.active(),"cancel drag releases left at last coordinates");
  events.clear();p.begin(7,2,2);p.longPress();p.cancel();
  check(events.get(events.size()-1).equals("2:2:2.0:2.0"),"cancel context releases right");
  events.clear();p.begin(9,10,10);check(!p.begin(10,200,200),"second pointer cannot steal active cursor");
  p.move(10,300,300);p.finish(10,300,300);check(p.owns(9)&&events.size()==1,"secondary pointer does not click or move");
  p.finish(9,10,10);check(!p.active(),"original pointer completes");
  check(!p.begin(-1,0,0),"invalid negative ID rejected");
  events.clear();p.begin(11,20,20);p.finish(11,50,50);
  check(events.equals(Arrays.asList("0:0:20.0:20.0","1:1:20.0:20.0","0:1:50.0:50.0","2:1:50.0:50.0")),"final release coordinates retain drag even without move event");
  p.cancel();check(events.size()==4,"repeated cancel emits no extra release");
 }
}
