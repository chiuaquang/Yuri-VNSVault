package yuri.vnsvault.vn;
import android.app.*;import android.os.*;import android.content.*;import android.graphics.Color;import android.net.Uri;import android.view.*;import android.widget.*;import com.onscripter.ONScripterView;import com.onscripter.exception.NativeONSException;import org.json.*;import java.io.*;import java.util.*;
public class ONSActivity extends Activity {
 ONScripterView game;Game entry;FrameLayout root;boolean exiting=false,paused,auto=false,skip=false;File preparedDictionary,pendingFont;boolean pendingStart,nativeReady,nativeError;int translatedTokens;int[] initialSize=OnsStartup.normal();TextView loading;OnsLiveTranslation direct;OnsLiveClient.Settings liveSettings;boolean directPaused;String directNotice="";
 int dp(int a){return Math.round(a*getResources().getDisplayMetrics().density);}
 @Override public void onCreate(Bundle b){
  super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);getWindow().getDecorView().setSystemUiVisibility(5894);root=new FrameLayout(this);root.setBackgroundColor(Color.BLACK);setContentView(root);
  try{entry=new Game(new JSONObject(getIntent().getStringExtra("game")));android.system.Os.setenv("TMPDIR",getCacheDir().getPath(),true);}
  catch(Exception e){fail(e);return;}
  TextView preparing=new TextView(this);preparing.setText("Đang chuẩn bị NScripter…");preparing.setTextColor(Color.WHITE);preparing.setGravity(Gravity.CENTER);root.addView(preparing,new FrameLayout.LayoutParams(-1,-1));
  new Thread(()->{
   File dictionary=null,font=null;int count=0;String notice=null;
   int[] size=OnsStartup.normal();try{size=OnsStartup.dimensions(entry);}catch(IOException ignored){}
   OnsLiveTranslation live=null;OnsLiveClient.Settings settings=null;String liveNotice="";
   try{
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
    root.removeView(preparing);preparedDictionary=dict;translatedTokens=n;initialSize=gameSize;direct=liveSession;liveSettings=launchSettings;directNotice=stopped;if(direct!=null)direct.pause(paused);
    if(message!=null){new AlertDialog.Builder(this).setTitle("Việt hóa NScripter").setMessage(message+"\nGame gốc không bị thay đổi. Anh có thể chơi bằng ngôn ngữ gốc.").setNegativeButton("Quay lại",(d,w)->finish()).setPositiveButton("Chơi game",(d,w)->queueGame(selectedFont)).setCancelable(false).show();}
    else{if(!stopped.isEmpty())Toast.makeText(this,stopped,Toast.LENGTH_LONG).show();queueGame(selectedFont);}
   });
  },"yuri-ons-saved-translation").start();
 }
 void fail(Throwable e){new AlertDialog.Builder(this).setTitle("ONScripter không khởi động được").setMessage(e.toString()).setPositiveButton("Quay lại",(d,w)->finish()).show();}
 void queueGame(File font){if(paused){pendingStart=true;pendingFont=font;}else startGame(font);}
 void startGame(File font){
  try{
   ONScripterView.Builder builder=new ONScripterView.Builder(this,Uri.fromFile(entry.root())).useHQAudio().useRenderOutline().setInitialGameSize(initialSize[0],initialSize[1]);
   if(preparedDictionary!=null){builder.setYuriSavedTranslations(preparedDictionary.getAbsolutePath());}
   if(direct!=null){OnsLiveTranslation running=direct;builder.setYuriLiveLookup(running::lookup);}
   if(font!=null)builder.setFontPath(font.getAbsolutePath());
   else if(!new File(entry.root(),"default.ttf").isFile()){
    for(String f:new String[]{"/system/fonts/NotoSansCJK-Regular.ttc","/system/fonts/Roboto-Regular.ttf"})if(new File(f).isFile()){builder.setFontPath(f);break;}
   }
   game=builder.create();game.setONScripterEventListener(new ONScripterView.ONScripterEventListener(){
    public void autoStateChanged(boolean s){auto=s;}public void skipStateChanged(boolean s){skip=s;}public void singlePageStateChanged(boolean s){}
    public void videoRequested(Uri uri,boolean click,boolean loop){runOnUiThread(()->Toast.makeText(ONSActivity.this,"Video nội bộ chưa tương thích",Toast.LENGTH_SHORT).show());}
    public void onNativeError(NativeONSException e,String line,String backtrace){nativeError=true;if(!exiting)new AlertDialog.Builder(ONSActivity.this).setTitle("Lỗi tương thích NScripter").setMessage(e.getMessage()).setPositiveButton("Thoát",(d,w)->quit()).show();}
    public void onReady(){nativeReady=true;if(loading!=null)root.removeView(loading);loading=null;}
    public void onUserMessage(ONScripterView.UserMessage msg){Toast.makeText(ONSActivity.this,"Save có thể bị lỗi",Toast.LENGTH_LONG).show();}
    public void onGameFinished(){stopLive();if(nativeError&&!exiting)return;if(!nativeReady&&!exiting){if(!nativeError)new AlertDialog.Builder(ONSActivity.this).setTitle("Không khởi động được NScripter").setMessage("Không mở được script hoặc runtime. Kiểm tra thư mục game và tệp script.") .setPositiveButton("Quay lại",(d,w)->finish()).setCancelable(false).show();return;}exiting=true;setResult(RESULT_OK);finish();}
   });
   root.addView(game,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
   loading=new TextView(this);loading.setText("Đang khởi động ONScripter…");loading.setTextColor(Color.WHITE);loading.setGravity(Gravity.CENTER);loading.setBackgroundColor(Color.BLACK);root.addView(loading,new FrameLayout.LayoutParams(-1,-1));
   TextView m=new TextView(this);m.setText("☰");m.setTextSize(20);m.setGravity(17);m.setTextColor(Color.WHITE);m.setBackgroundColor(0xaa30405c);FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(44),dp(36),Gravity.TOP|Gravity.RIGHT);lp.setMargins(0,dp(8),dp(8),0);root.addView(m,lp);
   m.setOnClickListener(v->new AlertDialog.Builder(this).setTitle(entry.title).setItems(new String[]{"Menu trò chơi","Font / cỡ chữ","Dịch / Việt hóa","Xưởng Việt hóa","Thoát"},(d,w)->{if(w==0)game.sendNativeKeyPress(KeyEvent.KEYCODE_ESCAPE);if(w==1)fontMenu();if(w==2)translationMenu();if(w==3)openWorkshop();if(w==4)confirm();}).show());
  }catch(Throwable e){fail(e);}
 }
 void stopLive(){OnsLiveTranslation running=direct;direct=null;if(running!=null)running.close();}
 void translationMenu(){
  String pair=liveSettings==null?"Chưa đọc cấu hình":TranslationLanguage.label(liveSettings.source)+" → "+TranslationLanguage.label(liveSettings.target);
  String model=liveSettings==null?"":yuri.vnsvault.shared.LiveChoices.label(liveSettings.choice);
  OnsLiveTranslation running=direct;
  String state=running==null?(directNotice.isEmpty()?"Chỉ bản dịch đã lưu; bật dịch trực tiếp trong Trợ giúp game.":directNotice):((directPaused?"Tạm dừng dịch":"Dịch trực tiếp")+ " • "+running.status()+"\nĐã có "+Math.max(translatedTokens,running.count())+" thoại/lựa chọn.");
  AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("Việt hóa NScripter").setMessage(pair+"\n"+model+"\n"+state+"\nĐổi ngôn ngữ hoặc model trong Xưởng/Trợ giúp rồi khởi chạy lại. Câu chưa kịp dịch có thể hiện gốc lần đầu; bản dịch đã có dùng ngay ở lượt tiếp theo.").setNegativeButton("Xưởng Việt hóa",(d,w)->openWorkshop()).setPositiveButton("Quay lại game",null);
  if(running!=null)dialog.setNeutralButton(directPaused?"Tiếp tục dịch":"Tạm dừng dịch",(d,w)->{directPaused=!directPaused;running.pause(directPaused);});
  dialog.show();
 }
 void fontMenu(){
  new AlertDialog.Builder(this).setTitle("Cỡ chữ NScripter")
   .setItems(new String[]{"85% • nhỏ hơn","100% • mặc định","120% • lớn hơn","Chọn font cho lần sau"},(d,w)->{
    if(w<3&&game!=null)game.setFontScaling(new double[]{.85,1.0,1.2}[w]);
    if(w==3)openWorkshop();
   }).setNegativeButton("Quay lại",null).show();
 }
 void openWorkshop(){
  new AlertDialog.Builder(this).setTitle("Xưởng Việt hóa").setMessage("Có thể chỉnh cặp nguồn/đích, model, font và từ điển. Các thiết lập mới áp dụng sau khi khởi chạy lại NScripter; game hiện tại giữ phiên cũ để không mất save.").setNegativeButton("Hủy",null).setPositiveButton("Mở Xưởng",(d,w)->{
   try{startActivity(new Intent(this,TranslatorActivity.class).putExtra("game",entry.json().toString()).putExtra("privacy",true));}
   catch(Exception e){Toast.makeText(this,"Không mở được Xưởng Việt hóa",Toast.LENGTH_LONG).show();}
  }).show();
 }
 void confirm(){new AlertDialog.Builder(this).setTitle("Thoát trò chơi?").setMessage("Hãy lưu game trước khi thoát.").setNegativeButton("Tiếp tục",null).setPositiveButton("Thoát",(d,w)->quit()).show();}
 void quit(){if(exiting)return;exiting=true;stopLive();setResult(RESULT_OK);if(game!=null)try{game.exitApp();}catch(Throwable e){finish();}else finish();new Handler().postDelayed(()->{if(!isFinishing())finish();},1500);}
 @Override public void onBackPressed(){confirm();}
 @Override protected void onPause(){super.onPause();paused=true;if(direct!=null)direct.pause(true);if(game!=null&&!exiting)game.onPause();}
 @Override protected void onResume(){super.onResume();paused=false;if(direct!=null)direct.pause(directPaused);if(game!=null&&!exiting)game.onResume();else if(pendingStart&&!exiting){pendingStart=false;startGame(pendingFont);pendingFont=null;}}
 @Override protected void onDestroy(){stopLive();if(preparedDictionary!=null)preparedDictionary.delete();super.onDestroy();}
}
