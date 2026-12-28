package yuri.vnsvault.renpy;

import android.app.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.math.BigDecimal;
import java.util.*;
import org.json.*;

/** A game-native dark cheat panel using only typed, live-discovered Ren'Py values. */
public final class NativeTrainerUi {
 private static final int BG=0xff161b24,PANEL=0xff202733,FILL=0xff283445,TEXT=0xfff2f5fa,MUTED=0xffa9b6c8,EDGE=0xff425469,GREEN=0xff83cca4,DANGER=0xfff0a1a9;
 private static void toast(Activity a,String s){if(!a.isFinishing())Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
 private static int dp(Activity a,int n){return Math.round(a.getResources().getDisplayMetrics().density*n);}
 private static GradientDrawable round(Activity a,int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(a,radius));if(stroke!=0)d.setStroke(dp(a,1),stroke);return d;}
 private static TextView text(Activity a,String value,int size,int color,boolean bold){
  TextView t=new TextView(a);t.setText(value);t.setTextSize(size);t.setTextColor(color);if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
 }
 private static LinearLayout column(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.VERTICAL);return l;}
 private static LinearLayout row(Activity a){LinearLayout l=new LinearLayout(a);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 private static void gap(Activity a,LinearLayout l,int size){View v=new View(a);l.addView(v,new LinearLayout.LayoutParams(l.getOrientation()==LinearLayout.HORIZONTAL?dp(a,size):1,l.getOrientation()==LinearLayout.VERTICAL?dp(a,size):1));}
 private static TextView action(Activity a,String title,int fg,int bg,Runnable run){
  TextView t=text(a,title,13,fg,true);t.setGravity(Gravity.CENTER);t.setMinHeight(dp(a,38));t.setPadding(dp(a,12),dp(a,4),dp(a,12),dp(a,4));t.setBackground(round(a,bg,12,EDGE));t.setOnClickListener(v->run.run());t.setFocusable(true);return t;
 }
 private static LinearLayout.LayoutParams weighted(){return new LinearLayout.LayoutParams(0,-2,1);}
 private static LinearLayout content(Activity a){
  LinearLayout panel=column(a);panel.setPadding(dp(a,15),dp(a,12),dp(a,15),dp(a,12));panel.setBackground(round(a,BG,19,EDGE));return panel;
 }
 private static Dialog dialog(Activity a,View panel,boolean edit){
  Dialog d=new Dialog(a);d.requestWindowFeature(Window.FEATURE_NO_TITLE);d.setContentView(panel);d.show();Window w=d.getWindow();if(w!=null){
   w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);WindowManager.LayoutParams p=w.getAttributes();p.dimAmount=.45f;w.setAttributes(p);
   int width=Math.min(a.getResources().getDisplayMetrics().widthPixels-dp(a,24),dp(a,edit?460:560));
   int height=edit?WindowManager.LayoutParams.WRAP_CONTENT:Math.min(a.getResources().getDisplayMetrics().heightPixels-dp(a,22),dp(a,425));
   w.setLayout(width,height);w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);
  }
  Handler demand=new Handler(Looper.getMainLooper());
  Runnable refresh=new Runnable(){public void run(){if(!d.isShowing()||a.isFinishing())return;NativeTrainerBridge.requestSnapshot();demand.postDelayed(this,1000);}};
  refresh.run();
  return d;
 }
 private static EditText editText(Activity a,String value,String hint){
  EditText e=new EditText(a);e.setText(value);e.setHint(hint);e.setTextColor(TEXT);e.setHintTextColor(MUTED);e.setTextSize(14);e.setSingleLine(true);e.setPadding(dp(a,12),dp(a,7),dp(a,12),dp(a,7));e.setBackground(round(a,FILL,11,EDGE));return e;
 }
 public static void show(Activity a){waitSnapshot(a,new Handler(Looper.getMainLooper()),0);}
 private static void waitSnapshot(Activity a,Handler h,int attempt){
  if(a.isFinishing())return;
  try{JSONObject state=NativeTrainerBridge.snapshot();if(state.optBoolean("ready")){list(a,state);return;}if(attempt>=15){toast(a,"Vào màn chơi hoặc tải save trước khi mở Trainer");return;}}
  catch(Exception e){if(attempt>=15){toast(a,"Trainer chưa nhận được dữ liệu engine. Vào game rồi thử lại.");return;}}
  if(attempt==0)toast(a,"Đang tìm giá trị trong game…");
  h.postDelayed(()->waitSnapshot(a,h,attempt+1),250);
 }
 private static final class Entry {
  final JSONObject value;final String name,category,friendly,search,current;
  Entry(JSONObject r){value=r;name=r.optString("name");category=TrainerCatalog.category(r);friendly=TrainerCatalog.displayLabel(r);current=r.optString("value");search=TrainerCatalog.normalize(name+" "+TrainerCatalog.rawPath(r)+" "+current+" "+friendly+" "+TrainerCatalog.label(category));}
  boolean matches(String cat,String q){return (TrainerCatalog.ALL.equals(cat)||TrainerCatalog.LOCKED.equals(cat)&&value.optBoolean("locked")||category.equals(cat))&&(q.isEmpty()||search.contains(q));}
 }
 private static void list(Activity a,JSONObject state){
  JSONArray rows=state.optJSONArray("variables");ArrayList<Entry> all=new ArrayList<>();LinkedHashMap<String,Integer> counts=new LinkedHashMap<>();for(String id:TrainerCatalog.IDS)counts.put(id,0);
  if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r==null||!TrainerCatalog.allowed(r))continue;Entry e=new Entry(r);all.add(e);counts.put(e.category,counts.get(e.category)+1);if(r.optBoolean("locked"))counts.put(TrainerCatalog.LOCKED,counts.get(TrainerCatalog.LOCKED)+1);}
  counts.put(TrainerCatalog.ALL,all.size());
  final List<String> order=Arrays.asList(TrainerCatalog.MONEY,TrainerCatalog.ITEMS,TrainerCatalog.RELATION,TrainerCatalog.STATS,TrainerCatalog.PROGRESS);
  Collections.sort(all,(x,y)->{int c=Integer.compare(order.indexOf(x.category),order.indexOf(y.category));return c!=0?c:x.name.compareToIgnoreCase(y.name);});
  LinearLayout box=content(a);box.setFocusableInTouchMode(true);
  LinearLayout head=row(a);LinearLayout heading=column(a);heading.addView(text(a,"Cheat Mod",17,TEXT,true));
  TextView caption=text(a,all.size()+" mục có thể chỉnh · Chọn nhóm",12,MUTED,false);heading.addView(caption);head.addView(heading,weighted());
  TextView live=text(a,"●  Đang chơi",11,GREEN,true);live.setBackground(round(a,FILL,25,0));live.setPadding(dp(a,10),dp(a,6),dp(a,10),dp(a,6));head.addView(live);box.addView(head);
  gap(a,box,7);
  HorizontalScrollView categories=new HorizontalScrollView(a);categories.setHorizontalScrollBarEnabled(false);categories.setFillViewport(false);LinearLayout chips=row(a);categories.addView(chips);box.addView(categories);
  gap(a,box,6);
  EditText query=editText(a,"","Tìm vật phẩm, chỉ số, tiền…");box.addView(query,new LinearLayout.LayoutParams(-1,dp(a,38)));
  gap(a,box,6);
  TextView status=text(a,"",11,MUTED,false);box.addView(status);
  FrameLayout holder=new FrameLayout(a);box.addView(holder,new LinearLayout.LayoutParams(-1,0,1));ListView lv=new ListView(a);lv.setDivider(new ColorDrawable(BG));lv.setDividerHeight(dp(a,5));lv.setCacheColorHint(Color.TRANSPARENT);holder.addView(lv,new FrameLayout.LayoutParams(-1,-1));
  TextView empty=text(a,"",14,MUTED,false);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(a,14),0,dp(a,14),0);holder.addView(empty,new FrameLayout.LayoutParams(-1,-1));empty.setVisibility(View.GONE);
  ArrayList<Entry> filtered=new ArrayList<>();
  BaseAdapter adapter=new BaseAdapter(){
   public int getCount(){return filtered.size();}public Object getItem(int i){return filtered.get(i);}public long getItemId(int i){return i;}
   public View getView(int i,View previous,ViewGroup group){
    Entry e=filtered.get(i);LinearLayout tile=row(a);tile.setPadding(dp(a,10),dp(a,7),dp(a,10),dp(a,7));tile.setBackground(round(a,PANEL,10,0));
    LinearLayout names=column(a);TextView title=text(a,e.friendly,14,TEXT,true);title.setMaxLines(2);title.setEllipsize(TextUtils.TruncateAt.END);names.addView(title);
    tile.addView(names,weighted());gap(a,tile,8);
    String val="boolean".equals(e.value.optString("type"))?e.value.optBoolean("value")?"Bật":"Tắt":e.current;TextView badge=text(a,val+(e.value.optBoolean("locked")?"  🔒":""),14,GREEN,true);badge.setSingleLine(true);badge.setMaxWidth(dp(a,180));badge.setEllipsize(TextUtils.TruncateAt.END);badge.setGravity(Gravity.CENTER);badge.setPadding(dp(a,8),dp(a,6),dp(a,8),dp(a,6));badge.setBackground(round(a,FILL,9,0));tile.addView(badge);
    TextView arrow=text(a,"  ›",20,MUTED,true);tile.addView(arrow);return tile;
   }
  };lv.setAdapter(adapter);
  String[] selected={TrainerCatalog.ALL};Map<String,TextView> views=new LinkedHashMap<>();
  Runnable refresh=()->{
   String q=TrainerCatalog.normalize(query.getText().toString()).trim();filtered.clear();int matching=0;
   for(Entry e:all)if(e.matches(selected[0],q)){matching++;if(filtered.size()<500)filtered.add(e);}
   for(Map.Entry<String,TextView> v:views.entrySet()){boolean on=v.getKey().equals(selected[0]);v.getValue().setTextColor(on?BG:counts.get(v.getKey())>0?TEXT:MUTED);v.getValue().setBackground(round(a,on?GREEN:FILL,12,on?0:EDGE));}
   adapter.notifyDataSetChanged();status.setText(TrainerCatalog.label(selected[0])+"  ·  "+matching+" mục"+(matching>500?" (hiện 500, thu hẹp tìm kiếm)":""));
   empty.setText("Không có mục phù hợp.\nGame có thể không cung cấp giá trị nhận diện được.");empty.setVisibility(filtered.isEmpty()?View.VISIBLE:View.GONE);lv.setVisibility(filtered.isEmpty()?View.INVISIBLE:View.VISIBLE);if(!filtered.isEmpty())lv.setSelection(0);
  };
  for(String id:TrainerCatalog.IDS){
   String symbol=TrainerCatalog.MONEY.equals(id)?"₫  ":TrainerCatalog.ITEMS.equals(id)?"▣  ":TrainerCatalog.RELATION.equals(id)?"♥  ":TrainerCatalog.STATS.equals(id)?"✦  ":"";
   TextView chip=action(a,symbol+TrainerCatalog.label(id)+"  "+counts.get(id),MUTED,FILL,()->{selected[0]=id;refresh.run();});chips.addView(chip);gap(a,chips,5);views.put(id,chip);
  }
  query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){refresh.run();}public void afterTextChanged(Editable e){}});
  gap(a,box,5);
  TextView note=text(a,"Chỉ hiện giá trị game nhận diện được. Hãy sao lưu save trước khi chỉnh.",11,MUTED,false);note.setMaxLines(2);box.addView(note);
  gap(a,box,6);LinearLayout footer=row(a);box.addView(footer);
  Dialog[] dlg={null};footer.addView(action(a,"Đóng",TEXT,PANEL,()->dlg[0].dismiss()),weighted());gap(a,footer,6);
  footer.addView(action(a,"Bỏ khóa ("+counts.get(TrainerCatalog.LOCKED)+")",DANGER,PANEL,()->{dlg[0].dismiss();submit(a,state,"reset","",null);}),weighted());gap(a,footer,6);
  footer.addView(action(a,"↻  Làm mới",GREEN,FILL,()->{dlg[0].dismiss();show(a);}),weighted());
  lv.setOnItemClickListener((parent,v,i,id)->{Entry e=filtered.get(i);dlg[0].dismiss();edit(a,state,e);});
  refresh.run();box.requestFocus();dlg[0]=dialog(a,box,false);
 }
 private static Object parse(String type,String raw){
  if(type.equals("boolean")){String t=raw.trim();if(!t.equalsIgnoreCase("true")&&!t.equalsIgnoreCase("false"))throw new IllegalArgumentException();return Boolean.parseBoolean(t);}
  if(type.equals("integer")){long v=Long.parseLong(raw.trim());if(v>1000000000000L||v< -1000000000000L)throw new IllegalArgumentException();return v;}
  if(type.equals("number")){double v=Double.parseDouble(raw.trim());if(Double.isNaN(v)||Double.isInfinite(v)||Math.abs(v)>1.0e12)throw new IllegalArgumentException();return v;}
  if(!type.equals("string")||raw.length()>1024)throw new IllegalArgumentException();return raw;
 }
 private static void increment(EditText input,String type,long delta){
  try{BigDecimal base=new BigDecimal(input.getText().toString().trim());BigDecimal next=base.add(BigDecimal.valueOf(delta));String result=type.equals("integer")?next.toBigIntegerExact().toString():next.stripTrailingZeros().toPlainString();parse(type,result);input.setText(result);input.setSelection(input.length());}catch(Exception e){input.setError("Giá trị không hợp lệ hoặc vượt giới hạn");}
 }
 private static void edit(Activity a,JSONObject state,Entry entry){
  JSONObject row=entry.value;if(!TrainerCatalog.allowed(row)){toast(a,"Giá trị không còn hỗ trợ");return;}String type=row.optString("type"),key=row.optString("key");
  LinearLayout panel=content(a);panel.setFocusableInTouchMode(true);panel.addView(text(a,entry.friendly,18,TEXT,true));
  panel.addView(text(a,TrainerCatalog.label(entry.category),12,MUTED,false));gap(a,panel,6);
  panel.addView(text(a,"Giá trị hiện tại: "+("boolean".equals(type)?row.optBoolean("value")?"Bật":"Tắt":entry.current)+(row.optBoolean("locked")?"  🔒":""),13,GREEN,true));gap(a,panel,7);
  EditText input=editText(a,entry.current,type.equals("boolean")?"Chọn Bật hoặc Tắt":"Nhập giá trị mới");
  if(type.equals("integer"))input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_SIGNED);
  else if(type.equals("number"))input.setInputType(InputType.TYPE_CLASS_NUMBER|InputType.TYPE_NUMBER_FLAG_DECIMAL|InputType.TYPE_NUMBER_FLAG_SIGNED);
  panel.addView(input,new LinearLayout.LayoutParams(-1,dp(a,43)));gap(a,panel,6);
  if(type.equals("integer")||type.equals("number")){
   LinearLayout quick=row(a);long[] steps=TrainerCatalog.increments(entry.category);
   quick.addView(action(a,"−"+steps[0],MUTED,FILL,()->increment(input,type,-steps[0])),weighted());gap(a,quick,5);
   for(long step:steps){quick.addView(action(a,"+"+step,GREEN,FILL,()->increment(input,type,step)),weighted());gap(a,quick,5);}panel.addView(quick);
  }else if(type.equals("boolean")){
   LinearLayout quick=row(a);input.setVisibility(View.GONE);TextView selection=text(a,row.optBoolean("value")?"Đã chọn: Bật":"Đã chọn: Tắt",13,TEXT,true);panel.addView(selection);quick.addView(action(a,"Tắt",MUTED,FILL,()->{input.setText("false");selection.setText("Đã chọn: Tắt");}),weighted());gap(a,quick,6);quick.addView(action(a,"Bật",GREEN,FILL,()->{input.setText("true");selection.setText("Đã chọn: Bật");}),weighted());panel.addView(quick);
  }
  gap(a,panel,6);panel.addView(text(a,"Khóa giữ giá trị trong phiên chơi. Mở khóa không phục hồi giá trị cũ.",11,MUTED,false));
  gap(a,panel,7);LinearLayout controls=row(a);panel.addView(controls);Dialog[] dlg={null};
  controls.addView(action(a,"Quay lại",TEXT,PANEL,()->{dlg[0].dismiss();list(a,state);}),weighted());gap(a,controls,6);
  controls.addView(action(a,row.optBoolean("locked")?"Mở khóa":"Khóa",MUTED,FILL,()->{
   if(row.optBoolean("locked")){dlg[0].dismiss();submit(a,state,"unlock",key,null);return;}
   try{Object v=parse(type,input.getText().toString());dlg[0].dismiss();submit(a,state,"lock",key,v);}catch(Exception ex){input.setError("Giá trị không hợp lệ");}
  }),weighted());gap(a,controls,6);
  controls.addView(action(a,"Áp dụng",BG,GREEN,()->{try{Object v=parse(type,input.getText().toString());dlg[0].dismiss();submit(a,state,"set",key,v);}catch(Exception ex){input.setError("Giá trị không hợp lệ");}}),weighted());
  ScrollView scroll=new ScrollView(a);scroll.addView(panel);scroll.setFillViewport(true);panel.requestFocus();dlg[0]=dialog(a,scroll,true);
 }
 private static void submit(Activity a,JSONObject state,String action,String key,Object value){
  try{String id=NativeTrainerBridge.submit(action,key,value,state);toast(a,"Đang áp dụng khi trở lại game…");awaitAck(a,id,new Handler(Looper.getMainLooper()),0);}
  catch(Exception e){toast(a,e.getMessage());}
 }
 private static void awaitAck(Activity a,String id,Handler h,int attempt){
  if(a.isFinishing())return;
  try{JSONObject s=NativeTrainerBridge.snapshot();if(id.equals(s.optString("ack"))){String error=s.optString("error","");toast(a,error.isEmpty()?"Đã áp dụng trong game":error);return;}}catch(Exception ignored){}
  if(attempt>=60){toast(a,"Engine chưa xác nhận lệnh. Mở lại Trainer để kiểm tra.");return;}
  h.postDelayed(()->awaitAck(a,id,h,250),250);
 }
 private NativeTrainerUi(){}
}
