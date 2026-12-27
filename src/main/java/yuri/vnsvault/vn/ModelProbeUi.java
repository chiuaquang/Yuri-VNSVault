package yuri.vnsvault.vn;

import android.app.*;
import android.os.*;
import android.text.InputFilter;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.util.*;
import yuri.vnsvault.shared.LiveChoices;

/** Accessible Settings dialog: explicit choice, actual output, wall-clock duration and cancel. */
final class ModelProbeUi {
 private ModelProbeUi(){}
 static void show(Activity a,String choice){
  YuriUi ui=new YuriUi(a);
  LinearLayout form=ui.col();int padding=ui.dp(18);form.setPadding(padding,ui.dp(8),padding,ui.dp(12));
  ui.add(form,ui.label("Kiểm tra bằng dịch vụ thật",16,ui.text,true),0);
  ui.add(form,ui.label("Không thay đổi game, từ điển hay model mặc định. Kết quả chỉ xuất hiện trong cửa sổ này.",12,ui.muted,false),4);
  ui.add(form,ui.label("Model / dịch vụ",13,ui.text,true),12);
  Spinner models=spinner(a,LiveChoices.LABELS,LiveChoices.index(choice));ui.add(form,models,2);
  TextView desc=ui.label("",12,ui.muted,false);ui.add(form,desc,4);
  ui.add(form,ui.label("Ngôn ngữ gốc",13,ui.text,true),12);
  Spinner from=spinner(a,TranslationLanguage.LABELS,TranslationLanguage.index("en",false));ui.add(form,from,2);
  ui.add(form,ui.label("Ngôn ngữ đích",13,ui.text,true),8);
  Spinner to=spinner(a,TranslationLanguage.LABELS,TranslationLanguage.index("vi",false));ui.add(form,to,2);
  ui.add(form,ui.label("Văn bản cần dịch",13,ui.text,true),10);
  EditText sample=new EditText(a);sample.setTextColor(ui.text);sample.setText(ModelProbe.SAMPLE);sample.setTextSize(15);sample.setMinLines(2);sample.setMaxLines(6);sample.setGravity(Gravity.TOP|Gravity.START);sample.setFilters(new InputFilter[]{new InputFilter.LengthFilter(ModelProbe.MAX_TEXT)});sample.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_MULTI_LINE|InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);ui.add(form,sample,2);
  ProgressBar busy=new ProgressBar(a,null,android.R.attr.progressBarStyleHorizontal);busy.setIndeterminate(true);busy.setVisibility(View.GONE);ui.add(form,busy,8);
  TextView status=ui.label("Chưa kiểm tra",13,ui.muted,true);ui.add(form,status,8);
  TextView duration=ui.label("",12,ui.muted,false);ui.add(form,duration,3);
  ui.add(form,ui.label("Kết quả thực tế",13,ui.text,true),10);
  TextView output=ui.label("Chưa có bản dịch",15,ui.muted,false);output.setTextIsSelectable(true);output.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(10));output.setBackground(ui.shape(ui.fill,10,true));ui.add(form,output,5);
  ScrollView scroll=new ScrollView(a);scroll.setFillViewport(false);scroll.addView(form);
  AlertDialog dialog=new AlertDialog.Builder(a).setTitle("Dịch thử / Kiểm tra model").setView(scroll).setNegativeButton("Đóng",null).setPositiveButton("Dịch thử",null).create();
  final ModelProbe[] active={null};final long[] started={0L};Handler timer=new Handler(Looper.getMainLooper());
  Runnable tick=new Runnable(){public void run(){if(active[0]==null||!dialog.isShowing())return;duration.setText(String.format(Locale.US,"Đang chạy %.1f giây",(SystemClock.elapsedRealtime()-started[0])/1000.0));timer.postDelayed(this,250);}};
  Runnable refresh=()->{String id=LiveChoices.IDS[models.getSelectedItemPosition()];String message=ModelProbe.methodDescription(id);if("ai".equals(id))try{ModelSettings.Profile p=ModelSettings.get(a,"ai");message+="\nModel đã lưu: "+p.model+" • "+p.keys.size()+" API key";}catch(Exception ignored){message+="\nChưa đọc được cấu hình đã lưu.";}desc.setText(message);};
  models.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){
   public void onItemSelected(AdapterView<?> parent,View view,int position,long id){refresh.run();}
   public void onNothingSelected(AdapterView<?> parent){}
  });
  dialog.setOnDismissListener(d->{timer.removeCallbacksAndMessages(null);if(active[0]!=null){active[0].cancel();active[0]=null;}});
  dialog.show();refresh.run();
  dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
   if(active[0]==null){dialog.dismiss();return;}
   status.setText("Đang hủy kiểm tra…");active[0].cancel();dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(false);
  });
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{
   if(active[0]!=null)return;
   String id=LiveChoices.IDS[models.getSelectedItemPosition()],source=TranslationLanguage.CODES[from.getSelectedItemPosition()],target=TranslationLanguage.CODES[to.getSelectedItemPosition()],text=sample.getText().toString().trim();
   try{ModelProbe.validate(id,source,target,text);}catch(ProviderFailure e){status.setTextColor(ui.red);status.setText(e.getMessage());output.setText("Chưa có bản dịch");output.setTextColor(ui.muted);duration.setText("");return;}
   OfflineReadinessUi.ensure(a,id,source,target,()->{if(active[0]!=null||!dialog.isShowing())return;
   ModelProbe probe=new ModelProbe(a,id,source,target,text);active[0]=probe;started[0]=SystemClock.elapsedRealtime();models.setEnabled(false);from.setEnabled(false);to.setEnabled(false);sample.setEnabled(false);busy.setVisibility(View.VISIBLE);
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(false);dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Hủy");status.setTextColor(ui.muted);status.setText("Đang dịch bằng "+LiveChoices.label(id)+"…");output.setTextColor(ui.muted);output.setText("Đang chờ bản dịch thực tế…");timer.post(tick);
   probe.start(result->a.runOnUiThread(()->{
    if(active[0]!=probe||!dialog.isShowing()||a.isFinishing()||a.isDestroyed())return;
    active[0]=null;timer.removeCallbacks(tick);busy.setVisibility(View.GONE);models.setEnabled(true);from.setEnabled(true);to.setEnabled(true);sample.setEnabled(true);
    dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setEnabled(true);dialog.getButton(AlertDialog.BUTTON_NEGATIVE).setText("Đóng");dialog.getButton(AlertDialog.BUTTON_POSITIVE).setEnabled(true);
    boolean canceled=probe.cancelled();status.setTextColor(canceled?ui.muted:result.translated?ui.green:ui.red);status.setText(canceled?"Đã hủy kiểm tra.":result.message);duration.setText(String.format(Locale.US,"Tổng thời gian: %.2f giây (gồm nạp model/kết nối)",result.millis/1000.0));output.setTextColor(canceled||result.text.isEmpty()?ui.muted:ui.text);output.setText(canceled||result.text.isEmpty()?"Không có bản dịch":result.text);
   }));
   });
  });
 }
 private static Spinner spinner(Activity a,String[] labels,int selected){
  Spinner spinner=new Spinner(a,Spinner.MODE_DROPDOWN);ArrayAdapter<String> adapter=new ArrayAdapter<>(a,android.R.layout.simple_spinner_item,labels);adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);spinner.setAdapter(adapter);spinner.setSelection(selected);return spinner;
 }
}
