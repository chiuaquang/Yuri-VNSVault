package org.easyrpg.player.player;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

/** In-game controls use the main-process settings broker; no save/relaunch for active-pair model, cache, wrap or font refresh. */
public final class YuriEasySettings {
    private static final Uri BROKER=Uri.parse("content://yuri.vnsvault.easyrpg.bridge");
    private static final ExecutorService io=Executors.newSingleThreadExecutor();
    private final Activity a;
    private final String id,token;
    private Bundle state;
    private AlertDialog dialog;
    private CheckBox display,live,wrap;
    private String activeSource,activeTarget,nextSource,nextTarget,choice,font;
    private int size;
    private TextView summary;
    private YuriEasySettings(Activity a,String id,String token){this.a=a;this.id=id;this.token=token;}

    public static void show(Activity a,String id,String token){
        if(id==null||token==null||a.isFinishing())return;
        new YuriEasySettings(a,id,token).load();
    }
    private boolean valid(){return !a.isFinishing()&&!a.isDestroyed();}
    private int dp(float x){return Math.round(x*a.getResources().getDisplayMetrics().density);}
    private GradientDrawable fill(int c,int rad){GradientDrawable g=new GradientDrawable();g.setColor(c);g.setCornerRadius(dp(rad));return g;}
    private TextView label(String text,int sp,int color,boolean bold){
        TextView t=new TextView(a);t.setText(text);t.setTextSize(sp);t.setTextColor(color);t.setTypeface(Typeface.create("sans-serif",bold?Typeface.BOLD:Typeface.NORMAL));return t;
    }
    private void note(LinearLayout card,String text){TextView t=label(text,13,0xffb0b0b0,false);t.setPadding(0,dp(4),0,dp(4));card.addView(t);}
    private LinearLayout card(LinearLayout box,String title){
        LinearLayout c=new LinearLayout(a);c.setOrientation(LinearLayout.VERTICAL);c.setPadding(dp(13),dp(11),dp(13),dp(11));c.setBackground(fill(0xff202020,13));
        c.addView(label(title,16,0xfff4f4f4,true));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(10);box.addView(c,lp);return c;
    }
    private CheckBox check(LinearLayout card,String title,boolean on){
        CheckBox b=new CheckBox(a);b.setText(title);b.setTextColor(0xffededed);b.setButtonTintList(ColorStateList.valueOf(0xffdedede));b.setChecked(on);card.addView(b);return b;
    }
    private TextView button(LinearLayout card,String title,Runnable run){
        TextView b=label(title,15,0xfff1f1f1,true);b.setGravity(Gravity.CENTER);b.setPadding(dp(8),dp(12),dp(8),dp(12));b.setMinHeight(dp(48));b.setBackground(fill(0xff303030,10));
        b.setFocusable(true);b.setClickable(true);b.setContentDescription(title);b.setOnClickListener(v->run.run());
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);card.addView(b,lp);return b;
    }
    private Bundle req(){Bundle b=new Bundle();b.putString("token",token);return b;}
    private Bundle call(String method,Bundle args){return a.getContentResolver().call(BROKER,method,id,args);}
    private void toast(String s){if(valid())Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
    private void load(){
        io.execute(()->{Bundle result;try{result=call("settings",req());}catch(Exception e){result=null;}
            Bundle received=result;a.runOnUiThread(()->{
                if(!valid())return;if(received==null||!received.getBoolean("ok",false)){toast("Không đọc được cài đặt trong phiên EasyRPG");return;}state=received;open();
            });
        });
    }
    private ArrayList<String> list(String key){ArrayList<String> l=state.getStringArrayList(key);return l==null?new ArrayList<>():l;}
    private String value(String codes,String labels,String selected){ArrayList<String> c=list(codes),l=list(labels);int i=c.indexOf(selected);return i>=0&&i<l.size()?l.get(i):selected;}
    private String sourceLabel(String x){return value("sourceCodes","sourceLabels",x);}
    private String targetLabel(String x){return value("targetCodes","targetLabels",x);}
    private String modelLabel(){return value("modelCodes","modelLabels",choice);}
    private String fontLabel(){return value("fontCodes","fontLabels",font);}
    interface Selected{void select(String value);}
    private void choose(String title,String codes,String labels,String selected,Selected fn){
        ArrayList<String> c=list(codes),l=list(labels);if(c.isEmpty()||c.size()!=l.size())return;
        new AlertDialog.Builder(a).setTitle(title).setSingleChoiceItems(l.toArray(new String[0]),c.indexOf(selected),(d,w)->{if(w>=0&&w<c.size())fn.select(c.get(w));d.dismiss();}).setNegativeButton("Hủy",null).show();
    }
    private void open(){
        activeSource=state.getString("source","auto");activeTarget=state.getString("target","vi");
        nextSource=state.getString("nextSource",activeSource);nextTarget=state.getString("nextTarget",activeTarget);
        choice=state.getString("choice","mlkit");font=state.getString("font","noto-sans");size=Math.max(10,Math.min(14,state.getInt("fontSize",12)));
        LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(14),dp(6),dp(14),dp(12));
        ScrollView scroll=new ScrollView(a);scroll.addView(box);
        LinearLayout mode=card(box,"Dịch hội thoại");
        display=check(mode,"Dùng bản dịch đã lưu",state.getBoolean("display",true));
        live=check(mode,"Tự dịch câu mới chưa có bản dịch",state.getBoolean("live",false));
        display.setOnCheckedChangeListener((v,on)->{if(!on)live.setChecked(false);});live.setOnCheckedChangeListener((v,on)->{if(on)display.setChecked(true);});
        final TextView[] modelButton={null};modelButton[0]=button(mode,modelLabel()+" ▾",()->choose("Model dịch","modelCodes","modelLabels",choice,x->{choice=x;modelButton[0].setText(modelLabel()+" ▾");}));
        note(mode,"Model và chế độ áp dụng ngay cho hội thoại tiếp theo. Câu đã dịch dùng từ điển; thiếu model không chặn game.");
        if(state.getBoolean("po"))note(mode,"Bản dịch PO đã nạp không thể gỡ giữa phiên. Tắt toàn bộ bản PO cần mở lại trò chơi.");
        LinearLayout pair=card(box,"Ngôn ngữ");
        note(pair,"Đang chơi: "+sourceLabel(activeSource)+" → "+targetLabel(activeTarget));
        final String fromPrefix=state.getBoolean("po")?"Nguồn lần mở sau: ":"Nguồn: ",toPrefix=state.getBoolean("po")?"Đích lần mở sau: ":"Đích: ";
        final TextView[] fromButton={null},toButton={null};
        fromButton[0]=button(pair,fromPrefix+sourceLabel(nextSource)+" ▾",()->choose("Ngôn ngữ gốc","sourceCodes","sourceLabels",nextSource,x->{nextSource=x;fromButton[0].setText(fromPrefix+sourceLabel(x)+" ▾");updateSummary();}));
        toButton[0]=button(pair,toPrefix+targetLabel(nextTarget)+" ▾",()->choose("Ngôn ngữ đích","targetCodes","targetLabels",nextTarget,x->{nextTarget=x;toButton[0].setText(toPrefix+targetLabel(x)+" ▾");updateSummary();}));
        summary=label("",13,0xffb0b0b0,false);pair.addView(summary);updateSummary();
        LinearLayout appearance=card(box,"Font / xuống dòng");
        final TextView[] fontButton={null};
        TextView sizeLabel=label("Cỡ chữ: "+size+" px (gốc 12 px)",14,0xffdddddd,true);
        SeekBar sb=new SeekBar(a);sb.setMax(4);sb.setProgress(size-10);sb.setContentDescription("Cỡ chữ hội thoại");
        fontButton[0]=button(appearance,fontLabel()+" ▾",()->choose("Font hội thoại","fontCodes","fontLabels",font,x->{font=x;fontButton[0].setText(fontLabel()+" ▾");if("__game__".equals(font)){size=12;sb.setProgress(2);}sb.setEnabled(!"__game__".equals(font));sizeLabel.setText("__game__".equals(font)?"Cỡ gốc của engine":"Cỡ chữ: "+size+" px (gốc 12 px)");}));
        if("__game__".equals(font)){size=12;sb.setProgress(2);sb.setEnabled(false);sizeLabel.setText("Cỡ gốc của engine");}
        appearance.addView(sizeLabel);appearance.addView(sb);sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int n,boolean user){size=10+n;sizeLabel.setText("Cỡ chữ: "+size+" px (gốc 12 px)");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}
        });
        wrap=check(appearance,"Tự xuống dòng hội thoại",state.getBoolean("wrap",true));
        note(appearance,"Font mới áp dụng lúc mở thoại tiếp theo sau khi engine nạp thành công; chữ dạng ảnh và font riêng của game có thể giữ nguyên. Xuống dòng chỉ áp dụng trang thoại an toàn.");
        note(appearance,"Trạng thái font: "+YuriLiveBridge.fontStatus());
        dialog=new AlertDialog.Builder(a).setTitle("Yuri · Dịch / Font").setView(scroll).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();dialog.show();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->confirm());
    }
    private void updateSummary(){if(summary!=null)summary.setText(nextSource.equals(activeSource)&&nextTarget.equals(activeTarget)?"Giữ nguyên cặp ngôn ngữ của phiên đang chơi.":state.getBoolean("po")?"Cặp ngôn ngữ mới sẽ dùng khi mở lại game; phiên này vẫn dùng cặp trên, không trộn bản dịch.":"Cặp ngôn ngữ mới sẽ áp dụng cho hội thoại tiếp theo vì chưa nạp bản PO.");}
    private void confirm(){
        if(nextSource.equals(nextTarget)){toast("Ngôn ngữ gốc và đích phải khác nhau");return;}
        boolean online=live.isChecked()&&!("mlkit".equals(choice)||"zhiyi".equals(choice)||"lingva".equals(choice));
        if(online)new AlertDialog.Builder(a).setTitle("Bật dịch trực tuyến?").setMessage("Chỉ các câu thoại cần dịch sẽ được gửi tới "+modelLabel()+". Có thể phát sinh phí. Không gửi save, file game hoặc API key.")
                .setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->save(true)).show();
        else save(false);
    }
    private void save(boolean onlineApproved){
        if(dialog==null||!dialog.isShowing())return;
        final String selectedFont=font;final int selectedSize=size;
        final boolean changedFont=!selectedFont.equals(state.getString("font",""))||selectedSize!=state.getInt("fontSize",12)||YuriLiveBridge.fontStatus().startsWith("Không");
        Bundle in=req();in.putLong("revision",state.getLong("revision",0));in.putString("nextSource",nextSource);in.putString("nextTarget",nextTarget);in.putString("choice",choice);
        in.putBoolean("display",display.isChecked());in.putBoolean("live",live.isChecked());in.putBoolean("wrap",wrap.isChecked());in.putString("font",selectedFont);in.putInt("fontSize",selectedSize);
        if(onlineApproved)in.putString("approvedChoice",choice);
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);
        io.execute(()->{Bundle result;try{result=call("applySettings",in);}catch(Exception e){result=null;}
            if(result!=null&&result.getBoolean("ok",false)&&valid()&&YuriLiveBridge.currentSession(id,token)){
                YuriLiveBridge.reconfigure(a.getApplicationContext(),id,result.getString("source","auto"),result.getString("target","vi"),token,result.getLong("revision",0),result.getBoolean("live",false),result.getBoolean("wrap",true),result.getBoolean("display",true));
                if(changedFont)YuriLiveBridge.requestFont(result.getString("fontPath",""),selectedSize,true);
            }
            Bundle received=result;a.runOnUiThread(()->{
                if(!valid()||dialog==null||!dialog.isShowing())return;
                if(received==null||!received.getBoolean("ok",false)){dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);toast(received==null?"Không lưu được cấu hình":received.getString("error","Không lưu được cấu hình"));return;}
                dialog.dismiss();boolean pending=!received.getString("source","").equals(received.getString("nextSource",""))||!received.getString("target","").equals(received.getString("nextTarget",""));
                String text="Đã áp dụng cho thoại tiếp theo";if(changedFont)text+="; font đang chờ engine nạp";if(pending)text+="; cặp ngôn ngữ mới dùng lần mở sau";
                toast(text);
            });
        });
    }
}
