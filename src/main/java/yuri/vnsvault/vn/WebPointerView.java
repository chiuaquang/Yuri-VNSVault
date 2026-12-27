package yuri.vnsvault.vn;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.webkit.WebView;

/** Optional PC-style mouse cursor for web RPG engines. Overlay is absent in normal touch mode. */
final class WebPointerView extends View {
 private final WebView web;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);private int pointer=-1;private float x,y,startX,startY;private boolean moved,right;private long lastMove;
 private final Runnable longPress=()->{if(pointer!=-1&&!moved){emit("mouseup",0,0);right=true;emit("mousedown",2,2);emit("contextmenu",2,2);}};
 WebPointerView(Context c,WebView web){super(c);this.web=web;setVisibility(GONE);setContentDescription("Chế độ con trỏ chuột");}
 void enable(boolean yes){if(!yes)release();setVisibility(yes?VISIBLE:GONE);invalidate();}
 void release(){removeCallbacks(longPress);if(pointer!=-1){emit("mouseup",right?2:0,0);pointer=-1;}right=false;invalidate();}
 // Convert native view coordinates to the WebView's actual CSS viewport, including scale.
 private void emit(String type,int button,int buttons){if(getWidth()==0||getHeight()==0)return;float fx=Math.max(0,Math.min(.9999f,x/getWidth())),fy=Math.max(0,Math.min(.9999f,y/getHeight()));String js="(function(){var x=innerWidth*"+fx+",y=innerHeight*"+fy+",t=document.elementFromPoint(x,y)||document.body;while(t&&t.shadowRoot&&t.shadowRoot.elementFromPoint){var q=t.shadowRoot.elementFromPoint(x,y);if(!q||q===t)break;t=q;}if(t)t.dispatchEvent(new MouseEvent('"+type+"',{view:window,bubbles:true,cancelable:true,composed:true,clientX:x,clientY:y,button:"+button+",buttons:"+buttons+"}));})()";web.evaluateJavascript(js,null);}
 @Override public boolean onTouchEvent(MotionEvent e){int action=e.getActionMasked(),i=e.getActionIndex();if(action==MotionEvent.ACTION_DOWN){pointer=e.getPointerId(i);startX=x=e.getX(i);startY=y=e.getY(i);moved=false;right=false;emit("mousemove",0,0);emit("mousedown",0,1);postDelayed(longPress,550);invalidate();return true;}if(action==MotionEvent.ACTION_MOVE&&pointer!=-1){int p=e.findPointerIndex(pointer);if(p<0)return true;x=e.getX(p);y=e.getY(p);if(Math.hypot(x-startX,y-startY)>10*getResources().getDisplayMetrics().density){moved=true;removeCallbacks(longPress);}long now=SystemClock.uptimeMillis();if(now-lastMove>=24){emit("mousemove",right?2:0,right?2:1);lastMove=now;}invalidate();return true;}if(action==MotionEvent.ACTION_CANCEL){release();return true;}if((action==MotionEvent.ACTION_UP||action==MotionEvent.ACTION_POINTER_UP)&&e.getPointerId(i)==pointer){x=e.getX(i);y=e.getY(i);boolean click=!moved&&!right;release();if(click)emit("click",0,0);return true;}return true;}
 @Override protected void onDraw(Canvas c){super.onDraw(c);if(pointer<0)return;float s=18*getResources().getDisplayMetrics().density;Path a=new Path();a.moveTo(x,y);a.lineTo(x,y+s);a.lineTo(x+s*.36f,y+s*.65f);a.lineTo(x+s*.63f,y+s*.94f);a.lineTo(x+s*.82f,y+s*.78f);a.lineTo(x+s*.54f,y+s*.51f);a.lineTo(x+s*.94f,y+s*.50f);a.close();paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(2);paint.setColor(Color.BLACK);c.drawPath(a,paint);paint.setStyle(Paint.Style.FILL);paint.setColor(Color.WHITE);c.drawPath(a,paint);}
}
