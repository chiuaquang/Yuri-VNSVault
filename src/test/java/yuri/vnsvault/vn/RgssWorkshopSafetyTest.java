package yuri.vnsvault.vn;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import android.content.Intent;
import java.io.File;
import java.util.*;
import org.json.JSONObject;
import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class RgssWorkshopSafetyTest {
 @Test public void hidesPreviouslyPollutedEntriesAndPreservesFile()throws Exception{
  Game g=new Game("Synthetic","RPG Maker VX Ace",new File("/tmp/yuri-synthetic"),"");
  TranslatorActivity a=Robolectric.buildActivity(TranslatorActivity.class,new Intent().putExtra("game",g.json().toString())).create().get();
  a.sourceLang="en";a.targetLang="vi";
  String code="【T01】 B1F",line="Start Game",translation="Bắt đầu trò chơi";
  a.catalog=new TranslationCore.Catalog();a.catalog.context.put(line,"System.rvdata2/@terms");a.catalog.context.put(code,"MapInfos.rvdata2/10/@name");
  LinkedHashMap<String,String> entries=new LinkedHashMap<>();entries.put(code,"【】 T01 b1f");entries.put(line,translation);
  a.dictFile=new File(a.getCacheDir(),"old-dictionary.json");yuri.vnsvault.shared.TranslationStorage.write(a.dictFile,new JSONObject(entries).toString());
  a.dict.clear();a.load();a.pruneVisibleDictionary();
  assertFalse(a.dict.containsKey(code));assertEquals(translation,a.dict.get(line));
  assertTrue(new JSONObject(TranslationCore.read(a.dictFile)).has(code)); // no silent data deletion
  assertFalse(a.workshopSource(code,"MapInfos.rvdata2/10/@name"));
  assertTrue(a.workshopSource(line,"System.rvdata2/@terms"));
  a.mergeVisibleDictionary(entries);assertFalse(a.dict.containsKey(code));assertEquals(translation,a.dict.get(line));
  a.apiMode="Google ML Kit (offline)";assertEquals("mlkit",a.workshopLiveChoice());
  a.apiMode="Index-Translate (API miễn phí)";a.indexModel="Index-Translate-2B";assertEquals("index2",a.workshopLiveChoice());
  a.indexModel="Index-Translate-35B-A3B";assertEquals("index35",a.workshopLiveChoice());
  a.apiMode="AI (OpenAI compatible)";assertEquals("ai",a.workshopLiveChoice());
 }
}
