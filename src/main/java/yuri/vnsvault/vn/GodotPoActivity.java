package yuri.vnsvault.vn;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.graphics.BitmapFactory;
import android.view.*;
import android.widget.*;
import android.text.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.JSONObject;

/** Godot workshop shares the normal Yuri visual language, but only exposes
 * capabilities that work for an explicitly selected loose gettext catalog. */
public final class GodotPoActivity extends Activity {
 private static final int OPEN_PO=610, OPEN_DICT=611, SAVE_PO=612, SAVE_DICT=613, PAGE_SIZE=20;
 private GodotPo.Catalog catalog;
 private Uri original,dictionaryUri;
 private Map<String,GodotPo.Entry> rows=Collections.emptyMap();
 private final LinkedHashMap<String,String> translations=new LinkedHashMap<>();
 private boolean localized,missingOnly,privacy;
 private String targetLocale="vi",pendingText;
 private YuriUi ui;
 private String gameTitle="Godot",gameEngine="",gameCover="";
 private LinearLayout body,results;
 private TextView status,mode,targetButton,headerStatus,pageTitle,previous,next,importButton,exportPoButton,exportDictionaryButton;
 private EditText query;
 private ProgressBar progress;
 private Thread worker;
 private int offset;
 private boolean busy;
 private final Handler filterHandler=new Handler(Looper.getMainLooper());
 private final Runnable filterRefresh=()->{offset=0;render();};
 @Override public void onCreate(Bundle state){
  YuriUi.apply(this);super.onCreate(state);ui=new YuriUi(this);ui.bars(this);
  privacy=getIntent().getBooleanExtra("privacy",false);
  String title=getIntent().getStringExtra("godot_title"),engine=getIntent().getStringExtra("godot_engine"),cover=getIntent().getStringExtra("godot_cover");
  if(!privacy&&title!=null&&!title.isEmpty())gameTitle=title;if(engine!=null)gameEngine=engine;
  if(!privacy&&cover!=null)gameCover=cover;
  LinearLayout root=ui.col();root.setBackgroundColor(ui.bg);setContentView(root);
  LinearLayout top=ui.row();top.setPadding(dp(12),dp(9),dp(12),dp(8));
  top.addView(ui.iconButton("back","Quay lại",this::onBackPressed,false));
  LinearLayout titleCol=ui.col();titleCol.setPadding(dp(10),0,0,0);
  titleCol.addView(ui.label("Xưởng Việt hóa",17,ui.text,true));
  top.addView(titleCol,new LinearLayout.LayoutParams(0,-2,1));headerStatus=ui.badge("PO/POT · Beta",ui.muted);top.addView(headerStatus);root.addView(top);
  View line=new View(this);line.setBackgroundColor(ui.border);root.addView(line,new LinearLayout.LayoutParams(-1,dp(1)));
  ScrollView whole=new ScrollView(this);whole.setFillViewport(true);whole.setVerticalScrollBarEnabled(false);
  body=ui.col();body.setPadding(dp(14),dp(12),dp(14),dp(18));whole.addView(body);root.addView(whole,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout header=ui.col(),gameRow=ui.row();ImageView thumb=new ImageView(this);
  thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);thumb.setBackground(ui.shape(ui.fill,9,true));thumb.setClipToOutline(true);
  if(!privacy&&!gameCover.isEmpty()&&new File(gameCover).isFile()){
   BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=4;thumb.setImageBitmap(BitmapFactory.decodeFile(gameCover,opts));
  }else thumb.setImageDrawable(ui.new Icon("game",ui.muted));
  gameRow.addView(thumb,new LinearLayout.LayoutParams(dp(64),dp(48)));
  LinearLayout name=ui.col();name.setPadding(dp(10),0,0,0);
  TextView gameName=ui.label(privacy?"Game riêng tư":gameTitle,17,ui.text,true);gameName.setMaxLines(2);name.addView(gameName);
  ui.add(name,ui.label(gameEngine.isEmpty()?"Godot · Beta":Game.engineDisplay(gameEngine),12,ui.muted,false),5);gameRow.addView(name,new LinearLayout.LayoutParams(0,-2,1));header.addView(gameRow);
  status=ui.label("Chưa trích xuất văn bản.",12,ui.muted,false);ui.add(header,status,10);
  progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);progress.setMax(10000);progress.setProgressTintList(android.content.res.ColorStateList.valueOf(ui.accent));progress.setIndeterminateTintList(android.content.res.ColorStateList.valueOf(ui.accent));ui.add(header,progress,3);ui.add(body,header,2);

  LinearLayout first=step("1","Chuẩn bị văn bản","Chọn tệp ngôn ngữ rời của game hoặc nhập từ điển bản dịch có sẵn.");
  LinearLayout r=ui.row();item(r,action("Trích xuất PO/POT","search",()->discardThen(()->pick(OPEN_PO)),true));
  importButton=action("Nhập bản dịch","folder",()->pick(OPEN_DICT),false);item(r,importButton);ui.add(first,r,12);
  ui.add(first,ui.label("Đọc tệp gettext .po/.pot UTF-8 do anh chọn. Không quét PCK/EXE, mã script hay dữ liệu game. Bỏ qua mục số nhiều, fuzzy, mã nội bộ và khóa mơ hồ.",11,ui.muted,false),9);
  ui.add(body,first,12);

  LinearLayout second=step("2","Dịch và hiệu đính","Chỉnh từng câu hoặc nhập bản dịch JSON/CSV; chưa gửi văn bản lên model.");
  mode=action("msgid · Văn bản gốc ▾",null,this::chooseSource,false);
  targetButton=action(targetName()+" ▾",null,this::chooseTarget,false);
  ui.add(second,settingRow("Ngôn ngữ gốc / nguồn",mode),10);ui.add(second,settingRow("Ngôn ngữ đích",targetButton),7);
  ui.add(second,ui.label("msgid là khóa/văn bản gốc; msgstr là ngôn ngữ có sẵn trong catalog. Chỉ msgstr có thể có mã ngôn ngữ khai báo trong header. Chọn đích theo locale PO.",11,ui.muted,false),6);
  ui.add(second,action("Hiệu đính văn bản","file",()->{query.requestFocus();query.post(()->whole.smoothScrollTo(0,Math.max(0,query.getTop()-dp(20))));},false),9);
  ui.add(second,ui.label("Tìm và sửa từng câu ở danh sách bên dưới. Các mã, biến và xuống dòng phải giữ nguyên.",12,ui.muted,false),6);ui.add(body,second,12);

  LinearLayout third=step("3","Xuất bản dịch","Tạo bản PO đích hoặc từ điển để tiếp tục hiệu đính. Không ghi đè tệp nguồn.");
  exportPoButton=action("Xuất file .po Việt hóa","download",()->prepareExport(true),true);
  exportDictionaryButton=action("Xuất từ điển JSON","download",()->prepareExport(false),false);
  ui.add(third,exportPoButton,10);ui.add(third,exportDictionaryButton,7);
  ui.add(third,ui.label("Godot Beta chưa tự áp dụng bản dịch khi chơi. Game cần đăng ký file PO mới bằng hệ thống ngôn ngữ của chính game. Tệp xuất chỉ chứa mục số ít đã dịch hợp lệ. Hãy xuất từ điển trước khi đổi catalog hoặc đóng xưởng.",12,ui.muted,false),6);
  ui.add(body,third,12);

  ui.add(body,ui.label("Văn bản & bản dịch",18,ui.text,true),18);
  query=field("Tìm văn bản nguồn / bản dịch");query.setSingleLine(true);ui.add(body,query,8);
  query.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){}public void onTextChanged(CharSequence s,int a,int b,int c){filterHandler.removeCallbacks(filterRefresh);filterHandler.postDelayed(filterRefresh,180);}public void afterTextChanged(Editable e){}});
  Switch missing=new Switch(this);missing.setText("Chỉ hiện câu chưa dịch");missing.setTextColor(ui.text);missing.setOnCheckedChangeListener((v,on)->{missingOnly=on;offset=0;render();});ui.add(body,missing,6);
  results=ui.col();ui.add(body,results,8);
  pageTitle=ui.label("Trang 0 / 0",12,ui.muted,false);pageTitle.setGravity(Gravity.CENTER);ui.add(body,pageTitle,8);
  r=ui.row();previous=action("‹ Trang trước",null,()->{offset=Math.max(0,offset-PAGE_SIZE);render();},false);next=action("Trang sau ›",null,()->{offset+=PAGE_SIZE;render();},false);item(r,previous);item(r,next);ui.add(body,r,10);
  render();
 }
 private int dp(int n){return ui.dp(n);}
 private void item(LinearLayout r,View v){ui.weight(r,v,r.getChildCount()==0?0:7);}
 private TextView action(String name,String icon,Runnable fn,boolean primary){return ui.button(name,icon,()->{if(!busy)fn.run();},primary);}
 private LinearLayout step(String no,String title,String subtitle){
  LinearLayout card=ui.panel(),h=ui.row();
  TextView badge=ui.label(no,14,ui.muted,true);badge.setGravity(Gravity.CENTER);badge.setBackground(ui.shape(ui.card,20,true));
  h.addView(badge,new LinearLayout.LayoutParams(dp(29),dp(29)));TextView t=ui.label(title,17,ui.text,true);t.setPadding(dp(9),0,0,0);h.addView(t);card.addView(h);ui.add(card,ui.label(subtitle,13,ui.muted,false),5);return card;
 }
 private LinearLayout settingRow(String title,View value){LinearLayout r=ui.row();r.addView(ui.label(title,13,ui.text,true),new LinearLayout.LayoutParams(0,-2,1));r.addView(value,new LinearLayout.LayoutParams(0,-2,1));return r;}
 private EditText field(String hint){EditText e=new EditText(this);e.setHint(hint);e.setTextColor(ui.text);e.setHintTextColor(ui.muted);e.setPadding(dp(12),dp(8),dp(12),dp(8));e.setBackground(ui.shape(ui.fill,10,false));return e;}
 private String sourceName(){
  if(!localized)return "msgid · Gốc";
  String declared=declaredLocale(catalog);
  return "msgstr · "+(declared.isEmpty()?"Không khai báo":declared);
 }
 static String declaredLocale(GodotPo.Catalog c){if(c==null)return "";for(String row:c.header.split("\\r?\\n"))if(row.startsWith("Language:")){String value=row.substring(9).trim();return value.matches("[A-Za-z0-9_-]{2,24}")?value:"";}return "";}
 static String godotLocale(String code){return code.replace('-','_');}
 private String targetName(){for(String code:TranslationLanguage.CODES)if(godotLocale(code).equals(targetLocale))return TranslationLanguage.label(code);return targetLocale;}
 private void chooseSource(){
  if(catalog==null){toast("Hãy trích xuất PO/POT trước.");return;}
  String[] choices={"msgid · Văn bản gốc","msgstr · "+(declaredLocale(catalog).isEmpty()?"Ngôn ngữ có sẵn":declaredLocale(catalog))};
  new AlertDialog.Builder(this).setTitle("Nguồn văn bản").setSingleChoiceItems(choices,localized?1:0,(d,w)->{d.dismiss();boolean wanted=w==1;if(wanted!=localized)discardThen(()->{localized=wanted;translations.clear();refreshRows();});}).setNegativeButton("Hủy",null).show();
 }
 private void chooseTarget(){
  String[] all=Arrays.copyOf(TranslationLanguage.choices(false),TranslationLanguage.CODES.length+1);all[all.length-1]="Locale khác…";int selected=all.length-1;
  for(int i=0;i<TranslationLanguage.CODES.length;i++)if(godotLocale(TranslationLanguage.CODES[i]).equals(targetLocale))selected=i;
  new AlertDialog.Builder(this).setTitle("Ngôn ngữ đích").setSingleChoiceItems(all,selected,(d,w)->{
   d.dismiss();if(w<TranslationLanguage.CODES.length)applyTarget(godotLocale(TranslationLanguage.selected(w,false)));
   else{EditText value=field("Ví dụ: vi, en_US, zh_Hant");value.setSingleLine(true);value.setText(targetLocale);
    AlertDialog custom=new AlertDialog.Builder(this).setTitle("Locale đích PO").setView(value).setNegativeButton("Hủy",null).setPositiveButton("Chọn",null).create();
    custom.setOnShowListener(v->custom.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(x->{String locale=value.getText().toString().trim();if(!GodotPo.validLocale(locale)){value.setError("Mã locale không hợp lệ.");return;}custom.dismiss();applyTarget(locale);}));custom.show();
   }
  }).setNegativeButton("Hủy",null).show();
 }
 private void applyTarget(String locale){if(!targetLocale.equals(locale))discardThen(()->{targetLocale=locale;translations.clear();render();});}
 private void discardThen(Runnable action){
  if(translations.isEmpty()){action.run();return;}
  new AlertDialog.Builder(this).setTitle("Thay đổi lựa chọn?").setMessage("Các chỉnh sửa trong màn hình hiện tại sẽ mất. Hãy xuất từ điển trước nếu muốn giữ.").setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->action.run()).show();
 }
 private void pick(int request){
  Intent i=new Intent(request==OPEN_PO||request==OPEN_DICT?Intent.ACTION_OPEN_DOCUMENT:Intent.ACTION_CREATE_DOCUMENT);
  i.addCategory(Intent.CATEGORY_OPENABLE);i.setType(request==SAVE_DICT?"application/json":"*/*");
  if(request==SAVE_PO)i.putExtra(Intent.EXTRA_TITLE,"yuri-"+targetLocale+".po");
  if(request==SAVE_DICT)i.putExtra(Intent.EXTRA_TITLE,"yuri-godot-"+targetLocale+"-dictionary.json");
  try{startActivityForResult(i,request);}catch(Exception e){pendingText=null;toast("Không mở được bộ chọn tệp.");}
 }
 void applyCatalog(GodotPo.Catalog selected,Uri uri){catalog=selected;original=uri;dictionaryUri=null;localized=false;translations.clear();refreshRows();}
 private void refreshRows(){rows=catalog==null?Collections.emptyMap():catalog.eligible(localized);offset=0;render();}
 private void enable(TextView button,boolean enabled){button.setEnabled(enabled);button.setAlpha(enabled?1f:.55f);}
 private void render(){
  if(results==null||isDestroyed())return;
  mode.setText(sourceName()+" ▾");targetButton.setText(targetName()+" ▾");
  int total=rows.size(),done=translations.size();
  status.setText(catalog==null?"Chưa trích xuất văn bản.":done+" / "+total+" mục đã dịch · "+String.format(Locale.US,"%.1f%%",WorkshopPage.percent(done,total,0))+" · "+(catalog.entries.size()-total)+" mục bỏ qua");
  progress.setIndeterminate(busy);progress.setProgress(total==0?0:Math.min(10000,done*10000/total));
  enable(importButton,catalog!=null&&!busy);enable(exportDictionaryButton,catalog!=null&&!busy);enable(exportPoButton,done>0&&!busy);enable(mode,catalog!=null&&!busy);
  results.removeAllViews();
  String q=query.getText().toString().toLowerCase(Locale.ROOT);int matched=0;ArrayList<String> shown=new ArrayList<>();
  for(String key:rows.keySet()){
   String value=translations.getOrDefault(key,"");if(missingOnly&&!value.isEmpty())continue;
   if(!q.isEmpty()&&!key.toLowerCase(Locale.ROOT).contains(q)&&!value.toLowerCase(Locale.ROOT).contains(q))continue;
   int ordinal=matched++;if(ordinal>=offset&&shown.size()<PAGE_SIZE)shown.add(key);
  }
  if(offset>=matched&&offset>0){offset=matched==0?0:((matched-1)/PAGE_SIZE)*PAGE_SIZE;render();return;}
  for(String key:shown){
   String value=translations.getOrDefault(key,"");LinearLayout card=ui.panel();card.setPadding(dp(10),dp(9),dp(10),dp(9));
   LinearLayout h=ui.row();h.addView(ui.badge(value.isEmpty()?"Chưa dịch":"Đã dịch",value.isEmpty()?ui.muted:ui.green));TextView edit=ui.label("Sửa",13,ui.text,true);edit.setGravity(Gravity.END);edit.setPadding(dp(10),dp(6),dp(5),dp(6));h.addView(edit,new LinearLayout.LayoutParams(0,-2,1));edit.setOnClickListener(v->{if(!busy)edit(key);});card.addView(h);
   TextView source=ui.label(key,13,ui.muted,false);source.setMaxLines(4);source.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.add(card,source,5);
   if(!value.isEmpty()){TextView translated=ui.label(value,14,ui.text,true);translated.setMaxLines(4);translated.setEllipsize(android.text.TextUtils.TruncateAt.END);ui.add(card,translated,5);}
   card.setOnClickListener(v->{if(!busy)edit(key);});ui.add(results,card,6);
  }
  if(shown.isEmpty())ui.add(results,ui.label(catalog==null?"Chọn tệp PO/POT để bắt đầu.":"Không có mục phù hợp.",13,ui.muted,false),5);
  pageTitle.setText(matched==0?"Trang 0 / 0":"Trang "+(offset/PAGE_SIZE+1)+" / "+((matched+PAGE_SIZE-1)/PAGE_SIZE));
  enable(previous,offset>0&&!busy);enable(next,offset+shown.size()<matched&&!busy);
 }
 private void edit(String key){
  EditText input=field("Nhập bản dịch");input.setMinLines(3);input.setText(translations.getOrDefault(key,""));input.setHint("Nhập bản dịch");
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
  if(busy)return;busy=true;render();status.setText("Đang xử lý tệp…");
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
  final String locale=targetLocale;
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
    return ()->applyCatalog(selected,uri);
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
 @Override protected void onDestroy(){filterHandler.removeCallbacks(filterRefresh);if(worker!=null)worker.interrupt();super.onDestroy();}
}
