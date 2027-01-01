package yuri.vnsvault.vn;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

/** Explicit local catalog editor; no providers, no executable/game data access. */
public final class GodotPoActivity extends Activity {
 private static final int OPEN_PO=610, OPEN_DICT=611, SAVE_PO=612, SAVE_DICT=613;
 private GodotPo.Catalog catalog;
 private Uri original,dictionaryUri;
 private Map<String,GodotPo.Entry> rows=Collections.emptyMap();
 private final LinkedHashMap<String,String> translations=new LinkedHashMap<>();
 private boolean localized;
 private String pendingText;
 private LinearLayout body,results;
 private TextView status,mode;
 private EditText query,target;
 private Thread worker;
 private int offset;
 private boolean busy;
 @Override public void onCreate(Bundle state){
  YuriUi.apply(this);super.onCreate(state);
  ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);
  int pad=Math.round(16*getResources().getDisplayMetrics().density);body.setPadding(pad,pad,pad,pad);scroll.addView(body);setContentView(scroll);
  label(body,"Việt hóa Godot PO/POT · Beta",22);
  label(body,"Chọn tệp gettext của game do anh có quyền sử dụng. Chỉ đọc văn bản, không sửa game gốc. Xuất PO để tích hợp theo hệ thống ngôn ngữ của game; Yuri chưa tự áp dụng khi chơi. Mục số nhiều, fuzzy, mã nội bộ hoặc khóa mơ hồ sẽ bỏ qua.",14);
  button(body,"Mở catalog PO/POT",()->discardThen(()->pick(OPEN_PO)));
  mode=label(body,"Nguồn: msgid (văn bản gốc)",14);
  button(body,"Đổi nguồn msgid / msgstr",()->{
   if(catalog==null||busy)return;
   discardThen(()->{localized=!localized;translations.clear();refreshRows();});
  });
  button(body,"Nhập từ điển JSON/CSV",()->{if(catalog!=null&&!busy)pick(OPEN_DICT);});
  button(body,"Xuất từ điển JSON",()->prepareExport(false));
  target=new EditText(this);target.setSingleLine(true);target.setHint("Mã ngôn ngữ đích (vi, en, zh_CN)");target.setText("vi");body.addView(target);
  button(body,"Xuất PO ngôn ngữ đích",()->prepareExport(true));
  status=label(body,"Chưa mở catalog.",14);
  query=new EditText(this);query.setSingleLine(true);query.setHint("Tìm văn bản trong catalog");body.addView(query);
  button(body,"Tìm / về đầu",()->{offset=0;render();});
  results=new LinearLayout(this);results.setOrientation(LinearLayout.VERTICAL);body.addView(results);
 }
 private TextView label(LinearLayout parent,String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setPadding(0,8,0,8);parent.addView(t);return t;}
 private void button(LinearLayout parent,String s,Runnable action){Button b=new Button(this);b.setAllCaps(false);b.setText(s);b.setOnClickListener(v->{if(!busy)action.run();});parent.addView(b);}
 private void discardThen(Runnable action){
  if(translations.isEmpty()){action.run();return;}
  new AlertDialog.Builder(this).setTitle("Đổi catalog / nguồn?").setMessage("Các chỉnh sửa trong màn hình hiện tại sẽ mất. Hãy xuất từ điển trước nếu muốn giữ.").setNegativeButton("Hủy",null).setPositiveButton("Đổi", (d,w)->action.run()).show();
 }
 private void pick(int request){
  Intent i=new Intent(request==OPEN_PO||request==OPEN_DICT?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
  i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(request==SAVE_DICT?"application/json":"*/*");
  if(request==SAVE_PO)i.putExtra(Intent.EXTRA_TITLE,"yuri-"+target.getText().toString().trim()+".po");
  if(request==SAVE_DICT)i.putExtra(Intent.EXTRA_TITLE,"yuri-godot-dictionary.json");
  try{startActivityForResult(i,request);}catch(Exception e){pendingText=null;toast("Không mở được bộ chọn tệp.");}
 }
 private void refreshRows(){
  rows=catalog==null?Collections.emptyMap():catalog.eligible(localized);offset=0;render();
 }
 private void render(){
  mode.setText(localized?"Nguồn: msgstr (ngôn ngữ đã có)":"Nguồn: msgid (văn bản gốc)");
  status.setText(catalog==null?"Chưa mở catalog.":rows.size()+" mục đủ điều kiện · "+translations.size()+" mục đã dịch · "+(catalog.entries.size()-rows.size())+" mục bỏ qua");
  results.removeAllViews();
  String q=query.getText().toString().toLowerCase(Locale.ROOT);int matched=0,shown=0;
  for(String key:rows.keySet()){
   String value=translations.getOrDefault(key,"");
   if(!q.isEmpty()&&!key.toLowerCase(Locale.ROOT).contains(q)&&!value.toLowerCase(Locale.ROOT).contains(q))continue;
   int ordinal=matched++;if(ordinal<offset||shown>=25)continue;shown++;
   String preview=key.length()>180?key.substring(0,180)+"…":key;
   if(!value.isEmpty())preview+="\n→ "+(value.length()>180?value.substring(0,180)+"…":value);
   button(results,preview,()->edit(key));
  }
  label(results,shown==0?"Không có mục phù hợp.":(offset+1)+"–"+(offset+shown)+"/"+matched,12);
  if(offset>0)button(results,"Trang trước",()->{offset=Math.max(0,offset-25);render();});
  if(offset+shown<matched)button(results,"Trang sau",()->{offset+=25;render();});
 }
 private void edit(String key){
  EditText input=new EditText(this);input.setMinLines(3);input.setText(translations.getOrDefault(key,""));input.setHint("Nhập bản dịch");
  AlertDialog dialog=new AlertDialog.Builder(this).setTitle(key).setView(input).setNegativeButton("Hủy",null).setNeutralButton("Xóa bản dịch",(d,w)->{translations.remove(key);render();}).setPositiveButton("Lưu",null).create();
  dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   String value=input.getText().toString();
   if(value.equals(key)||!GodotPo.valid(key,value)){input.setError("Không hợp lệ: giữ nguyên mã, biến và xuống dòng.");return;}
   long size=value.length();for(Map.Entry<String,String> row:translations.entrySet())if(!row.getKey().equals(key))size+=row.getValue().length();
   if(size>GodotPo.MAX_BYTES){input.setError("Bản dịch vượt giới hạn bộ nhớ. Hãy xuất và chia nhỏ catalog.");return;}
   translations.put(key,value);dialog.dismiss();render();
  }));dialog.show();
 }
 private void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
 private interface Work { Runnable run()throws Exception; }
 private void work(Work task){
  if(busy)return;busy=true;status.setText("Đang xử lý tệp…");
  worker=new Thread(()->{
   try{Runnable done=task.run();runOnUiThread(()->{if(isDestroyed()||isFinishing())return;busy=false;worker=null;done.run();});}
   catch(Exception e){runOnUiThread(()->{if(isDestroyed()||isFinishing())return;busy=false;worker=null;render();toast(e instanceof IOException?"Không đọc/xuất được tệp: "+e.getMessage():"Không xử lý được catalog.");});}
  },"yuri-godot-po");worker.start();
 }
 private void prepareExport(boolean nativePo){
  if(catalog==null)return;
  if(nativePo&&translations.isEmpty()){toast("Chưa có bản dịch hợp lệ.");return;}
  final GodotPo.Catalog selected=catalog;final boolean from=localized;
  final Map<String,String> saved=new LinkedHashMap<>(translations);final Map<String,GodotPo.Entry> selectedRows=rows;
  final String locale=target.getText().toString().trim();
  work(()->{
   String output;
   if(nativePo)output=GodotPo.export(selected,from,saved,locale);
   else{
    JSONObject json=new JSONObject();
    // A source-only template has empty values, not fictional completed rows.
    for(String key:selectedRows.keySet())json.put(key,saved.getOrDefault(key,""));
    output=json.toString(2);
   }
   if(output.getBytes(StandardCharsets.UTF_8).length>32*1024*1024)throw new IOException("Tệp xuất quá lớn.");
   return ()->{pendingText=output;render();pick(nativePo?SAVE_PO:SAVE_DICT);};
  });
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(result!=RESULT_OK||data==null||data.getData()==null){pendingText=null;return;}
  Uri uri=data.getData();
  if(request==OPEN_PO){
   work(()->{
    GodotPo.Catalog selected=GodotPo.read(getContentResolver().openInputStream(uri));
    return ()->{catalog=selected;original=uri;dictionaryUri=null;localized=false;translations.clear();refreshRows();};
   });
  }else if(request==OPEN_DICT&&catalog!=null){
   final Map<String,GodotPo.Entry> selected=rows;
   work(()->{
    LinkedHashMap<String,String> imported=new LinkedHashMap<>();
    InputStream raw=getContentResolver().openInputStream(uri);if(raw==null)throw new IOException("Không mở được từ điển.");
    final long[] chars={0};
    TranslationImport.read(new FilterInputStream(raw){long bytes;
     void add(int n)throws IOException{if(n>0&&(bytes+=n)>16L*1024*1024)throw new IOException("Từ điển vượt 16 MiB.");}
     @Override public int read()throws IOException{int n=super.read();if(n>=0)add(1);return n;}
     @Override public int read(byte[] b,int off,int len)throws IOException{int n=super.read(b,off,len);add(n);return n;}
    },(s,t)->{
     if(selected.containsKey(s)&&!s.equals(t)&&GodotPo.valid(s,t)){String prior=imported.put(s,t);chars[0]+=t.length()-(prior==null?0:prior.length());if(chars[0]>GodotPo.MAX_BYTES)throw new IllegalArgumentException("Bản dịch vượt giới hạn.");}
    });
    return ()->{long size=0;for(Map.Entry<String,String> row:translations.entrySet())if(!imported.containsKey(row.getKey()))size+=row.getValue().length();for(String value:imported.values())size+=value.length();if(size>GodotPo.MAX_BYTES){render();toast("Bản dịch vượt giới hạn bộ nhớ. Hãy xuất và chia nhỏ catalog.");return;}dictionaryUri=uri;translations.putAll(imported);render();toast("Đã nhập "+imported.size()+" mục hợp lệ.");};
   });
  }else if(request==SAVE_PO||request==SAVE_DICT){
   final String output=pendingText;pendingText=null;
   if(output==null)return;
   if(uri.equals(original)||uri.equals(dictionaryUri)){toast("Hãy chọn tệp mới; không ghi đè tệp nguồn.");return;}
   work(()->{
    try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
     if(out==null)throw new IOException("Không mở được tệp đích.");
     out.write(output.getBytes(StandardCharsets.UTF_8));
    }
    return ()->{render();toast(request==SAVE_PO?"Đã xuất PO mới. Cần đăng ký locale trong game để sử dụng.":"Đã xuất từ điển JSON.");};
   });
  }
 }
 @Override public void onBackPressed(){if(!busy)discardThen(this::finish);else toast("Hãy chờ xử lý tệp hoàn tất.");}
 @Override protected void onDestroy(){if(worker!=null)worker.interrupt();super.onDestroy();}
}
