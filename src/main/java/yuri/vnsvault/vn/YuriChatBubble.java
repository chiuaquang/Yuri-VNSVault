package yuri.vnsvault.vn;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.FrameLayout;

/** In-app draggable chat head; no overlay permission, service or background AI. */
final class YuriChatBubble extends View {
 private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
 private float downX,downY,startX,startY;private boolean moved;private final int slop;
 YuriChatBubble(Context c,Runnable open){super(c);slop=ViewConfiguration.get(c).getScaledTouchSlop();setContentDescription("Mở chat Yuri AI");setClickable(true);setFocusable(true);setOnClickListener(v->open.run());setElevation(dp(6));}
 private int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 static YuriChatBubble add(FrameLayout root,Runnable open,int bottomDp,boolean top){
  YuriChatBubble bubble=new YuriChatBubble(root.getContext(),open);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(bubble.dp(52),bubble.dp(52),Gravity.RIGHT|(top?Gravity.TOP:Gravity.BOTTOM));lp.rightMargin=bubble.dp(12);if(top)lp.topMargin=bubble.dp(bottomDp);else lp.bottomMargin=bubble.dp(bottomDp);root.addView(bubble,lp);return bubble;
 }
 @Override protected void onDraw(Canvas c){super.onDraw(c);float w=getWidth(),h=getHeight(),cx=w/2,cy=h/2,r=Math.min(w,h)*.47f;paint.setColor(0xff257be9);c.drawCircle(cx,cy,r,paint);android.graphics.drawable.Drawable avatar=getContext().getDrawable(R.drawable.yuri_brand);if(avatar!=null){int save=c.save();Path clip=new Path();clip.addCircle(cx,cy,r*.89f,Path.Direction.CW);c.clipPath(clip);avatar.setBounds((int)(cx-r*.9f),(int)(cy-r*.9f),(int)(cx+r*.9f),(int)(cy+r*.9f));avatar.draw(c);c.restoreToCount(save);paint.setColor(0xff35ce86);c.drawCircle(w*.83f,h*.83f,w*.12f,paint);return;}paint.setColor(Color.WHITE);RectF b=new RectF(w*.22f,h*.24f,w*.78f,h*.68f);c.drawRoundRect(b,w*.16f,w*.16f,paint);Path tail=new Path();tail.moveTo(w*.34f,h*.62f);tail.lineTo(w*.31f,h*.77f);tail.lineTo(w*.50f,h*.65f);tail.close();c.drawPath(tail,paint);paint.setColor(0xff257be9);for(int i=0;i<3;i++)c.drawCircle(w*(.37f+.13f*i),h*.46f,w*.038f,paint);}
 @Override public boolean onTouchEvent(android.view.MotionEvent event){
  switch(event.getActionMasked()){
   case MotionEvent.ACTION_DOWN:downX=event.getRawX();downY=event.getRawY();startX=getX();startY=getY();moved=false;getParent().requestDisallowInterceptTouchEvent(true);return true;
   case MotionEvent.ACTION_MOVE:float dx=event.getRawX()-downX,dy=event.getRawY()-downY;if(Math.abs(dx)>slop||Math.abs(dy)>slop)moved=true;if(moved&&getParent() instanceof View){View p=(View)getParent();setX(Math.max(0,Math.min(p.getWidth()-getWidth(),startX+dx)));setY(Math.max(0,Math.min(p.getHeight()-getHeight(),startY+dy)));}return true;
   case MotionEvent.ACTION_UP:if(!moved)performClick();return true;
   case MotionEvent.ACTION_CANCEL:return true;
   default:return true;
  }
 }
 @Override public boolean performClick(){return super.performClick();}
}
