package yuri.vnsvault.vn;
import android.app.*;import android.os.*;import android.content.*;import android.graphics.Color;import android.net.Uri;import android.view.*;import android.widget.*;import com.onscripter.ONScripterView;import com.hatkid.mkxpz.ui.QuickGameMenu;import com.onscripter.exception.NativeONSException;import org.json.*;import java.io.*;import java.util.*;
public class ONSActivity extends Activity {
 com.hatkid.mkxpz.RgssGameLock saveLock; ONScripterView game;Game entry;FrameLayout root;boolean exiting=false,paused,auto=false,skip=false;File preparedDictionary,pendingFont;boolean pendingStart,nativeReady,nativeError;int translatedTokens;int[] initialSize=OnsStartup.normal();TextView loading;OnsLiveTranslation direct;OnsLiveClient.Settings liveSettings;boolean directPaused;String directNotice="";ImageButton controlMenu;QuickGameMenu quickMenu;boolean singlePage=false;double fontScale=1.0;OnsSessionLog sessionLog;
 int dp(int a){return Math.round(a*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().getDecorView().setSystemUiVisibility(5894);root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);setContentView(root);
  try{entry=new Game(new JSONObject(getIntent().getStringExtra("game")));saveLock=com.hatkid.mkxpz.RgssGameLock.acquire(this,entry.id);sessionLog=OnsSessionLog.begin(this,entry);android.system.Os.setenv("TMPDIR",getCacheDir().getPath(),true);}
  catch(Exception e){fail(e);return;}
  TextView preparing=new TextView(this);preparing.setText("Đang chuẩn bị NScripter…");preparing.setTextColor(Color.WHITE);preparing.setGravity(Gravity.CENTER);root.addView(preparing,new FrameLayout.LayoutParams(-1,-1));
  new Thread(()->{
   File dictionary=null,font=null;int count=0;String notice=null;
   int[] size=OnsStartup.normal();try{size=OnsStartup.dimensions(entry);}catch(IOException ignored){}
   OnsLiveTranslation live=null;OnsLiveClient.Settings settings=null;String liveNotice="";
   try{
    stage("translation");
    settings=OnsLiveClient.prepare(this,entry);
    if(settings.translation){
     String from=settings.source,to=settings.target;
     Map<String,String> saved=WorkshopCache.readDictionary(TranslationLanguage.dictionary(getFilesDir(),entry.id,from,to));
     Map<String,String> tokens=Collections.emptyMap();OnsScript.Catalog catalog=null;
     if(settings.requested){
      if(!settings.approved)liveNotice="Model online đã thay đổi; cần xác nhận trong Trợ giúp trước khi dịch.";
      else if(!ONScripterView.supportsYuriLiveTranslations())liveNotice="Runtime NScripter chưa hỗ trợ dịch trực tiếp.";
      else try{catalog=OnsScript.catalog(entry);if(catalog.ordered.isEmpty())liveNotice="Không tìm thấy lời thoại an toàn để dịch trực tiếp.";}catch(IOException e){liveNotice=e.getMessage();}
     }
     if(ONScripterView.supportsYuriSavedTranslations()){
      if(catalog!=null)tokens=catalog.saved(saved);
      else if(!saved.isEmpty())tokens=OnsScript.runtime(entry,saved);
     }else if(!saved.isEmpty())notice="Runtime ONScripter chưa hỗ trợ bản dịch UTF-8.";
     if(!tokens.isEmpty()){
      dictionary=File.createTempFile("yuri-ons-dialogue-",".bin",getCacheDir());OnsScript.write(dictionary,tokens);count=tokens.size();
     }
     if(catalog!=null&&!catalog.ordered.isEmpty()&&liveNotice.isEmpty()){
      try{
       live=new OnsLiveTranslation(catalog,saved,OnsLiveClient.open(this,entry,settings));live.prefetch();
      }catch(Exception e){liveNotice=e.getMessage()==null?"Không thể bật dịch trực tiếp.":e.getMessage();}
     }
     if(dictionary!=null||live!=null){
      YuriFonts.Entry selected=YuriFonts.selected(this,entry);
      if(selected==null||("vi".equals(to)&&!selected.vietnamese))selected=YuriFonts.BUILTIN[0];
      font=YuriFonts.prepare(this,selected);
     }else if(notice==null&&!saved.isEmpty())notice="Chưa có câu phù hợp trong từ điển NScripter.";
    }
    if(font==null){YuriFonts.Entry selected=YuriFonts.selected(this,entry);if(selected!=null)try{font=YuriFonts.prepare(this,selected);}catch(Exception ignored){}}
   }catch(Throwable e){if(dictionary!=null)dictionary.delete();if(live!=null)live.close();live=null;dictionary=null;count=0;font=null;notice=e.getMessage()==null?"Không nạp được bản dịch NScripter.":e.getMessage();}
   final OnsLiveTranslation liveSession=live;final OnsLiveClient.Settings launchSettings=settings;final String stopped=liveNotice;
   final File dict=dictionary,selectedFont=font;final int n=count;final String message=notice;final int[] gameSize=size;
   runOnUiThread(()->{
    if(exiting||isFinishing()||isDestroyed()){if(dict!=null)dict.delete();if(liveSession!=null)liveSession.close();return;}
    stage("configuration");
    root.removeView(preparing);preparedDictionary=dict;translatedTokens=n;initialSize=gameSize;direct=liveSession;liveSettings=launchSettings;directNotice=stopped;if(direct!=null)direct.pause(paused);
    if(message!=null){new AlertDialog.Builder(this).setTitle("Việt hóa NScripter").setMessage(message+"\nGame gốc không bị thay đổi. Anh có thể chơi bằng ngôn ngữ gốc.").setNegativeButton("Quay lại",(d,w)->{mark("cancelled");finish();}).setPositiveButton("Chơi game",(d,w)->queueGame(selectedFont)).setCancelable(false).show();}
    else{if(!stopped.isEmpty())Toast.makeText(this,stopped,Toast.LENGTH_LONG).show();queueGame(selectedFont);}
   });
  },"yuri-ons-saved-translation").start();
 }
 void stage(String stage){OnsSessionLog log=sessionLog;if(log!=null)log.stage(stage);}
 void mark(String event){OnsSessionLog log=sessionLog;if(log!=null)log.mark(event);}
 void diagnosticError(String kind,String message){OnsSessionLog log=sessionLog;if(log!=null)log.error(kind,message);}
 void fail(Throwable e){diagnosticError("launch",null);new AlertDialog.Builder(this).setTitle("ONScripter không khởi động được").setMessage(e.toString()).setPositiveButton("Quay lại",(d,w)->finish()).show();}
 void queueGame(File font){if(paused){pendingStart=true;pendingFont=font;}else startGame(font);}
 void startGame(File font){
  try{
   stage("view");
   ONScripterView.Builder builder=new ONScripterView.Builder(this,Uri.fromFile(entry.root())).useHQAudio().useRenderOutline().setInitialGameSize(initialSize[0],initialSize[1]);
   if(preparedDictionary!=null){builder.setYuriSavedTranslations(preparedDictionary.getAbsolutePath());}
   if(direct!=null){OnsLiveTranslation running=direct;builder.setYuriLiveLookup(running::lookup);}
   if(font!=null)builder.setFontPath(font.getAbsolutePath());
   else if(!new File(entry.root(),"default.ttf").isFile()){
    for(String f:new String[]{"/system/fonts/NotoSansCJK-Regular.ttc","/system/fonts/Roboto-Regular.ttf"})if(new File(f).isFile()){builder.setFontPath(f);break;}
   }
   final OnsSessionLog log=sessionLog;
   if(log!=null)builder.setDiagnostics(new ONScripterView.Diagnostics(){
    public void checkpoint(String name){log.stage(name);}
    public void error(String message){log.error("native",message);}
    public void finished(){log.stage("engine-finished");log.mark("finished");}
   });
   game=builder.create();game.setONScripterEventListener(new ONScripterView.ONScripterEventListener(){
    public void autoStateChanged(boolean s){auto=s;}public void skipStateChanged(boolean s){skip=s;}public void singlePageStateChanged(boolean s){singlePage=s;}
    public void videoRequested(Uri uri,boolean click,boolean loop){runOnUiThread(()->Toast.makeText(ONSActivity.this,"Video nội bộ chưa tương thích",Toast.LENGTH_SHORT).show());}
    public void onNativeError(NativeONSException e,String line,String backtrace){diagnosticError("native",e.getMessage());nativeError=true;if(quickMenu!=null)quickMenu.close();if(controlMenu!=null)controlMenu.setVisibility(View.GONE);if(!exiting)new AlertDialog.Builder(ONSActivity.this).setTitle("Lỗi tương thích NScripter").setMessage(e.getMessage()).setPositiveButton("Thoát",(d,w)->quit()).show();}
    public void onReady(){nativeReady=true;if(loading!=null)root.removeView(loading);loading=null;if(controlMenu!=null&&!exiting&&!nativeError)controlMenu.setVisibility(View.VISIBLE);}
    public void onUserMessage(ONScripterView.UserMessage msg){diagnosticError("save",null);Toast.makeText(ONSActivity.this,"Save có thể bị lỗi",Toast.LENGTH_LONG).show();}
    public void onGameFinished(){stage("engine-finished");mark("finished");stopLive();if(nativeError&&!exiting)return;if(!nativeReady&&!exiting){if(!nativeError)new AlertDialog.Builder(ONSActivity.this).setTitle("Không khởi động được NScripter").setMessage("Không mở được script hoặc runtime. Kiểm tra thư mục game và tệp script.") .setPositiveButton("Quay lại",(d,w)->finish()).setCancelable(false).show();return;}exiting=true;setResult(RESULT_OK);finish();}
   });
   root.addView(game,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
   loading=new TextView(this);loading.setText("Đang khởi động ONScripter…");loading.setTextColor(Color.WHITE);loading.setGravity(Gravity.CENTER);loading.setBackgroundColor(Color.BLACK);root.addView(loading,new FrameLayout.LayoutParams(-1,-1));
   createControls();
  }catch(Throwable e){fail(e);}
 }
 /** Same floating palette as RPG Maker; the menu never mutates native state
     directly, only dispatches supported engine actions after closing itself. */
 void createControls(){
  controlMenu=QuickGameMenu.iconButton(this,QuickGameMenu.PAD,"Mở điều khiển NScripter",false);
  FrameLayout.LayoutParams position=new FrameLayout.LayoutParams(dp(38),dp(38),Gravity.TOP|Gravity.END);
  position.setMargins(0,dp(14),dp(14),0);root.addView(controlMenu,position);
  controlMenu.setVisibility(nativeReady?View.VISIBLE:View.GONE);
  quickMenu=new QuickGameMenu(this);root.addView(quickMenu,new FrameLayout.LayoutParams(-1,-1));
  quickMenu.setOnRefresh(this::refreshQuickMenu);
  quickMenu.setOnVisibility(open->{if(controlMenu!=null)controlMenu.setVisibility(nativeReady&&!nativeError&&!exiting&&!open?View.VISIBLE:View.GONE);if(!open&&canControl())game.requestFocus();});
  controlMenu.setOnClickListener(v->{if(!canControl())return;refreshQuickMenu();quickMenu.setAnchor(controlMenu);quickMenu.toggle();});
  refreshQuickMenu();
 }
 boolean canControl(){return nativeReady&&!nativeError&&!exiting&&!paused&&game!=null&&!isFinishing();}
 void pressNative(int key){if(canControl())game.sendNativeKeyPress(key);}
 // Native SDL Android maps KEYCODE_BACK (not Android KEYCODE_ESCAPE) to Escape.
 // Save/load belongs to the game's own menu, including games with custom saves.
 void nativeMenu(){pressNative(KeyEvent.KEYCODE_BACK);}
 void refreshQuickMenu(){
  if(quickMenu==null)return;
  ArrayList<QuickGameMenu.Action> primary=new ArrayList<>(),tools=new ArrayList<>();
  primary.add(new QuickGameMenu.Action(QuickGameMenu.FILE,"Menu gốc • Lưu / tải",this::nativeMenu));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.STAR,"Công cụ trò chơi",null));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.TRANSLATE,"Việt hóa • trạng thái",this::translationMenu));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.PLAY,"Điều khiển đọc",this::readingMenu));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.SETTINGS,"Font / cỡ chữ",this::fontMenu));
  primary.add(new QuickGameMenu.Action(QuickGameMenu.EXIT,"Thoát trò chơi",this::confirm));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.FILE,"Menu gốc • Lưu / tải",this::nativeMenu));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.TRANSLATE,"Việt hóa • ngôn ngữ / model",this::translationMenu));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.LIVE,direct==null?"Dịch trực tiếp • cấu hình":(directPaused?"Tiếp tục dịch trực tiếp":"Tạm dừng dịch trực tiếp"),this::liveControl,direct!=null&&!directPaused));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.SETTINGS,"Font / cỡ chữ",this::fontMenu));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.FOLDER,"Xưởng Việt hóa",this::openWorkshop));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.PLAY,"Điều khiển đọc",this::readingMenu));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,"Thông tin phiên chơi",this::sessionInfo));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.EXIT,"Thoát trò chơi",this::confirm));
  tools.add(new QuickGameMenu.Action(QuickGameMenu.INFO,"Yuri AI",()->{if(canControl()){Intent chat=new Intent(this,YuriChatActivity.class);chat.putExtra("YURI_CHAT_GAME_ID",entry.id);startActivity(chat);}}));
  quickMenu.setControls(primary,tools);
 }
 void liveControl(){
  OnsLiveTranslation running=direct;
  if(!canControl())return;
  if(running==null){translationMenu();return;}
  directPaused=!directPaused;running.pause(directPaused);
  Toast.makeText(this,directPaused?"Đã tạm dừng dịch trực tiếp":"Đã tiếp tục dịch trực tiếp",Toast.LENGTH_SHORT).show();
 }
 void readingMenu(){
  if(!canControl())return;
  String state=auto?"Đang tự động đọc":skip?"Đang bỏ qua thoại":"Đọc thủ công";
  new AlertDialog.Builder(this).setTitle("Điều khiển đọc • NScripter")
   .setItems(new String[]{"Tiếp tục thoại (Enter)","Tự động đọc (A)","Bỏ qua thoại (S)","Đổi chế độ hiện cả trang (O)","Tốc độ chữ chậm (1)","Tốc độ chữ vừa (2)","Tốc độ chữ nhanh (3)"},(d,w)->{
     int[] keys={KeyEvent.KEYCODE_ENTER,KeyEvent.KEYCODE_A,KeyEvent.KEYCODE_S,KeyEvent.KEYCODE_O,KeyEvent.KEYCODE_1,KeyEvent.KEYCODE_2,KeyEvent.KEYCODE_3};
     if(w>=0&&w<keys.length)pressNative(keys[w]);
   }).setNegativeButton("Quay lại game",null)
   .setNeutralButton("Trạng thái",(d,w)->new AlertDialog.Builder(this).setTitle("Điều khiển đọc")
      .setMessage(state+"\n"+(singlePage?"Hiện cả trang":"Hiện chữ theo game")+"\nCác phím A/S chỉ bật khi engine cho phép. Chạm game để ngừng tự động hoặc bỏ qua.").setPositiveButton("Đóng",null).show()).show();
 }
 void sessionInfo(){
  if(!canControl())return;
  new AlertDialog.Builder(this).setTitle("Thông tin phiên chơi")
   .setMessage("NScripter / ONScripter\n"+game.getGameWidth()+" × "+game.getGameHeight()+"\nCỡ chữ: "+Math.round(fontScale*100)+"%\nBản dịch đã nạp: "+translatedTokens+"\nLưu/tải bằng menu gốc của trò chơi.")
   .setPositiveButton("Quay lại game",null).show();
 }
 void stopLive(){OnsLiveTranslation running=direct;direct=null;if(running!=null)running.close();}
 void translationMenu(){
  if(!canControl())return;
  String pair=liveSettings==null?"Chưa đọc cấu hình":TranslationLanguage.label(liveSettings.source)+" → "+TranslationLanguage.label(liveSettings.target);
  String model=liveSettings==null?"":yuri.vnsvault.shared.LiveChoices.label(liveSettings.choice);
  OnsLiveTranslation running=direct;
  String state=running==null?(!directNotice.isEmpty()?directNotice:(liveSettings!=null&&!liveSettings.translation?"Việt hóa chưa bật.":("Đã nạp "+translatedTokens+" thoại/lựa chọn từ bản dịch lưu. Bật dịch trực tiếp trong Trợ giúp game."))):((directPaused?"Tạm dừng dịch":"Dịch trực tiếp")+ " • "+running.status()+"\nĐã có "+Math.max(translatedTokens,running.count())+" thoại/lựa chọn.");
  AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Việt hóa NScripter").setMessage(pair+"\n"+model+"\n"+state+"\nĐổi ngôn ngữ hoặc model trong Xưởng/Trợ giúp rồi khởi chạy lại. Câu chưa kịp dịch có thể hiện gốc lần đầu; bản dịch đã có dùng ngay ở lượt tiếp theo.").setNegativeButton("Đổi model / ngôn ngữ",(d,w)->openWorkshop()).setPositiveButton("Quay lại game",null);
  if(running!=null)dialog.setNeutralButton(directPaused?"Tiếp tục dịch":"Tạm dừng dịch",(d,w)->liveControl());
  dialog.show();
 }
 void fontMenu(){
  if(!canControl())return;
  int checked=fontScale==.85?0:fontScale==1.2?2:1;
  new AlertDialog.Builder(this).setTitle("Font / cỡ chữ • NScripter")
   .setSingleChoiceItems(new String[]{"85% • nhỏ hơn","100% • mặc định","120% • lớn hơn","Chọn font cho lần sau"},checked,(d,w)->{
    d.dismiss();if(w>=0&&w<3&&canControl()){fontScale=new double[]{.85,1.0,1.2}[w];game.setFontScaling(fontScale);}
    if(w==3)openWorkshop();
   }).setNegativeButton("Quay lại",null).show();
 }
 void openWorkshop(){
  if(!canControl())return;
  new AlertDialog.Builder(this).setTitle("Xưởng Việt hóa").setMessage("Có thể chỉnh cặp nguồn/đích, model, font và từ điển. Các thiết lập mới áp dụng sau khi khởi chạy lại NScripter; game hiện tại giữ phiên cũ để không mất save.").setNegativeButton("Hủy",null).setPositiveButton("Mở Xưởng",(d,w)->{
   if(!canControl())return;
   try{startActivity(new Intent(this,TranslatorActivity.class).putExtra("game",entry.json().toString()).putExtra("privacy",true));}
   catch(Exception e){Toast.makeText(this,"Không mở được Xưởng Việt hóa",Toast.LENGTH_LONG).show();}
  }).show();
 }
 void confirm(){new AlertDialog.Builder(this).setTitle("Thoát trò chơi?").setMessage("Hãy lưu game trước khi thoát.").setNegativeButton("Tiếp tục",null).setPositiveButton("Thoát",(d,w)->quit()).show();}
 void quit(){if(exiting)return;mark("requested");exiting=true;stopLive();setResult(RESULT_OK);if(game!=null)try{game.exitApp();}catch(Throwable e){finish();}else finish();new Handler().postDelayed(()->{if(!isFinishing())finish();},1500);}
 @Override public void onBackPressed(){if(quickMenu!=null&&quickMenu.back())return;confirm();}
 @Override public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(focused&&!exiting)getWindow().getDecorView().setSystemUiVisibility(5894);}
 @Override protected void onPause(){super.onPause();paused=true;if(quickMenu!=null&&quickMenu.isOpen())quickMenu.close();if(direct!=null)direct.pause(true);if(game!=null&&!exiting)game.onPause();}
 @Override protected void onResume(){super.onResume();paused=false;if(direct!=null)direct.pause(directPaused);if(game!=null&&!exiting)game.onResume();else if(pendingStart&&!exiting){pendingStart=false;startGame(pendingFont);pendingFont=null;}}
 @Override protected void onDestroy(){mark("closed");stopLive();if(preparedDictionary!=null)preparedDictionary.delete();if(saveLock!=null)try{saveLock.close();}catch(IOException ignored){}super.onDestroy();}
}
