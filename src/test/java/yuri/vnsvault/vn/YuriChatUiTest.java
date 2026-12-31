package yuri.vnsvault.vn;
import android.app.Activity;
import android.app.Dialog;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowDialog;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34,qualifiers="w393dp-h852dp-xhdpi")
public class YuriChatUiTest {
 private View find(View root,String text,boolean desc){
  CharSequence value=desc?root.getContentDescription():root instanceof TextView?((TextView)root).getText():null;
  if(value!=null&&text.contentEquals(value))return root;
  if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View result=find(g.getChildAt(i),text,desc);if(result!=null)return result;}}
  return null;
 }
 private View prefix(View root,String str){
  if(root instanceof TextView&&((TextView)root).getText().toString().startsWith(str))return root;
  if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++){View v=prefix(g.getChildAt(i),str);if(v!=null)return v;}}
  return null;
 }
 private int edits(View root){int n=root instanceof EditText?1:0;if(root instanceof ViewGroup){ViewGroup g=(ViewGroup)root;for(int i=0;i<g.getChildCount();i++)n+=edits(g.getChildAt(i));}return n;}
 @Test public void actualComposerCollapsesContextAndQuotesSelectedBubble()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  YuriChatDialog.show(a,null,null,null);Shadows.shadowOf(Looper.getMainLooper()).idle();
  Dialog dialog=ShadowDialog.getLatestDialog();assertNotNull(dialog);View root=dialog.getWindow().getDecorView();
  assertEquals("Only one visible composer EditText",1,edits(root));
  assertNotNull(find(root,"Đính kèm ngữ cảnh",true));assertNotNull(find(root,"Gửi tin nhắn",true));
  View greeting=null;for(int i=0;i<200&&greeting==null;i++){Shadows.shadowOf(Looper.getMainLooper()).idle();greeting=find(root,"Xin chào! Bạn cần mình hỗ trợ gì?",false);if(greeting==null)Thread.sleep(10);}assertNotNull(greeting);assertTrue(greeting.performClick());
  View quote=prefix(root,"Trả lời Yuri: Xin chào!");assertNotNull(quote);assertEquals(View.VISIBLE,((View)quote.getParent()).getVisibility());
  View cancel=find(root,"Hủy trả lời",true);assertNotNull(cancel);assertTrue(cancel.performClick());assertEquals(View.GONE,((View)quote.getParent()).getVisibility());
  dialog.dismiss();a.finish();
 }
 @Test public void defaultFreeModelHasNoApiKeyAndMigratesOldTrial()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  a.getSharedPreferences("translation_models",0).edit().clear().putString("yuri-free.endpoint","https://api.meoai.top/v1").commit();
  ModelSettings.Profile profile=ModelSettings.get(a,"yuri-free");
  assertEquals(ModelSettings.defaultEndpoint("yuri-free"),profile.endpoint);assertTrue(profile.keys.isEmpty());
  assertEquals("deepseek/deepseek-v4.1-flash-1214-jb",profile.model);a.finish();
 }
}
