package yuri.vnsvault.vn;
import android.app.Activity;
import android.content.SharedPreferences;
import java.io.File;
import java.util.*;
import yuri.vnsvault.shared.LiveChoices;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=34)
public class YuriFreeUiTest {
 @Test public void retiredModelNotInListsOrApiConfiguration()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  assertFalse(Arrays.asList(LiveChoices.IDS).contains("yuri-free"));
  assertFalse(Arrays.asList(LiveChoices.LABELS).contains("Yuri DeepSeek Free"));
  assertTrue(Arrays.asList(LiveChoices.IDS).contains("ai"));
  assertTrue(Arrays.asList(LiveChoices.IDS).contains("bing"));
  try{ModelSettings.get(a,"yuri-free");fail("Retired model profile must not load");}catch(ProviderFailure expected){}
  a.finish();
 }
 @Test public void oldSelectionsDisableLiveButKeepDictionaryAndOtherModels()throws Exception{
  Activity a=Robolectric.buildActivity(Activity.class).setup().get();
  File root=new File(a.getCacheDir(),"retired-model");root.mkdirs();
  Game mv=new Game("MV","RPG Maker MV",root,"index.html"),rgss=new Game("RGSS","RPG Maker VX Ace",root,"Game.exe"),renpy=new Game("Renpy","Ren'Py",root,"game.exe"),other=new Game("Other","RPG Maker MZ",root,"index.html"),inherited=new Game("Inherited","TyranoScript",root,"index.html");
  SharedPreferences p=a.getSharedPreferences("translation",0),models=a.getSharedPreferences("translation_models",0);
  models.edit().putString("rpg-default","yuri-free").commit();
  p.edit().putBoolean(mv.id,true).putBoolean(mv.id+"-live",true).putString(mv.id+"-live-provider","yuri-free").putBoolean(rgss.id,true).putBoolean(rgss.id+"-rgss-live",true).putString(rgss.id+"-rgss-live-choice","yuri-free").putBoolean(renpy.id,true).putBoolean(renpy.id+"-dictionary-only",false).putString(renpy.id+"-renpy-live-choice","yuri-free").putBoolean(other.id,true).putString(other.id+"-live-provider","bing").putBoolean(other.id+"-live",true).putBoolean(inherited.id,true).putBoolean(inherited.id+"-live",true).commit();
  ModelSettings.retireYuriFree(a,Arrays.asList(mv,rgss,renpy,other,inherited));
  for(Game g:Arrays.asList(mv,rgss,renpy,inherited)){assertTrue(p.getBoolean(g.id,false));assertTrue(p.getBoolean(g.id+"-dictionary-only",false));assertFalse(p.getBoolean(g.id+"-live",false));assertFalse(p.getBoolean(g.id+"-rgss-live",false));assertEquals("mlkit",ModelSettings.gameChoice(a,g));}
  assertEquals("bing",ModelSettings.gameChoice(a,other));assertTrue(p.getBoolean(other.id+"-live",false));assertEquals("mlkit",ModelSettings.defaultChoice(a,false));a.finish();
 }
}
