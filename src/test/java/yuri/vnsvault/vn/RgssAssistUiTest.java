package yuri.vnsvault.vn;
import android.app.AlertDialog;
import android.view.*;
import android.widget.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowAlertDialog;
import static org.junit.Assert.*;
import java.io.File;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi",shadows=RtpUiTest.StorageShadow.class)
public class RgssAssistUiTest {
 private View find(View v,String title){if(v instanceof TextView&&title.contentEquals(((TextView)v).getText()))return v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View x=find(group.getChildAt(i),title);if(x!=null)return x;}}return null;}
 @Test public void rgssSettingsPersistTrainerAndModels()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();Game g=new Game("Test","RPG Maker VX Ace",new File(a.getCacheDir(),"vx"),"");
  a.getSharedPreferences("translation",0).edit().putString(g.id+"-rgss-live-choice","mlkit").commit();
  a.assistMenu(g);AlertDialog d=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(d);
  View root=d.getWindow().getDecorView();CheckBox cheat=(CheckBox)find(root,"Bật Trainer / Cheat mod"),live=(CheckBox)find(root,"Tự dịch văn bản chưa có bản dịch");assertNotNull(cheat);assertNotNull(live);
  cheat.setChecked(true);live.setChecked(true);d.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id+"-trainer",false));assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id+"-rgss-live",false));assertTrue(a.getSharedPreferences("translation",0).getBoolean(g.id,false));assertFalse(a.getSharedPreferences("translation",0).getBoolean(g.id+"-dictionary-only",true));
  assertNotNull(AssistConfig.prepareRgss(a,g));assertTrue(new File(AssistConfig.directory(a,g),"rgss.rb").isFile());
 }

 private void selectLanguage(AlertDialog panel,String title,String code,boolean source){
  View button=described(panel.getWindow().getDecorView(),title);assertNotNull(title,button);button.performClick();
  AlertDialog picker=ShadowAlertDialog.getLatestAlertDialog();assertNotSame(panel,picker);
  ListView list=picker.getListView();assertNotNull(list);assertEquals(TranslationLanguage.choices(source).length,list.getAdapter().getCount());
  int index=TranslationLanguage.index(code,source);list.performItemClick(null,index,list.getAdapter().getItemId(index));
  org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  assertEquals(TranslationLanguage.label(code)+" ▾",((TextView)button).getText().toString());
 }
 @Test public void allGameDetailHelpPanelsEditLanguagePairsWithoutLosingTranslations()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  android.content.SharedPreferences p=a.getSharedPreferences("translation",0);
  String[] engines={"RPG Maker MV","RPG Maker MZ","RPG Maker XP","RPG Maker VX","RPG Maker VX Ace","Ren'Py","RPG Maker 2000/2003","TyranoScript","NScripter"};
  for(int i=0;i<engines.length;i++){
   File path=new File(a.getCacheDir(),"language-pair-"+i);path.mkdirs();
   Game g=new Game("Demo",engines[i],path,"");
   p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").putBoolean(g.id,true).commit();
   ModelSettings.setGameChoice(a,g,"mlkit");
   File old=AssistConfig.dictionaryFile(a,g);old.getParentFile().mkdirs();
   java.nio.file.Files.write(old.toPath(),"{\"Hello world\":\"Xin chào\"}".getBytes(java.nio.charset.StandardCharsets.UTF_8));
   // Actual button in Chi tiết tác phẩm, not a synthetic form.
   a.detail(g);View help=described(a.findViewById(android.R.id.content),"Trainer và trợ giúp");assertNotNull(engines[i],help);
   help.performClick();AlertDialog panel=ShadowAlertDialog.getLatestAlertDialog();
   assertNotNull(engines[i],find(panel.getWindow().getDecorView(),"Tự động phát hiện ngôn ngữ"));
   assertEquals("Tiếng Anh ▾",((TextView)described(panel.getWindow().getDecorView(),"Ngôn ngữ nguồn")).getText().toString());
   selectLanguage(panel,"Ngôn ngữ nguồn","auto",true);
   selectLanguage(panel,"Ngôn ngữ đích","ja",false);
   assertEquals("en",AssistConfig.source(a,g));assertEquals("vi",AssistConfig.target(a,g));
   panel.getButton(AlertDialog.BUTTON_NEGATIVE).performClick();
   assertEquals("en",AssistConfig.source(a,g));assertEquals("vi",AssistConfig.target(a,g));
   help.performClick();panel=ShadowAlertDialog.getLatestAlertDialog();
   selectLanguage(panel,"Ngôn ngữ nguồn","vi",true);
   panel.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   assertTrue("Identical pair must stay in dialog",panel.isShowing());
   assertEquals("en",AssistConfig.source(a,g));
   selectLanguage(panel,"Ngôn ngữ nguồn","auto",true);
   selectLanguage(panel,"Ngôn ngữ đích","ja",false);
   // Opening workshop without saving cannot silently discard the new pair.
   panel.getButton(AlertDialog.BUTTON_NEUTRAL).performClick();assertTrue(panel.isShowing());
   CheckBox live=(CheckBox)find(panel.getWindow().getDecorView(),"Tự dịch văn bản chưa có bản dịch");assertNotNull(live);live.setChecked(false);
   panel.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   assertFalse(panel.isShowing());assertEquals("auto",AssistConfig.source(a,g));assertEquals("ja",AssistConfig.target(a,g));
   assertNotEquals(old,AssistConfig.dictionaryFile(a,g));assertEquals("{\"Hello world\":\"Xin chào\"}",new String(java.nio.file.Files.readAllBytes(old.toPath()),java.nio.charset.StandardCharsets.UTF_8));
   help.performClick();panel=ShadowAlertDialog.getLatestAlertDialog();
   assertEquals("Tự nhận diện ▾",((TextView)described(panel.getWindow().getDecorView(),"Ngôn ngữ nguồn")).getText().toString());
   assertEquals("Tiếng Nhật ▾",((TextView)described(panel.getWindow().getDecorView(),"Ngôn ngữ đích")).getText().toString());
   panel.dismiss();
  }
  a.finish();
 }
 @Test public void mvMzPreviousErrorLogVisibleAndCopyableWithoutGameCrash()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  for(String engine:new String[]{"RPG Maker MV","RPG Maker MZ"}){
   Game g=new Game("Log test",engine,new File(a.getCacheDir(),engine),"index.html");
   WebGameDiagnostics.Session session=WebGameDiagnostics.begin(a.getFilesDir(),g.id,
     engine.endsWith("MV")?WebGameDiagnostics.RuntimeKind.RPG_MV:WebGameDiagnostics.RuntimeKind.RPG_MZ,34,"0.2.62",123);
   assertNotNull(session);
   session.consoleError("ReferenceError: Textsize is not defined\n at f (http://127.0.0.1:24567/js/plugins/TestFont.js:42:2)","http://127.0.0.1:24567/js/rpg_managers.js",11);
   WebGameDiagnostics.awaitWrites();
   a.detail(g);View config=find(a.findViewById(android.R.id.content),"Cấu hình");assertNotNull(config);config.performClick();
   View log=find(a.findViewById(android.R.id.content),"Nhật ký lỗi lần trước");assertNotNull(engine,log);
   AlertDialog old=ShadowAlertDialog.getLatestAlertDialog();log.performClick();
   AlertDialog dialog=null;
   for(int attempt=0;attempt<100;attempt++){
    org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
    dialog=ShadowAlertDialog.getLatestAlertDialog();
    if(dialog!=null&&dialog!=old&&dialog.isShowing())break;
    Thread.sleep(20);
   }
   assertNotNull(dialog);assertNotSame(old,dialog);
   String report=org.robolectric.Shadows.shadowOf(dialog).getMessage().toString();
   assertTrue(report.contains(engine)&&report.contains("Textsize is not defined")&&report.contains("js/plugins/TestFont.js · dòng 42")&&report.contains("Chưa ghi nhận kết thúc"));
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   // AlertDialog posts its button listener to the main Handler. Drain it before reading clipboard.
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   android.content.ClipboardManager clipboard=(android.content.ClipboardManager)a.getSystemService(android.content.Context.CLIPBOARD_SERVICE);
   assertNotNull(clipboard.getPrimaryClip());assertEquals(report,clipboard.getPrimaryClip().getItemAt(0).getText().toString());
   session.finish(WebGameDiagnostics.State.USER_QUIT);WebGameDiagnostics.awaitWrites();
  }
  a.finish();
 }
 private View described(View v,String label){if(label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup){ViewGroup group=(ViewGroup)v;for(int i=0;i<group.getChildCount();i++){View x=described(group.getChildAt(i),label);if(x!=null)return x;}}return null;}
 @Test public void inGameFontAndWordWrapControlsWriteRunningConfig()throws Exception{
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();Game g=new Game("Live layout","RPG Maker VX Ace",new File(a.getCacheDir(),"vx-live"),"");
  a.getSharedPreferences("translation",0).edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").putBoolean(g.id,true).commit();
  AssistConfig.prepareRgss(a,g,java.util.Arrays.asList(YuriFonts.SANS,YuriFonts.SERIF));
  android.os.Bundle current=new android.os.Bundle();
  current.putStringArrayList("layoutFontIds",new java.util.ArrayList<>(java.util.Arrays.asList("",YuriFonts.SANS,YuriFonts.SERIF)));
  current.putStringArrayList("layoutFontLabels",new java.util.ArrayList<>(java.util.Arrays.asList("Font gốc","Noto Sans","Noto Serif")));
  current.putInt("fontPercent",92);current.putInt("wrapPercent",100);current.putBoolean("wordWrap",true);
  java.util.concurrent.atomic.AtomicReference<android.os.Bundle> applied=new java.util.concurrent.atomic.AtomicReference<>();
  AlertDialog dialog=RgssTranslationUi.showLayout(a,current,extras->{applied.set(extras);try{AssistConfig.saveRgssLayout(a,g,extras.getString("fontId"),extras.getInt("fontPercent"),extras.getBoolean("wordWrap"),extras.getInt("wrapPercent"));}catch(Exception e){throw new AssertionError(e);}});
  View root=dialog.getWindow().getDecorView();Spinner font=(Spinner)described(root,"Font chữ game");SeekBar size=(SeekBar)described(root,"Cỡ chữ game"),width=(SeekBar)described(root,"Độ rộng xuống dòng");CheckBox wrap=(CheckBox)find(root,"Tự xuống dòng");
  assertNotNull(font);assertNotNull(size);assertNotNull(width);assertNotNull(wrap);
  font.setSelection(2);org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();size.setProgress(28);wrap.setChecked(false);assertFalse(width.isEnabled());wrap.setChecked(true);assertTrue(width.isEnabled());width.setProgress(20);
  dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
  org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
  assertNotNull("Apply button did not invoke the callback",applied.get());assertEquals(YuriFonts.SERIF,applied.get().getString("fontId"));
  org.json.JSONObject config=new org.json.JSONObject(TranslationCore.read(new File(AssistConfig.directory(a,g),"config.json")));
  assertEquals("Noto Serif",config.getString("fontFamily"));assertEquals(.78,config.getDouble("fontScale"),.0001);assertEquals(.7,config.getDouble("wrapWidth"),.0001);assertTrue(config.getBoolean("wordWrap"));
 }

 @Test @org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
 public void gameDetailEngineHelpPanelsPersistAndRender()throws Exception{
  org.robolectric.RuntimeEnvironment.getApplication().getSharedPreferences("appearance",0).edit().putString("mode","Tối").commit();
  MainActivity a=Robolectric.buildActivity(MainActivity.class).setup().get();
  String[] engines={"RPG Maker 2000/2003","TyranoScript","NScripter"};
  String[] names={"easy-assist","tyrano-assist","ons-assist"};
  android.content.SharedPreferences p=a.getSharedPreferences("translation",0);
  for(int i=0;i<engines.length;i++){
   Game g=new Game("Demo",engines[i],new File(a.getCacheDir(),names[i]),"");
   p.edit().putString(g.id+"-source-lang","en").putString(g.id+"-target-lang","vi").putBoolean(g.id,true).commit();
   ModelSettings.setGameChoice(a,g,"mlkit");
   if(i==1)p.edit().putString(g.id+"-display","original").commit();
   a.assistMenu(g);AlertDialog dialog=ShadowAlertDialog.getLatestAlertDialog();assertNotNull(dialog);
   View v=dialog.getWindow().getDecorView();
   assertNotNull(find(v,"Chức năng trong game"));assertNotNull(find(v,"Dịch trực tiếp"));assertNotNull(find(v,"Hiển thị bản dịch"));
   assertNotNull(described(v,"Chọn font game"));
   CheckBox tr=(CheckBox)find(v,"Bật Việt hóa khi chơi"),live=(CheckBox)find(v,"Tự dịch văn bản chưa có bản dịch");
   assertNotNull(tr);assertNotNull(live);tr.setChecked(true);
   if(i==0)assertEquals(EasyRpgNative.installed(a),live.isEnabled());else assertTrue(live.isEnabled());
   if(live.isEnabled())live.setChecked(true);
   CheckBox wrap=(CheckBox)find(v,"Tự xuống dòng hội thoại");
   if(i<2){assertNotNull(wrap);wrap.setChecked(false);wrap.setChecked(true);}else assertNull(wrap);
   CheckBox cheat=(CheckBox)find(v,"Bật Trainer / Cheat mod");
   if(i==1){assertNotNull(cheat);cheat.setChecked(true);SeekBar width=(SeekBar)described(v,"Độ rộng xuống dòng"),size=(SeekBar)described(v,"Cỡ chữ game");assertNotNull(width);assertNotNull(size);width.setProgress(20);size.setProgress(30);}else assertNull(cheat);
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();
   int w=786,maxH=1500;
   v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(maxH,View.MeasureSpec.AT_MOST));int h=Math.max(1,v.getMeasuredHeight());v.layout(0,0,w,h);
   android.graphics.Bitmap bmp=android.graphics.Bitmap.createBitmap(w,h,android.graphics.Bitmap.Config.ARGB_8888);v.draw(new android.graphics.Canvas(bmp));
   File directory=new File("build/controls-preview");assertTrue(directory.isDirectory()||directory.mkdirs());try(java.io.FileOutputStream out=new java.io.FileOutputStream(new File(directory,names[i]+".png"))){assertTrue(bmp.compress(android.graphics.Bitmap.CompressFormat.PNG,100,out));}
   dialog.getButton(AlertDialog.BUTTON_POSITIVE).performClick();
   assertTrue(p.getBoolean(g.id,false));
   if(i==0){assertTrue(p.getBoolean(g.id+"-wrap",false));assertEquals(EasyRpgNative.installed(a),p.getBoolean(g.id+"-easy-live",false));}
   if(i==1){assertTrue(p.getBoolean(g.id+"-live",false));assertTrue(p.getBoolean(g.id+"-trainer",false));assertTrue(p.getBoolean(g.id+"-tyrano-appearance",false));assertEquals("translated",p.getString(g.id+"-display",""));assertEquals(70,p.getInt(g.id+"-wrap-width",0));assertEquals(.80f,p.getFloat(g.id+"-font",0),.001f);}
   if(i==2)assertTrue(p.getBoolean(g.id+"-ons-live",false));
   dialog.dismiss();
  }
  a.finish();
 }
}
