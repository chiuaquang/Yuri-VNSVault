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
 private Dialog dialog;private ScrollView transcript;private LinearLayout messages,replyBar,contextBar;private TextView status,replyLabel,contextLabel;private String replyQuote="";private ModelSettings.Profile consentedProfile;private Runnable onClosed;private EditText request,context;private Spinner mode;private Button send;private volatile YuriChatClient client;private volatile boolean dismissed;
 private YuriChatDialog(Activity a,Game g,Cheat cheat,Picker picker){activity=a;game=g;this.cheat=cheat;this.picker=picker;ui=new YuriUi(a);}
 static YuriChatDialog show(Activity a,Game g,Cheat cheat,Picker picker){YuriChatDialog chat=new YuriChatDialog(a,g,cheat,picker);chat.open();return chat;}
 void closeWith(Runnable r){onClosed=r;}
 static void settings(Activity a){
  YuriUi ui=new YuriUi(a);LinearLayout l=new LinearLayout(a);l.setOrientation(1);l.setPadding(ui.dp(18),ui.dp(8),ui.dp(18),ui.dp(8));
  CheckBox own=new CheckBox(a);own.setText("Dùng Yuri DeepSeek Free");own.setChecked(YuriChatClient.separate(a));l.addView(own);
  ModelSettings.Profile p;try{p=ModelSettings.get(a,YuriChatClient.PROFILE);}catch(Exception e){p=new ModelSettings.Profile(ModelSettings.defaultEndpoint("yuri-free"),"",Collections.emptyList());}
  EditText ep=new EditText(a);ep.setHint("Endpoint https://…/v1");ep.setSingleLine();ep.setText(p.endpoint.equals("https://api.openai.com/v1")&&p.keys.isEmpty()?ModelSettings.defaultEndpoint("yuri-free"):p.endpoint);l.addView(ep);
  EditText model=new EditText(a);model.setHint("Tên model");model.setSingleLine();model.setText(p.endpoint.equals("https://api.openai.com/v1")&&p.keys.isEmpty()?"deepseek/deepseek-v4.1-flash-1214-jb":p.model.isEmpty()?"deepseek/deepseek-v4.1-flash-1214-jb":p.model);model.setEnabled(false);l.addView(model);
  EditText key=new EditText(a);key.setHint("Key riêng tùy chọn · không cần key cho Yuri Free");key.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD);key.setTransformationMethod(PasswordTransformationMethod.getInstance());l.addView(key);
  CheckBox clear=new CheckBox(a);clear.setText("Xóa key riêng đã lưu");l.addView(clear);
  TextView note=new TextView(a);note.setText("Yuri DeepSeek Free dùng relay mặc định và không cần nhập key. Máy chủ có giới hạn lượt sử dụng. Nếu chọn API riêng, key được lưu mã hóa; không tự đổi model.");l.addView(note);
  AlertDialog d=new AlertDialog.Builder(a).setTitle("Cấu hình Yuri AI").setView(l).setNegativeButton("Hủy",null).setPositiveButton("Lưu",null).create();
  d.show();d.getButton(-1).setOnClickListener(v->{try{if(own.isChecked()){if(model.getText().toString().trim().isEmpty())throw new IllegalArgumentException("Nhập tên model");ModelSettings.save(a,YuriChatClient.PROFILE,ep.getText().toString().trim(),model.getText().toString(),key.getText().toString(),clear.isChecked());}a.getSharedPreferences(YuriChatClient.PREF,0).edit().putBoolean("yuri-chat.separate",own.isChecked()).apply();d.dismiss();}catch(Exception e){Toast.makeText(a,"Không lưu được. Kiểm tra endpoint, model và API key.",Toast.LENGTH_LONG).show();}});
 }
 private int dp(int n){return (int)(n*activity.getResources().getDisplayMetrics().density+.5f);}
 private void open(){
  LinearLayout box=new LinearLayout(activity);box.setOrientation(1);box.setPadding(dp(10),dp(10),dp(10),dp(8));box.setBackground(ui.shape(ui.dark?0xff1b1d22:0xfff7f8fb,22,false));
  LinearLayout header=new LinearLayout(activity);header.setGravity(Gravity.CENTER_VERTICAL);header.setPadding(dp(7),dp(3),dp(7),dp(9));
  ImageView avatar=new ImageView(activity);avatar.setImageResource(R.drawable.yuri_brand);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackground(ui.shape(ui.fill,30,false));avatar.setClipToOutline(true);header.addView(avatar,new LinearLayout.LayoutParams(dp(42),dp(42)));
  LinearLayout title=new LinearLayout(activity);title.setOrientation(1);title.setPadding(dp(10),0,0,0);
  title.addView(ui.label("Yuri",18,ui.text,true));TextView subtitle=ui.label(game==null?"Trợ lý AI · DeepSeek Free":game.title+" · "+game.engine,11,0xff38a169,false);subtitle.setSingleLine(true);subtitle.setEllipsize(android.text.TextUtils.TruncateAt.END);title.addView(subtitle);header.addView(title,new LinearLayout.LayoutParams(0,-2,1));
  header.addView(ui.iconButton("gear","Cấu hình AI",()->settings(activity),false));header.addView(ui.iconButton("close","Đóng chat",()->dialog.dismiss(),false));box.addView(header);
  mode=new Spinner(activity);String[] choices=game==null?new String[]{"Hỏi Yuri"}:cheat==null?new String[]{"Tự động · Hỏi Yuri","Ngữ cảnh / xưng hô"}:new String[]{"Tự động · Hỏi Yuri","Ngữ cảnh / xưng hô","Cheat (offline)"};
  mode.setAdapter(new ArrayAdapter<>(activity,android.R.layout.simple_spinner_dropdown_item,choices));if(game!=null)box.addView(mode,new LinearLayout.LayoutParams(-1,dp(36)));
  transcript=new ScrollView(activity);transcript.setFillViewport(false);transcript.setVerticalScrollBarEnabled(false);messages=new LinearLayout(activity);messages.setOrientation(1);messages.setPadding(dp(5),dp(6),dp(5),dp(8));transcript.addView(messages);box.addView(transcript,new LinearLayout.LayoutParams(-1,0,1));append("Yuri","Xin chào! Bạn cần mình hỗ trợ gì?");
  context=new EditText(activity);
  replyBar=new LinearLayout(activity);replyBar.setGravity(Gravity.CENTER_VERTICAL);replyBar.setBackground(ui.shape(ui.dark?0xff30343d:0xffe7edf5,10,false));replyLabel=ui.label("",12,ui.text,false);replyLabel.setMaxLines(2);replyLabel.setEllipsize(android.text.TextUtils.TruncateAt.END);replyLabel.setPadding(dp(12),dp(7),dp(4),dp(7));replyBar.addView(replyLabel,new LinearLayout.LayoutParams(0,-2,1));replyBar.addView(ui.iconButton("close","Hủy trả lời",()->clearReply(),false));box.addView(replyBar);replyBar.setVisibility(View.GONE);
  contextBar=new LinearLayout(activity);contextBar.setGravity(Gravity.CENTER_VERTICAL);contextBar.setBackground(ui.shape(ui.dark?0xff30343d:0xffe7edf5,10,false));contextLabel=ui.label("",12,ui.text,false);contextLabel.setMaxLines(1);contextLabel.setPadding(dp(10),0,0,0);contextBar.addView(contextLabel,new LinearLayout.LayoutParams(0,-2,1));contextBar.addView(ui.iconButton("close","Bỏ ngữ cảnh",()->{context.setText("");refreshContext();},false));box.addView(contextBar);contextBar.setVisibility(View.GONE);
  status=ui.label("",11,ui.muted,false);status.setMaxLines(2);status.setPadding(dp(8),dp(2),dp(8),dp(2));box.addView(status);
  LinearLayout composer=new LinearLayout(activity);composer.setGravity(Gravity.CENTER_VERTICAL);composer.setPadding(dp(3),dp(4),dp(3),dp(2));
  TextView attach=ui.label("+",28,0xff087ded,true);attach.setGravity(Gravity.CENTER);attach.setContentDescription("Đính kèm ngữ cảnh");attach.setOnClickListener(v->attachContext());composer.addView(attach,new LinearLayout.LayoutParams(dp(40),dp(44)));
  request=new EditText(activity);request.setHint("Nhắn cho Yuri…");request.setTextColor(ui.text);request.setHintTextColor(ui.muted);request.setTextSize(14);request.setMaxLines(3);request.setMinLines(1);request.setPadding(dp(14),dp(11),dp(14),dp(11));request.setBackground(ui.shape(ui.dark?0xff34363e:0xffe5e8ef,24,false));composer.addView(request,new LinearLayout.LayoutParams(0,-2,1));
  send=new Button(activity);send.setText("➤");send.setAllCaps(false);send.setTextSize(19);send.setTextColor(0xffffffff);send.setContentDescription("Gửi tin nhắn");send.setMinWidth(0);send.setMinimumWidth(0);send.setPadding(0,0,0,0);send.setBackground(ui.shape(0xff087ded,24,false));send.setOnClickListener(v->send());LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(dp(44),dp(44));sp.leftMargin=dp(7);composer.addView(send,sp);box.addView(composer);
  dialog=new Dialog(activity);dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);dialog.setContentView(box);dialog.setOnDismissListener(v->{dismissed=true;YuriChatClient c=client;if(c!=null)c.close();if(onClosed!=null)onClosed.run();});dialog.show();
  Window window=dialog.getWindow();if(window!=null){window.setBackgroundDrawableResource(android.R.color.transparent);window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);int w=activity.getResources().getConfiguration().screenWidthDp,h=activity.getResources().getConfiguration().screenHeightDp;window.setLayout(dp(Math.max(240,Math.min(w-20,560))),dp(Math.max(220,Math.min(h-25,h>=600?(int)(h*.78):h-20))));window.setGravity(Gravity.CENTER);window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE|WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN);}
 }
 private void refreshContext(){if(contextLabel==null)return;String value=context.getText().toString();contextBar.setVisibility(value.isEmpty()?View.GONE:View.VISIBLE);contextLabel.setText("Ngữ cảnh đính kèm · "+value.length()+" ký tự");}
 private void attachContext(){
  String[] options=picker==null?new String[]{"Dán đoạn văn bản"}:new String[]{"Dán đoạn văn bản","Chọn tệp văn bản UTF-8"};
  new AlertDialog.Builder(activity).setTitle("Đính kèm ngữ cảnh").setItems(options,(d,w)->{if(w==1&&picker!=null){picker.open(this);return;}EditText edit=new EditText(activity);edit.setText(context.getText());edit.setHint("Hội thoại, quy tắc xưng hô…");edit.setMinLines(3);new AlertDialog.Builder(activity).setTitle("Thêm ngữ cảnh").setView(edit).setNegativeButton("Hủy",null).setPositiveButton("Đính kèm",(a,b)->{try{context.setText(YuriChatProtocol.bounded(edit.getText().toString(),YuriChatProtocol.MAX_INPUT));refreshContext();}catch(Exception ex){status.setText(ex.getMessage());}}).show();}).show();
 }
 private void clearReply(){replyQuote="";if(replyBar!=null)replyBar.setVisibility(View.GONE);}
 private void chooseReply(String who,String message){
  String text=who+": "+message;replyQuote=text.length()>YuriChatProtocol.MAX_REPLY_QUOTE?text.substring(0,YuriChatProtocol.MAX_REPLY_QUOTE):text;
  if(replyLabel!=null){replyLabel.setText("Trả lời "+replyQuote);replyBar.setVisibility(View.VISIBLE);}
  if(request!=null)request.requestFocus();
 }
 void load(Uri uri){if(dismissed)return;status.setText("Đang đọc nội dung tệp…");new Thread(()->{try(InputStream in=activity.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("Không mở được tệp");String text=YuriChatClient.read(in,64000);text=YuriChatProtocol.bounded(text,YuriChatProtocol.MAX_INPUT);if(text.indexOf('\0')>=0)throw new IOException("Không phải văn bản");final String result=text;activity.runOnUiThread(()->{if(!dismissed){context.setText(result);refreshContext();status.setText("Đã đọc; xem lại nội dung trước khi gửi. Tệp gốc không bị sửa.");}});}catch(Exception e){activity.runOnUiThread(()->{if(!dismissed)status.setText("Không đọc được tệp văn bản hoặc tệp quá lớn.");});}},"yuri-chat-document").start();}
 private String localRules(){if(game==null)return "";return activity.getSharedPreferences("translate_settings",0).getString(game.id+"-prompt","");}
 private void send(){
  final String question,selected,rules,chosen,quote;
  try{quote=replyQuote;question=YuriChatProtocol.bounded(request.getText().toString(),YuriChatProtocol.MAX_INPUT);if(question.isEmpty())return;chosen=YuriChatProtocol.modeForRequest(mode.getSelectedItemPosition(),game!=null,cheat!=null,question);selected=YuriChatProtocol.CHEAT.equals(chosen)?"":YuriChatProtocol.bounded(context.getText().toString(),YuriChatProtocol.MAX_INPUT);rules=YuriChatProtocol.CONTEXT.equals(chosen)?YuriChatProtocol.bounded(localRules(),YuriChatProtocol.MAX_RULES):"";}catch(Exception e){status.setText(e.getMessage());return;}
  final ModelSettings.Profile p;try{p=YuriChatClient.profile(activity);}catch(Exception e){status.setText("Không đọc được cấu hình AI. Kiểm tra API / Model.");return;}
  boolean same=consentedProfile!=null&&consentedProfile.endpoint.equals(p.endpoint)&&consentedProfile.model.equals(p.model)&&consentedProfile.keys.equals(p.keys);
  if(same&&YuriChatProtocol.CHAT.equals(chosen)&&selected.isEmpty()){start(chosen,question,selected,rules,p,quote);return;}
  String note=YuriChatProtocol.CHEAT.equals(chosen)?" Kèm danh sách vật phẩm/trang bị, vàng và chỉ số được hỗ trợ của game để Yuri chọn đúng ID (không gửi save).":"";
  new AlertDialog.Builder(activity).setTitle("Gửi tới AI?").setMessage("Máy chủ: "+safeHost(p.endpoint)+"\nModel: "+p.model+"\n"+(game==null?"":"Game/engine: "+safeGameTitle()+" · "+game.engine+"\n")+"Câu hỏi và "+(selected.isEmpty()?"không có tệp đính kèm":"ngữ cảnh đã chọn ("+selected.length()+" ký tự)")+". "+(rules.isEmpty()?"":"Kèm quy tắc dịch của game. ")+(quote.isEmpty()?"":"Kèm tin nhắn được trích dẫn. ")+(p.endpoint.equals(ModelSettings.defaultEndpoint("yuri-free"))?"Dùng Yuri Free, có giới hạn lượt.":"Có thể tính phí theo API.")+note).setNegativeButton("Hủy",null).setPositiveButton("Gửi",(d,w)->{consentedProfile=p;if(YuriChatProtocol.CHEAT.equals(chosen)&&cheat!=null){cheat.snapshot(catalog->{if(!dismissed){if(catalog==null||catalog.isEmpty())status.setText("Vào bản đồ và bật Trainer trước khi Cheat.");else start(chosen,question,catalog,rules,p,quote);}});}else start(chosen,question,selected,rules,p,quote);}).show();
 }
 private String safeGameTitle(){if(game==null||game.title==null)return "";String title=game.title;return title.length()>256?title.substring(0,256):title;}
 private static String safeHost(String url){try{return new java.net.URL(url).getHost();}catch(Exception e){return "Endpoint chưa hợp lệ";}}
 private void start(String chosen,String question,String selected,String rules,ModelSettings.Profile profile,String quote){
  if(dismissed||client!=null)return;send.setEnabled(false);mode.setEnabled(false);request.setText("");clearReply();append("Bạn",question,quote);status.setText("Yuri đang trả lời…");YuriChatClient c=new YuriChatClient();client=c;
  // A different mode is a distinct trust boundary; no file/context history is sent to Cheat.
  JSONArray previous=YuriChatProtocol.CHAT.equals(chosen)?history:new JSONArray();
  new Thread(()->{try{
   ModelSettings.Profile current=YuriChatClient.profile(activity);if(!profile.endpoint.equals(current.endpoint)||!profile.model.equals(current.model)||!profile.keys.equals(current.keys))throw new IOException("Cấu hình AI đã đổi; xác nhận lại");
   YuriChatProtocol.Reply r=c.ask(activity,chosen,game==null?"":game.engine,rules,selected,previous,question,cheat!=null,quote,safeGameTitle());
   activity.runOnUiThread(()->{if(dismissed)return;append("Yuri",r.text);if(YuriChatProtocol.CHAT.equals(chosen)){try{while(history.length()>=YuriChatProtocol.MAX_HISTORY)history.remove(0);history.put(new JSONObject().put("role","user").put("content",quote.isEmpty()?question:("Trả lời tin: "+quote+"\n"+question).substring(0,Math.min(YuriChatProtocol.MAX_INPUT,("Trả lời tin: "+quote+"\n"+question).length()))));history.put(new JSONObject().put("role","assistant").put("content",r.text));}catch(Exception ignored){}}status.setText("Đã trả lời");if(!r.rules.isEmpty()&&game!=null)previewRules(r.rules,rules);else if(!r.action.equals("none")&&cheat!=null)previewCheat(r,selected);});
  }catch(Exception e){activity.runOnUiThread(()->{if(!dismissed)status.setText("Không nhận được câu trả lời. "+ProviderFailure.reason(e));});}finally{c.close();client=null;activity.runOnUiThread(()->{if(!dismissed){send.setEnabled(true);mode.setEnabled(true);}});}},"yuri-chat-request").start();
 }
 private void append(String who,String message){append(who,message,"");}
 private void append(String who,String message,String quote){
  boolean mine="Bạn".equals(who);LinearLayout row=new LinearLayout(activity);row.setGravity(mine?Gravity.RIGHT:Gravity.LEFT);row.setOrientation(0);
  if(!mine){ImageView avatar=new ImageView(activity);avatar.setImageResource(R.drawable.yuri_brand);avatar.setScaleType(ImageView.ScaleType.CENTER_CROP);avatar.setBackground(ui.shape(ui.fill,20,false));avatar.setClipToOutline(true);LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(dp(24),dp(24));ap.rightMargin=dp(5);ap.gravity=Gravity.BOTTOM;row.addView(avatar,ap);}
  LinearLayout bubble=new LinearLayout(activity);bubble.setOrientation(1);bubble.setPadding(dp(12),dp(9),dp(12),dp(9));bubble.setBackground(ui.shape(mine?0xff087ded:(ui.dark?0xff34363e:0xffe5e8ef),18,false));
  int maxWidth=dp(Math.min(activity.getResources().getConfiguration().screenWidthDp-94,444));
  if(!quote.isEmpty()){TextView quoted=ui.label(quote,11,mine?0xffe2efff:ui.muted,false);quoted.setMaxLines(2);quoted.setEllipsize(android.text.TextUtils.TruncateAt.END);quoted.setMaxWidth(maxWidth);quoted.setPadding(dp(6),dp(4),dp(6),dp(4));quoted.setBackground(ui.shape(mine?0xff0665bb:(ui.dark?0xff25272e:0xffd7dfeb),8,false));bubble.addView(quoted);}
  TextView text=ui.label(message,14,mine?0xffffffff:ui.text,false);text.setMaxWidth(maxWidth);bubble.addView(text);
  bubble.setContentDescription((mine?"Tin nhắn của bạn. ":"Tin nhắn Yuri. ")+message+" Nhấn giữ để trả lời.");
  View.OnLongClickListener action=v->{PopupMenu menu=new PopupMenu(activity,bubble);menu.getMenu().add("Trả lời").setOnMenuItemClickListener(item->{chooseReply(who,message);return true;});menu.getMenu().add("Sao chép").setOnMenuItemClickListener(item->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)activity.getSystemService(Context.CLIPBOARD_SERVICE);if(clipboard!=null)clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Tin nhắn Yuri",message));return true;});menu.show();return true;};
  bubble.setOnLongClickListener(action);text.setOnLongClickListener(action);bubble.setOnClickListener(v->chooseReply(who,message));text.setOnClickListener(v->chooseReply(who,message));
  row.addView(bubble,new LinearLayout.LayoutParams(-2,-2));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(7);messages.addView(row,lp);while(messages.getChildCount()>40)messages.removeViewAt(0);transcript.post(()->transcript.fullScroll(View.FOCUS_DOWN));
 }
 private void previewRules(String proposed,String original){EditText edit=new EditText(activity);edit.setText(proposed);edit.setMinLines(4);new AlertDialog.Builder(activity).setTitle("Áp dụng xưng hô cho game này?").setMessage("Yuri chỉ cập nhật quy tắc dịch riêng của game đang chọn. Nội dung gốc và bản dịch đã lưu không đổi; các lượt dịch mới dùng quy tắc này. Chạy lại game để session mới nhận cấu hình.").setView(edit).setNegativeButton("Hủy",null).setPositiveButton("Lưu quy tắc",(d,w)->{try{String value=YuriChatProtocol.bounded(edit.getText().toString(),YuriChatProtocol.MAX_RULES);if(value.isEmpty()||!localRules().equals(original))throw new IOException("Quy tắc đã đổi hoặc trống");if(!activity.getSharedPreferences("translate_settings",0).edit().putString(game.id+"-prompt",value).commit())throw new IOException("Không lưu được");status.setText("Đã lưu quy tắc riêng của game.");}catch(Exception e){status.setText("Không áp dụng: "+e.getMessage());}}).show();}
 private void previewCheat(YuriChatProtocol.Reply r,String catalog){String detail=YuriChatProtocol.preview(r);if(detail.isEmpty())return;if(r.itemId>0){try{String key=r.action.equals("add_weapon")?"weapons":r.action.equals("add_armor")?"armor":"items";JSONArray rows=new JSONObject(catalog).getJSONArray(key);String name=null;for(int i=0;i<rows.length();i++){JSONObject row=rows.getJSONObject(i);if(row.getInt("id")==r.itemId){name=row.getString("name");break;}}if(name==null)throw new JSONException("Unknown ID");detail+=" · "+name;}catch(Exception e){status.setText("Yuri chưa xác định được đúng vật phẩm trong game; không áp dụng.");return;}}new AlertDialog.Builder(activity).setTitle("Xác nhận Cheat trong phiên chơi").setMessage(detail+"\nChỉ game offline. Thay đổi giá trị phiên hiện tại; nên lưu bản dự phòng. Không sửa mã nguồn hay tự ghi file save.").setNegativeButton("Hủy",null).setPositiveButton("Áp dụng",(d,w)->{if(!dismissed)cheat.apply(r,receipt->{if(!dismissed){append("Yuri",receipt);status.setText(receipt);}});}).show();}
}
