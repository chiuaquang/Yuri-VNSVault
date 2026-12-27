package com.hatkid.mkxpz.touch;

import java.util.ArrayDeque;
import java.util.Objects;

/** A bounded, independent timeline of editor operations. No draft writes to disk. */
final class EditorHistory {
    private static final int MAX_UNDO=40;
    static final class Snapshot {
        final TouchLayout layout;
        final int selected;
        Snapshot(TouchLayout l,int selected){layout=copy(l);this.selected=selected;}
        TouchControl selection(TouchLayout restored){
            return selected>=0&&selected<restored.controls.size()?restored.controls.get(selected):null;
        }
    }
    private final Snapshot start;
    private final ArrayDeque<Snapshot> undo=new ArrayDeque<>();
    EditorHistory(TouchLayout layout){start=snapshot(layout,null);}
    static Snapshot snapshot(TouchLayout l,TouchControl selected){return new Snapshot(l,l.controls.indexOf(selected));}
    void record(Snapshot before,TouchLayout current){
        if(before==null||same(before.layout,current))return;
        if(undo.size()==MAX_UNDO)undo.removeFirst();
        undo.addLast(before);
    }
    boolean canUndo(){return !undo.isEmpty();}
    Snapshot pop(){return undo.pollLast();}
    Snapshot original(){return start;}
    static TouchLayout copy(TouchLayout src){
        TouchLayout out=new TouchLayout();out.mouseMode=src.mouseMode;
        for(TouchControl c:src.controls){
            TouchControl cloned=new TouchControl(c.type,c.key,c.label,c.x,c.y,c.size);
            cloned.shape=c.shape;cloned.width=c.width;cloned.haptic=c.haptic;cloned.opacity=c.opacity;cloned.toggle=c.toggle;out.controls.add(cloned);
        }
        return out;
    }
    static boolean same(TouchLayout a,TouchLayout b){
        if(a.mouseMode!=b.mouseMode||a.controls.size()!=b.controls.size())return false;
        for(int i=0;i<a.controls.size();i++){
            TouchControl x=a.controls.get(i),y=b.controls.get(i);
            if(!Objects.equals(x.type,y.type)||!Objects.equals(x.shape,y.shape)||x.key!=y.key||!Objects.equals(x.label,y.label)||
                Float.compare(x.x,y.x)!=0||Float.compare(x.y,y.y)!=0||Float.compare(x.size,y.size)!=0||
                Float.compare(x.width,y.width)!=0||x.haptic!=y.haptic||x.opacity!=y.opacity||x.toggle!=y.toggle)return false;
        }
        return true;
    }
}
