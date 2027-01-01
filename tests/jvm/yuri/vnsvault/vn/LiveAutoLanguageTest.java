package yuri.vnsvault.vn;
import java.util.*;
import org.json.*;
public class LiveAutoLanguageTest {
 static int passed;
 static void ok(boolean b,String s){if(!b)throw new AssertionError(s);System.out.println("PASS "+s);passed++;}
 static class Transport implements LiveTranslationSession.Transport {
  int calls,detects;List<String> from=new ArrayList<>();
  boolean missingJapanese;
  public String detect(String sample){detects++;if(sample.contains("今天天气"))return "zh";if(sample.contains("繁體中文"))return "zh-Hant";if(sample.contains("Bonjour")||sample.contains("français"))return "fr";if(sample.contains("tôi đang"))return "vi";if(sample.contains("The door")||sample.contains("English words"))return "en";return "und";}
  public String mlkit(String t,String s,String d)throws Exception{calls++;from.add(s);if("ja".equals(s)&&missingJapanese)throw new ProviderFailure("ML Kit chưa tải: Tiếng Nhật (ja)",true);return "Đã dịch "+calls;}
  public String http(String u,String b,String a){throw new AssertionError("Unexpected online provider");}
  public String offline(String p,String t,String f,String to){throw new AssertionError("Unexpected provider");}
 }
 static JSONArray lines(String... s){return new JSONArray(Arrays.asList(s));}
 public static void main(String[] args)throws Exception{
  Transport t=new Transport();
  try(LiveTranslationSession s=new LiveTranslationSession(null,"auto","vi","mlkit","","","",t)){
   for(int i=0;i<5;i++)s.translate(lines("RPG Maker VX","Menu"));
   ok(s.enabled&&t.calls==0,"Ambiguous title text never shuts down ML Kit live session");
   s.observeSourceContext(Arrays.asList("New Game","Continue","Shutdown"));
   JSONObject r=s.translate(lines("New Game","Continue"));
   ok(s.enabled&&r.getJSONObject("translations").length()==2&&t.from.equals(Arrays.asList("en","en")),"Stock English title menu translates without ML Kit language-ID success");
   r=s.translate(lines("The door is locked and I cannot open it.","日本語の台詞を翻訳します。","Bonjour, je parle français ici."));
   ok(r.getJSONObject("translations").length()==3&&t.from.subList(2,5).equals(Arrays.asList("en","ja","fr")),"Auto recognizes each language in a mixed game, not one pinned language");
   int calls=t.calls;
   r=s.translate(lines("tôi đang đi về nhà và ăn cơm."));
   ok(t.calls==calls&&r.getJSONObject("translations").getString("tôi đang đi về nhà và ăn cơm.").equals("tôi đang đi về nhà và ăn cơm."),"Already-target-language row is retained without calling model");
  }
  Transport mixed=new Transport();
  try(LiveTranslationSession s=new LiveTranslationSession(null,"auto","vi","mlkit","","","",mixed)){
   JSONObject r=s.translate(lines("안녕하세요 오늘 집에 갑니다.","Name","Rent","김","People","Continue"));
   ok(r.getJSONObject("translations").length()==6&&mixed.from.equals(Arrays.asList("ko","en","en","ko","en","en")),"Auto routes Korean dialogue, single-syllable name, and short English UI to their own models");
   LiveAutoLanguage lang=new LiveAutoLanguage();lang.choose("안녕하세요 오늘 집에 갑니다.",v->"ko");
   ok(lang.choose("Abcde",v->"und").isEmpty(),"Unclassified Latin label never inherits Korean context");
  }
  Transport m=new Transport();m.missingJapanese=true;
  try(LiveTranslationSession s=new LiveTranslationSession(null,"auto","vi","mlkit","","","",m)){
   JSONObject r=s.translate(lines("日本語の台詞です。","The door is locked and I cannot open it."));
   ok(s.enabled&&r.getJSONObject("translations").has("The door is locked and I cannot open it.")&&!r.getJSONObject("translations").has("日本語の台詞です。"),"Missing Japanese pack does not block available English translation");
   ok(r.getString("error").contains("ML Kit chưa tải"),"Missing model has actionable row status");
  }
  for(String selected:Arrays.asList("zh-CN","zh-TW")){
   Transport cn=new Transport();
   try(LiveTranslationSession s=new LiveTranslationSession(null,selected,"vi","mlkit","","","",cn)){
    JSONObject r=s.translate(lines("今天天气很好，我们一起散步。","日本語の台詞です。","The door is locked and I cannot open it."));
    ok(r.getJSONObject("translations").length()==1&&cn.from.equals(Collections.singletonList("zh")),"Generic Han detection honors explicit "+selected+" and skips recognized Japanese/English");
    ok(s.acceptsExplicitSource("繁體中文的文字測試。")==selected.equals("zh-TW"),"Confident traditional Chinese source remains strict");
   }
  }
  Transport e=new Transport();
  try(LiveTranslationSession s=new LiveTranslationSession(null,"en","vi","mlkit","","","",e)){
   JSONObject r=s.translate(lines("The door is locked and I cannot open it.","日本語の台詞です。","Bonjour, je parle français ici."));
   ok(r.getJSONObject("translations").length()==1&&e.from.equals(Collections.singletonList("en")),"Explicit English source never translates recognized Japanese or French");
  }
  Transport localized=new Transport(){@Override public String detect(String sample){detects++;return "fr";}};
  try(LiveTranslationSession s=new LiveTranslationSession(null,"en","vi","mlkit","","","",localized)){
   ok(s.acceptsExplicitSource("Mayonnaise Addiction","lang/en/Items.json/282/name"),"Explicit English pack takes priority over ambiguous short label classifier");
   ok(s.acceptsExplicitSource("Arf arf arrrf!","lang/en/Map001.json/overlay/1/page/0/slot/1"),"Localized interjection remains eligible rather than falsely excluded");
   ok(s.acceptsExplicitSource("Open the door. [name]","data_en/Map001.json/event 401"),"Language-specific MV data uses the selected locale");
   ok(!s.acceptsExplicitSource("日本語の台詞です。","lang/en/Map001.json/overlay/1/page/0/slot/1"),"Genuinely foreign-script dialogue remains excluded from English");
   ok(!s.acceptsExplicitSource("Привет как дела","lang/en/Map001.json/overlay/1/page/0/slot/1"),"Cyrillic remains foreign in English pack");
   ok(!s.acceptsExplicitSource("Bonjour le monde","Map001.json/event 401"),"Unqualified mixed game retains strict per-row filtering");
   ok(!s.acceptsExplicitSource("Bonjour le monde","lang/fr/Map001.json/overlay/1/page/0/slot/1"),"Other language folder cannot override selected source");
  }
  Transport g=new Transport();
  try(LiveTranslationSession s=new LiveTranslationSession(null,"auto","vi","mlkit","","","",g)){
   s.offerCatalogSource(Arrays.asList("The door is locked and I cannot open it.","More English words in a full sentence."));
   JSONObject r=s.translate(lines("Continue"));
   ok(r.getJSONObject("translations").has("Continue")&&g.from.equals(Collections.singletonList("en")),"Weak runtime label uses longer existing workshop context");
  }
  Transport unknown=new Transport();
  try(LiveTranslationSession s=new LiveTranslationSession(null,"auto","vi","mlkit","","","",unknown)){
   JSONObject r=s.translate(lines("あいうえおのテキスト"));
   ok(r.getJSONObject("translations").length()==1&&unknown.from.get(0).equals("ja"),"Kana identifies Japanese without pinning source");
   r=s.translate(lines("Bonjour, je parle français ici."));
   ok(r.getJSONObject("translations").length()==1&&unknown.from.get(1).equals("fr"),"Later substantive dialogue can change language");
  }
  Transport prefetch=new Transport();
  try(LiveTranslationSession s=new LiveTranslationSession(null,"en","vi","mlkit","","","",prefetch)){
   JSONObject r=s.translate(lines("The door opens now.","The door closes next.","The door stays locked."),v->{},()->prefetch.calls>=1);
   ok(prefetch.calls==1&&r.getJSONObject("translations").length()==1&&s.invalidRows.isEmpty(),"Foreground arrival interrupts speculative ML Kit batch after one completed sentence");
   r=s.translate(lines("The door closes next."));
   ok(prefetch.calls==2&&r.getJSONObject("translations").length()==1,"Unattempted prediction remains eligible as next visible line");
  }
  Set<String> saved=new HashSet<>();
  AutoTranslationQueue.Result q=AutoTranslationQueue.run(Arrays.asList("Missing Japanese dialogue","Second English dialogue"),1,b->{if(b.get(0).startsWith("Missing"))throw new ProviderFailure.RowDeferred("ML Kit chưa tải Nhật",false);return Arrays.asList("Bản dịch");},new AutoTranslationQueue.Store(){public boolean has(String s){return saved.contains(s);}public void accept(Map<String,String> values){saved.addAll(values.keySet());}},new AutoTranslationQueue.Control(){public void await(){}public void backoff(long ms,String reason){throw new AssertionError("A missing model cannot trigger network backoff");}public void report(int retries,int failed,String reason){}});
  ok(!q.stopped&&q.remaining==1&&saved.contains("Second English dialogue"),"Full-game queue continues other languages after an unavailable model");
  System.out.println("TOTAL LIVE AUTO LANGUAGE PASS: "+passed);
 }
}
