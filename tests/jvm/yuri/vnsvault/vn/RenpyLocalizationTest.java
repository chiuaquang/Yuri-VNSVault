package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import java.util.*;
public class RenpyLocalizationTest {
 static int n;static void ok(boolean b,String label){if(!b)throw new AssertionError(label);n++;System.out.println("PASS "+label);}
 static void put(File f,String s)throws Exception{f.getParentFile().mkdirs();Files.write(f.toPath(),s.getBytes("UTF-8"));}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("renpy-localized").toFile();
  File base=new File(root,"game/script.rpy");put(base,"label start:\n    e \"日本語\"\n");
  File eng=new File(root,"game/tl/english/chapter/day1.rpy");
  String text="# Source\ntranslate english start_abc:\n    # e \"日本語\"\n    e happy \"Hello [name].\"\n    \"Alice\" \"Welcome!\"\n\ntranslate english strings:\n    old \"日本語\"\n    new \"New Game\"\n    old \"Another\"\n    new \"Options\"\n\ntranslate english other_id:\n    \"Keep English if not translated\"\n";
  put(eng,text);put(new File(root,"game/tl/chinese/script.rpy"),"translate chinese start_abc:\n    e \"中文\"\n");
  Game g=Game.detect(root);ok(g!=null&&g.engine.equals("Ren'Py"),"RenPy with tl/english detected");
  TranslationCore.Catalog cat=new TranslationCore.Catalog();ok(RenpyLocalization.preferred(g,cat),"English localization preferred");
  ok(cat.context.keySet().equals(new LinkedHashSet<>(Arrays.asList("Hello [name].","Welcome!","New Game","Options","Keep English if not translated"))),"Only English new values, dialogue and quoted speaker; old/source other language ignored");
  Map<String,String> dict=new LinkedHashMap<>();dict.put("Hello [name].","Xin chào [name].");dict.put("Welcome!","Chào mừng!");dict.put("New Game","Trò chơi mới");dict.put("Options","Tùy chọn");
  File dest=RenpyLocalization.write(g,dict), f=new File(dest,"chapter/day1.rpy");
  ok(f.isFile(),"Original relative .rpy filename preserved");
  String result=TranslationCore.read(f);ok(result.contains("translate vietnamese start_abc:")&&result.contains("e happy \"Xin chào [name].\"")&&result.contains("\"Alice\" \"Chào mừng!\""),"Identical dialogue ID, expression and named speaker preserved");
  ok(result.contains("old \"日本語\"")&&result.contains("new \"Trò chơi mới\"")&&!result.contains("translate english"),"Native string keys retained and target header changed");
  ok(!result.contains("other_id"),"Untranslated blocks not falsely generated");
  ok(RenpyLocalization.readVietnamese(g).equals(dict),"Import existing RPY into English dictionary");
  ok(TranslationCore.read(eng).equals(text)&&TranslationCore.read(base).contains("日本語"),"English and base scripts unchanged");
  File external=new File(dest,"external.rpy");put(external,"translate vietnamese other_id:\n    \"Bản dịch thủ công\"\n");
  dict.put("Keep English if not translated","Không ghi đè");RenpyLocalization.write(g,dict);
  ok(TranslationCore.read(external).contains("Bản dịch thủ công")&&!TranslationCore.read(f).contains("other_id"),"Existing external translation ID protected");
  ok(RenpyLocalization.decode("Line\\nA\\\"B").equals("Line\nA\"B")&&RenpyLocalization.encode("Line\nA\"B",'\"').equals("Line\\nA\\\"B"),"Preserve RenPy quotes and escapes");
  File spanishBase=new File(root,"spanish");put(new File(spanishBase,"game/script.rpy"),"label start:\n    n \"Hola mundo\"\n");
  put(new File(spanishBase,"game/tl/english/chapter.rpy"),"translate english start_id:\n    # n \"Hola mundo\"\n    n \"Hello world\"\n\ntranslate english strings:\n    old \"Salir\"\n    new \"Exit\"\n    old \"Sin traducción\"\n    new \"\"\n");
  Game sg=Game.detect(spanishBase);TranslationCore.Catalog sc=new TranslationCore.Catalog();RenpyLocalization.preferred(sg,sc);
  ok(sc.context.keySet().equals(new LinkedHashSet<>(Arrays.asList("Hello world","Exit"))),"Strict English catalog: no Spanish comments, old keys or blank fallback");
  File oldScript=new File(spanishBase,"game/tl/vietnamese/chapter.rpy");
  put(oldScript,RenpyLocalization.MARK+"\ntranslate vietnamese start_id:\n    n \"Sai nguồn\"\n");
  ok(RenpyLocalization.readVietnamese(sg).isEmpty(),"Legacy generated Spanish translation is not imported as English");
  Map<String,String> mixed=new LinkedHashMap<>();mixed.put("Hola mundo","Sai nguồn");mixed.put("Salir","Sai nguồn");
  RenpyLocalization.write(sg,mixed);
  ok(!TranslationCore.read(oldScript).contains("start_id")&&new File(oldScript.getParentFile(),"Yuri/chapter.rpy.yuri-legacy.bak").isFile(),"Legacy output disabled and backed up when only Spanish cache is available");
  mixed.put("Hello world","Xin chào thế giới");mixed.put("Exit","Thoát");RenpyLocalization.write(sg,mixed);
  String good=TranslationCore.read(oldScript);
  ok(good.contains("# n \"Hello world\"")&&good.contains("n \"Xin chào thế giới\"")&&!good.contains("Hola mundo")&&!good.contains("Sai nguồn"),"Export English comment and translate only English key");
  ok(good.contains("old: khóa gốc Ren’Py")&&good.contains("KHÔNG phải nguồn")&&good.contains("new: bản tiếng Việt"),"Generated RPY clearly explains the original key and English translation source");
  ok(good.contains("# English: \"Exit\"")&&good.contains("old \"Salir\"")&&good.contains("new \"Thoát\""),"Keep engine original string lookup ID but display English source");
  // MV has native www/data and MZ has root data; verify portable actual database.
  File mv=new File(root,"mv");put(new File(mv,"www/index.html"),"<html/>");put(new File(mv,"www/js/rpg_core.js"),"// RPG Maker MV");put(new File(mv,"www/data/Actors.json"),"[null,{\"name\":\"Hero\"}]");
  Game mg=Game.detect(mv);ok(mg!=null,"MV fixture recognized");File patch=TranslationCore.exportMvFiles(mg,Collections.singletonMap("Hero","Anh hùng"),new File(root,"patches"));ok(new File(patch,"www/data/Actors.json").isFile()&&TranslationCore.read(new File(patch,"www/data/Actors.json")).contains("Anh hùng"),"MV patch retains www/data and translated JSON");ok(TranslationCore.read(new File(mv,"www/data/Actors.json")).contains("Hero"),"MV original preserved");
  File zip=new File(root,"native-patch.zip");RenpyLocalization.zip(g,dict,zip);try(java.util.zip.ZipFile z=new java.util.zip.ZipFile(zip)){ok(z.getEntry("game/tl/vietnamese/chapter/day1.rpy")!=null&&z.getEntry("game/script.rpy")==null,"RenPy patch ZIP contains localization only");}
  File mz=new File(root,"mz");put(new File(mz,"index.html"),"<html/>");put(new File(mz,"js/rmmz_core.js"),"// RPG Maker MZ");put(new File(mz,"data/Items.json"),"[null,{\"name\":\"Potion\"}]");Game mzGame=Game.detect(mz);ok(mzGame!=null&&mzGame.engine.equals("RPG Maker MZ"),"MZ fixture recognized");File mzPatch=TranslationCore.exportMvFiles(mzGame,Collections.singletonMap("Potion","Thuốc"),new File(root,"patches"));ok(TranslationCore.read(new File(mzPatch,"data/Items.json")).contains("Thuốc"),"MZ native data folder preserved");
  put(new File(dest,"foreign.rpyc"),"compiled only");boolean blocked=false;try{RenpyLocalization.write(g,dict);}catch(IOException e){blocked=true;}ok(blocked,"No conflicting export over uninspectable compiled Vietnamese scripts");
  put(new File(mz,"data/Animations.json"),"[null,{\"name\":\"Spark\"}]");put(new File(mz,"data/Tilesets.json"),"[null,{\"name\":\"Town\"}]");put(new File(mz,"data/Map001.json"),"{\"displayName\":\"Old Town\",\"events\":[]}");
  File stable=new File(root,"patch-auto-vi");Map<String,String> progress=new LinkedHashMap<>();progress.put("Potion","Thuốc");MvPatchWriter.writeNow(mzGame,stable,progress);
  ok(new File(stable,"data/Animations.json").isFile()&&new File(stable,"data/Tilesets.json").isFile()&&new File(stable,"data/Map001.json").isFile(),"Stable output includes animations, tilesets and maps");
  progress.put("Old Town","Phố cổ");MvPatchWriter.request(mzGame,stable,progress);long until=System.currentTimeMillis()+5000;while(!TranslationCore.read(new File(stable,"data/Map001.json")).contains("Phố cổ")&&System.currentTimeMillis()<until)Thread.sleep(30);ok(TranslationCore.read(new File(stable,"data/Map001.json")).contains("Phố cổ"),"Incremental export automatically updates same native map");
  ok(TranslationCore.read(new File(mz,"data/Map001.json")).contains("Old Town"),"Progressive output does not alter original");
  String longLine="a".repeat(6000);ok(RenpyLocalization.decode(longLine).equals(longLine)&&RenpyLocalization.QUOTE.matcher("\""+longLine+"\"").matches(),"Long text parser does not overflow stack");
  File multi=new File(root,"multiline");put(new File(multi,"game/script.rpy"),"label start:\n    e \"Original dialogue.\"\n");
  File enMulti=new File(multi,"game/tl/english/chapter/day2.rpy");
  put(enMulti,"translate english garden_full:\n    # e \"Original dialogue.\"\n    e \"(Is the garden still open?\n      I hoped [name] would come.)\"\n    e \"First part. \" \"Second part.\"\n    e \"\"\"A long\n        triple quoted message.\"\"\"\n    voice \"audio/voice.ogg\"\n    python:\n        \"Never translate this code.\"\n\ntranslate english strings:\n    old \"Old key\n        continued.\"\n    new \"Menu entry\n        continued.\"\n");
  Game multiGame=Game.detect(multi);TranslationCore.Catalog mc=new TranslationCore.Catalog();RenpyLocalization.preferred(multiGame,mc);
  String longSource="(Is the garden still open? I hoped [name] would come.)",adjacent="First part. Second part.",triple="A long triple quoted message.",menu="Menu entry continued.";
  ok(mc.context.keySet().equals(new LinkedHashSet<>(Arrays.asList(longSource,adjacent,triple,menu))),"Logical statements extract complete multiline/adjacent/triple strings, not code or old keys");
  ok(mc.context.get(longSource).endsWith("day2.rpy:3"),"Multiline source references start line and original path");
  Map<String,String> multiDict=new LinkedHashMap<>();multiDict.put(longSource,"(Vườn còn mở không? Tôi mong [name] tới.)");multiDict.put(adjacent,"Phần đầu. Phần hai.");multiDict.put(triple,"Một lời thoại dài.");multiDict.put(menu,"Mục menu tiếp theo.");
  File multiTarget=new File(RenpyLocalization.write(multiGame,multiDict),"chapter/day2.rpy");String exported=TranslationCore.read(multiTarget);
  ok(exported.contains("translate vietnamese garden_full:")&&exported.contains("e \"(Vườn còn mở không? Tôi mong [name] tới.)\"")&&!exported.contains("\n      I hoped")&&exported.contains("voice \"audio/voice.ogg\"")&&exported.contains("Never translate this code."),"Native multiline export preserves block ID, controls and code; removes original continuation lines");
  ok(exported.contains("old \"Old key continued.\"")&&exported.contains("new \"Mục menu tiếp theo.\"")&&RenpyLocalization.readVietnamese(multiGame).equals(multiDict),"Native multilingual old/new keys and round-trip import retained");
  File plain=new File(root,"base-multi");put(new File(plain,"game/script.rpy"),"label start:\n    e \"First line\n      continued.\"\n    menu:\n        \"Leave the garden\n         now\":\n            pass\n    python:\n        \"Ignored code string.\"\n");
  TranslationCore.Catalog pc=TranslationCore.extract(Game.detect(plain));
  ok(pc.context.containsKey("First line continued.")&&pc.context.containsKey("Leave the garden now")&&!pc.context.containsKey("Ignored code string."),"Base English RenPy workshop extracts multiline dialogue/choices, not Python");
  File compiled=new File(root,"compiled-english");put(new File(compiled,"game/script.rpy"),"label start:\n    e \"Texto original.\"\n");put(new File(compiled,"game/tl/english/chapter/scene.rpyc"),"compiled localization");
  Game compiledGame=Game.detect(compiled);TranslationCore.Catalog cc=new TranslationCore.Catalog();
  ok(RenpyLocalization.preferred(compiledGame,cc)&&cc.context.isEmpty()&&!cc.errors.isEmpty(),"Compiled-only English localization keeps source selected and permits runtime-only extraction");
  File privateFiles=new File(root,"runtime-app");RenpyRuntimeCapture.merge(privateFiles,compiledGame.id,"en",Collections.singletonList("A new line appeared in history."));
  TranslationCore.Catalog runtimeOnly=WorkshopCache.withRenpyRuntime(privateFiles,compiledGame.id,compiledGame.engine,"en",cc);
  ok(runtimeOnly.context.containsKey("A new line appeared in history.")&&!runtimeOnly.context.containsKey("Texto original."),"Compiled-only English workshop can recover captured text without parsing foreign base script");
  System.out.println("REN'PY LOCALIZATION PASSES: "+n);
 }
}
