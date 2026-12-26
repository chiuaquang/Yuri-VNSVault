package yuri.vnsvault.renpy;
import android.app.*;
import android.os.*;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import org.json.*;

/** Native game-overlay trainer, no scripts or arbitrary code input. */
public final class NativeTrainerUi {
 private static void toast(Activity a,String s){if(!a.isFinishing())Toast.makeText(a,s,Toast.LENGTH_LONG).show();}
 private static int dp(Activity a,int n){return (int)(a.getResources().getDisplayMetrics().density*n+.5f);}
 public static void show(Activity a){waitSnapshot(a,new Handler(Looper.getMainLooper()),0);}
 private static void waitSnapshot(Activity a,Handler h,int attempt){
  if(a.isFinishing())return;
  try{JSONObject state=NativeTrainerBridge.snapshot();if(state.optBoolean("ready")){list(a,state);return;}if(attempt>=15){toast(a,"Vào màn chơi hoặc tải save trước khi mở Trainer");return;}}
  catch(Exception e){if(attempt>=15){toast(a,"Trainer chưa nhận được dữ liệu engine. Vào game rồi thử lại.");return;}}
  if(attempt==0)toast(a,"Đang đọc biến từ engine…");
  h.postDelayed(()->waitSnapshot(a,h,attempt+1),250);
 }
 private static void list(Activity a,JSONObject state){
  final JSONArray rows=state.optJSONArray("variables");
  LinearLayout box=new LinearLayout(a);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(a,14),0,dp(a,14),0);
  TextView status=new TextView(a);status.setText((rows==null?0:rows.length())+" biến đơn · Tìm tên hoặc giá trị. Bật khóa để duy trì giá trị trong phiên chơi.");box.addView(status);
  EditText query=new EditText(a);query.setHint("Tìm tên, giá trị, tiền, điểm…");query.setSingleLine(true);box.addView(query);
  ListView lv=new ListView(a);box.addView(lv,new LinearLayout.LayoutParams(-1,dp(a,200)));
  ArrayList<JSONObject> filtered=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
  ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_list_item_1,labels);lv.setAdapter(adapter);
  Runnable filter=()->{
   labels.clear();filtered.clear();String q=query.getText().toString().trim().toLowerCase(Locale.ROOT);
   if(rows!=null)for(int i=0;i<rows.length();i++){JSONObject r=rows.optJSONObject(i);if(r==null)continue;String value=r.optString("value"),name=r.optString("name");String display=name+" = "+value+(r.optBoolean("locked")?" 🔒":"");if(!display.toLowerCase(Locale.ROOT).contains(q))continue;filtered.add(r);labels.add(display.length()>180?display.substring(0,180)+"…":display);if(labels.size()>=500)break;}adapter.notifyDataSetChanged();
  };
  query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int after){}public void onTextChanged(CharSequence s,int st,int before,int count){filter.run();}public void afterTextChanged(Editable e){}});
  filter.run();
  AlertDialog dlg=new AlertDialog.Builder(a).setTitle("Yuri Trainer • Ren’Py").setView(box).setNegativeButton("Đóng",null).setNeutralButton("Bỏ tất cả khóa",(d,w)->submit(a,state,"reset","",null)).setPositiveButton("Làm mới",(d,w)->show(a)).create();
  lv.setOnItemClickListener((parent,v,i,id)->{JSONObject r=filtered.get(i);dlg.dismiss();edit(a,state,r);});dlg.show();
 }
 private static void edit(Activity a,JSONObject state,JSONObject row){
  Object old=row.opt("value");String key=row.optString("key");EditText input=new EditText(a);input.setText(String.valueOf(old));
  String type=row.optString("type");
  if(type.equals("integer"))input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
  else if(type.equals("number"))input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER|android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL|android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
  else input.setInputType(android.text.InputType.TYPE_CLASS_TEXT);
  AlertDialog d=new AlertDialog.Builder(a).setTitle(row.optString("name")).setMessage("Kiểu: "+type+(type.equals("boolean")?" (true/false)":"")+(row.optBoolean("locked")?" · đang khóa":"")).setView(input).setNegativeButton(row.optBoolean("locked")?"Mở khóa":"Hủy",null).setNeutralButton("Khóa",null).setPositiveButton("Đổi",null).create();d.show();
  if(row.optBoolean("locked"))d.getButton(-2).setOnClickListener(v->{d.dismiss();submit(a,state,"unlock",key,null);});
  View.OnClickListener set=v->{try{
   String raw=input.getText().toString();Object parsed;
   if(type.equals("boolean")){if(!raw.trim().equalsIgnoreCase("true")&&!raw.trim().equalsIgnoreCase("false"))throw new IllegalArgumentException();parsed=Boolean.parseBoolean(raw.trim());}
   else if(type.equals("integer"))parsed=Long.parseLong(raw.trim());
   else if(type.equals("number")){double n=Double.parseDouble(raw.trim());if(Double.isNaN(n)||Double.isInfinite(n))throw new IllegalArgumentException();parsed=n;}
   else parsed=raw;
   String action=v==d.getButton(-3)?"lock":"set";d.dismiss();submit(a,state,action,key,parsed);
  }catch(Exception e){input.setError("Giá trị không hợp lệ");}};
  d.getButton(-3).setOnClickListener(set);d.getButton(-1).setOnClickListener(set);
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
