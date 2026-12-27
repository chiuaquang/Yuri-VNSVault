package com.hatkid.mkxpz.touch;

import android.view.KeyEvent;
import java.util.*;

public final class TouchEditorTest{
    static void check(boolean condition,String label){if(!condition)throw new AssertionError(label);System.out.println("PASS "+label);}
    public static void main(String[] args){
        TouchLayout l=TouchLayout.webDefault();
        EditorHistory h=new EditorHistory(l);
        TouchControl c=l.controls.get(0);
        float x=c.x,y=c.y;
        EditorHistory.Snapshot before=EditorHistory.snapshot(l,c);
        c.x=.41f;c.y=.35f;
        h.record(before,l);
        check(h.canUndo()&&l.controls.get(0).x!=x,"drag adds one undo operation");
        EditorHistory.Snapshot drag=h.pop();
        l=EditorHistory.copy(drag.layout);c=drag.selection(l);
        check(c==l.controls.get(0)&&c.x==x&&c.y==y&&!h.canUndo(),"undo restores geometry and selection");
        h.record(EditorHistory.snapshot(l,c),l);
        check(!h.canUndo(),"tap / no-op does not add undo");
        before=EditorHistory.snapshot(l,c);
        c.size=100;c.opacity=70;c.label="new label";c.toggle=true;
        h.record(before,l);EditorHistory.Snapshot prop=h.pop();
        l=EditorHistory.copy(prop.layout);c=prop.selection(l);
        check(c.size==132&&c.opacity==100&&!c.toggle,"undo restores all selected control properties");
        before=EditorHistory.snapshot(l,c);
        TouchControl extra=new TouchControl(TouchControl.BUTTON,KeyEvent.KEYCODE_Q,"Q",.5f,.5f,54);
        l.controls.add(extra);h.record(before,l);
        check(l.controls.size()==8,"add control");
        before=EditorHistory.snapshot(l,extra);l.controls.remove(extra);h.record(before,l);
        EditorHistory.Snapshot removal=h.pop();l=EditorHistory.copy(removal.layout);
        check(l.controls.size()==8&&removal.selection(l).key==KeyEvent.KEYCODE_Q,"delete undo restores control and selection");
        l=EditorHistory.copy(h.pop().layout);
        check(l.controls.size()==7,"second undo restores initial control count");
        before=EditorHistory.snapshot(l,null);
        l.mouseMode=true;h.record(before,l);
        check(!h.pop().layout.mouseMode,"mouse mode change undo");
        check(EditorHistory.same(h.original().layout,TouchLayout.webDefault()),"cancel snapshot remains original");
        TouchControl b=l.controls.get(1);
        check(b.rectangular()&&Math.abs(b.widthDp()-b.size*2.8f)<.01f,"legacy wide control retains natural dimensions");
        before=EditorHistory.snapshot(l,b);
        b.shape=TouchControl.ROUNDED;b.size=42;b.width=135;b.haptic=true;h.record(before,l);
        try {
            TouchControl decoded=TouchControl.fromJson(b.toJson());
            check(decoded.rectangular()&&decoded.widthDp()==135&&decoded.size==42&&decoded.haptic,"rectangular geometry and vibration persist");
            decoded.shape=TouchControl.CIRCLE;
            check(decoded.widthDp()==decoded.size&&!decoded.rectangular(),"circle stays circular regardless of previous width");
            org.json.JSONObject bad=b.toJson().put("width",9000);
            check(TouchControl.fromJson(bad).width==290,"independent width bounded");
        }catch(Exception e){throw new AssertionError(e);}
        EditorHistory.Snapshot geom=h.pop();
        l=EditorHistory.copy(geom.layout);
        check(TouchControl.WIDE.equals(l.controls.get(1).shape)&&!l.controls.get(1).haptic&&l.controls.get(1).width==0,"undo restores shape, width and vibration");
        l.controls.get(0).pressed=true;l.controls.get(0).latched=true;
        TouchControl released=EditorHistory.copy(l).controls.get(0);
        check(!released.pressed&&!released.latched,"draft cannot retain runtime pressed states");
        for(int i=0;i<75;i++){before=EditorHistory.snapshot(l,null);l.controls.get(0).x+=.001f;h.record(before,l);}
        int count=0;while(h.pop()!=null)count++;
        check(count==40,"bounded undo history");
        check(EditorHistory.same(h.original().layout,TouchLayout.webDefault()),"cancel original survives undo eviction");
        int[] defaultPos=EditorPanelGeometry.initial(800,400,160,105,8,Collections.emptyList());
        check(Arrays.equals(defaultPos,new int[]{632,147}),"floating panel prefers right-center");
        List<int[]> obstacles=Arrays.asList(new int[]{630,140,800,260});
        int[] avoiding=EditorPanelGeometry.initial(800,400,160,105,8,obstacles);
        check(avoiding[0]==632&&avoiding[1]==8,"floating panel avoids occupied right-center");
        int[] tight=EditorPanelGeometry.initial(140,90,160,105,8,Collections.emptyList());
        check(Arrays.equals(tight,new int[]{0,0}),"panel clamped on tiny view");
        check(EditorPanelGeometry.clamp(999,800,160)==640&&EditorPanelGeometry.clamp(-10,800,160)==0,"drag panel clamped horizontally");
        check(EditorPanelGeometry.clamp(999,400,105)==295&&EditorPanelGeometry.clamp(-10,400,105)==0,"drag panel clamped vertically");
    }
}
