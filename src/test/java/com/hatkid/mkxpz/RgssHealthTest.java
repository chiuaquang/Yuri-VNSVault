package com.hatkid.mkxpz;
import org.json.JSONObject;
import static org.junit.Assert.*;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class RgssHealthTest {
 @Test public void reportsRealErrorNotEnabledPreference()throws Exception{
  assertTrue(RgssHealth.waiting(new JSONObject()).contains("khởi tạo"));
  JSONObject fail=new JSONObject().put("state","failed").put("stage","preload").put("errorClass","LoadError<private_path>");
  assertTrue(RgssHealth.error(fail).contains("LoadError"));
  assertFalse(RgssHealth.error(fail).contains("<"));
  JSONObject ready=new JSONObject().put("state","ready").put("stage","frame");
  assertEquals("",RgssHealth.error(ready));
  JSONObject tick=new JSONObject().put("state","ready").put("stage","tick-error").put("errorClass","TypeError");
  assertTrue(RgssHealth.error(tick).contains("TypeError"));
 }
}
