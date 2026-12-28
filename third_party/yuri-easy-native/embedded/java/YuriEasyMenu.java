package org.easyrpg.player.player;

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
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;

/** Yuri's compact in-game tools layer. No extra Activity, Dialog or SDL surface for the menu itself. */
public final class YuriEasyMenu extends FrameLayout {
    public static final String PLAY="play", PAD="pad", HIDE_PAD="hide_pad", EDIT="edit", FPS="fps", SETTINGS="settings",
            TRANSLATE="translate", INFO="info", RESET="reset", EXIT="exit", CLOSE="close";
    public static final class Action {
        final String glyph, title, subtitle;
        final Runnable run;
        public Action(String glyph,String title,String subtitle,Runnable run){
            if(run==null)throw new IllegalArgumentException("Menu action missing");
            this.glyph=glyph;this.title=title;this.subtitle=subtitle;this.run=run;
        }
    }
    private final Context context;
    private final LinearLayout panel;
    private final ArrayList<Action> controls=new ArrayList<>(),tools=new ArrayList<>();
    private boolean opened,anchorLeft=true;
    private int lastWidth,lastHeight;
    private int cellHeightDp=88,iconSizeDp=46,labelHeightDp=32;

    public YuriEasyMenu(Context c){
        super(c);context=c;
        setVisibility(GONE);setClickable(true);
        setBackgroundColor(0x55000000);
        setOnClickListener(v->close());
        setContentDescription("Đóng bảng điều khiển");
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        panel=new LinearLayout(c);panel.setOrientation(LinearLayout.VERTICAL);
        panel.setPadding(dp(12),dp(9),dp(12),dp(10));
        panel.setBackground(shape(0xf21b1d22,dp(18),0x553f4653));
        panel.setElevation(dp(7)); panel.setClickable(true); // clicks inside never leak into game
        panel.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        addView(panel,new LayoutParams(dp(340),-2,Gravity.TOP|Gravity.LEFT));
    }
    private int dp(float n){return Math.round(n*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int radius,int border){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(radius);if(border!=0)d.setStroke(dp(1),border);return d;
    }
    private Drawable ripple(int color,int radius,int border){
        return new RippleDrawable(ColorStateList.valueOf(0x44ffffff),shape(color,radius,border),shape(Color.WHITE,radius,0));
    }
    public boolean isOpen(){return opened;}
    public void open(boolean left,List<Action> first,List<Action> second){
        if(first==null||second==null)throw new IllegalArgumentException("Missing menu actions");
        controls.clear();controls.addAll(first);tools.clear();tools.addAll(second);anchorLeft=left;opened=true;
        setVisibility(VISIBLE);bringToFront();render();
    }
    public void close(){
        opened=false;setVisibility(GONE);panel.removeAllViews();controls.clear();tools.clear();
    }
    @Override protected void onSizeChanged(int w,int h,int oldw,int oldh){
        super.onSizeChanged(w,h,oldw,oldh);
        if(opened&&(w!=lastWidth||h!=lastHeight))post(()->{if(opened)render();});
    }
    private TextView text(String value,float size,int color,boolean bold){
        TextView t=new TextView(context);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));
        t.setIncludeFontPadding(true);return t;
    }
    private ImageView icon(String name,int color){
        ImageView v=new ImageView(context);v.setImageDrawable(new Glyph(name,color));
        v.setScaleType(ImageView.ScaleType.FIT_CENTER);v.setPadding(dp(10),dp(10),dp(10),dp(10));return v;
    }
    private void render(){
        lastWidth=getWidth();lastHeight=getHeight();panel.removeAllViews();
        int viewportWidth=lastWidth>0?lastWidth:getResources().getDisplayMetrics().widthPixels;
        int viewportHeight=lastHeight>0?lastHeight:getResources().getDisplayMetrics().heightPixels;
        int panelWidth=Math.max(dp(170),Math.min(dp(352),viewportWidth-dp(20)));
        int panelHeight=Math.min(dp(430),Math.max(dp(100),viewportHeight-dp(14)));
        boolean compact=viewportHeight<dp(406);cellHeightDp=compact?76:88;iconSizeDp=compact?40:46;labelHeightDp=compact?28:32;
        LayoutParams plp=new LayoutParams(panelWidth,panelHeight,Gravity.TOP|(anchorLeft?Gravity.LEFT:Gravity.RIGHT));
        plp.setMargins(dp(10),dp(7),dp(10),dp(7));panel.setLayoutParams(plp);
        LinearLayout header=new LinearLayout(context);header.setGravity(Gravity.CENTER_VERTICAL);header.setOrientation(LinearLayout.HORIZONTAL);
        ImageView mark=icon(PAD,0xfff7f8ff);mark.setBackground(shape(0xff343b48,dp(22),0x445c687e));header.addView(mark,new LinearLayout.LayoutParams(dp(42),dp(42)));
        LinearLayout title=new LinearLayout(context);title.setOrientation(LinearLayout.VERTICAL);title.setPadding(dp(9),0,dp(2),0);
        TextView titleLine=text("Yuri · EasyRPG",17,0xfff6f7ff,true);titleLine.setMaxLines(1);
        title.addView(titleLine);TextView sub=text("RPG Maker 2000 / 2003",11,0xffaeb6c6,false);sub.setMaxLines(1);title.addView(sub);
        header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        ImageView close=icon(CLOSE,0xfff2f3f7);close.setBackground(ripple(0xff292c33,dp(24),0));close.setContentDescription("Đóng, tiếp tục chơi");
        close.setFocusable(true);close.setClickable(true);if(Build.VERSION.SDK_INT>=26)close.setTooltipText("Tiếp tục chơi");
        close.setOnClickListener(v->close());header.addView(close,new LinearLayout.LayoutParams(dp(48),dp(48)));
        panel.addView(header,new LinearLayout.LayoutParams(-1,-2));

        ScrollView scroll=new ScrollView(context);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(true);scroll.setScrollbarFadingEnabled(true);
        scroll.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        LinearLayout content=new LinearLayout(context);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(0,dp(5),0,dp(4));
        scroll.addView(content,new ScrollView.LayoutParams(-1,-2));
        int columns=panelWidth>=dp(295)?3:2;
        section(content,"ĐIỀU KHIỂN",controls,columns);
        section(content,"TRỢ GIÚP TRÒ CHƠI",tools,columns);
        panel.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        TextView resume=text("Tiếp tục chơi",14,0xfff7f8ff,true);resume.setGravity(Gravity.CENTER);resume.setMinHeight(dp(46));
        resume.setBackground(ripple(0xff383d48,dp(12),0x555d6577));resume.setContentDescription("Tiếp tục chơi, đóng menu");
        resume.setFocusable(true);resume.setClickable(true);resume.setOnClickListener(v->close());
        LinearLayout.LayoutParams rlp=new LinearLayout.LayoutParams(-1,dp(46));rlp.topMargin=dp(4);panel.addView(resume,rlp);
    }
    private void section(LinearLayout root,String heading,List<Action> rows,int cols){
        if(rows.isEmpty())return;
        TextView label=text(heading,11,0xffaeb9cc,true);label.setLetterSpacing(.045f);label.setPadding(dp(2),dp(8),0,dp(4));root.addView(label);
        for(int i=0;i<rows.size();i+=cols){
            LinearLayout row=new LinearLayout(context);row.setOrientation(LinearLayout.HORIZONTAL);
            for(int j=0;j<cols;j++){
                if(i+j<rows.size())row.addView(cell(rows.get(i+j)),new LinearLayout.LayoutParams(0,dp(cellHeightDp),1));
                else row.addView(new View(context),new LinearLayout.LayoutParams(0,dp(cellHeightDp),1));
            }
            root.addView(row,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private LinearLayout cell(Action a){
        LinearLayout cell=new LinearLayout(context);cell.setOrientation(LinearLayout.VERTICAL);cell.setGravity(Gravity.CENTER_HORIZONTAL);
        cell.setPadding(dp(2),dp(3),dp(2),dp(2));cell.setBackground(ripple(0x001b1d22,dp(12),0));
        cell.setClickable(true);cell.setFocusable(true);cell.setContentDescription(a.title+(a.subtitle.isEmpty()?"":", "+a.subtitle));
        if(Build.VERSION.SDK_INT>=26)cell.setTooltipText(a.title);
        ImageView glyph=icon(a.glyph,EXIT.equals(a.glyph)?0xffffdddd:0xfff5f6fa);
        glyph.setBackground(shape(EXIT.equals(a.glyph)?0xff5b373c:0xff2b3039,dp(25),0x554a5363));
        glyph.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cell.addView(glyph,new LinearLayout.LayoutParams(dp(iconSizeDp),dp(iconSizeDp)));
        TextView title=text(a.title,11,0xffedf0f5,true);title.setGravity(Gravity.CENTER);title.setMaxLines(2);title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        cell.addView(title,new LinearLayout.LayoutParams(-1,dp(labelHeightDp)));
        cell.setOnClickListener(v->{close();a.run.run();});
        return cell;
    }
    /** Text-free pictograms are drawn from original vector primitives. */
    private static final class Glyph extends Drawable{
        final String kind;final int color;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Glyph(String kind,int color){this.kind=kind;this.color=color;}
        @Override public int getIntrinsicWidth(){return 48;}
        @Override public int getIntrinsicHeight(){return 48;}
        @Override public void setAlpha(int alpha){p.setAlpha(alpha);}
        @Override public void setColorFilter(ColorFilter cf){p.setColorFilter(cf);}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        void line(Canvas c,float x,float y,float x2,float y2){p.setStyle(Paint.Style.STROKE);c.drawLine(x,y,x2,y2,p);p.setStyle(Paint.Style.FILL);}
        void stroke(Canvas c,float x,float y,float x2,float y2,float r){p.setStyle(Paint.Style.STROKE);c.drawRoundRect(x,y,x2,y2,r,r,p);p.setStyle(Paint.Style.FILL);}
        void triangle(Canvas c,float x,float y,float x2,float y2,float x3,float y3){Path path=new Path();path.moveTo(x,y);path.lineTo(x2,y2);path.lineTo(x3,y3);path.close();c.drawPath(path,p);}
        void words(Canvas c,String s,float size){p.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));p.setTextSize(size);p.setTextAlign(Paint.Align.CENTER);c.drawText(s,24,24-(p.ascent()+p.descent())/2,p);}
        @Override public void draw(Canvas c){
            Rect b=getBounds();float scale=Math.min(b.width(),b.height())/48f;int saved=c.save();
            c.translate(b.left+(b.width()-48*scale)/2,b.top+(b.height()-48*scale)/2);c.scale(scale,scale);p.setColor(color);p.setStrokeWidth(3.5f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.FILL);
            switch(kind){
                case PAD:case HIDE_PAD:
                    stroke(c,5,11,43,37,9);line(c,10,24,22,24);line(c,16,18,16,30);c.drawCircle(32,20,2.5f,p);c.drawCircle(37,26,2.5f,p);c.drawCircle(28,26,2.5f,p);
                    if(HIDE_PAD.equals(kind)){p.setStrokeWidth(5);line(c,7,6,41,42);}break;
                case EDIT:stroke(c,8,8,40,40,7);line(c,14,34,33,15);line(c,29,13,35,19);break;
                case SETTINGS:p.setStyle(Paint.Style.STROKE);c.drawCircle(24,24,13,p);c.drawCircle(24,24,5,p);p.setStyle(Paint.Style.FILL);for(int i=0;i<8;i++){c.save();c.rotate(45*i,24,24);line(c,24,4,24,11);c.restore();}break;
                case TRANSLATE:words(c,"A文",18);line(c,8,39,40,39);break;
                case FPS:words(c,"FPS",15);break;
                case INFO:c.drawCircle(24,9,2.5f,p);line(c,24,18,24,37);line(c,19,37,29,37);break;
                case RESET:p.setStyle(Paint.Style.STROKE);c.drawArc(8,8,40,40,-65,285,false,p);p.setStyle(Paint.Style.FILL);triangle(c,34,2,45,15,30,15);break;
                case EXIT:stroke(c,7,8,27,40,2);line(c,19,24,42,24);triangle(c,34,15,44,24,34,33);break;
                case CLOSE:line(c,13,13,35,35);line(c,35,13,13,35);break;
                case PLAY:triangle(c,15,9,39,24,15,39);break;
                default:c.drawCircle(24,24,7,p);
            }
            c.restoreToCount(saved);
        }
    }
}
