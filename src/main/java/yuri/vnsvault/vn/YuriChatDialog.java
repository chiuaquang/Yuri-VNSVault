package yuri.vnsvault.vn;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.text.method.PasswordTransformationMethod;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.util.*;

/** Explicit, bounded chat session. Nothing is uploaded on launch; no game file or save is opened automatically. */
final class YuriChatDialog {
 interface Cheat {void apply(YuriChatProtocol.Reply r,java.util.function.Consumer<String> receipt);void snapshot(java.util.function.Consumer<String> result);}
 interface Picker {void open(YuriChatDialog dialog);}
 private final Activity activity;private final Game game;private final Cheat cheat;private final Picker picker;
 private final YuriUi ui;private final JSONArray history=new JSONArray();
 private Dialog dialog;private ScrollView transcript;private LinearLayout messages;private TextView status;private Runnable onClosed;private EditText request,context;private Spinner mode;private Button send;private volatile YuriChatClient client;private volatile boolean dismissed;
 private YuriChatDialog(Activity a,Game g,Cheat cheat,Picker picker){activity=a;game=g;this.cheat=cheat;this.picker=picker;ui=new YuriUi(a);}
 static YuriChatDialog show(Activity a,Game g,Cheat cheat,Picker picker){YuriChatDialog chat=new YuriChatDialog(a,g,cheat,picker);chat.open();return chat;}
 void closeWith(Runnable r){onClosed=r;}
 static void settings(Activity a){
  YuriUi ui=new YuriUi(a);LinearLayout l=new LinearLayout(a);l.setOrientation(1);l.setPadding(ui.dp(18),ui.dp(8),ui.dp(18),ui.dp(8));
  CheckBox own=new CheckBox(a);own.setText("Dùng Yuri DeepSeek Free");own.setChecked(YuriChatClient.separate(a));l.addView(own);
  ModelSettings.Profile p;try{p=ModelSettings.get(a,YuriChatClient.PROFILE);}catch(Exception e){p=new ModelSettings.Profile("https://api.meoai.top/v1","",Collections.emptyList());}
  EditText ep=new EditText(a);ep.setHint("Endpoint https://…/v1");ep.setSingleLine();ep.setText(p.endpoint.equals("https://api.openai.com/v1")&&p.keys.isEmpty()?"https://api.meoai.top/v1":p.endpoint);l.addView(ep);
  EditText model=new EditText(a);model.setHint("Tên model");model.setSingleLine();model.setText(p.endpoint.equals("https://api.openai.com/v1")&&p.keys.isEmpty()?"deepseek/deepseek-v4.1-flash-1214-jb":p.model.isEmpty()?"deepseek/deepseek-v4.1-flash-1214-jb":p.model);model.setEnabled(false);l.addView(model);
  EditText key=new EditText(a);key.setHint("API key mới, mỗi dòng một key (để trống giữ nguyên)");key.setTransformationMethod(PasswordTransformationMethod.getInstance());l.addView(key);
  CheckBox clear=new CheckBox(a);clear.setText("Xóa key riêng đã lưu");l.addView(clear);
  TextView note=new TextView(a);note.setText("Nếu tắt API riêng, dùng cấu hình AI / LLM trong Models. API riêng có thể dùng máy chủ miễn phí không cần key; không nhúng key của nhà phát triển vào APK.");l.addView(note);
  AlertDialog d=new AlertDialog.Builder(a).setTitle("Cấu hình Yuri AI").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
  d.show();d.getButton(-1).setOnClickListener(v->{try{if(own.isChecked()){if(model.getText().toString().trim().isEmpty())throw new IllegalArgumentException("Nhập tên model");ModelSettings.save(a,YuriChatClient.PROFILE,ep.getText().toString().trim(),model.getText().toString(),key.getText().toString(),clear.isChecked());}a.getSharedPreferences(YuriChatClient.PREF,0).edit().putBoolean("yuri-chat.separate",own.isChecked()).apply();d.dismiss();}catch(Exception e){Toast.makeText(a,"Không lưu được. Kiểm tra endpoint, model và API key.",Toast.LENGTH_LONG).show();}});
 }
 private int dp(int n){return (int)(n*activity.getResources().getDisplayMetrics().density+.5f);}
 private void open(){
  LinearLayout box=new LinearLayout(activity);box.setOrientation(1);box.setPadding(dp(16),dp(8),dp(16),dp(8));
  box.setBackground(ui.shape(ui.dark?0xff1e2024:0xfff6f7fa,18,false));
  LinearLayout header=new LinearLayout(activity);header.setGravity(Gravity.CENTER_VERTICAL);ImageView avatar=new ImageView(activity);avatar.setImageResource(R.drawable.yuri_brand);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackground(ui.shape(ui.fill,30,false));avatar.setClipToOutline(true);header.addView(avatar,new LinearLayout.LayoutParams(dp(44),dp(44)));
  LinearLayout title=new LinearLayout(activity);title.setOrientation(1);title.setPadding(dp(10),0,0,0);TextView name=ui.label("Yuri",19,ui.text,true),sub=ui.label(game==null?"Trợ lý AI":Game.engineDisplay(game.engine)+" · Trợ lý AI",12,0xff38a169,false);title.addView(name);title.addView(sub);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  header.addView(ui.iconButton("gear","Cấu hình API",()->settings(activity),false));header.addView(ui.iconButton("close","Đóng chat",()->dialog.dismiss(),false));box.addView(header);
  mode=new Spinner(activity);String[] choices=game==null?new String[]{"Hỏi Yuri"}:cheat==null?new String[]{"Hỏi Yuri","Ngữ cảnh / xưng hô"}:new String[]{"Hỏi Yuri","Ngữ cảnh / xưng hô","Cheat (offline)"};mode.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,choices));box.addView(mode);
  transcript=new ScrollView(activity);transcript.setFillViewport(false);messages=new LinearLayout(activity);messages.setOrientation(1);transcript.addView(messages);box.addView(transcript,new LinearLayout.LayoutParams(-1,dp(activity.getResources().getConfiguration().screenHeightDp>=600?260:120)));append("Yuri","Xin chào! Bạn cần mình hỗ trợ gì?");
  context=new EditText(activity);context.setHint("Ngữ cảnh tùy chọn: dán lời thoại hoặc chọn tệp văn bản");context.setMaxLines(2);box.addView(context);
  if(picker!=null){Button file=new Button(activity);file.setText("Chọn tệp UTF-8 để lấy ngữ cảnh");file.setOnClickListener(v->picker.open(this));box.addView(file);}
  request=new EditText(activity);request.setHint("Nhắn cho Yuri…");request.setMaxLines(3);box.addView(request);
  status=new TextView(activity);box.addView(status);
  LinearLayout controls=new LinearLayout(activity);send=new Button(activity);send.setText("Gửi");send.setOnClickListener(v->send());controls.addView(send,new LinearLayout.LayoutParams(0,-2,1));box.addView(controls);
  ScrollView outer=new ScrollView(activity);outer.setFillViewport(false);outer.addView(box);dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setContentView(outer);dialog.setOnDismissListener(v->{dismissed=true;YuriChatClient c=client;if(c!=null)c.close();if(onClosed!=null)onClosed.run();});dialog.show();Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);window.setLayout(dp(Math.min(activity.getResources().getConfiguration().screenWidthDp-24,560)),WindowManager.LayoutParams.WRAP_CONTENT);window.setGravity(Gravity.CENTER);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);}
 }
 void load(Uri uri){if(dismissed)return;status.setText("Đang đọc nội dung tệp…");new Thread(()->{try(InputStream in=activity.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Không mở được tệp");String text=YuriChatClient.read(in,64000);text=YuriChatProtocol.bounded(text,YuriChatProtocol.MAX_INPUT);if(text.indexOf('\0')>=0)throw new IOException("Không phải văn bản");final String result=text;activity.runOnUiThread(()->{if(!dismissed){context.setText(result);status.setText("Đã đọc; xem lại nội dung trước khi gửi. Tệp gốc không bị sửa.");}});}catch(Exception e){activity.runOnUiThread(()->{if(!dismissed)status.setText("Không đọc được tệp văn bản hoặc tệp quá lớn.");});}},"yuri-chat-document").start();}
 private String localRules(){if(game==null)return "";return activity.getSharedPreferences("translate_settings",0).getString(game.id+"-prompt","");}
 private void send(){
  final String question,selected,rules,chosen;
  try{question=YuriChatProtocol.bounded(request.getText().toString(),YuriChatProtocol.MAX_INPUT);if(question.isEmpty())return;chosen=mode.getSelectedItemPosition()==1?YuriChatProtocol.CONTEXT:mode.getSelectedItemPosition()==2||cheat!=null&&question.toLowerCase(java.util.Locale.ROOT).startsWith("cheat")?YuriChatProtocol.CHEAT:YuriChatProtocol.CHAT;selected=YuriChatProtocol.CHEAT.equals(chosen)?"":YuriChatProtocol.bounded(context.getText().toString(),YuriChatProtocol.MAX_INPUT);rules=YuriChatProtocol.CONTEXT.equals(chosen)?YuriChatProtocol.bounded(localRules(),YuriChatProtocol.MAX_RULES):"";}catch(Exception e){status.setText(e.getMessage());return;}
  final ModelSettings.Profile p;try{p=YuriChatClient.profile(activity);}catch(Exception e){status.setText("Không đọc được cấu hình AI. Kiểm tra API / Model.");return;}
  String note=YuriChatProtocol.CHEAT.equals(chosen)?" Kèm danh sách vật phẩm/trang bị, vàng và chỉ số được hỗ trợ của game để Yuri chọn đúng ID (không gửi save).":"";
  new AlertDialog.Builder(activity).setTitle("Gửi tới AI?").setMessage("Máy chủ: "+safeHost(p.endpoint)+"\nModel: "+p.model+"\nCâu hỏi và "+(selected.isEmpty()?"không có tệp đính kèm":"ngữ cảnh đã chọn ("+selected.length()+" ký tự)")+". "+(rules.isEmpty()?"":"Kèm quy tắc dịch của game. ")+"Có thể tính phí theo API."+note).setNegativeButton("Hủy",null).setPositiveButton("Gửi",(d,w)->{if(YuriChatProtocol.CHEAT.equals(chosen)&&cheat!=null){cheat.snapshot(catalog->{if(!dismissed){if(catalog==null||catalog.isEmpty())status.setText("Vào bản đồ và bật Trainer trước khi Cheat.");else start(chosen,question,catalog,rules,p);}});}else start(chosen,question,selected,rules,p);}).show();
 }
 private static String safeHost(String url){try{return new java.net.URL(url).getHost();}catch(Exception e){return "Endpoint chưa hợp lệ";}}
 private void start(String chosen,String question,String selected,String rules,ModelSettings.Profile profile){
  if(dismissed||client!=null)return;send.setEnabled(false);mode.setEnabled(false);request.setText("");append("Bạn",question);status.setText("Yuri đang trả lời…");YuriChatClient c=new YuriChatClient();client=c;
  // A different mode is a distinct trust boundary; no file/context history is sent to Cheat.
  JSONArray previous=YuriChatProtocol.CHAT.equals(chosen)?history:new JSONArray();
  new Thread(()->{try{
   ModelSettings.Profile current=YuriChatClient.profile(activity);if(!profile.endpoint.equals(current.endpoint)||!profile.model.equals(current.model)||!profile.keys.equals(current.keys))throw new IOException("Cấu hình AI đã đổi; xác nhận lại");
   YuriChatProtocol.Reply r=c.ask(activity,chosen,game==null?"":game.engine,rules,selected,previous,question,cheat!=null);
   activity.runOnUiThread(()->{if(dismissed)return;append("Yuri",r.text);if(YuriChatProtocol.CHAT.equals(chosen)){try{while(history.length()>=YuriChatProtocol.MAX_HISTORY)history.remove(0);history.put(new JSONObject().put("role","user").put("content",question));history.put(new JSONObject().put("role","assistant").put("content",r.text));}catch(Exception ignored){}}status.setText("Đã trả lời");if(!r.rules.isEmpty()&&game!=null)previewRules(r.rules,rules);else if(!r.action.equals("none")&&cheat!=null)previewCheat(r,selected);});
  }catch(Exception e){activity.runOnUiThread(()->{if(!dismissed)status.setText("Không nhận được câu trả lời. "+ProviderFailure.reason(e));});}finally{c.close();client=null;activity.runOnUiThread(()->{if(!dismissed){send.setEnabled(true);mode.setEnabled(true);}});}},"yuri-chat-request").start();
 }
 private void append(String who,String message){boolean mine="Bạn".equals(who);TextView bubble=ui.label(message,14,mine?0xffffffff:ui.text,false);bubble.setTextIsSelectable(true);bubble.setPadding(dp(12),dp(9),dp(12),dp(9));bubble.setMaxWidth(dp(Math.min(activity.getResources().getConfiguration().screenWidthDp-76,455)));bubble.setBackground(ui.shape(mine?0xff087ded:(ui.dark?0xff383a40:0xffe5e8ef),17,false));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,-2);lp.gravity=mine?Gravity.RIGHT:Gravity.LEFT;lp.topMargin=dp(6);messages.addView(bubble,lp);while(messages.getChildCount()>40)messages.removeViewAt(0);transcript.post(()->transcript.fullScroll(View.FOCUS_DOWN));}
 private void previewRules(String proposed,String original){EditText edit=new EditText(activity);edit.setText(proposed);edit.setMinLines(4);new AlertDialog.Builder(activity).setTitle("Áp dụng xưng hô cho game này?").setMessage("Yuri chỉ cập nhật quy tắc dịch riêng của game đang chọn. Nội dung gốc và bản dịch đã lưu không đổi; các lượt dịch mới dùng quy tắc này. Chạy lại game để session mới nhận cấu hình.").setView(edit).setNegativeButton("Hủy",null).setPositiveButton("Lưu quy tắc",(d,w)->{try{String value=YuriChatProtocol.bounded(edit.getText().toString(),YuriChatProtocol.MAX_RULES);if(value.isEmpty()||!localRules().equals(original))throw new IOException("Quy tắc đã đổi hoặc trống");if(!activity.getSharedPreferences("translate_settings",0).edit().putString(game.id+"-prompt",value).commit())throw new IOException("Không lưu được");status.setText("Đã lưu quy tắc riêng của game.");}catch(Exception e){status.setText("Không áp dụng: "+e.getMessage());}}).show();}
 private void previewCheat(YuriChatProtocol.Reply r,String catalog){String detail=YuriChatProtocol.preview(r);if(detail.isEmpty())return;if(r.itemId>0){try{String key=r.action.equals("add_weapon")?"weapons":r.action.equals("add_armor")?"armor":"items";JSONArray rows=new JSONObject(catalog).getJSONArray(key);String name=null;for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);if(row.getInt("id")==r.itemId){name=row.getString("name");break;}}if(name==null)throw new JSONException("Unknown ID");detail+=" · "+name;}catch(Exception e){status.setText("Yuri chưa xác định được đúng vật phẩm trong game; không áp dụng.");return;}}new AlertDialog.Builder(activity).setTitle("Xác nhận Cheat trong phiên chơi").setMessage(detail+"\nChỉ game offline. Thay đổi giá trị phiên hiện tại; nên lưu bản dự phòng. Không sửa mã nguồn hay tự ghi file save.").setNegativeButton("Hủy",null).setPositiveButton("Áp dụng",(d,w)->{if(!dismissed)cheat.apply(r,receipt->{if(!dismissed){append("Yuri",receipt);status.setText(receipt);}});}).show();}
}
