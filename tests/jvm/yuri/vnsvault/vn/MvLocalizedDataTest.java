package yuri.vnsvault.vn;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

public final class MvLocalizedDataTest {
 static void check(boolean yes,String label){if(!yes)throw new AssertionError(label);System.out.println("PASS "+label);}
 static final String EN="Open the door.", JA="扉を開けてください。", ZH="请打开门。", TW="請打開門。", KO="문을 열어 주세요.", FR="Ouvrez la porte.", SHARED="Shared line.", V="Mở cửa đi.";
 static String map(String text){
  JSONArray list=new JSONArray().put(new JSONObject().put("code",401).put("parameters",new JSONArray().put(text))).put(new JSONObject().put("code",401).put("parameters",new JSONArray().put(SHARED))).put(new JSONObject().put("code",355).put("parameters",new JSONArray().put(text)));
  return new JSONObject().put("events",list).toString();
 }
 static void put(File f,String s)throws IOException{if(!f.getParentFile().isDirectory())f.getParentFile().mkdirs();Files.writeString(f.toPath(),s);}
 static String read(File f)throws IOException{return Files.readString(f.toPath());}
 static Set<String> keys(Game g,String from){return TranslationCore.extract(g,from).context.keySet();}
 static Set<String> entries(File z)throws IOException{try(ZipFile zip=new ZipFile(z)){Set<String> names=new HashSet<>();zip.stream().forEach(e->names.add(e.getName()));return names;}}
 static void customTable(File base)throws Exception{
  File root=new File(base,"custom localization"),patch=new File(base,"custom patch"),enPatch=new File(base,"custom English patch"),zip=new File(base,"custom.zip");
  Game g=new Game("Custom","RPG Maker MV",root,"index.html");root.mkdirs();
  String key="Lookup key must stay.",english="Translated English entry.",chinese="这是中文界面。",unknown="Unknown technical language row.";
  String raw="\uFEFF"+new JSONArray().put(new JSONObject().put("jp",key).put("trnDatas",new JSONArray()
    .put(new JSONObject().put("name","en").put("str",english).put("extra","keep"))
    .put(new JSONObject().put("name","cn").put("str",chinese))
    .put(new JSONObject().put("name","xx").put("str",unknown)))).toString();
  for(String folder:Arrays.asList("data","data_en")){
   put(new File(root,folder+"/Map001.json"),"\uFEFF"+map(EN));
   put(new File(root,folder+"/N_Localize.json"),raw);
  }
  check(keys(g,"auto").containsAll(Arrays.asList(english,chinese))&&!keys(g,"auto").contains(key)&&!keys(g,"auto").contains(unknown),"Known localization table: Auto extracts recognized str slots, never lookup keys or unknown tags");
  check(keys(g,"en").contains(english)&&!keys(g,"en").contains(chinese)&&!keys(g,"ja").contains(english),"Custom table explicit source matches language tags rather than scanning other languages");
  Map<String,String> rows=new LinkedHashMap<>();rows.put(english,V);rows.put(chinese,V);rows.put(key,V);rows.put(unknown,V);
  MvPatchWriter.writeNow(g,patch,rows,"auto");TranslationCore.exportPatch(g,rows,zip,"auto");
  NativeExportAudit.Result a=NativeExportAudit.directory(g,patch,rows,false,"auto"),z=NativeExportAudit.zip(g,zip,rows,"auto");
  check(a.found==2&&z.found==2&&a.errors==0&&z.errors==0,"Custom localization audit confirms only actual recognized display fields across copies");
  for(String folder:Arrays.asList("data","data_en")){
   JSONArray out=(JSONArray)TranslationCore.json(new File(patch,folder+"/N_Localize.json"));JSONObject row=out.getJSONObject(0);JSONArray slots=row.getJSONArray("trnDatas");
   check(row.getString("jp").equals(key)&&slots.getJSONObject(0).getString("name").equals("en")&&slots.getJSONObject(0).getString("str").equals(V)&&slots.getJSONObject(0).getString("extra").equals("keep")&&slots.getJSONObject(1).getString("str").equals(V)&&slots.getJSONObject(2).getString("str").equals(unknown)&&read(new File(root,folder+"/N_Localize.json")).equals(raw),"Custom export preserves exact lookup metadata, other fields and source");
  }
  MvPatchWriter.writeNow(g,enPatch,rows,"en");JSONArray out=(JSONArray)TranslationCore.json(new File(enPatch,"data_en/N_Localize.json"));
  check(out.getJSONObject(0).getJSONArray("trnDatas").getJSONObject(1).getString("str").equals(chinese)&&NativeExportAudit.directory(g,enPatch,rows,false,"en").found==1,"Explicit custom export does not modify other languages even if dictionary contains matches");
  File invalid=new File(root,"data_en/Map002.json");put(invalid,"\uFEFFunparsed scalar");
  check(TranslationCore.extract(g,"en").errors.size()==1,"BOM scalar is reported as a source error, not an empty successful map");
  boolean blocked=false;
  try{TranslationCore.exportPatch(g,rows,new File(base,"scalar.zip"),"en");}catch(IOException e){blocked=true;}
  check(blocked&&read(invalid).equals("\uFEFFunparsed scalar"),"Invalid map scalar explicitly blocks corrupt native export, original preserved");
 }
 static void run(File base)throws Exception{
  for(String code:TranslationLanguage.CODES)check(code.equals(TranslationCore.mvDataLanguage("DATA_"+code.replace('-','_'))),"Canonical MV folder alias "+code);
  check("en".equals(TranslationCore.mvDataLanguage("data_en-US"))&&"ja".equals(TranslationCore.mvDataLanguage("data_jp"))&&"zh-TW".equals(TranslationCore.mvDataLanguage("data_zh-Hant-TW"))&&"zh-CN".equals(TranslationCore.mvDataLanguage("data_cn"))&&"zh-TW".equals(TranslationCore.mvDataLanguage("data_tc"))&&"ko".equals(TranslationCore.mvDataLanguage("data_kr"))&&"".equals(TranslationCore.mvDataLanguage("data_en_backup")),"Regional/legacy aliases, never unrelated backups");
  customTable(base);
  for(String engine:Arrays.asList("RPG Maker MV","RPG Maker MZ")){
   File root=new File(base,engine+" localized"),patch=new File(base,engine+" localized Auto"),enPatch=new File(base,engine+" localized English"),zip=new File(base,engine+" localization.zip"),enZip=new File(base,engine+" English.zip");
   root.mkdirs();
   Game g=new Game("Localized",engine,root,"www/index.html");
   LinkedHashMap<String,String> data=new LinkedHashMap<>();
   data.put("data",JA);data.put("data_en-US",EN);data.put("data_cn",ZH);data.put("data_tc",TW);data.put("data_ko",KO);data.put("data_french",FR);
   for(Map.Entry<String,String> e:data.entrySet())put(new File(root,"www/"+e.getKey()+"/Map001.json"),"\uFEFF"+map(e.getValue()));
   put(new File(root,"www/data_en_backup/Map001.json"),map("Unrelated backup."));
   put(new File(root,"www/data_de/settings.json"),map("Not RPG Maker data."));
   Set<String> all=keys(g,"auto");
   check(all.size()==7&&all.containsAll(data.values())&&all.contains(SHARED)&&!all.contains("Unrelated backup."),"Auto scans every localized database copy, not backup/settings: "+engine);
   check(keys(g,"en").equals(new HashSet<>(Arrays.asList(EN,SHARED)))&&keys(g,"zh-TW").equals(new HashSet<>(Arrays.asList(TW,SHARED)))&&keys(g,"ja").equals(new HashSet<>(Arrays.asList(JA,SHARED))),"Explicit languages choose only matching copy or root");
   check(keys(g,"de").equals(new HashSet<>(Arrays.asList(JA,SHARED))),"Unrecognized database contents fall back to root without guessing another localized folder");
   TranslationCore.Catalog english=TranslationCore.extract(g,"en");
   check(english.context.get(EN).startsWith("data_en-US/Map001.json/"),"Catalog retains actual localization directory in native context");
   Map<String,String> rows=new LinkedHashMap<>();for(String original:all)rows.put(original,V);
   MvPatchWriter.writeNow(g,patch,rows,"auto");TranslationCore.exportPatch(g,rows,zip,"auto");
   check(entries(zip).size()==data.size()&&NativeExportAudit.directory(g,patch,rows,false,"auto").found==7&&NativeExportAudit.zip(g,zip,rows,"auto").found==7,"Auto native/ZIP all localized JSON and repeated same-key coverage");
   for(String folder:data.keySet()){
    File source=new File(root,"www/"+folder+"/Map001.json"),output=new File(patch,"www/"+folder+"/Map001.json");
    check(read(source).equals("\uFEFF"+map(data.get(folder)))&&read(output).contains(V)&&new JSONObject(read(output)).getJSONArray("events").getJSONObject(2).getJSONArray("parameters").getString(0).equals(data.get(folder)),"Source and script preserved; translated native output "+folder);
   }
   Map<String,String> enRows=new LinkedHashMap<>();enRows.put(EN,V);enRows.put(SHARED,V);
   MvPatchWriter.writeNow(g,enPatch,enRows,"en");TranslationCore.exportPatch(g,enRows,enZip,"en");
   check(!new File(enPatch,"www/data").exists()&&entries(enZip).equals(Collections.singleton("www/data_en-US/Map001.json"))&&NativeExportAudit.directory(g,enPatch,enRows,false,"en").found==2&&NativeExportAudit.zip(g,enZip,enRows,"en").found==2,"English patch never includes Japanese or other language folders");
   Files.copy(new File(root,"www/data_cn/Map001.json").toPath(),new File(patch,"www/data_cn/Map001.json").toPath(),StandardCopyOption.REPLACE_EXISTING);
   check(NativeExportAudit.directory(g,patch,rows,false,"auto").found==5,"Missing localized occurrence cannot be hidden by matching output in other directories");
  }
 }
}
