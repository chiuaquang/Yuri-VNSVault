package yuri.vnsvault.vn;
import android.content.Context;
import android.content.SharedPreferences;
import java.io.File;
import java.util.*;
import org.json.*;

public final class TranslationPromptTest {
 static int count;
 static void ok(boolean b,String name){if(!b)throw new AssertionError(name);System.out.println("PASS "+name);count++;}
 static final class Prefs extends SharedPreferences{
  final Map<String,String> values=new HashMap<>();
  @Override public String getString(String k,String v){return values.getOrDefault(k,v);}
  @Override public Editor edit(){return new Editor(){
   @Override public Editor putString(String k,String v){values.put(k,v);return this;}
   @Override public Editor remove(String k){values.remove(k);return this;}
  };}
 }
 public static void main(String[] a)throws Exception{
  Prefs pref=new Prefs();
  Context c=new Context(new File(System.getProperty("java.io.tmpdir")),new File(".")){
   @Override public SharedPreferences getSharedPreferences(String n,int m){return pref;}
  };
  ok(TranslationPrompt.get(c).equals(TranslationPrompt.DEFAULT),"Default shared prompt");
  String rule="# AGENT.md\nDịch mượt, giữ tên nhân vật.";
  TranslationPrompt.save(c,rule);
  ok(TranslationPrompt.get(c).equals(rule),"Global Markdown rules persist via settings");
  String both=TranslationPrompt.combine(c,"Separate game style");
  ok(both.contains(rule)&&both.contains("Separate game style"),"Shared and game-specific rules compose");
  String compulsory=TranslationLanguage.aiDirection("en","vi");
  String sys=TranslationPrompt.system("en","vi",both,"hero = anh hùng");
  ok(sys.contains(rule)&&sys.contains("hero = anh hùng")&&sys.endsWith(compulsory)&&sys.contains("Mandatory constraints override"),"OpenAI protocol overrides rules");
  String ix=IndexTranslate.request(Collections.singletonList("Example"),"en","vi",IndexTranslate.MODELS[0],both,"Gloss").getJSONArray("messages").getJSONObject(0).getString("content");
  ok(ix.contains(rule)&&ix.contains("Gloss")&&ix.contains("越南语")&&ix.contains("规则优先级"),"Index protocol retains shared prompt and mandatory target");
  ok(sys.contains("Return ONLY a JSON object")&&sys.contains("include every id"),"AI schema explicitly fixed after custom prompt");
  String partial=new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",new JSONObject().put("content","{\"2\":\"Ba\",\"0\":\"Một\"}")))).toString();
  ok(TranslationPrompt.parseAi(partial,3).equals(Arrays.asList("Một","","Ba")),"AI partial indexed reply preserves exact mapping");
  String huge=String.join("",Collections.nCopies(TranslationPrompt.MAX_LENGTH+1,"a"));
  boolean denied=false;try{TranslationPrompt.save(c,huge);}catch(IllegalArgumentException expected){denied=true;}
  ok(denied&&TranslationPrompt.get(c).equals(rule),"Oversized rules are rejected without loss");
  TranslationPrompt.save(c,"  ");
  ok(TranslationPrompt.get(c).equals(TranslationPrompt.DEFAULT),"Reset default");
  System.out.println("TOTAL PROMPT PASS: "+count);
 }
}
