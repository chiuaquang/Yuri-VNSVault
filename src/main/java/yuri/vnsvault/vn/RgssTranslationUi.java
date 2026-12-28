package yuri.vnsvault.vn;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;
import yuri.vnsvault.shared.LiveChoices;

/** Invoked by the mkxp runtime through reflection. UI never waits for a provider request. */
public final class RgssTranslationUi {
 private static final Map<Activity,Controller> controllers=new WeakHashMap<>();
 public static void attach(Activity activity,File directory){if(activity==null||directory==null)return;detach(activity);Controller c=new Controller(activity,directory);synchronized(controllers){controllers.put(activity,c);}c.start();}
 public static void detach(Activity activity){Controller c;synchronized(controllers){c=controllers.remove(activity);}if(c!=null)c.close();}
 public static void detach(Activity activity,File directory){detach(activity);}
 public static void show(Activity activity,File directory){
  Controller c;synchronized(controllers){c=controllers.get(activity);}
  if(c==null){attach(activity,directory);synchronized(controllers){c=controllers.get(activity);}}
  if(c!=null)c.open();
 }
 /** Shared UI for the real in-game menu and Android view regression tests. */
 static AlertDialog showLayout(Activity a,Bundle current,java.util.function.Consumer<Bundle> apply){
  LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);int pad=(int)(16*a.getResources().getDisplayMetrics().density);panel.setPadding(pad,pad,pad,pad);
  ArrayList<String> ids=current.getStringArrayList("layoutFontIds"),labels=current.getStringArrayList("layoutFontLabels");
  if(ids==null||labels==null||ids.size()!=labels.size()||ids.isEmpty()){ids=new ArrayList<>();ids.add("");labels=new ArrayList<>();labels.add("Font gốc của game");}
  final ArrayList<String> fontIds=ids;
  TextView family=new TextView(a);family.setText("Font chữ game");panel.addView(family);
  Spinner choices=new Spinner(a);choices.setContentDescription("Font chữ game");
  ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);choices.setAdapter(adapter);choices.setSelection(Math.max(0,ids.indexOf(current.getString("fontId",""))));panel.addView(choices,new LinearLayout.LayoutParams(-1,-2));
  TextView note=new TextView(a);note.setText("Chỉ chọn font đã nạp vào engine. Font đã nhập khác cần mở lại game. Font/cỡ chữ áp dụng cả menu, lựa chọn và thoại do engine vẽ; chữ đã vẽ cần chuyển trang hoặc mở lại menu. Word Wrap áp dụng cho thoại đã dịch.");note.setTextSize(13);note.setPadding(0,pad/2,0,pad/2);panel.addView(note);
  int scale=Math.max(50,Math.min(100,current.getInt("fontPercent",92))),width=Math.max(50,Math.min(100,current.getInt("wrapPercent",100)));
  TextView sizeLabel=new TextView(a);sizeLabel.setText("Cỡ chữ game • "+scale+"%");panel.addView(sizeLabel);
  SeekBar size=new SeekBar(a);size.setContentDescription("Cỡ chữ game");size.setMax(50);size.setProgress(scale-50);panel.addView(size);
  size.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){sizeLabel.setText("Cỡ chữ game • "+(50+n)+"%");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  CheckBox wrap=new CheckBox(a);wrap.setText("Tự xuống dòng");wrap.setChecked(current.getBoolean("wordWrap",true));panel.addView(wrap);
  TextView widthLabel=new TextView(a);widthLabel.setText("Độ rộng xuống dòng • "+width+"%");panel.addView(widthLabel);
  SeekBar wrapWidth=new SeekBar(a);wrapWidth.setContentDescription("Độ rộng xuống dòng");wrapWidth.setMax(50);wrapWidth.setProgress(width-50);wrapWidth.setEnabled(wrap.isChecked());panel.addView(wrapWidth);
  wrap.setOnCheckedChangeListener((v,on)->wrapWidth.setEnabled(on));
  wrapWidth.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){public void onProgressChanged(SeekBar b,int n,boolean user){widthLabel.setText("Độ rộng xuống dòng • "+(50+n)+"%");}public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}});
  ScrollView sc=new ScrollView(a);sc.addView(panel);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Font & xuống dòng").setView(sc).setNegativeButton("Hủy",null).setPositiveButton("Áp dụng",(d,w)->{
   Bundle extras=new Bundle();extras.putString("fontId",fontIds.get(choices.getSelectedItemPosition()));extras.putInt("fontPercent",50+size.getProgress());extras.putBoolean("wordWrap",wrap.isChecked());extras.putInt("wrapPercent",50+wrapWidth.getProgress());apply.accept(extras);
  }).create();dialog.show();return dialog;
 }
 private static final class Controller {
  final Activity a;final String id;final Uri uri;
  final ScheduledExecutorService live=Executors.newSingleThreadScheduledExecutor(),control=Executors.newSingleThreadScheduledExecutor();
  volatile boolean closed=false;volatile String error="";volatile boolean preparing=false,pollPaused=false,menuOpen=false,liveMode=false;long nextPoll=0,lastModeCheck=0;int failures=0;
  AlertDialog dialog;TextView status;Bundle state;
  Controller(Activity activity,File dir){a=activity;id=dir.getName();uri=Uri.parse("content://"+a.getPackageName()+".rgssTranslation");}
  Bundle call(String method,Bundle extras){try{Bundle result=a.getContentResolver().call(uri,method,id,extras);return result==null?new Bundle():result;}catch(Exception e){Bundle b=new Bundle();b.putString("error","Không kết nối được dịch vụ Yuri");return b;}}
  void start(){live.scheduleWithFixedDelay(()->{
   if(closed)return;long now=android.os.SystemClock.elapsedRealtime();if(now<nextPoll)return;
   long checkInterval=liveMode?3000:1000;
   if(now-lastModeCheck>=checkInterval||lastModeCheck==0){
    lastModeCheck=now;Bundle m=call("mode",null);
    if(m.getBoolean("ok",false)){boolean enabled=m.getInt("mode")==2;if(!enabled){pollPaused=false;failures=0;}liveMode=enabled;}
   }
   if(!liveMode||pollPaused)return;
   Bundle b=call("poll",null);error=b.getString("error","");
   if(b.getBoolean("stopped",false)){
    pollPaused=true;
    // Do not open a blocking model-download dialog while starting/playing.
    // The existing status and explicit model menu allow manual retry/download.
    if(b.getBoolean("modelMissing",false))toast("ML Kit chưa có ngôn ngữ; vẫn dùng bản dịch đã lưu.");
    return;
   }
   // A local model occupied by background translation is a queue delay,
   // not a provider failure. Give the current dialogue another quick chance.
   if(b.getBoolean("busy",false)){nextPoll=now+(error.startsWith(LiveAutoLanguage.WAITING)?500:100);return;}
   // Transient IPC/network errors are retried, not permanently disabling the mode.
   if(!b.getBoolean("ok",false)||!error.isEmpty()){nextPoll=now+Math.min(30000,1000L<<Math.min(5,failures++));}
   else {failures=0;nextPoll=android.os.SystemClock.elapsedRealtime()+RgssLivePoll.idleDelay(b.getBoolean("current",false),b.getBoolean("work",false));}
  },40,40,TimeUnit.MILLISECONDS);control.scheduleWithFixedDelay(()->{if(!closed&&menuOpen)refresh();},1000,1500,TimeUnit.MILLISECONDS);}
  void close(){closed=true;live.shutdownNow();control.shutdownNow();a.runOnUiThread(()->{if(dialog!=null)dialog.dismiss();});new Thread(()->call("detach",null),"rgss-detach").start();}
  void toast(String text){a.runOnUiThread(()->{if(!closed&&!a.isFinishing())Toast.makeText(a,text,Toast.LENGTH_SHORT).show();});}
  void submit(String method,Bundle extras,Runnable after){if(closed)return;try{control.execute(()->{Bundle b=call(method,extras);if(!b.getBoolean("ok",false)){toast(b.getString("error","Không thực hiện được"));}else{error="";if("settings".equals(method)){pollPaused=false;liveMode=b.getInt("mode")==2;failures=0;nextPoll=0;}state=b;if(after!=null)a.runOnUiThread(after);}refresh();});}catch(RejectedExecutionException ignored){}}
  void refresh(){Bundle b=call("state",null);if(b.getBoolean("ok",false)){state=b;liveMode=b.getInt("mode")==2;}else error=b.getString("error",error);a.runOnUiThread(()->updateText());}
  void updateText(){if(status==null||closed)return;Bundle b=state;if(b==null){status.setText("Đang kết nối…"+(error.isEmpty()?"":"\n"+error));return;}int mode=b.getInt("mode");String label=mode==0?"Đã tắt":mode==1?"Chỉ dùng bản dịch có sẵn":"Dịch trực tiếp";String msg=label+" • "+LiveChoices.label(b.getString("choice","mlkit"))+"\n"+TranslationLanguage.label(b.getString("source","auto"))+" → "+TranslationLanguage.label(b.getString("target","vi"))+"\n"+(preparing?"Đang trích xuất toàn bộ game…":b.getString("progress",""));String e=error.isEmpty()?b.getString("error",""):error;if(b.getInt("currentCount")>0)msg+="\nCâu thoại đang hiển thị: "+b.getInt("currentCount")+" đoạn";String model=b.getString("modelStatus","");if(!model.isEmpty())msg+="\n"+model;if(!e.isEmpty())msg+="\n"+e;status.setText(msg);}
  void open(){if(closed||a.isFinishing())return;if(dialog!=null&&dialog.isShowing())return;
   LinearLayout panel=new LinearLayout(a);panel.setOrientation(LinearLayout.VERTICAL);int pad=(int)(16*a.getResources().getDisplayMetrics().density);panel.setPadding(pad,pad,pad,pad);
   status=new TextView(a);status.setTextSize(14);status.setPadding(0,0,0,pad/2);panel.addView(status);
   button(panel,"Chế độ dịch / chọn model",this::settings);
   button(panel,"Font / cỡ chữ / xuống dòng",this::layout);
   button(panel,"Dịch tự động toàn bộ game",this::auto);
   button(panel,"Tạm dừng / tiếp tục dịch",()->submit("autoToggle",null,null));
   button(panel,"Dừng dịch tự động",()->submit("autoStop",null,null));
   button(panel,"Chỉnh sửa câu vừa hiện",this::recent);
   button(panel,"Xưởng Việt hóa • nhập/xuất/chia sẻ",this::workshop);
   ScrollView sc=new ScrollView(a);sc.addView(panel);dialog=new AlertDialog.Builder(a).setTitle("Yuri • Việt hóa RPG Maker").setView(sc).setNegativeButton("Quay lại game",null).create();dialog.setOnDismissListener(d->{menuOpen=false;dialog=null;status=null;});dialog.show();menuOpen=true;updateText();control.execute(this::refresh);
  }
  void button(LinearLayout p,String label,Runnable action){Button b=new Button(a);b.setAllCaps(false);b.setText(label);p.addView(b,new LinearLayout.LayoutParams(-1,-2));b.setOnClickListener(v->action.run());}
  void layout(){
   Bundle current=state;
   if(current==null||!current.getBoolean("layoutReady")){toast("Chờ game nạp cấu hình chữ; nếu đã đổi ngôn ngữ, hãy mở lại game.");return;}
   showLayout(a,current,extras->submit("layout",extras,()->toast("Đã lưu. Áp dụng cho chữ khi game vẽ lại; chuyển trang hoặc mở lại menu nếu cần.")));
  }
  void settings(){Bundle current=state;if(current==null){toast("Đợi kết nối");return;}int[] selected={current.getInt("mode")};String[] modes={"Tắt dịch","Chỉ bản dịch đã nhập","Dịch trực tiếp"};
   new AlertDialog.Builder(a).setTitle("Chế độ dịch").setSingleChoiceItems(modes,selected[0],(d,w)->selected[0]=w).setNegativeButton("Hủy",null).setPositiveButton("Tiếp",(d,w)->{
    if(selected[0]!=2){set(selected[0],current.getString("choice","mlkit"));return;}
    new AlertDialog.Builder(a).setTitle("Chọn dịch vụ dịch").setSingleChoiceItems(LiveChoices.LABELS,LiveChoices.index(current.getString("choice","mlkit")),(choose,k)->{choose.dismiss();String id=LiveChoices.IDS[k];consent(id,()->set(2,id));}).setNegativeButton("Hủy",null).show();
   }).show();
  }
  void consent(String choice,Runnable done){if(!LiveChoices.online(choice)){done.run();return;}new AlertDialog.Builder(a).setTitle("Dịch trực tuyến").setMessage("Khi dịch bằng "+LiveChoices.label(choice)+", Yuri gửi văn bản cần dịch đến dịch vụ đã chọn. API có thể tính phí hoặc giới hạn. Không gửi save hay file game.").setNegativeButton("Hủy",null).setPositiveButton("Đồng ý",(d,w)->done.run()).show();}
  void set(int mode,String choice){
   Bundle extras=new Bundle();extras.putInt("mode",mode);extras.putString("choice",choice);
   Runnable save=()->submit("settings",extras,null);Bundle b=state;
   if(mode==2&&b!=null)OfflineReadinessUi.ensure(a,choice,b.getString("source","auto"),b.getString("target","vi"),save);else save.run();
  }
  void auto(){Bundle b=state;if(b==null){toast("Đợi kết nối");return;}if(preparing||b.getBoolean("auto")){toast("Đang có tác vụ");return;}String choice=b.getString("choice","mlkit");new AlertDialog.Builder(a).setTitle("Tự động dịch hết game").setMessage("Yuri sẽ trích xuất lời thoại và dữ liệu hỗ trợ, sau đó dịch các câu chưa có bằng "+LiveChoices.label(choice)+". Có thể tiếp tục chơi; tiến độ được lưu. Phần văn bản động chưa xuất hiện có thể cần dịch trực tiếp.").setNegativeButton("Hủy",null).setPositiveButton("Bắt đầu",(d,w)->consent(choice,()->OfflineReadinessUi.ensure(a,choice,b.getString("source","auto"),b.getString("target","vi"),()->{
     preparing=true;updateText();new Thread(()->{Bundle result=call("autoStart",null);preparing=false;if(!result.getBoolean("ok",false))toast(result.getString("error","Không bắt đầu được"));else state=result;a.runOnUiThread(this::updateText);},"rgss-auto-start").start();
   }))).show();}
  void recent(){Bundle b=state;ArrayList<String> rows=b==null?null:b.getStringArrayList("recent");if(rows==null||rows.isEmpty()){toast("Chưa ghi nhận câu nào. Hãy bật dịch rồi tiếp tục chơi.");return;}
   String[] labels=new String[rows.size()];for(int i=0;i<labels.length;i++){String t=rows.get(i);labels[i]=t.length()>160?t.substring(0,157)+"…":t;}
   new AlertDialog.Builder(a).setTitle("Chọn câu gốc vừa xuất hiện").setItems(labels,(d,i)->{String original=rows.get(i);Bundle x=new Bundle();x.putString("text",original);control.execute(()->{Bundle r=call("lookup",x);if(!r.getBoolean("ok",false)){toast(r.getString("error","Không đọc được"));return;}a.runOnUiThread(()->edit(original,r.getString("translation","")));});}).setNegativeButton("Đóng",null).show();}
  void edit(String original,String translation){if(closed||a.isFinishing())return;EditText input=new EditText(a);input.setMinLines(3);input.setText(translation);input.setHint("Nhập bản dịch, giữ nguyên mã game");new AlertDialog.Builder(a).setTitle("Sửa bản dịch").setMessage(original.length()>900?original.substring(0,900)+"…":original).setView(input).setNegativeButton("Hủy",null).setPositiveButton("Lưu",(d,w)->{Bundle x=new Bundle();x.putString("text",original);x.putString("translation",input.getText().toString());submit("edit",x,()->toast("Đã lưu; cập nhật khi câu được vẽ lại."));}).show();}
  void workshop(){Bundle b=state;if(b==null){toast("Đợi kết nối");return;}try{Intent i=new Intent().setClassName(a,a.getPackageName()+".TranslatorActivity").putExtra("game",b.getString("game"));a.startActivity(i);}catch(Exception e){toast("Không mở được Xưởng Việt hóa");}}
 }
}
