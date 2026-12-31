package yuri.vnsvault.vn;

import android.app.Activity;import android.content.Context;import android.content.res.ColorStateList;import android.content.res.Configuration;import android.graphics.*;import android.graphics.drawable.*;import android.view.*;import android.widget.*;

/** Native Android translation of the monochrome Tsumigeya Features design. */
final class YuriUi {
 final Context c;final boolean dark;final int bg,card,fill,text,muted,border,accent,accentSoft,onAccent,green,red,orange;
 YuriUi(Context c){this.c=c;String mode=c.getSharedPreferences("appearance",0).getString("mode","Sáng");dark=mode.equals("Tối")||(mode.equals("Hệ thống")&&(c.getResources().getConfiguration().uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES);bg=dark?0xff181818:0xffffffff;card=dark?0xff202020:0xffffffff;fill=dark?0xff303030:0xffeeeeee;text=dark?0xfff2f2f2:0xff222222;muted=dark?0xffb3b3b3:0xff777777;border=dark?0xff3c3c3c:0xffe5e5e5;accent=dark?0xffe7e7e7:0xff202020;accentSoft=dark?0xff323232:0xffededed;onAccent=dark?0xff202020:Color.WHITE;green=dark?0xff83cca4:0xff308353;red=dark?0xffec8798:0xffb33e58;orange=dark?0xffffc77c:0xffbc6c1d;}
 static void apply(Activity a){YuriUi u=new YuriUi(a);a.setTheme(u.dark?R.style.YuriDark:R.style.YuriLight);}
 void bars(Activity a){a.getWindow().setStatusBarColor(bg);a.getWindow().setNavigationBarColor(card);int flags=uFlags();a.getWindow().getDecorView().setSystemUiVisibility(flags);}int uFlags(){return dark?0:View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;}
 int dp(float n){return Math.round(n*c.getResources().getDisplayMetrics().density);}GradientDrawable shape(int color,float radius,boolean stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke)d.setStroke(dp(.8f),border);return d;}
 Drawable actionBg(int color,int radius,boolean border){return new RippleDrawable(ColorStateList.valueOf(dark?0x22ffffff:0x16000000),shape(color,radius,border),null);}
 TextView label(String s,int size,int color,boolean bold){TextView t=new TextView(c);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setIncludeFontPadding(false);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return t;}
 LinearLayout col(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}LinearLayout row(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void add(LinearLayout l,View v,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(gap);l.addView(v,p);}
 void weight(LinearLayout l,View v,int left){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.leftMargin=dp(left);l.addView(v,p);}
 TextView button(String title,String icon,Runnable r,boolean primary){TextView t=label(title,14,primary?onAccent:text,true);t.setGravity(Gravity.CENTER);t.setPadding(dp(12),dp(10),dp(12),dp(10));t.setMinHeight(dp(44));t.setBackground(actionBg(primary?accent:fill,9,false));if(icon!=null){Icon i=new Icon(icon,primary?onAccent:text);i.setBounds(0,0,dp(19),dp(19));t.setCompoundDrawables(i,null,null,null);t.setCompoundDrawablePadding(dp(7));}t.setOnClickListener(v->r.run());return t;}
 ImageButton iconButton(String name,String description,Runnable r,boolean primary){ImageButton b=new ImageButton(c);b.setImageDrawable(new Icon(name,primary?onAccent:text));b.setScaleType(ImageView.ScaleType.CENTER);b.setPadding(dp(9),dp(9),dp(9),dp(9));b.setBackground(actionBg(primary?accent:fill,9,false));b.setContentDescription(description);b.setLayoutParams(new LinearLayout.LayoutParams(dp(40),dp(40)));b.setOnClickListener(v->r.run());return b;}
 ImageView icon(String name,int color,int size){ImageView v=new ImageView(c);v.setImageDrawable(new Icon(name,color));v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));v.setScaleType(ImageView.ScaleType.FIT_CENTER);return v;}
 TextView badge(String title,int color){TextView t=label(title,11,color,true);t.setPadding(dp(8),dp(3),dp(8),dp(3));t.setBackground(shape(color==green?(dark?0xff254137:0xffe8f6ed):color==accent?accentSoft:fill,14,false));t.setMaxLines(1);return t;}
 LinearLayout panel(){LinearLayout l=col();l.setBackground(shape(card,12,true));l.setPadding(dp(14),dp(14),dp(14),dp(14));return l;}
 TextView segmented(String title,boolean selected,Runnable action){TextView t=label(title,13,selected?text:muted,selected);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(42));t.setPadding(dp(5),dp(8),dp(5),dp(8));t.setBackground(actionBg(selected?card:fill,8,selected));t.setOnClickListener(v->action.run());return t;}
 LinearLayout segments(String[] names,String selected,java.util.function.Consumer<String> action){LinearLayout r=row();r.setBackground(shape(fill,10,false));r.setPadding(dp(3),dp(3),dp(3),dp(3));for(String n:names){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.rightMargin=dp(2);r.addView(segmented(n,n.equals(selected),()->action.accept(n)),lp);}return r;}
 void divider(LinearLayout l){View v=new View(c);v.setBackgroundColor(border);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,dp(1));p.topMargin=dp(9);p.bottomMargin=dp(9);l.addView(v,p);}
 final class Icon extends Drawable {
  final String key;final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);Icon(String n,int color){key=n;p.setColor(color);p.setStrokeWidth(1.8f);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);p.setStyle(Paint.Style.STROKE);}
  void line(Canvas c,float x,float y,float xx,float yy){c.drawLine(x,y,xx,yy,p);}void rect(Canvas c,float l,float t,float r,float b,float rad){c.drawRoundRect(l,t,r,b,rad,rad,p);}void path(Canvas c,float... a){Path x=new Path();x.moveTo(a[0],a[1]);for(int i=2;i<a.length;i+=2)x.lineTo(a[i],a[i+1]);c.drawPath(x,p);}
  @Override public void draw(Canvas c){Rect b=getBounds();c.save();c.translate(b.left,b.top);c.scale(b.width()/24f,b.height()/24f);switch(key){
   case "books":rect(c,3,3,8,21,1.3f);rect(c,9,3,14,21,1.3f);c.save();c.rotate(-16,17,12);rect(c,16,4,21,21,1.4f);c.restore();line(c,4,7,7,7);line(c,10,7,13,7);break;
   case "plus":c.drawCircle(12,12,9,p);line(c,12,7,12,17);line(c,7,12,17,12);break;
   case "search":c.drawCircle(10.4f,10.4f,6.5f,p);line(c,15.2f,15.2f,21,21);break;
   case "filter":c.drawCircle(12,12,10,p);line(c,6,8,18,8);line(c,8,12,16,12);line(c,10,16,14,16);break;
   case "menu":line(c,4,6,20,6);line(c,4,12,20,12);line(c,4,18,20,18);break;
   case "sort":path(c,5,8,9,4,13,8);line(c,9,4,9,20);path(c,12,16,16,20,20,16);line(c,16,5,16,20);break;
   case "sparkle":path(c,12,2,14.5f,9.5f,22,12,14.5f,14.5f,12,22,9.5f,14.5f,2,12,9.5f,9.5f,12,2);break;
   case "tag":path(c,3,3,13,3,21,11,11,21,3,13,3,3);c.drawCircle(8,8,1.6f,p);break;
   case "sliders":line(c,3,6,21,6);line(c,3,12,21,12);line(c,3,18,21,18);c.drawCircle(8,6,2,p);c.drawCircle(16,12,2,p);c.drawCircle(10,18,2,p);break;
   case "link":path(c,8,15,5,18,2,15,8,9,11,9);path(c,16,9,19,6,22,9,16,15,13,15);line(c,8,16,16,8);break;
   case "grid":rect(c,3,3,10,10,1.4f);rect(c,14,3,21,10,1.4f);rect(c,3,14,10,21,1.4f);rect(c,14,14,21,21,1.4f);break;
   case "list":for(int y=5;y<=19;y+=7){line(c,8,y,21,y);c.drawCircle(3,y,1.2f,p);}break;
   case "chip":rect(c,6,6,18,18,2);rect(c,9,9,15,15,1);for(int v=9;v<=15;v+=3){line(c,v,3,v,6);line(c,v,18,v,21);line(c,3,v,6,v);line(c,18,v,21,v);}break;
   case "close":line(c,6,6,18,18);line(c,18,6,6,18);break;
   case "gear":c.drawCircle(12,12,5.8f,p);c.drawCircle(12,12,2.2f,p);for(int i=0;i<8;i++){double t=i*Math.PI/4;line(c,12+(float)Math.cos(t)*6,12+(float)Math.sin(t)*6,12+(float)Math.cos(t)*9.3f,12+(float)Math.sin(t)*9.3f);}break;
   case "translate":line(c,3,5,15,5);line(c,9,3,9,5);path(c,5,8,8,12,12,15);path(c,13,6,10,12,4,16);path(c,13,21,17,11,21,21);line(c,15,17,19,17);break;
   case "folder":path(c,2,6,9,6,11,8,22,8,21,20,3,20,2,6);break;
   case "zip":rect(c,5,2,19,22,2);line(c,12,2,12,15);for(int y=4;y<15;y+=3){line(c,12,y,14,y);}rect(c,10,15,14,18,1);break;
   case "play":p.setStyle(Paint.Style.FILL);Path tri=new Path();tri.moveTo(8,4);tri.lineTo(21,12);tri.lineTo(8,20);tri.close();c.drawPath(tri,p);p.setStyle(Paint.Style.STROKE);break;
   case "heart":Path h=new Path();h.moveTo(12,20);h.cubicTo(4,14,1,10,4,6);h.cubicTo(7,1,11,5,12,7);h.cubicTo(13,5,17,1,20,6);h.cubicTo(23,10,20,14,12,20);c.drawPath(h,p);break;
   case "back":path(c,14,4,6,12,14,20);break;
   case "more":for(int x=6;x<=18;x+=6){p.setStyle(Paint.Style.FILL);c.drawCircle(x,12,1.6f,p);p.setStyle(Paint.Style.STROKE);}break;
   case "refresh":c.drawArc(4,4,20,20,30,300,false,p);path(c,20,4,20,10,14,10);break;
   case "game":path(c,6,6,18,6,22,15,20,20,16,16,8,16,4,20,2,15,6,6);line(c,8,9,8,14);line(c,5.5f,11.5f,10.5f,11.5f);c.drawCircle(16,10,1.2f,p);c.drawCircle(19,13,1.2f,p);break;
   case "clock":c.drawCircle(12,12,9,p);path(c,12,6,12,12,16,15);break;
   case "check":c.drawCircle(12,12,9,p);path(c,7,12,10,15,17,8);break;
   case "download":line(c,12,3,12,15);path(c,7,10,12,15,17,10);path(c,4,16,4,21,20,21,20,16);break;
   case "photo":rect(c,2,4,22,20,2);c.drawCircle(16,9,2,p);path(c,3,18,9,11,14,16,17,13,21,18);break;
   case "save":rect(c,3,3,21,21,2);rect(c,7,3,17,10,1);rect(c,7,14,17,21,1);break;
   case "eye":Path e=new Path();e.moveTo(2,12);e.quadTo(12,1,22,12);e.quadTo(12,23,2,12);c.drawPath(e,p);c.drawCircle(12,12,3,p);break;
   case "mail":rect(c,2,5,22,19,2);path(c,3,6,12,13,21,6);break;
   case "video":rect(c,2,5,22,19,3);path(c,10,8,16,12,10,16,10,8);break;
   case "bug":c.drawOval(6,6,18,21,p);line(c,12,7,12,21);path(c,9,6,7,3);path(c,15,6,17,3);for(int y=9;y<=17;y+=4){line(c,3,y,6,y+1);line(c,18,y+1,21,y);}break;
   case "trash":line(c,4,6,20,6);path(c,9,6,9,3,15,3,15,6);path(c,6,6,7,21,17,21,18,6);line(c,10,10,10,17);line(c,14,10,14,17);break;
   case "chevron":path(c,9,5,16,12,9,19);break;
   default:c.drawCircle(12,12,9,p);line(c,12,10,12,17);c.drawCircle(12,7,1,p);
  }c.restore();}
  @Override public void setAlpha(int a){p.setAlpha(a);invalidateSelf();}@Override public void setColorFilter(ColorFilter cf){p.setColorFilter(cf);invalidateSelf();}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}@Override public int getIntrinsicWidth(){return dp(23);}@Override public int getIntrinsicHeight(){return dp(23);}
 }
}
