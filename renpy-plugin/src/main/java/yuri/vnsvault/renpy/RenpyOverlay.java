package yuri.vnsvault.renpy;

import android.app.Activity;
import android.app.Dialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Rounded in-game surfaces; independent of the legacy SDL activity theme. */
public final class RenpyOverlay {
 public static final int BG=0xff161b24, CARD=0xff202733, FILL=0xff283445, TEXT=0xfff2f5fa, MUTED=0xffa9b6c8, EDGE=0xff425469, GREEN=0xff83cca4, RED=0xfff0a1a9;
 public static final class Action {
  final String icon,title,detail;final Runnable run;final int color;
  public Action(String i,String t,String d,Runnable r){this(i,t,d,TEXT,r);}
  public Action(String i,String t,String d,int c,Runnable r){icon=i;title=t;detail=d;color=c;run=r;}
 }
 private RenpyOverlay(){}
 public static int dp(Context c,float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}
 public static GradientDrawable shape(Context c,int color,float radius,boolean stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(c,radius));if(stroke)d.setStroke(dp(c,1),EDGE);return d;}
 private static GradientDrawable oval(Context c,int color,boolean border){GradientDrawable d=new GradientDrawable();d.setShape(GradientDrawable.OVAL);d.setColor(color);if(border)d.setStroke(dp(c,1.5f),EDGE);return d;}
 private static Drawable ripple(Context c,int color,float radius){return new RippleDrawable(ColorStateList.valueOf(0x30ffffff),shape(c,color,radius,true),null);}
 public static FrameLayout avatar(Context c,int size,Runnable click){
  FrameLayout outer=new FrameLayout(c);outer.setBackground(oval(c,EDGE,true));outer.setPadding(dp(c,2),dp(c,2),dp(c,2),dp(c,2));
  ImageView picture=new CircleAvatar(c);picture.setImageResource(R.drawable.plugin_brand);picture.setScaleType(ImageView.ScaleType.CENTER_CROP);picture.setBackground(oval(c,BG,false));picture.setClipToOutline(true);
  outer.addView(picture,new FrameLayout.LayoutParams(-1,-1));outer.setLayoutParams(new ViewGroup.LayoutParams(dp(c,size),dp(c,size)));
  if(click!=null){outer.setContentDescription("Menu Yuri • Việt hóa, Cheat Mod và thoát game");outer.setFocusable(true);outer.setClickable(true);outer.setElevation(dp(c,3));outer.setOnClickListener(v->click.run());}
  return outer;
 }
 /** Clip the bitmap itself as well as the outline, including software rendering. */
 private static final class CircleAvatar extends ImageView {
  private final Path circle=new Path();
  CircleAvatar(Context c){super(c);}
  @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);circle.reset();circle.addCircle(w*.5f,h*.5f,Math.min(w,h)*.5f,Path.Direction.CW);}
  @Override protected void onDraw(Canvas canvas){int saved=canvas.save();canvas.clipPath(circle);super.onDraw(canvas);canvas.restoreToCount(saved);}
 }
 private static LinearLayout column(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(1);return l;}
 private static LinearLayout row(Context c){LinearLayout l=new LinearLayout(c);l.setOrientation(0);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private static TextView label(Context c,String text,int size,int color,boolean bold){TextView v=new TextView(c);v.setText(text);v.setTextSize(size);v.setTextColor(color);v.setIncludeFontPadding(false);v.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return v;}
 private static void add(Context c,LinearLayout l,View view,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(c,gap);l.addView(view,p);}
 private static TextView button(Context c,String title,int color,Runnable action){TextView v=label(c,title,14,color,true);v.setGravity(Gravity.CENTER);v.setMinHeight(dp(c,44));v.setPadding(dp(c,12),dp(c,8),dp(c,12),dp(c,8));v.setBackground(ripple(c,FILL,12));v.setFocusable(true);v.setOnClickListener(w->action.run());return v;}
 private static Dialog dialog(Activity a,LinearLayout root){
  Dialog d=new Dialog(a,android.R.style.Theme_Material_Dialog_NoActionBar);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(root);d.setCancelable(true);d.setCanceledOnTouchOutside(true);d.show();
  Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND|WindowManager.LayoutParams.FLAG_FULLSCREEN);WindowManager.LayoutParams p=w.getAttributes();p.dimAmount=.66f;w.setAttributes(p);int width=a.getResources().getDisplayMetrics().widthPixels;w.setLayout(Math.min(dp(a,510),width-dp(a,32)),WindowManager.LayoutParams.WRAP_CONTENT);w.getDecorView().setSystemUiVisibility(a.getWindow().getDecorView().getSystemUiVisibility());}
  return d;
 }
 private static LinearLayout base(Activity a,String title,String subtitle){
  LinearLayout box=column(a);box.setBackground(shape(a,BG,18,true));box.setPadding(dp(a,16),dp(a,14),dp(a,16),dp(a,14));
  LinearLayout header=row(a);FrameLayout logo=avatar(a,40,null);header.addView(logo,new LinearLayout.LayoutParams(dp(a,40),dp(a,40)));LinearLayout words=column(a);add(a,words,label(a,title,19,TEXT,true),0);if(subtitle!=null&&!subtitle.isEmpty())add(a,words,label(a,subtitle,12,MUTED,false),4);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(a,12);header.addView(words,p);add(a,box,header,0);return box;
 }
 private static View actionRow(Activity a,Action item,Runnable click){
  LinearLayout r=row(a);r.setBackground(ripple(a,CARD,12));r.setMinimumHeight(dp(a,52));r.setPadding(dp(a,10),dp(a,8),dp(a,10),dp(a,8));
  ImageView picture=new ImageView(a);picture.setBackground(shape(a,FILL,10,false));picture.setPadding(dp(a,8),dp(a,8),dp(a,8),dp(a,8));picture.setImageDrawable(new Glyph(item.icon,item.color));r.addView(picture,new LinearLayout.LayoutParams(dp(a,36),dp(a,36)));
  LinearLayout words=column(a);add(a,words,label(a,item.title,15,item.color,true),0);if(item.detail!=null&&!item.detail.isEmpty())add(a,words,label(a,item.detail,12,MUTED,false),3);LinearLayout.LayoutParams wp=new LinearLayout.LayoutParams(0,-2,1);wp.leftMargin=dp(a,10);r.addView(words,wp);
  ImageView chevron=new ImageView(a);chevron.setImageDrawable(new Glyph("next",MUTED));r.addView(chevron,new LinearLayout.LayoutParams(dp(a,18),dp(a,18)));r.setFocusable(true);r.setClickable(true);r.setOnClickListener(v->click.run());return r;
 }
 public static void menu(Activity a,String title,String subtitle,Action... items){
  if(a.isFinishing()||a.isDestroyed())return;LinearLayout box=base(a,title,subtitle);LinearLayout content=column(a);Dialog[] holder={null};
  for(int i=0;i<items.length;i++){Action item=items[i];add(a,content,actionRow(a,item,()->{holder[0].dismiss();item.run.run();}),i==0?0:7);}
  ScrollView sc=new ScrollView(a){@Override protected void onMeasure(int w,int h){int limit=Math.max(dp(a,70),a.getResources().getDisplayMetrics().heightPixels-dp(a,162));super.onMeasure(w,MeasureSpec.makeMeasureSpec((MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?limit:Math.min(limit,MeasureSpec.getSize(h))),MeasureSpec.AT_MOST));}};sc.setFillViewport(false);sc.setClipToPadding(false);sc.setVerticalScrollBarEnabled(false);sc.addView(content,new ScrollView.LayoutParams(-1,-2));add(a,box,sc,12);add(a,box,button(a,"Đóng • Tiếp tục chơi",TEXT,()->holder[0].dismiss()),12);holder[0]=dialog(a,box);
 }
 public static void select(Activity a,String title,String[] options,int selected,java.util.function.IntConsumer chosen){
  Action[] items=new Action[options.length];for(int i=0;i<options.length;i++){final int id=i;items[i]=new Action(i==selected?"check":"next",options[i],i==selected?"Đang sử dụng":"",i==selected?GREEN:TEXT,()->chosen.accept(id));}menu(a,title,"Chọn một tùy chọn",items);
 }
 public static void confirm(Activity a,String title,String message,String positive,Runnable run){
  if(a.isFinishing()||a.isDestroyed())return;LinearLayout box=base(a,title,"");TextView text=label(a,message,14,MUTED,false);text.setLineSpacing(dp(a,3),1);add(a,box,text,12);LinearLayout buttons=row(a);Dialog[] ref={null};TextView cancel=button(a,"Quay lại",TEXT,()->ref[0].dismiss());buttons.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));TextView ok=button(a,positive,TEXT,()->{ref[0].dismiss();run.run();});LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(a,8);buttons.addView(ok,p);add(a,box,buttons,16);ref[0]=dialog(a,box);
 }
 /** Small line icons use the same visual language as the in-game RPG controls. */
 private static final class Glyph extends Drawable{
  private final String key;private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  Glyph(String k,int color){key=k;paint.setColor(color);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(1.8f);paint.setStrokeJoin(Paint.Join.ROUND);paint.setStrokeCap(Paint.Cap.ROUND);}
  private void line(Canvas c,float a,float b,float x,float y){c.drawLine(a,b,x,y,paint);}
  private void path(Canvas c,float... xy){Path p=new Path();p.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)p.lineTo(xy[i],xy[i+1]);c.drawPath(p,paint);}
  @Override public void draw(Canvas c){Rect bounds=getBounds();c.save();c.translate(bounds.left,bounds.top);c.scale(bounds.width()/24f,bounds.height()/24f);
   switch(key){
    case "translate":line(c,3,5,15,5);line(c,9,3,9,5);path(c,5,8,8,12,12,15);path(c,13,6,10,12,4,16);path(c,13,21,17,11,21,21);line(c,15,17,19,17);break;
    case "trainer":line(c,3,6,21,6);line(c,3,12,21,12);line(c,3,18,21,18);c.drawCircle(8,6,2.4f,paint);c.drawCircle(16,12,2.4f,paint);c.drawCircle(10,18,2.4f,paint);break;
    case "switch":c.drawRoundRect(2,6,22,18,6,6,paint);c.drawCircle(15,12,3,paint);break;
    case "exit":path(c,12,4,4,4,4,20,12,20);line(c,9,12,21,12);path(c,17,8,21,12,17,16);break;
    case "save":c.drawRoundRect(3,3,21,21,2,2,paint);c.drawRect(7,3,17,10,paint);c.drawRect(7,14,17,21,paint);break;
    case "edit":path(c,4,20,4,15,16,3,21,8,9,20,4,20);line(c,13,6,18,11);break;
    case "check":c.drawCircle(12,12,9,paint);path(c,7,12,10,15,17,8);break;
    case "status":c.drawCircle(12,12,9,paint);line(c,12,7,12,12);line(c,12,15.5f,12,17);break;
    case "chip":c.drawRoundRect(6,6,18,18,2,2,paint);c.drawRect(9,9,15,15,paint);for(int v=9;v<=15;v+=3){line(c,v,3,v,6);line(c,v,18,v,21);line(c,3,v,6,v);line(c,18,v,21,v);}break;
    default:path(c,9,5,16,12,9,19);break;
   }c.restore();}
  @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
  @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
  @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
 }
}
