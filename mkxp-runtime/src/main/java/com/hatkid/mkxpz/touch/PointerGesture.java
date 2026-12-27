package com.hatkid.mkxpz.touch;

/** Shared pointer state machine. A long press never fires a speculative left click. */
final class PointerGesture {
    static final int MOVE=0,DOWN=1,UP=2,TAP=3,CONTEXT=4;
    static final int NONE=0,LEFT=1,RIGHT=2;
    interface Output {void event(int action,int button,float x,float y);}
    private final float slop;
    private final Output output;
    private int pointer=-1,button=NONE;
    private float startX,startY,x,y;
    PointerGesture(float slop,Output output){this.slop=Math.max(1,slop);this.output=output;}
    boolean owns(int id){return pointer==id&&pointer>=0;}
    boolean active(){return pointer>=0;}
    boolean pending(){return active()&&button==NONE;}
    boolean begin(int id,float px,float py){
        if(id<0||active())return false;
        pointer=id;x=startX=px;y=startY=py;button=NONE;
        output.event(MOVE,NONE,x,y);return true;
    }
    void move(int id,float px,float py){
        if(!owns(id))return;
        x=px;y=py;
        if(button==NONE&&Math.hypot(x-startX,y-startY)>slop){
            button=LEFT;
            output.event(DOWN,LEFT,startX,startY);
        }
        output.event(MOVE,button,x,y);
    }
    void longPress(){
        if(!pending())return;
        button=RIGHT;output.event(DOWN,RIGHT,x,y);output.event(CONTEXT,RIGHT,x,y);
    }
    void finish(int id,float px,float py){
        if(!owns(id))return;
        if(px!=x||py!=y)move(id,px,py);
        if(button==NONE)output.event(TAP,LEFT,x,y);
        else output.event(UP,button,x,y);
        pointer=-1;button=NONE;
    }
    void cancel(){
        if(active()&&button!=NONE)output.event(UP,button,x,y);
        pointer=-1;button=NONE;
    }
}
