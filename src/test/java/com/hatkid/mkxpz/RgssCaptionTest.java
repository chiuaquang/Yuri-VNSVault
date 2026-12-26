package com.hatkid.mkxpz;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class RgssCaptionTest {
 @Test public void placesLateResultInsideLetterboxedMessage()throws Exception{
  JSONObject s=new JSONObject().put("screenWidth",544).put("screenHeight",416).put("x",90).put("y",315).put("width",340).put("height",75);
  assertArrayEquals(new int[]{611,716,772,170},RgssCaption.geometry(s,2048,945));
  assertNull(RgssCaption.geometry(s.put("width",9999),2048,945));
 }
 @Test public void currentLateTranslationOnly()throws Exception{
  JSONObject b=new JSONObject().put("active",true).put("pending",true).put("updated",10);
  assertEquals("",RgssCaption.presentation(b,11));
  assertTrue(RgssCaption.pending(b,11));
  assertFalse(RgssCaption.pending(b,16));
  b.put("translated","Xin chào").put("pending",false);
  assertEquals("Xin chào",RgssCaption.presentation(b,11));
  assertFalse(RgssCaption.pending(b,11));
  assertEquals("",RgssCaption.presentation(b,16));
  b.put("active",false);assertEquals("",RgssCaption.presentation(b,11));
  assertEquals("",RgssCaption.presentation(new JSONObject(),11));
 }
 @Test public void pendingStatusUsesOnlySmallMenuAnchoredDot()throws Exception{
  android.app.Activity a=org.robolectric.Robolectric.buildActivity(android.app.Activity.class).setup().get();
  android.widget.RelativeLayout parent=new android.widget.RelativeLayout(a);
  a.setContentView(parent);
  android.view.View menu=new android.view.View(a);menu.setId(android.view.View.generateViewId());
  android.widget.RelativeLayout.LayoutParams mp=new android.widget.RelativeLayout.LayoutParams(40,40);
  mp.addRule(android.widget.RelativeLayout.CENTER_HORIZONTAL);parent.addView(menu,mp);
  java.io.File dir=java.nio.file.Files.createTempDirectory("yuri-caption-test").toFile();
  java.io.File state=new java.io.File(dir,"caption.json");
  JSONObject b=new JSONObject().put("active",true).put("pending",true).put("updated",System.currentTimeMillis()/1000.0);
  java.nio.file.Files.write(state.toPath(),b.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
  RgssCaption caption=new RgssCaption(a,parent,dir,menu);
  try{
   parent.measure(android.view.View.MeasureSpec.makeMeasureSpec(1000,android.view.View.MeasureSpec.EXACTLY),android.view.View.MeasureSpec.makeMeasureSpec(500,android.view.View.MeasureSpec.EXACTLY));
   parent.layout(0,0,1000,500);
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(200,java.util.concurrent.TimeUnit.MILLISECONDS);
   android.view.View label=parent.getChildAt(1),dot=parent.getChildAt(2);
   assertEquals(android.view.View.GONE,label.getVisibility());
   assertEquals(android.view.View.VISIBLE,dot.getVisibility());
   android.widget.RelativeLayout.LayoutParams dp=(android.widget.RelativeLayout.LayoutParams)dot.getLayoutParams();
   assertEquals(menu.getId(),dp.getRule(android.widget.RelativeLayout.RIGHT_OF));
   assertTrue(dp.width<=com.hatkid.mkxpz.ui.Ui.dp(a,12));
   assertFalse(dot.isClickable());
   menu.setVisibility(android.view.View.GONE);
   org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idleFor(200,java.util.concurrent.TimeUnit.MILLISECONDS);
   assertEquals(android.view.View.GONE,dot.getVisibility());
  }finally{caption.close();state.delete();dir.delete();}
 }
}
