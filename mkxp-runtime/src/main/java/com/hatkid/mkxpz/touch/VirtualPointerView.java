package com.hatkid.mkxpz.touch;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;
import com.hatkid.mkxpz.R;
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
    private final Drawable cursor;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private float x,y,fx=.5f,fy=.5f;
    private boolean enabled,cursorShown;
    private static final long CURSOR_IDLE_MS=3000;
    private int barPointer=-1,barButton=NO_BUTTON,movePointer=-1;
    private long buttonDownAt;
    private int pendingButton=NO_BUTTON;
    private boolean pendingClick;
    private float pendingX,pendingY;
    private float buttonStartX,buttonStartY;
    private final Runnable delayedUp=()->flushRelease(true);
    private final Runnable idleHide;
    public VirtualPointerView(Context context,Sink sink){
        super(context);this.sink=sink;
        cursor=context.getDrawable(R.drawable.mdi_cursor_default).mutate();
        idleHide=()->{
            if(enabled&&barPointer<0&&movePointer<0&&pendingButton==NO_BUTTON){
                cursorShown=false;invalidate();
            }
        };
        setVisibility(GONE);setClickable(false);setContentDescription("Con trỏ chuột trong game");
    }
    public boolean isPointerEnabled(){return enabled;}
    public void enable(boolean on){
        if(enabled==on)return;
        if(!on)release();
        enabled=on;
        setVisibility(on?VISIBLE:GONE);
        if(on){fx=fy=.5f;wakeCursor();}else{handler.removeCallbacks(idleHide);cursorShown=false;}
        if(on&&getWidth()>0&&getHeight()>0){x=bound(fx*getWidth(),getWidth());y=bound(fy*getHeight(),getHeight());invalidate();}
    }
    public boolean isCursorShown(){return enabled&&cursorShown;}
    private void wakeCursor(){
        if(!enabled)return;
        cursorShown=true;handler.removeCallbacks(idleHide);
        handler.postDelayed(idleHide,CURSOR_IDLE_MS);invalidate();
    }
    public boolean ownsPointer(int id){return id>=0&&(barPointer==id||movePointer==id);}
    public float cursorX(){return x;} public float cursorY(){return y;}
    private static float bound(float coordinate,int extent){return Math.max(0,Math.min(Math.max(0,extent-1),coordinate));}
    private void flushRelease(boolean click){
        handler.removeCallbacks(delayedUp);
        if(pendingButton==NO_BUTTON)return;
        int button=pendingButton;pendingButton=NO_BUTTON;
        sink.event(UP,button,pendingX,pendingY);
        if(click&&pendingClick)sink.event(button==RIGHT?CONTEXT_MENU:CLICK,button,pendingX,pendingY);
        wakeCursor();
    }
    private void updateCursor(float px,float py){
        x=bound(px,getWidth());y=bound(py,getHeight());
        if(getWidth()>0)fx=x/getWidth();if(getHeight()>0)fy=y/getHeight();
        wakeCursor();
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
        pendingButton=button;pendingX=x;pendingY=y;
        pendingClick=click&&Math.hypot(x-buttonStartX,y-buttonStartY)<=ViewConfiguration.get(getContext()).getScaledTouchSlop();
        // A sub-frame tap can otherwise vanish from the SDL input state.
        long remaining=40-(SystemClock.uptimeMillis()-buttonDownAt);
        if(!click||remaining<=0)flushRelease(click);
        else handler.postDelayed(delayedUp,remaining);
        wakeCursor();
    }
    public boolean begin(int id,float px,float py){
        if(!enabled||id<0||ownsPointer(id))return false;
        wakeCursor();
        int hit=barHit(px,py);
        if(hit!=NO_BUTTON){
            if(barPointer>=0)return false;
            flushRelease(true);
            barPointer=id;barButton=hit;buttonStartX=x;buttonStartY=y;
            buttonDownAt=SystemClock.uptimeMillis();
            sink.event(DOWN,hit,x,y);invalidate();return true;
        }
        if(movePointer>=0)return false;
        // Mouse mode is pointer movement, not touch-to-click. Only L/M/R send buttons.
        flushRelease(true);movePointer=id;updateCursor(px,py);
        sink.event(MOVE,barButton,x,y);return true;
    }
    public void move(int id,float px,float py){
        if(id>=0&&id==barPointer){wakeCursor();return;}
        if(id>=0&&id==movePointer){flushRelease(true);updateCursor(px,py);sink.event(MOVE,barButton,x,y);}
    }
    public void finish(int id,float px,float py){
        if(id>=0&&id==barPointer){finishBar(true);return;}
        if(id>=0&&id==movePointer){
            flushRelease(true);updateCursor(px,py);sink.event(MOVE,barButton,x,y);movePointer=-1;wakeCursor();
        }
    }
    public void release(){
        finishBar(false);flushRelease(false);movePointer=-1;wakeCursor();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(oldw>0&&oldh>0&&(oldw!=w||oldh!=h))release();
        x=bound(fx*w,w);y=bound(fy*h,h);invalidate();
    }
    @Override protected void onDetachedFromWindow(){release();handler.removeCallbacks(idleHide);super.onDetachedFromWindow();}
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
        if(!cursorShown)return;
        // The already-attributed MDI cursor-default arrow is 24x24 with tip at
        // (6,2). Its visible tip is aligned to the event coordinate.
        float density=getResources().getDisplayMetrics().density;
        int size=Math.max(1,Math.round(24*density)),left=Math.round(x-6*density),top=Math.round(y-2*density);
        int shadow=Math.max(1,Math.round(density));
        cursor.setTint(Color.BLACK);
        for(int dx=-shadow;dx<=shadow;dx+=shadow*2)
            for(int dy=-shadow;dy<=shadow;dy+=shadow*2){
                cursor.setBounds(left+dx,top+dy,left+dx+size,top+dy+size);cursor.draw(c);
            }
        cursor.setTint(Color.WHITE);cursor.setBounds(left,top,left+size,top+size);cursor.draw(c);
    }
}
