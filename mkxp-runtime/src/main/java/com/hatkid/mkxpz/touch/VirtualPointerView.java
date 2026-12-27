package com.hatkid.mkxpz.touch;

import android.content.Context;
import android.graphics.*;
import android.os.Handler;
import android.os.Looper;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;

/** Persistent cursor drawn beneath the virtual controller; shared by WebView and SDL. */
public class VirtualPointerView extends View {
    public static final int MOVE=0,DOWN=1,UP=2,CLICK=3,CONTEXT_MENU=4;
    public static final int NO_BUTTON=0,LEFT=1,RIGHT=2,MIDDLE=4;
    public interface Sink {void event(int action,int button,float x,float y);}
    private final Sink sink;
    private final PointerGesture gesture;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float x,y,fx=.5f,fy=.5f,tapX,tapY;
    private boolean enabled,pulse;
    private int barPointer=-1,barButton=NO_BUTTON,movePointer=-1,gesturePointer=-1;
    private float buttonStartX,buttonStartY;
    private final Runnable longPress;
    private final Runnable tapRelease=()->finishTap(true);
    public VirtualPointerView(Context context,Sink sink){
        super(context);this.sink=sink;
        gesture=new PointerGesture(ViewConfiguration.get(context).getScaledTouchSlop(),this::event);
        longPress=()->{if(gesture.pending())gesture.longPress();};
        setVisibility(GONE);setClickable(false);setContentDescription("Con trỏ chuột trong game");
    }
    public boolean isPointerEnabled(){return enabled;}
    public void enable(boolean on){
        if(enabled==on)return;
        if(!on)release();
        enabled=on;
        setVisibility(on?VISIBLE:GONE);
        if(on&&getWidth()>0&&getHeight()>0){x=bound(fx*getWidth(),getWidth());y=bound(fy*getHeight(),getHeight());invalidate();}
    }
    public boolean ownsPointer(int id){return gesture.owns(id)||id>=0&&(barPointer==id||movePointer==id);}
    public float cursorX(){return x;} public float cursorY(){return y;}
    private static float bound(float coordinate,int extent){return Math.max(0,Math.min(Math.max(0,extent-1),coordinate));}
    private void finishTap(boolean click){
        handler.removeCallbacks(tapRelease);
        if(!pulse)return;
        pulse=false;
        sink.event(UP,LEFT,tapX,tapY);
        if(click)sink.event(CLICK,LEFT,tapX,tapY);
    }
    private void updateCursor(float px,float py){
        x=bound(px,getWidth());y=bound(py,getHeight());
        if(getWidth()>0)fx=x/getWidth();if(getHeight()>0)fy=y/getHeight();
        invalidate();
    }
    private void event(int action,int button,float px,float py){
        updateCursor(px,py);
        switch(action){
            case PointerGesture.MOVE:sink.event(MOVE,button,x,y);break;
            case PointerGesture.DOWN:sink.event(DOWN,button,x,y);break;
            case PointerGesture.UP:sink.event(UP,button,x,y);break;
            case PointerGesture.CONTEXT:sink.event(CONTEXT_MENU,button,x,y);break;
            case PointerGesture.TAP:
                // Give SDL's frame-based Input a chance to see a real short press.
                finishTap(true);tapX=x;tapY=y;pulse=true;sink.event(DOWN,LEFT,x,y);
                handler.postDelayed(tapRelease,40);break;
        }
    }
    // Mouse button bar is independent of gamepad visibility, and only its three hit
    // buttons consume touches. Existing gamepad controls keep first refusal.
    private float radius(){return Math.min(20*getResources().getDisplayMetrics().density,getWidth()/10f);}
    private float centerY(){return getHeight()-radius()-10*getResources().getDisplayMetrics().density;}
    private float centerX(int index){return getWidth()/2f+(index-1)*(radius()*2+8*getResources().getDisplayMetrics().density);}
    private int barHit(float px,float py){
        if(getWidth()<=0||getHeight()<=0)return NO_BUTTON;
        int[] buttons={LEFT,MIDDLE,RIGHT};
        for(int i=0;i<3;i++)if(Math.abs(px-centerX(i))<=radius()&&Math.abs(py-centerY())<=radius()*.75f)return buttons[i];
        return NO_BUTTON;
    }
    private void finishBar(boolean click){
        if(barPointer<0)return;
        int button=barButton;
        barPointer=-1;barButton=NO_BUTTON;
        sink.event(UP,button,x,y);
        if(click&&Math.hypot(x-buttonStartX,y-buttonStartY)<=ViewConfiguration.get(getContext()).getScaledTouchSlop()){
            if(button==RIGHT)sink.event(CONTEXT_MENU,button,x,y);
            else sink.event(CLICK,button,x,y);
        }
        invalidate();
    }
    public boolean begin(int id,float px,float py){
        if(!enabled||id<0||ownsPointer(id))return false;
        int hit=barHit(px,py);
        if(hit!=NO_BUTTON){
            if(barPointer>=0)return false;
            finishTap(true);handler.removeCallbacks(longPress);
            // If a free cursor gesture is underway, finish its button safely;
            // the same finger can now move while the explicit button is held.
            if(gesture.active()){movePointer=gesturePointer;gesture.cancel();gesturePointer=-1;}
            barPointer=id;barButton=hit;buttonStartX=x;buttonStartY=y;
            sink.event(DOWN,hit,x,y);invalidate();return true;
        }
        if(movePointer>=0||gesture.active())return false;
        if(barPointer>=0){movePointer=id;updateCursor(px,py);sink.event(MOVE,barButton,x,y);return true;}
        finishTap(true);handler.removeCallbacks(longPress);
        if(!gesture.begin(id,bound(px,getWidth()),bound(py,getHeight())))return false;
        gesturePointer=id;handler.postDelayed(longPress,550);return true;
    }
    public void move(int id,float px,float py){
        if(id>=0&&id==barPointer)return;
        if(id>=0&&id==movePointer){updateCursor(px,py);sink.event(MOVE,barButton,x,y);return;}
        if(!gesture.owns(id))return;
        gesture.move(id,bound(px,getWidth()),bound(py,getHeight()));
        if(!gesture.pending())handler.removeCallbacks(longPress);
    }
    public void finish(int id,float px,float py){
        if(id>=0&&id==barPointer){finishBar(true);return;}
        if(id>=0&&id==movePointer){updateCursor(px,py);sink.event(MOVE,barButton,x,y);movePointer=-1;return;}
        if(!gesture.owns(id))return;
        handler.removeCallbacks(longPress);
        gesture.finish(id,bound(px,getWidth()),bound(py,getHeight()));gesturePointer=-1;invalidate();
    }
    public void release(){
        handler.removeCallbacks(longPress);finishTap(false);gesture.cancel();gesturePointer=-1;finishBar(false);movePointer=-1;invalidate();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(oldw>0&&oldh>0&&(oldw!=w||oldh!=h))release();
        x=bound(fx*w,w);y=bound(fy*h,h);invalidate();
    }
    @Override protected void onDetachedFromWindow(){release();super.onDetachedFromWindow();}
    @Override public boolean onTouchEvent(MotionEvent e){
        if(!enabled)return false;
        int action=e.getActionMasked(),i=e.getActionIndex(),id=e.getPointerId(i);
        switch(action){
            case MotionEvent.ACTION_DOWN:return begin(id,e.getX(i),e.getY(i));
            case MotionEvent.ACTION_POINTER_DOWN:begin(id,e.getX(i),e.getY(i));return true;
            case MotionEvent.ACTION_MOVE:
                for(int n=0;n<e.getPointerCount();n++)if(ownsPointer(e.getPointerId(n)))move(e.getPointerId(n),e.getX(n),e.getY(n));
                return true;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_POINTER_UP:finish(id,e.getX(i),e.getY(i));return true;
            case MotionEvent.ACTION_CANCEL:release();return true;
            default:return true;
        }
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        if(!enabled)return;
        paint.setStyle(Paint.Style.FILL);
        int[] buttons={LEFT,MIDDLE,RIGHT};
        String[] labels={"L","M","R"};
        paint.setTextAlign(Paint.Align.CENTER);paint.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));
        paint.setTextSize(radius()*.85f);
        for(int i=0;i<3;i++){
            float cx=centerX(i),cy=centerY(),r=radius(),corner=r*.34f;
            RectF bounds=new RectF(cx-r,cy-r*.75f,cx+r,cy+r*.75f);
            paint.setColor(barButton==buttons[i]?0xcc666666:0x99202020);c.drawRoundRect(bounds,corner,corner,paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.5f*getResources().getDisplayMetrics().density);
            paint.setColor(0x77999999);c.drawRoundRect(bounds,corner,corner,paint);paint.setStyle(Paint.Style.FILL);
            paint.setColor(Color.WHITE);c.drawText(labels[i],cx,cy-(paint.ascent()+paint.descent())/2,paint);
        }
        float s=24*getResources().getDisplayMetrics().density;
        Path a=new Path();a.moveTo(x,y);a.lineTo(x,y+s);
        a.lineTo(x+s*.34f,y+s*.65f);a.lineTo(x+s*.60f,y+s*.95f);
        a.lineTo(x+s*.79f,y+s*.79f);a.lineTo(x+s*.52f,y+s*.51f);
        a.lineTo(x+s*.92f,y+s*.50f);a.close();
        paint.setStrokeJoin(Paint.Join.ROUND);paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(2,getResources().getDisplayMetrics().density*1.8f));
        paint.setColor(Color.BLACK);c.drawPath(a,paint);
        paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);c.drawPath(a,paint);
    }
}
