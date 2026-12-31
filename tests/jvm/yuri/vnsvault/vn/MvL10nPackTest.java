package yuri.vnsvault.vn;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.json.*;

public final class MvL10nPackTest{
 static int count=0;
 static void check(boolean yes,String message){if(!yes)throw new AssertionError(message);count++;System.out.println("PASS "+message);}
 static void put(File root,String path,String s)throws Exception{File f=new File(root,path);f.getParentFile().mkdirs();Files.writeString(f.toPath(),s);}
 static String read(File root,String path)throws Exception{return Files.readString(new File(root,path).toPath());}
 static Set<String> entries(File z)throws Exception{try(ZipFile f=new ZipFile(z)){Set<String> a=new HashSet<>();f.stream().forEach(e->a.add(e.getName()));return a;}}
 static void run()throws Exception{
  File tmp=Files.createTempDirectory("yuri-l10n-test").toFile(),root=new File(tmp,"game"),web=new File(root,"www");
  Game g=new Game("Synthetic overlay","RPG Maker MV",root,"www/index.html");
  String ja="扉を開けてください。",en="Please open the door.",zh="请打开这扇门。",target="Hãy mở cửa.";
  put(web,"data/Map001.json",new JSONObject().put("events",new JSONArray().put(JSONObject.NULL).put(new JSONObject().put("pages",new JSONArray().put(new JSONObject().put("list",new JSONArray().put(new JSONObject().put("code",401).put("parameters",new JSONArray().put(ja)))))))).toString());
  put(web,"data/System.json","{\"gameTitle\":\"日本語ゲーム\"}");
  for(String lang:Arrays.asList("en","zh")){
   String text=lang.equals("en")?en:zh;
   put(web,"lang/"+lang+"/System.json",new JSONObject().put("gameTitle",text).put("switches",new JSONArray().put("Editor only")).toString());
   put(web,"lang/"+lang+"/CommonEvents.json",new JSONObject().put("7",new JSONArray().put(text).put(new JSONArray().put("Continue quest").put("Cancel quest"))).toString());
   put(web,"lang/"+lang+"/Map001.json",new JSONObject().put("4",new JSONObject().put("0",new JSONArray().put(text).put(new JSONArray().put("Confirm choice")))).put("8",new JSONArray().put(new JSONArray().put(text)).put(JSONObject.NULL)).toString());
  }
  put(web,"lang/save_titles_en.json","{\"source_lookup\":\"Saved progress title\"}");
  put(web,"lang/characters_zh.json","{\"key\":\"原始坏文件\" \"not valid\"}");
  put(web,"lang/de/System.json","{\"gameTitle\":\"Unrelated setting\"}");
  put(web,"lang/en/settings.json","{\"source\":\"Never translate this\"}");
  put(web,"js/plugins.js","// generated fixture\nvar $plugins = [{\"name\":\"L10nMV\",\"status\":true,\"parameters\":{\"lang\":\"ja\",\"global-lang\":\"en\",\"specified-languages\":\"[\\\"en\\\",\\\"zh\\\"]\"}}];");
  String js="L10nMV.LANG_ROOT=\"./lang/\";L10nMV.LoadL10nDataFile=function(){};L10nMV.ApplyToEventList=function(){};L10nMV.MergeMapEventsData=function(){};L10nMV.MergeCommonEventsData=function(){};L10nMV.ApplyFromConfig=function(c){};L10nMV.Initialize();";
  put(web,"js/plugins/L10nMV.js",js);
  check(MvL10nPack.optionalProbes(g),"Verified non-strict plugin identifies one-byte probes");
  File privateRoot=new File(tmp,"private");put(privateRoot,"catalog-mv-v1/"+g.id+"-en.json",new JSONObject().put("Legacy Japanese fallback","data/Map001.json/event 401").toString());
  check(WorkshopCache.readCompatible(privateRoot,g.id,g.engine,"en")==null&&WorkshopCache.catalogFile(privateRoot,g.id,g.engine,"en").getParentFile().getName().equals("catalog-mv-v2"),"Old MV catalog is rescanned without deleting dictionaries");
  TranslationCore.Catalog auto=TranslationCore.extract(g,"auto"),eng=TranslationCore.extract(g,"en"),cn=TranslationCore.extract(g,"zh-CN"),jp=TranslationCore.extract(g,"ja");
  check(auto.context.keySet().containsAll(Arrays.asList(ja,en,zh,"Continue quest","Confirm choice","Saved progress title")),"Auto recognizes sparse map, common events, lookup values and stock base");
  check(eng.context.containsKey(en)&&!eng.context.containsKey(ja)&&!eng.context.containsKey(zh)&&cn.context.containsKey(zh)&&!cn.context.containsKey(en)&&jp.context.containsKey(ja)&&!jp.context.containsKey(en),"Explicit EN/zh-CN/JA selects only correct native data");
  check(!auto.context.containsKey("source_lookup")&&!auto.context.containsKey("Editor only")&&!auto.context.containsKey("Never translate this")&&!auto.context.containsKey("Unrelated setting"),"Technical keys, switches, unrelated language directories ignored");
  check(auto.errors.size()==1&&auto.errors.get(0).contains("characters_zh"),"Malformed optional original reported and left untouched");
  check(eng.context.get(en).startsWith("lang/en/")&&cn.context.get(zh).startsWith("lang/zh/"),"Real language path retained in context");
  check(MvL10nPack.adapt(g,"auto",js).equals(js)&&MvL10nPack.adapt(g,"fr",js).equals(js),"Auto and unsupported source preserve original plugin");
  check(MvL10nPack.adapt(g,"en",js).contains("LocalLanguage:\"en\"")&&MvL10nPack.adapt(g,"zh-CN",js).contains("LocalLanguage:\"zh\"")&&MvL10nPack.adapt(g,"ja",js).contains("LocalLanguage:\"ja\""),"Explicit source selects only supported native configuration language");
  Map<String,String> dict=new LinkedHashMap<>();dict.put(en,target);dict.put(zh,target);dict.put(ja,target);dict.put("Continue quest","Tiếp tục nhiệm vụ");dict.put("Saved progress title","Tên tiến trình đã lưu");
  File zip=new File(tmp,"en.zip");TranslationCore.exportPatch(g,dict,zip,"en");
  Set<String> names=entries(zip);
  check(names.contains("www/lang/en/CommonEvents.json")&&names.contains("www/lang/en/Map001.json")&&names.contains("www/lang/save_titles_en.json")&&!names.stream().anyMatch(s->s.contains("/lang/zh/")||s.contains("/data/")),"EN ZIP preserves sparse native directories without mixing language data");
  check(NativeExportAudit.zip(g,zip,dict,"en").found==3,"Native ZIP audit matches all 3 selected dictionary entries");
  try(ZipFile z=new ZipFile(zip)){
   JSONObject ce=new JSONObject(new String(z.getInputStream(z.getEntry("www/lang/en/CommonEvents.json")).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
   check(ce.getJSONArray("7").length()==2&&ce.getJSONArray("7").getString(0).equals(target)&&ce.getJSONArray("7").getJSONArray(1).getString(0).equals("Tiếp tục nhiệm vụ"),"Choice-array shape and positional slots preserved");
   JSONObject aux=new JSONObject(new String(z.getInputStream(z.getEntry("www/lang/save_titles_en.json")).readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
   check(aux.has("source_lookup")&&aux.getString("source_lookup").equals("Tên tiến trình đã lưu"),"Save-title lookup key stays intact");
  }
  check(read(web,"lang/en/CommonEvents.json").contains(en)&&read(web,"lang/characters_zh.json").contains("not valid"),"Original files unchanged");
  FilesUtil.remove(tmp);
 }
 static void actual(File root)throws Exception{
  Game g=new Game("Actual local fixture","RPG Maker MV",root,"index.html");
  String nativeJs=read(root,"js/plugins/L10nMV.js");check(MvL10nPack.optionalProbes(g),"Actual non-strict asset probes recognized");
  check(MvL10nPack.adapt(g,"auto",nativeJs).equals(nativeJs)&&MvL10nPack.adapt(g,"en",nativeJs).contains("LocalLanguage:\"en\"")&&MvL10nPack.adapt(g,"zh-CN",nativeJs).contains("LocalLanguage:\"zh\"")&&MvL10nPack.adapt(g,"ja",nativeJs).contains("LocalLanguage:\"ja\""),"Actual original language selector adapted only for explicit valid source");
  for(String source:Arrays.asList("ja","en","zh-CN","auto")){
   TranslationCore.Catalog c=TranslationCore.extract(g,source);
   List<File> fs=TranslationCore.files(g,source);
   System.out.println("ACTUAL "+source+" files="+fs.size()+" unique="+c.context.size()+" issues="+c.errors.size());
   check(c.context.size()>100,"Actual selected pack yields text "+source);
   if(source.equals("en")||source.equals("zh-CN"))check(fs.stream().noneMatch(f->f.getParentFile().getName().equals("data")),"Actual specific language excludes stock Japanese "+source);
   if(!source.equals("auto")){
    Map<String,String> d=new LinkedHashMap<>();for(String key:c.context.keySet()){if(key.length()>12&&!key.contains("\n")&&!key.contains("\r")&&TranslationCore.codes(key).isEmpty()&&TranslationCore.valid(key,"Nội dung kiểm thử tiếng Việt.")){d.put(key,"Nội dung kiểm thử tiếng Việt.");if(d.size()==30)break;}}
    check(d.size()==30,"Actual 30 safe synthetic entries selected "+source);
    File out=File.createTempFile("yuri-l10n-"+source,".zip");
    try{TranslationCore.exportPatch(g,d,out,source);NativeExportAudit.Result a=NativeExportAudit.zip(g,out,d,source);System.out.println("ACTUAL "+source+" audit "+a.found+"/"+d.size()+" errors="+a.errors);check(a.found==d.size(),"Actual exact native patch matches all selected test keys "+source);}finally{out.delete();}
   }
  }
 }
 public static void main(String[] args)throws Exception{run();if(args.length>0)actual(new File(args[0]));System.out.println("L10nPack passed "+count);}
}
