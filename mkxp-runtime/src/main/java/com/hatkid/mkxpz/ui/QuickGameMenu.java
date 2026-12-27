package com.hatkid.mkxpz.ui;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Original compact game-control palette: six floating circles, no menu sheet or hamburger. */
public final class QuickGameMenu extends FrameLayout {
    public static final String CURSOR="cursor", STAR="star", PAD="pad", PAD_HIDDEN="pad-hidden", DIAGONAL="8D", FOUR="4D", EDIT="edit", KEYBOARD="keyboard", BACK="back", ROTATE="rotate", RESET="reset", TRANSLATE="translate", TRAINER="trainer", AUDIO="audio", EXIT="exit", INFO="info", SETTINGS="settings", FPS="fps", FILE="file", FOLDER="folder", PLAY="play", LIVE="live", CLOSE="close";
    public static final class Action {
        public final String icon,title; public final Runnable run; public final boolean active;
        public Action(String icon,String title,Runnable run){this(icon,title,run,false);}
        public Action(String icon,String title,Runnable run,boolean active){this.icon=icon;this.title=title;this.run=run;this.active=active;}
    }
    private final Context ctx;
    private ImageButton quickReset;
    private Runnable onRefresh; private java.util.function.Consumer<Boolean> visibilityListener, toolsListener;
    private final LinearLayout panel;
    private final ArrayList<Action> quick=new ArrayList<>(), tools=new ArrayList<>();
    private boolean open,second;
    private int edge=Gravity.END;
    public QuickGameMenu(Context c){
        super(c);ctx=c;setVisibility(GONE);setClickable(false);
        panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);panel.setGravity(Gravity.CENTER_HORIZONTAL);panel.setPadding(dp(3),0,dp(3),0);
        addView(panel,new FrameLayout.LayoutParams(-2,-2,Gravity.END|Gravity.TOP));
    }
    int dp(float x){return Math.round(x*getResources().getDisplayMetrics().density);}
    public void setControls(List<Action> controls,List<Action> secondary){quick.clear();quick.addAll(controls);tools.clear();tools.addAll(secondary);if(open)render();}
    public void setOnRefresh(Runnable refresh){onRefresh=refresh;}
    public void setOnVisibility(java.util.function.Consumer<Boolean> listener){visibilityListener=listener;}
    public void setOnToolsVisibility(java.util.function.Consumer<Boolean> listener){toolsListener=listener;}
    private void setSecondary(boolean on){if(second!=on){second=on;if(toolsListener!=null)toolsListener.accept(on);}}
    public boolean isOpen(){return open;}
    public void toggle(){if(open)close();else open();}
    public void setAnchor(View anchor){int width=getWidth();if(width<=0&&anchor.getParent() instanceof View)width=((View)anchor.getParent()).getWidth();edge=width>0&&anchor.getLeft()+anchor.getWidth()/2<width/2?Gravity.START:Gravity.END;}
    public void open(){open=true;setSecondary(false);setVisibility(VISIBLE);bringToFront();render();if(visibilityListener!=null)visibilityListener.accept(true);}
    public void showTools(){open=true;setSecondary(true);setVisibility(VISIBLE);bringToFront();render();if(visibilityListener!=null)visibilityListener.accept(true);}
    public void close(){open=false;setSecondary(false);setVisibility(GONE);panel.removeAllViews();if(quickReset!=null){removeView(quickReset);quickReset=null;}if(visibilityListener!=null)visibilityListener.accept(false);}
    public boolean back(){if(!open)return false;if(second){setSecondary(false);render();}else close();return true;}
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){super.onSizeChanged(w,h,oldw,oldh);if(open)post(this::render);}
    private int circleSize(){int height=getHeight()>0?getHeight():getResources().getDisplayMetrics().heightPixels;return Math.max(dp(30),Math.min(dp(34),(height-dp(50))/5));}
    private void render(){
        panel.removeAllViews();if(quickReset!=null){removeView(quickReset);quickReset=null;}int size=circleSize();int gap=dp(10);FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)panel.getLayoutParams();lp.gravity=edge|Gravity.TOP;lp.setMargins(gap,gap,gap,gap);panel.setLayoutParams(lp);
        if(!second){panel.setBackground(null);
            // The staggered 3/2/1 arrangement follows the control interaction model,
            // while all pictograms are drawn here rather than reusing another APK.
            float[] xx={.50f,1.68f,2.88f,.66f,2.12f,1.43f},yy={.50f,.53f,.85f,1.78f,1.86f,2.84f};
            FrameLayout cluster=new FrameLayout(ctx);int index=0;
            for(;index<Math.min(6,quick.size());index++){
                Action action=quick.get(index);ImageButton button=iconButton(ctx,action.icon,action.title,action.active);
                FrameLayout.LayoutParams cell=new FrameLayout.LayoutParams(size,size,Gravity.TOP|Gravity.LEFT);
                cell.leftMargin=Math.round((xx[index]-.5f)*size);cell.topMargin=Math.round((yy[index]-.5f)*size);
                cluster.addView(button,cell);button.setOnClickListener(v->perform(action,false));
            }
            panel.addView(cluster,new LinearLayout.LayoutParams(Math.round(size*3.4f),Math.round(size*3.35f)));
            if(index<quick.size()){Action extra=quick.get(index++);quickReset=iconButton(ctx,extra.icon,extra.title,extra.active);FrameLayout.LayoutParams rp=new FrameLayout.LayoutParams(size,size,edge|Gravity.BOTTOM);rp.setMargins(dp(10),0,dp(10),dp(10));addView(quickReset,rp);quickReset.setOnClickListener(v->{close();if(extra.run!=null)extra.run.run();});}
            if(index<quick.size()){LinearLayout row=new LinearLayout(ctx);row.setGravity(Gravity.CENTER);while(index<quick.size())addCircle(row,quick.get(index++),size,false);panel.addView(row);}
        }else{
            // The tools page keeps the same individual floating controls as the
            // first page; no solid rectangular menu, no list and no modal scrim.
            panel.setBackground(null);
            LinearLayout heading=new LinearLayout(ctx);heading.setGravity(Gravity.END);ImageButton back=iconButton(ctx,BACK,"Quay lại điều khiển",false);heading.addView(back,new LinearLayout.LayoutParams(dp(34),dp(34)));back.setOnClickListener(v->{setSecondary(false);render();});panel.addView(heading,new LinearLayout.LayoutParams(-1,-2));
            ScrollView scroll=new ScrollView(ctx);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);LinearLayout content=new LinearLayout(ctx);content.setOrientation(LinearLayout.VERTICAL);scroll.addView(content);
            int cols=3;for(int i=0;i<tools.size();i+=cols){LinearLayout row=new LinearLayout(ctx);row.setGravity(Gravity.END);for(int j=0;j<cols&&i+j<tools.size();j++)addCircle(row,tools.get(i+j),size,false);content.addView(row);}
            int height=Math.max(dp(92),(getHeight()>0?getHeight():getResources().getDisplayMetrics().heightPixels)-dp(54));panel.addView(scroll,new LinearLayout.LayoutParams(-2,Math.min(height,((tools.size()+cols-1)/cols)*(size+dp(4)))));
        }
    }
    private void perform(Action a,boolean label){
        if(a.run==null){showTools();return;}
        boolean keep=!second&&!label&&(CURSOR.equals(a.icon)||DIAGONAL.equals(a.icon)||FOUR.equals(a.icon)||KEYBOARD.equals(a.icon));
        if(!keep)close();a.run.run();if(keep&&onRefresh!=null)onRefresh.run();
    }
    private void addCircle(LinearLayout row,Action a,int size,boolean label){
        ImageButton button=iconButton(ctx,a.icon,a.title,a.active);
        Runnable perform=()->perform(a,label);button.setOnClickListener(v->perform.run());
        if(!label){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(size,size);p.setMargins(dp(2),dp(2),dp(2),dp(2));row.addView(button,p);}
        else{LinearLayout cell=new LinearLayout(ctx);cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER);cell.setPadding(dp(3),dp(3),dp(3),dp(3));cell.addView(button,new LinearLayout.LayoutParams(size,size));TextView title=new TextView(ctx);title.setGravity(Gravity.CENTER);title.setText(a.title);title.setTextColor(0xfff8f8f8);title.setTextSize(10);title.setMaxLines(2);title.setShadowLayer(4,0,1,Color.BLACK);cell.addView(title,new LinearLayout.LayoutParams(dp(68),dp(24)));title.setOnClickListener(v->perform.run());row.addView(cell,new LinearLayout.LayoutParams(dp(74),-2));}
    }
    public static ImageButton iconButton(Context c,String icon,String title,boolean active){
        ImageButton b=new ImageButton(c);b.setContentDescription(title);b.setTooltipText(title);b.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
        GradientDrawable fill=new GradientDrawable();fill.setShape(GradientDrawable.OVAL);fill.setColor(active?0xC24A5264:0xB5232326);GradientDrawable mask=new GradientDrawable();mask.setShape(GradientDrawable.OVAL);mask.setColor(Color.WHITE);b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x66FFFFFF),fill,mask));
        int pad=Math.round(c.getResources().getDisplayMetrics().density*6);b.setPadding(pad,pad,pad,pad);b.setImageDrawable(iconDrawable(c,icon));return b;
    }
    // Published MIT JoiPad resources (original vectors, not extracted from the APK).
    public static Drawable iconDrawable(Context c,String icon){
        int id=0;
        switch(icon){
            case PAD:id=com.hatkid.mkxpz.R.drawable.mdi_controller;break;
            case PAD_HIDDEN:id=com.hatkid.mkxpz.R.drawable.mdi_controller_off;break;
            case CURSOR:id=com.hatkid.mkxpz.R.drawable.mdi_cursor_default;break;
            case STAR:id=com.hatkid.mkxpz.R.drawable.mdi_star_four_points;break;
            case EDIT:id=com.hatkid.mkxpz.R.drawable.mdi_pencil_outline;break;
            case KEYBOARD:id=com.hatkid.mkxpz.R.drawable.mdi_keyboard;break;
            case RESET:id=com.hatkid.mkxpz.R.drawable.joipad_refresh;break;
            case ROTATE:id=com.hatkid.mkxpz.R.drawable.joipad_rotate;break;
            case AUDIO:id=com.hatkid.mkxpz.R.drawable.joipad_sound_on;break;
            case SETTINGS:id=com.hatkid.mkxpz.R.drawable.joipad_settings;break;
            case TRAINER:id=com.hatkid.mkxpz.R.drawable.joipad_flare;break;
            case CLOSE:id=com.hatkid.mkxpz.R.drawable.mdi_close;break;
        }
        return id==0?new Glyph(icon):c.getDrawable(id);
    }
    public static Drawable glyph(String icon){return new Glyph(icon);}
    private static final class Glyph extends Drawable {
        private final String icon;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);Glyph(String icon){this.icon=icon;}
        public int getIntrinsicWidth(){return 48;}public int getIntrinsicHeight(){return 48;}
        public void setAlpha(int a){p.setAlpha(a);}public void setColorFilter(ColorFilter f){p.setColorFilter(f);}public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        private void fill(Canvas c,float... coords){Path path=new Path();path.moveTo(coords[0],coords[1]);for(int i=2;i<coords.length;i+=2)path.lineTo(coords[i],coords[i+1]);path.close();p.setStyle(Paint.Style.FILL);c.drawPath(path,p);}
        private void line(Canvas c,float x,float y,float a,float b){p.setStyle(Paint.Style.STROKE);c.drawLine(x,y,a,b,p);p.setStyle(Paint.Style.FILL);}
        private void round(Canvas c,float x,float y,float a,float b,float r){c.drawRoundRect(x,y,a,b,r,r,p);}
        private void text(Canvas c,String s,float size){p.setStyle(Paint.Style.FILL);p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);c.drawText(s,24,24-(p.ascent()+p.descent())/2,p);}
        public void draw(Canvas canvas){Rect b=getBounds();int sc=canvas.save();canvas.translate(b.left,b.top);float s=Math.min(b.width(),b.height())/48f;canvas.translate((b.width()-48*s)/2,(b.height()-48*s)/2);canvas.scale(s,s);p.setColor(Color.WHITE);p.setStrokeWidth(4);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.FILL);
            switch(icon){
                case CURSOR:fill(canvas,9,4,39,27,26,27,20,43,14,40,20,25,9,32);break;
                case STAR:fill(canvas,24,2,31,17,46,24,31,31,24,46,17,31,2,24,17,17);break;
                case PAD:case PAD_HIDDEN:round(canvas,4,12,44,36,10);p.setColor(0xff29292c);line(canvas,9,24,21,24);line(canvas,15,18,15,30);canvas.drawCircle(34,20,2.7f,p);canvas.drawCircle(39,26,2.7f,p);canvas.drawCircle(29,26,2.7f,p);if(PAD_HIDDEN.equals(icon)){p.setColor(0xff2b2b2e);p.setStrokeWidth(8);line(canvas,6,5,42,43);p.setColor(Color.WHITE);p.setStrokeWidth(4);line(canvas,6,5,42,43);}break;
                case EDIT:fill(canvas,7,34,33,8,41,16,15,42,4,44);p.setColor(0xff29292c);line(canvas,29,12,37,20);break;
                case KEYBOARD:round(canvas,3,10,45,37,5);p.setColor(0xff29292c);for(int x=8;x<43;x+=7)for(int y=15;y<29;y+=6)round(canvas,x,y,x+4,y+4,1);round(canvas,13,31,35,34,1);break;
                case BACK:line(canvas,30,9,16,24);line(canvas,16,24,30,39);break;
                case CLOSE:line(canvas,10,10,38,38);line(canvas,38,10,10,38);break;
                case ROTATE:case RESET:p.setStyle(Paint.Style.STROKE);canvas.drawArc(8,8,40,40,-70,285,false,p);p.setStyle(Paint.Style.FILL);fill(canvas,35,2,45,16,28,16);if(ROTATE.equals(icon)){p.setStyle(Paint.Style.STROKE);canvas.drawRoundRect(18,16,31,33,2,2,p);p.setStyle(Paint.Style.FILL);}break;
                case TRANSLATE:text(canvas,"A文",18);break;
                case TRAINER:round(canvas,5,14,43,39,5);p.setStyle(Paint.Style.STROKE);canvas.drawRoundRect(16,7,32,15,3,3,p);p.setStyle(Paint.Style.FILL);p.setColor(0xff29292c);line(canvas,17,26,31,26);line(canvas,24,19,24,33);break;
                case LIVE:fill(canvas,26,2,11,26,23,26,19,46,39,20,27,20);break;
                case AUDIO:fill(canvas,5,19,15,19,25,10,25,38,15,29,5,29);p.setStyle(Paint.Style.STROKE);canvas.drawArc(19,12,43,36,-60,120,false,p);canvas.drawArc(19,4,48,44,-60,120,false,p);p.setStyle(Paint.Style.FILL);break;
                case EXIT:p.setStyle(Paint.Style.STROKE);canvas.drawRect(6,7,27,41,p);p.setStyle(Paint.Style.FILL);line(canvas,16,24,43,24);fill(canvas,34,15,45,24,34,33);break;
                case SETTINGS:canvas.drawCircle(24,24,14,p);for(int i=0;i<8;i++){canvas.save();canvas.rotate(i*45,24,24);round(canvas,20,2,28,14,2);canvas.restore();}p.setColor(0xff29292c);canvas.drawCircle(24,24,6,p);break;
                case INFO:canvas.drawCircle(24,10,3,p);round(canvas,21,17,27,40,2);break;
                case FILE:fill(canvas,10,4,29,4,40,15,40,44,10,44);p.setColor(0xff29292c);line(canvas,16,23,34,23);line(canvas,16,30,34,30);line(canvas,16,37,31,37);break;
                case FOLDER:fill(canvas,4,10,20,10,25,16,44,16,44,40,4,40);break;
                case PLAY:fill(canvas,12,6,41,24,12,42);break;
                case DIAGONAL:case FOUR:text(canvas,icon,22);break;
                case FPS:text(canvas,"FPS",15);break;
                default:text(canvas,"•",28);
            }canvas.restoreToCount(sc);
        }
    }
}
