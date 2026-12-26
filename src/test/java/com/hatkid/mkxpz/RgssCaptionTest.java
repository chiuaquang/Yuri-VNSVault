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
  assertEquals("Đang dịch…",RgssCaption.presentation(b,11));
  b.put("translated","Xin chào").put("pending",false);
  assertEquals("Xin chào",RgssCaption.presentation(b,11));
  assertEquals("",RgssCaption.presentation(b,16));
  b.put("active",false);assertEquals("",RgssCaption.presentation(b,11));
  assertEquals("",RgssCaption.presentation(new JSONObject(),11));
 }
}
