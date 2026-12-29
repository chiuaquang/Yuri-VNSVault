package yuri.vnsvault.vn;
import java.io.File;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

public final class GameLanguageDetectionTest {
 static int count;
 static void ok(boolean yes,String msg){if(!yes)throw new AssertionError(msg);System.out.println("PASS "+msg);count++;}
 static TranslationCore.Catalog catalog(String... lines){TranslationCore.Catalog c=new TranslationCore.Catalog();for(String line:lines)c.context.put(line,"Map001.json/event 401/0");return c;}
 public static void main(String[] args)throws Exception{
  AtomicInteger calls=new AtomicInteger();
  GameLanguageDetection.Result english=GameLanguageDetection.analyze(catalog("An old friend arrived at the village yesterday.","We need to finish our work before tomorrow morning.","Please tell me where the treasure is hidden."),s->{calls.incrementAndGet();return "en";});
  ok("en".equals(english.source)&&english.candidates.equals(Collections.singletonList("en")),"Concrete English suggestion on explicit action");
  ok(calls.get()<=10&&english.coverage==100,"Bounded local identification; full sample evidence reported");
  GameLanguageDetection.Result japanese=GameLanguageDetection.analyze(catalog("今日はまるで夢のようです。","あなたはどうしてそんなことをするのですか。","この村には秘密が隠されています。","Start game","Options"),s->"und");
  ok("ja".equals(japanese.source),"Japanese conversation beats incidental English menu");
  GameLanguageDetection.Result korean=GameLanguageDetection.analyze(catalog("오늘은 정말 아름다운 날입니다.","우리는 함께 여행을 떠나기로 했어요.","친구가 기다리고 있어요. 빨리 가세요."),s->"und");
  ok("ko".equals(korean.source),"Distinct Hangul yields Korean without provider calls");
  GameLanguageDetection.Result mixed=GameLanguageDetection.analyze(catalog("この村で友達と暮らしています。","今日はまるで夢のようです。","This adventure begins on the island across the sea.","We will never forget the wonderful adventure together."),s->"en");
  ok(mixed.source.isEmpty()&&mixed.candidates.contains("en")&&mixed.candidates.contains("ja"),"Mixed game requires an explicit candidate choice; no arbitrary source");
  GameLanguageDetection.Result traditional=GameLanguageDetection.analyze(catalog("這個國家的朋友們還在這裡等待。","書寫這些話讓我們學會關心別人。","今天請把書帶來，對每個朋友說話。"),s->"zh");
  ok("zh-TW".equals(traditional.source),"Generic zh is resolved only with Traditional-specific characters");
  GameLanguageDetection.Result simplified=GameLanguageDetection.analyze(catalog("这个国家的朋友们还在这里等待。","书写这些话让我们学会关心别人。","今天请把书带来，对每个朋友说话。"),s->"zh");
  ok("zh-CN".equals(simplified.source),"Generic zh resolves Simplified-specific characters");
  GameLanguageDetection.Result han=GameLanguageDetection.analyze(catalog("今日山川日月風雨。","人心民生活在天地之中。","春水秋花夏木冬日。"),s->"zh");
  ok(han.source.isEmpty()&&han.candidates.contains("zh-CN")&&han.candidates.contains("zh-TW"),"Ambiguous Han script never blindly defaults to Simplified Chinese");
  TranslationCore.Catalog unsafe=catalog("Hello there my friends, welcome to this town.","The user has chosen the key in the inventory.");
  unsafe.context.put("This is not game dialogue and should never be sent.","Map001.json/event 355/0");
  unsafe.context.put("Another invalid row with the title in source context.","System.json/variables/0");
  unsafe.context.put("Excluded by extraction.","Map001.json/event 401/0");unsafe.rejected.add("Excluded by extraction.");
  GameLanguageDetection.analyze(unsafe,s->{ok(!s.contains("never be sent")&&!s.contains("Another invalid")&&!s.contains("Excluded"),"Script, editor and rejected rows are never passed to detector");return "en";});
  GameLanguageDetection.Result unknown=GameLanguageDetection.analyze(catalog("Name","Yes","No","HP"),s->{throw new AssertionError("Short ambiguous menu should not reach language ID");});
  ok(unknown.source.isEmpty()&&unknown.candidates.isEmpty(),"Too little text leaves the selected source unchanged");
  TranslationCore.Catalog many=new TranslationCore.Catalog();for(int i=0;i<2000;i++)many.context.put("This is a long enough dialogue sentence from our test game, with some varied characters "+i+" that could be used to classify the text.","Map001.json/event 401/0");
  AtomicInteger bounded=new AtomicInteger();GameLanguageDetection.Result limited=GameLanguageDetection.analyze(many,s->{ok(s.length()<=1000,"Detector gets a bounded chunk");bounded.incrementAndGet();return "en";});
  ok(limited.sampleRows<=72&&bounded.get()<=10&&"en".equals(limited.source),"Huge monolingual catalog resolves correctly with at most 72 sampled rows and 10 calls");
  // Actual original text ingestion; the detector must not sample generated
  // Ren'Py localization or modify either source or translated files.
  File root=Files.createTempDirectory("yuri-lang-detect").toFile();
  try{
   File gameFolder=new File(root,"game");gameFolder.mkdirs();File original=new File(gameFolder,"script.rpy");
   String orig="label start:\n    \"この村には秘密が隠されています。\"\n    \"今日はまるで夢のようです。\"\n    \"あなたはどうしてそんなことをするのですか。\"\n";Files.writeString(original.toPath(),orig);
   File vi=new File(gameFolder,"tl/vietnamese/script.rpy");vi.getParentFile().mkdirs();String translated="translate vietnamese strings:\n    old \"This is not original dialogue.\"\n    new \"Bản dịch tiếng Việt.\"\n";Files.writeString(vi.toPath(),translated);
   Game g=Game.detect(root);ok(g!=null&&g.engine.equals("Ren'Py"),"Fixture detected by real RenPy engine parser");
   GameLanguageDetection.Result got=GameLanguageDetection.detect(g,s->{ok(!s.contains("Bản dịch")&&!s.contains("not original"),"No target-language localization is read by detector");return "und";});
   ok(got.source.equals("ja")&&Files.readString(original.toPath()).equals(orig)&&Files.readString(vi.toPath()).equals(translated),"One-shot inspection reads original dialogue only and leaves both script files unchanged");
  }finally{FilesUtil.remove(root);}
  System.out.println("Game language detection: "+count+" checks passed");
 }
}
