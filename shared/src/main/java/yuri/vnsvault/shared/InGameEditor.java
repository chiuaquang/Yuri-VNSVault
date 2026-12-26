package yuri.vnsvault.shared;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Rounded, dark game overlay. Original keys are read-only; writes happen on an engine worker. */
public final class InGameEditor {
    private static final int BG=0xff161b24,CARD=0xff202733,FILL=0xff283445,TEXT=0xfff2f5fa,MUTED=0xffa9b6c8,EDGE=0xff425469,GREEN=0xff83cca4;
    public interface Save { void save(String original, String translated, Result callback); }
    public interface Result { void finish(String error); }
    public static final class Entry {
        public final String source,translation;
        public Entry(String source,String translation){this.source=source;this.translation=translation==null?"":translation;}
    }
    private InGameEditor(){}
    private static int dp(Activity a,int n){return Math.round(n*a.getResources().getDisplayMetrics().density);}
    private static GradientDrawable box(Activity a,int color,int corner){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(a,corner));d.setStroke(dp(a,1),EDGE);return d;
    }
    private static LinearLayout col(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(1);return l;}
    private static TextView label(Activity a,String s,int size,int color,boolean bold){TextView t=new TextView(a);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",Typeface.NORMAL));return t;}
    private static TextView button(Activity a,String name,int color,Runnable action){
        TextView t=label(a,name,15,color,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(a,44));t.setPadding(dp(a,12),dp(a,8),dp(a,12),dp(a,8));t.setBackground(box(a,FILL,12));t.setFocusable(true);t.setClickable(true);t.setOnClickListener(v->action.run());return t;
    }
    private static void add(Activity a,LinearLayout parent,android.view.View view,int gap){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(a,gap);parent.addView(view,p);}
    private static LinearLayout root(Activity a,String title,String detail){
        LinearLayout panel=col(a);panel.setBackground(box(a,BG,18));panel.setPadding(dp(a,16),dp(a,14),dp(a,16),dp(a,14));
        add(a,panel,label(a,title,19,TEXT,true),0);add(a,panel,label(a,detail,13,MUTED,false),4);return panel;
    }
    private static ScrollView scroll(Activity a,LinearLayout panel,int reserved){
        ScrollView v=new ScrollView(a){@Override protected void onMeasure(int w,int h){int limit=Math.max(dp(a,80),a.getResources().getDisplayMetrics().heightPixels-dp(a,reserved));int actual=MeasureSpec.getMode(h)==MeasureSpec.UNSPECIFIED?limit:Math.min(limit,MeasureSpec.getSize(h));super.onMeasure(w,MeasureSpec.makeMeasureSpec(actual,MeasureSpec.AT_MOST));}};
        v.setFillViewport(false);v.setVerticalScrollBarEnabled(true);v.addView(panel,new ScrollView.LayoutParams(-1,-2));return v;
    }
    private static Dialog dialog(Activity a,LinearLayout panel){
        Dialog d=new Dialog(a,android.R.style.Theme_Material_Dialog_NoActionBar);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(panel);d.setCanceledOnTouchOutside(true);d.show();
        Window w=d.getWindow();if(w!=null){w.setBackgroundDrawable(new ColorDrawable(android.graphics.Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams p=w.getAttributes();p.dimAmount=.66f;w.setAttributes(p);w.setLayout(Math.min(dp(a,520),a.getResources().getDisplayMetrics().widthPixels-dp(a,32)),-2);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);w.getDecorView().setSystemUiVisibility(a.getWindow().getDecorView().getSystemUiVisibility());}
        return d;
    }
    public static void open(Activity a,List<Entry> entries,Save save){
        if(a.isFinishing()||a.isDestroyed())return;
        if(entries.isEmpty()){Toast.makeText(a,"Chưa có hội thoại được ghi nhận. Hãy mở một đoạn hội thoại rồi thử lại.",Toast.LENGTH_LONG).show();return;}
        LinearLayout panel=root(a,"Chỉnh bản dịch trong game","Chọn câu gần đây để hiệu đính · không sửa dữ liệu gốc");
        LinearLayout list=col(a);Dialog[] d={null};
        for(Entry entry:entries){
            String name=entry.source.replace('\n',' ');if(name.length()>145)name=name.substring(0,145)+"…";
            LinearLayout row=col(a);row.setBackground(box(a,CARD,12));row.setPadding(dp(a,12),dp(a,10),dp(a,12),dp(a,10));add(a,row,label(a,name,15,TEXT,true),0);
            String value=entry.translation.isEmpty()?"Chưa dịch":entry.translation.replace('\n',' ');if(value.length()>100)value=value.substring(0,100)+"…";
            add(a,row,label(a,value,12,MUTED,false),4);row.setClickable(true);row.setFocusable(true);row.setOnClickListener(v->{d[0].dismiss();edit(a,entry,save);});add(a,list,row,7);
        }
        add(a,panel,scroll(a,list,160),8);add(a,panel,button(a,"Đóng • Tiếp tục chơi",TEXT,()->d[0].dismiss()),12);d[0]=dialog(a,panel);
    }
    private static void edit(Activity a,Entry entry,Save save){
        LinearLayout panel=root(a,"Chỉnh sửa bản dịch","Giữ nguyên biến, mã game và xuống dòng");LinearLayout details=col(a);
        add(a,details,label(a,"Văn bản gốc (chỉ đọc)",13,MUTED,true),0);
        TextView original=label(a,entry.source,15,TEXT,false);original.setTextIsSelectable(true);original.setBackground(box(a,CARD,10));original.setPadding(dp(a,11),dp(a,10),dp(a,11),dp(a,10));add(a,details,original,6);
        add(a,details,label(a,"Bản dịch mới",13,MUTED,true),12);
        EditText edit=new EditText(a);edit.setGravity(Gravity.TOP);edit.setTextSize(16);edit.setTextColor(TEXT);edit.setHintTextColor(MUTED);edit.setHint("Nhập bản dịch…");edit.setBackground(box(a,CARD,10));edit.setPadding(dp(a,12),dp(a,12),dp(a,12),dp(a,12));
        edit.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);edit.setMinLines(3);edit.setMaxLines(7);edit.setText(entry.translation);add(a,details,edit,6);
        TextView feedback=label(a,"",12,0xfff0a1a9,false);add(a,details,feedback,6);
        add(a,panel,scroll(a,details,165),12);
        LinearLayout actions=new LinearLayout(a);actions.setOrientation(0);Dialog[] d={null};TextView[] ok={null};
        TextView cancel=button(a,"Hủy",TEXT,()->d[0].dismiss());actions.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
        ok[0]=button(a,"Lưu & áp dụng",GREEN,()->{
            String translated=edit.getText().toString();if(!ManualTranslation.valid(entry.source,translated)){feedback.setText("Bản dịch trống hoặc làm thay đổi mã game / số dòng.");return;}
            ok[0].setEnabled(false);cancel.setEnabled(false);edit.setEnabled(false);d[0].setCancelable(false);feedback.setTextColor(MUTED);feedback.setText("Đang lưu bản dịch…");
            save.save(entry.source,translated,error->a.runOnUiThread(()->{
                if(a.isFinishing()||a.isDestroyed())return;
                if(error==null||error.isEmpty()){d[0].dismiss();Toast.makeText(a,"Đã lưu bản dịch chỉnh sửa",Toast.LENGTH_LONG).show();}
                else{edit.setEnabled(true);d[0].setCancelable(true);ok[0].setEnabled(true);cancel.setEnabled(true);feedback.setTextColor(0xfff0a1a9);feedback.setText(error);}
            }));
        });
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(0,-2,1);bp.leftMargin=dp(a,9);actions.addView(ok[0],bp);add(a,panel,actions,12);d[0]=dialog(a,panel);
    }
}
