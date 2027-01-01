package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.json.*;

public class GameTextSafetyTest {
    private static void ok(boolean condition,String label){if(!condition)throw new AssertionError(label);System.out.println("PASS "+label);}
    static void write(File file,String text)throws Exception{file.getParentFile().mkdirs();Files.write(file.toPath(),text.getBytes(StandardCharsets.UTF_8));}
    static byte[] object(String cls,String name)throws Exception{
        ByteArrayOutputStream b=new ByteArrayOutputStream();b.write(4);b.write(8);b.write('o');CoreTest.sym(b,cls);MarshalScanner.length(b,1);CoreTest.sym(b,"@name");CoreTest.str(b,name);return b.toByteArray();
    }
    public static void main(String[] args)throws Exception{
        String[] denied={"【T01】 B1F","【T01】 2F","【D07】 B1F","A12","Map003","B2F","2F","x_code","hero_hp","立ち絵H(特定)_ハコ-","---開始1---","◆◆戦闘カットイン文章②◆◆","①Hイベント開始①","\\CE[148]","\\SE[ba__ガラスが割れる1]","foo.png","Graphics/Characters/Actor1","// marker","$game_variables[2] = 1","let x = 3","battlebacks2","<name>"};
        for(int i=0;i<denied.length;i++)if(TranslationCore.useful(denied[i]))throw new AssertionError("Standalone code accepted at index "+i);
        ok(true,"Reject standalone map IDs, paths, annotations and engine expressions");
        for(String formula:new String[]{"100 + textSize * 10","base + rate * 2","(textSize + 1) * 10","speed - 1","value >= 5","foo.bar + 1","a ? b : c","Hello world\n100 + textSize * 10"}){
            if(TranslationCore.useful(formula)||TranslationCore.valid(formula,formula.replace("textSize","Textsize")))throw new AssertionError("Executable arithmetic accepted: "+formula);
        }
        ok(true,"MZ/MV plugin arithmetic and mixed code lines rejected before provider, cache or export");
        ok(!TranslationCore.valid("Normal label","100 + textSize * 10")&&TranslationCore.useful("Well-being")&&TranslationCore.useful("I have 10 apples + 2 oranges."),"Reject executable output without discarding legitimate UI and dialogue");
        String[] rubyCode={"if $game_switches[1]","unless @finished","SceneManager::Scene_Map","RPG::Actor","module Graphics","def refresh","Audio.bgm_play \"Theme\"","return true","foo();","Hello world\n$game_variables[3] = 4","battleback 2"};
        for(String code:rubyCode)if(TranslationCore.useful(code))throw new AssertionError("Ruby or mixed script accepted: "+code);
        ok(true,"Reject Ruby commands and embedded executable lines, not only JavaScript");
        ok(TranslationCore.useful("If you have time, help me.")&&TranslationCore.useful("Return to the village.")&&TranslationCore.useful("End")&&TranslationCore.useful("End of story."),"Keep ordinary conditional dialogue and menu labels");
        ok(TranslationCore.valid("Open [[지도] now.", "Mở [[Bản đồ] ngay.")&&!TranslationCore.valid("Open [[지도] now.","Mở [지도] ngay.")&&!TranslationCore.valid("Hello [name]","Xin chào [[name]"),"Preserve RenPy literal bracket escape, translate visible label, reject lost or introduced escape");
        ok(!TranslationCore.valid("Hello there","return true"),"Reject code-shaped model output before dictionary or export");
        String[] accepted={"Let me go.","Hello world","Yes","No","Well-being","Open the door, please.","Open Map003 now","Hi [player_name]","Use \\C[27] red text","Find the entrance to 【T01】 B1F."};
        for(int i=0;i<accepted.length;i++)if(!TranslationCore.useful(accepted[i]))throw new AssertionError("Natural dialogue rejected at index "+i);
        ok(true,"Keep ordinary dialogue and mixed inline tokens");
        String extra="Color #AABBCC {{actor}} %{value} \\#[font_id] end";
        String extraTranslated="Màu #AABBCC {{actor}} %{value} \\#[font_id] kết thúc";
        ok(TranslationCore.valid(extra,extraTranslated),"Preserve hex color, double-brace, Ruby format and bracket escape");
        ok(!TranslationCore.valid(extra,extraTranslated.replace("{{actor}}","{actor}"))&&!TranslationCore.valid(extra,extraTranslated.replace("#AABBCC","#000000")),"Reject altered braces or RGB tokens");
        String easyTerm="%S dealt %V %U to %O.";
        ok(TranslationCore.valid(easyTerm,"%S gây %V %U lên %O."),"EasyRPG preserves native subject/value/unit/object format placeholders");
        ok(!TranslationCore.valid(easyTerm,"%S gây %V sát thương lên %O."),"EasyRPG rejects a missing native format token");
        String easyMasked=ProtectedTranslation.mask(Collections.singletonList(easyTerm)).inputs.get(0);
        ok(!easyMasked.contains("%S")&&!easyMasked.contains("%V")&&!easyMasked.contains("%U")&&!easyMasked.contains("%O"),"No native EasyRPG format token sent to model");
        String drain="Stole %3 of %1's %2!",drainVi="Đã lấy %3 %2 của %1!";
        ok(TranslationCore.valid(drain,drainVi)&&yuri.vnsvault.shared.ManualTranslation.valid(drain,drainVi),"RPG Maker numbered arguments may reorder naturally by identity");
        ok(!TranslationCore.valid(drain,"Đã lấy %3 %2 của %2!")&&!TranslationCore.valid(drain,"Đã lấy %3 của %1!")&&!TranslationCore.valid(drain,"Đã lấy %3 %2 của %4!"),"Reject duplicate, missing or changed numbered argument");
        ok(!TranslationCore.valid("First %1\nSecond %2","Đầu %2\nSau %1")&&!TranslationCore.valid("First %1 \\C[2] second %2","Đầu %2 \\C[2] sau %1")&&!TranslationCore.valid("First %1 %s %2","Đầu %2 %s %1"),"Numbered arguments cannot cross newline, escape or anonymous argument barriers");
        ok(!TranslationCore.valid("First %1\nSecond","Đầu\nSau %1")&&!TranslationCore.valid("First %1 %01","Đầu %01 %1"),"Cannot move one numbered token across a line, or move ambiguous leading-zero code");
        ProtectedTranslation.Batch drainMask=ProtectedTranslation.mask(Collections.singletonList(drain));
        String expectedMask="Stole ⟦YURI_PH0_0_P3⟧ of ⟦YURI_PH0_1_P1⟧'s ⟦YURI_PH0_2_P2⟧!";
        ok(drainMask.inputs.get(0).equals(expectedMask),"Model receives tagged positional identities, never raw engine format tokens");
        String drainResponse="Đã lấy ⟦YURI_PH0_0_P3⟧ ⟦YURI_PH0_2_P2⟧ của ⟦YURI_PH0_1_P1⟧!";
        ok(drainMask.restore(Collections.singletonList(drainResponse)).get(0).equals(drainVi),"Masked provider result restores correct reordered MV argument identities");
        ok(drainMask.restore(Collections.singletonList(drainResponse.replace("_P2","_P1"))).get(0).isEmpty()&&drainMask.restore(Collections.singletonList(drainResponse.replace("0_2_P2","1_2_P2"))).get(0).isEmpty(),"Reject falsified marker identity and foreign-row marker");
        ProtectedTranslation.Batch blocked=ProtectedTranslation.mask(Collections.singletonList("First value %1\nSecond value %2"));
        ok(blocked.restore(Collections.singletonList("A ⟦YURI_PH0_2_P2⟧⟦YURI_PH0_1⟧B ⟦YURI_PH0_0_P1⟧")).get(0).isEmpty(),"Masked numbered markers cannot cross newline boundary");
        ProtectedTranslation.Batch controls=ProtectedTranslation.mask(Collections.singletonList("First value %1 \\C[2] second value %2"));
        ok(controls.restore(Collections.singletonList("A ⟦YURI_PH0_2_P2⟧ ⟦YURI_PH0_1⟧ B ⟦YURI_PH0_0_P1⟧")).get(0).isEmpty(),"Masked numbered markers cannot cross control boundary");
        String dynamic="<value1> points distributed\nto everyone.";
        String dynamicResult="Đã chia <value1> điểm\ncho mọi người.";
        ProtectedTranslation.Batch dynamicMask=ProtectedTranslation.mask(Collections.singletonList(dynamic));
        ok(!dynamicMask.inputs.get(0).contains("<value1>")&&!dynamicMask.inputs.get(0).contains("\n"),"DText numeric template and newline are masked before provider");
        String dynamicResponse="Đã chia ⟦YURI_PH0_0⟧ điểm⟦YURI_PH0_1⟧cho mọi người.";
        ok(dynamicMask.restore(Collections.singletonList(dynamicResponse)).get(0).equals(dynamicResult)&&TranslationCore.valid(dynamic,dynamicResult),"DText provider restore preserves numeric template and exact multiline layout");
        ok(!TranslationCore.valid(dynamic,dynamicResult.replace("<value1>","<value2>"))&&dynamicMask.restore(Collections.singletonList(dynamicResponse.replace("⟦YURI_PH0_0⟧",""))).get(0).isEmpty(),"DText rejects lost or changed numeric placeholder");
        // Real failure shape: a numeric limit and translated words are
        // immediately followed by bracketed RPG Maker escapes.
        String adjacent="\\c[2]Score: \\v[6]/100\\c[0] • Wins: \\v[8]Time(s)\\c[0]";
        String adjacentVi="\\c[2]Điểm: \\v[6]/100\\c[0] • Thắng: \\v[8]lần\\c[0]";
        ok(TranslationCore.valid(adjacent,adjacentVi),"Adjacent variable/color escapes no longer misdetected as Windows paths");
        ok(!TranslationCore.valid(adjacent,adjacentVi.replace("/100","/999")),"Numeric limit beside variable remains protected");
        ok(TranslationCore.valid("Open C:\\Game\\data.json now","Mở C:\\Game\\data.json ngay")&&!TranslationCore.valid("Open C:\\Game\\data.json now","Mở C:\\Other\\data.json ngay"),"Real Windows file path remains protected");
        String source="Find 【T01】 B1F, [player_name].\\C[27]\r\nThen open img/pictures/door.png.";
        String translated="Tìm 【T01】 B1F, [player_name].\\C[27]\r\nSau đó mở img/pictures/door.png.";
        ok(TranslationCore.valid(source,translated),"Preserve map marker, floor, actor variable, control code, file path and exact newline");
        ok(!TranslationCore.valid(source,translated.replace("B1F","Tầng 1"))&&!TranslationCore.valid(source,translated.replace("\r\n","\n"))&&!TranslationCore.valid(source,translated.replace("img/pictures/door.png","door.png")),"Reject mutation of protected tokens and newline");
        ok(!TranslationCore.valid("【D07】 B1F","Mã đã dịch"),"Polluted standalone old dictionary key rejected");
        ok(!TranslationCore.safeSource("Castle Entrance","MapInfos.rvdata2/10/@name")&&!TranslationCore.safeSource("Door event","Map003.rvdata2/@events/1/@name")&&TranslationCore.safeSource("Castle Entrance","Map003.rvdata2/@display_name")&&TranslationCore.safeSource("Castle Entrance",null),"Context rejects editor-only names but keeps visible map title");
        ProtectedTranslation.Batch masked=ProtectedTranslation.mask(Collections.singletonList(source));
        ok(!masked.inputs.get(0).contains("B1F")&&!masked.inputs.get(0).contains("player_name")&&!masked.inputs.get(0).contains("C[27]")&&!masked.inputs.get(0).contains("door.png"),"Model input receives placeholders, not actual inline game codes");
        String translatedMask=masked.inputs.get(0).replace("Find","Tìm").replace("Then open","Sau đó mở");
        ok(TranslationCore.valid(source,masked.restore(Collections.singletonList(translatedMask)).get(0)),"Ordered placeholder restore preserves exact game tokens");
        ok(masked.restore(Collections.singletonList(translatedMask.replace("⟦YURI_PH0_0⟧",""))).get(0).isEmpty(),"Lost placeholder rejected");
        ok(masked.restore(Collections.singletonList(translatedMask.replace("⟦YURI_PH0_0⟧","⟦YURI_PH0_1⟧"))).get(0).isEmpty(),"Duplicated/reordered placeholder rejected");
        String span=ProtectedTranslation.translate(source,part->{for(String code:TranslationCore.codes(source))if(part.contains(code))throw new AssertionError("Real token sent");return part.toUpperCase(Locale.ROOT);});
        ok(TranslationCore.valid(source,span),"Span fallback never sends actual game code and preserves layout");
        File tmp=Files.createTempDirectory("yuri-filter-fixture").toFile();
        File drainDictionary=new File(tmp,"drain.json");ManualDictionary.update(drainDictionary,drain,drainVi);
        ok(drainVi.equals(ManualDictionary.read(drainDictionary).get(drain)),"Reviewed reordered format round-trips through the real dictionary");
        JSONObject drainTable=new JSONObject().put("terms",new JSONObject().put("messages",new JSONObject().put("enemyDrain",drain)));
        TranslationCore.visitMv(new File(tmp,"www/lang/en/System.json"),drainTable,"en",(t,c)->drainVi);
        ok(drainVi.equals(drainTable.getJSONObject("terms").getJSONObject("messages").getString("enemyDrain")),"L10n native System.json visitor accepts reordered safe battle format");
        try{
            File mv=new File(tmp,"MV");write(new File(mv,"index.html"),"<html></html>");write(new File(mv,"js/rmmz_core.js"),"// fixture");
            write(new File(mv,"data/MapInfos.json"),new JSONArray().put(JSONObject.NULL).put(new JSONObject().put("name","Castle Entrance")).toString());
            JSONArray commands=new JSONArray()
                .put(new JSONObject().put("code",401).put("parameters",new JSONArray().put("Natural dialogue")))
                .put(new JSONObject().put("code",401).put("parameters",new JSONArray().put("【T01】 2F")))
                .put(new JSONObject().put("code",108).put("parameters",new JSONArray().put("Internal comment")))
                .put(new JSONObject().put("code",355).put("parameters",new JSONArray().put("Secret script")))
                .put(new JSONObject().put("code",356).put("parameters",new JSONArray().put("Plugin command")));
            JSONObject map=new JSONObject().put("displayName","Player map title").put("events",new JSONArray().put(new JSONObject().put("name","Internal event name").put("pages",new JSONArray().put(new JSONObject().put("list",commands)))));
            write(new File(mv,"data/Map003.json"),map.toString());
            Game g=Game.detect(mv);TranslationCore.Catalog cat=TranslationCore.extract(g);
            ok(cat.context.keySet().equals(new LinkedHashSet<>(Arrays.asList("Player map title","Natural dialogue"))),"MZ extraction includes only visible map text and natural dialogue");
            LinkedHashMap<String,String> dict=new LinkedHashMap<>();dict.put("Natural dialogue","Hội thoại");dict.put("Castle Entrance","Mã đã dịch");dict.put("Internal event name","Sai");dict.put("Internal comment","Sai");dict.put("Secret script","Sai");
            File dest=TranslationCore.exportMvFiles(g,dict,new File(tmp,"patch"));
            String patch=Files.readString(new File(dest,"data/Map003.json").toPath());
            ok(patch.contains("Hội thoại")&&patch.contains("Internal event name")&&patch.contains("Internal comment")&&patch.contains("Secret script"),"MZ patch preserves event names/comments/scripts");
            ok(Files.readString(new File(dest,"data/MapInfos.json").toPath()).contains("Castle Entrance"),"MapInfos unchanged in exported patch");
            ok(Files.readString(new File(mv,"data/Map003.json").toPath()).contains("Natural dialogue"),"Original source JSON untouched");
            ok(new MarshalScanner(object("RPG::MapInfo","Castle Entrance")).fields().isEmpty(),"RGSS MapInfo @name is editor metadata");
            ok(new MarshalScanner(object("RPG::Event","Internal event name")).fields().isEmpty(),"RGSS event @name is editor metadata");
            ok(new MarshalScanner(object("RPG::Actor","Alice Baker")).fields().size()==1,"RGSS actor visible name retained");
            byte[] metadata=object("RPG::MapInfo","Castle Entrance");
            ok(Arrays.equals(metadata,new MarshalScanner(metadata).patch(Collections.singletonMap("Castle Entrance","Mã đã dịch"))),"RGSS MapInfo patch leaves original bytes unchanged");
            File raw=new File(tmp,"dict.json");write(raw,new JSONObject().put("【T01】 B1F","Mã sai").put("Natural dialogue","Hội thoại").toString());
            ok(ManualDictionary.read(raw).size()==1,"Filtered dictionary hides polluted entries");
            ManualDictionary.mergeMissing(raw,Collections.singletonMap("Another natural line","Một câu khác"));
            JSONObject saved=new JSONObject(Files.readString(raw.toPath()));
            ok(saved.has("【T01】 B1F")&&ManualDictionary.read(raw).size()==2,"Dictionary merge preserves hidden old entries on disk");
        }finally{FilesUtil.remove(tmp);}
        if(args.length==2){
            byte[] maps=Files.readAllBytes(Path.of(args[0])),dialog=Files.readAllBytes(Path.of(args[1]));
            List<MarshalScanner.Field> meta=new MarshalScanner(maps).fields(),texts=new MarshalScanner(dialog).fields();
            ok(meta.isEmpty(),"Actual privately provided MapInfos: zero extracted rows");
            for(MarshalScanner.Field f:texts)if(!TranslationCore.safeSource(f.text,"Map003.rvdata2"+f.context))throw new AssertionError("Unexpected unsafe actual row");
            ok(true,"Actual privately provided Map003: "+texts.size()+" safe extracted rows");
        }
    }
}
