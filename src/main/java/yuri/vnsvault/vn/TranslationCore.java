package yuri.vnsvault.vn;
import java.io.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.regex.*;import org.json.*;
final class TranslationCore {
 static boolean supports(Game g){return g.engine.startsWith("RPG Maker M")||Game.rgss(g.engine)||g.engine.startsWith("Ren'Py")||g.engine.equals("TyranoScript")||g.engine.equals("NScripter")||g.engine.equals("RPG Maker 2000/2003");}
 static final Pattern PROTECTED=yuri.vnsvault.shared.GameTextSafety.PROTECTED;
 static boolean useful(String s){return yuri.vnsvault.shared.GameTextSafety.useful(s);}
 static List<String> codes(String s){return yuri.vnsvault.shared.GameTextSafety.tokens(s);}
 static boolean valid(String original,String translated){return yuri.vnsvault.shared.GameTextSafety.valid(original,translated);}
 static final Pattern RENPY_CONTEXT=Pattern.compile("(?i).*\\.rpyc?:[0-9]+$");
 static final Pattern CACHED_EVENT=Pattern.compile("(?:^|/)event\\s+(\\d+)(?:/(\\d+))?(?:/|$)");
 /** Also reject editor-only labels when loading old extraction caches. */
 static boolean safeSource(String text,String context){
  if(!useful(text))return false;if(context==null||context.isEmpty())return true;
  String p=context.replace('\\','/').toLowerCase(Locale.ROOT);if(RENPY_CONTEXT.matcher(p).matches()||p.matches("(?i).*\\.(?:ks|txt|dat):[0-9]+$"))return true;
  if(p.matches("(?s).*(?:mapinfos|animations|tilesets)\\.(?:json|rvdata2?|rxdata)(?:[/#:].*|$)"))return false;
  if(p.matches("(?s).*map[0-9]+\\.(?:json|rvdata2?|rxdata).*[/\\s]@?name$"))return false;
  if(p.matches("(?s).*system\\.(?:json|rvdata2?|rxdata).*[/]@?(?:switches|variables|note|plugins)(?:[/].*|$)"))return false;
  if(p.matches("(?s).*/@?(?:note|script|scripts|plugin|plugins)(?:/.*|$)"))return false;
  // Old extraction caches may contain perfectly natural-looking strings
  // in script, comment, plugin and file-name parameter slots. Context is
  // authoritative; do not let those become workshop extra dictionary rows.
  Matcher event=CACHED_EVENT.matcher(p);
  if(event.find()){
   String code=event.group(1),param=event.group(2);
   if(!Arrays.asList("101","102","401","405","402","320","324","325").contains(code))return false;
   if("101".equals(code)){
    if(p.contains(".rvdata"))return false; // VX/Ace face metadata, not XP's text
    if(p.contains(".json")&&param!=null&&!"4".equals(param))return false;
   }
   if(Arrays.asList("401","405").contains(code)&&param!=null&&!"0".equals(param))return false;
   if(Arrays.asList("402","320","324","325").contains(code)&&param!=null&&!"1".equals(param))return false;
  }
  if(p.matches("(?s).*(?:commonevents|troops)\\.(?:json|rvdata2?|rxdata).*/@?name$"))return false;
  return true;
 }
 static final Set<String> FIELDS=new HashSet<>(Arrays.asList("name","nickname","description","profile","message1","message2","message3","message4","displayName","gameTitle","currencyUnit","help","text"));
 static final Set<String> USER_DATABASE=new HashSet<>(Arrays.asList("Actors","Classes","Skills","Items","Weapons","Armors","Enemies","States"));
 static final Set<String> SYSTEM_TEXT=new HashSet<>(Arrays.asList("gameTitle","currencyUnit"));
 static final Set<String> SYSTEM_GROUPS=new HashSet<>(Arrays.asList("terms","skillTypes","weaponTypes","armorTypes","equipTypes","elements"));
 static final Set<String> DATABASE=new HashSet<>(Arrays.asList("Actors","Classes","Skills","Items","Weapons","Armors","Enemies","States","System","MapInfos","CommonEvents","Troops","Animations","Tilesets"));
 static void checkInterrupted(){if(Thread.currentThread().isInterrupted())throw new java.util.concurrent.CancellationException("Đã hủy đọc dữ liệu");}
 static void readChecked(InputStream in,OutputStream out)throws IOException{byte[] b=new byte[131072];int n;while((n=in.read(b))!=-1){checkInterrupted();out.write(b,0,n);}}
 static String read(File f)throws IOException{if(f.length()>32*1024*1024)throw new IOException("Tệp quá lớn: "+f.getName());try(InputStream in=new FileInputStream(f);ByteArrayOutputStream b=new ByteArrayOutputStream()){readChecked(in,b);return b.toString("UTF-8");}}
 static byte[] bytes(File f)throws IOException{if(f.length()>32*1024*1024)throw new IOException("Tệp quá lớn: "+f.getName());try(InputStream in=new FileInputStream(f);ByteArrayOutputStream b=new ByteArrayOutputStream()){readChecked(in,b);return b.toByteArray();}}
 interface Mapper{String map(String original,String context);}
 static String mapStr(Object s,String p,Mapper m){return s instanceof String&&useful((String)s)?m.map((String)s,p):String.valueOf(s);}
 static String jsonTable(String path){String n=path;int slash=n.indexOf('/');if(slash>=0)n=n.substring(0,slash);int dot=n.lastIndexOf('.');return dot>=0?n.substring(0,dot):n;}
 static boolean jsonField(String table,String path,String key,boolean systemTerms){
  if(systemTerms)return true;
  if(USER_DATABASE.contains(table))return (path.equals(table+".json")||path.matches(java.util.regex.Pattern.quote(table+".json")+"/[0-9]+"))&&FIELDS.contains(key)&&!key.equals("displayName")&&!SYSTEM_TEXT.contains(key);
  if("System".equals(table))return SYSTEM_TEXT.contains(key);
  if(table.matches("Map[0-9]+"))return key.equals("displayName");
  return false;
 }
 static void visit(Object root,String path,Mapper m,boolean systemTerms)throws JSONException{
  checkInterrupted();if(!(root instanceof JSONArray)&&!(root instanceof JSONObject))return;
  String table=jsonTable(path);
  // The editor names in these files are not shown to the player. Keep exact.
  if(table.equals("MapInfos")||table.equals("Animations")||table.equals("Tilesets"))return;
  if(root instanceof JSONArray){JSONArray a=(JSONArray)root;
   for(int i=0;i<a.length();i++){checkInterrupted();Object v=a.opt(i);
    // Tile arrays contain millions of plain numbers. Avoid constructing
    // context strings and recursively visiting values that cannot be text.
    if(v instanceof JSONObject||v instanceof JSONArray)visit(v,path+"/"+i,m,systemTerms);
    else if(systemTerms&&v instanceof String){String p=path+"/"+i;if(safeSource((String)v,p))a.put(i,m.map((String)v,p));}
   }return;
  }
  if(!(root instanceof JSONObject))return;JSONObject j=(JSONObject)root;
  if(j.has("code")&&j.opt("parameters") instanceof JSONArray){
   int c=j.optInt("code");JSONArray p=j.optJSONArray("parameters");String ctx=path+"/event "+c;
   if(c==401||c==405)change(p,0,ctx,m);
   else if(c==102){JSONArray choices=p.optJSONArray(0);if(choices!=null)for(int i=0;i<choices.length();i++)change(choices,i,ctx,m);}
   else if(c==402||c==320||c==324||c==325)change(p,1,ctx,m);
   else if(c==101)change(p,4,ctx,m);
   return; // script, comments, plugin commands and variable expressions never visited
  }
  for(Iterator<String> it=j.keys();it.hasNext();){
   String k=it.next();Object v=j.opt(k);String p=path+"/"+k;
   if(k.equals("note")||k.equals("plugins")||k.equals("script")||k.equals("scripts")||("System".equals(table)&&(k.equals("switches")||k.equals("variables"))))continue;
   boolean terms=systemTerms||("System".equals(table)&&SYSTEM_GROUPS.contains(k));
   if(v instanceof String&&jsonField(table,path,k,terms)&&safeSource((String)v,p))j.put(k,m.map((String)v,p));
   else if(v instanceof JSONObject||v instanceof JSONArray)visit(v,p,m,terms);
  }
 }
 static void change(JSONArray a,int i,String p,Mapper m)throws JSONException{
  if(i<a.length()&&a.opt(i) instanceof String&&safeSource(a.optString(i),p))a.put(i,m.map(a.optString(i),p+"/"+i));
 }
 static final Pattern REN=Pattern.compile("^(\\s*)(?:(?:[A-Za-z_][A-Za-z0-9_.]*(?:\\s+[A-Za-z_][A-Za-z0-9_]*)*|old|new)\\s+)?(\"(?:\\\\.|[^\"\\\\])*\"|'(?:\\\\.|[^'\\\\])*')(\\s*(?:[:]|(?:with|nointeract|id)\\b[^#]*)?\\s*(?:#.*)?)$");
 static final Set<String> SKIP=new HashSet<>(Arrays.asList("label","image","define","default","style","screen","transform","python","init","show","scene","hide","play","queue","stop","voice","jump","call","return","pass","if","elif","else","while","for","$","text","textbutton"));
 static String renLine(String line,String context,Mapper m){String trimmed=line.trim();if(trimmed.startsWith("#")||trimmed.startsWith("$")||trimmed.isEmpty()||SKIP.contains(trimmed.split("\\s+",2)[0]))return line;Matcher a=REN.matcher(line);if(!a.matches())return line;String literal=a.group(2),inner=literal.substring(1,literal.length()-1);if(!useful(inner))return line;String t=m.map(inner,context);if(t.equals(inner)||!valid(inner,t))return line;char quote=literal.charAt(0);if(t.indexOf('\n')>=0||t.indexOf('\r')>=0)return line;int escaped=0;for(int i=0;i<t.length();i++){char c=t.charAt(i);if(c==quote&&escaped%2==0)return line;escaped=c=='\\'?escaped+1:0;}return line.substring(0,a.start(2))+quote+t+quote+line.substring(a.end(2));}
 static String ren(File f,Mapper m)throws IOException{return ren(f,m,false);}
 static String ren(File f,Mapper m,boolean englishLocalization)throws IOException{
  return renText(read(f),f.getName(),m,englishLocalization,new HashSet<>(Arrays.asList("english","en")));
 }
 static String renText(String raw,String path,Mapper m,boolean localization,Set<String> languages){
  String newline=raw.contains("\r\n")?"\r\n":"\n";String[] lines=raw.split("\\r?\\n",-1);StringBuilder out=new StringBuilder();int skipIndent=-1;
  for(int i=0;i<lines.length;i++){checkInterrupted();String body=lines[i],t=body.trim();int indent=RenpyLocalization.indent(body);
   if(!t.isEmpty()&&!t.startsWith("#")&&skipIndent>=0&&indent<=skipIndent)skipIndent=-1;
   if(skipIndent<0&&t.matches("translate\\s+[A-Za-z_][A-Za-z0-9_]*\\s+.*:.*")){String lang=t.split("\\s+",3)[1];if(!lang.equals("None")&&!(localization&&languages.contains(lang.toLowerCase(Locale.ROOT))))skipIndent=indent;}
   if(skipIndent<0&&t.matches("(?:python|init(?: +python)?|screen|style|transform)(?: +[^:]+)? *:.*"))skipIndent=indent;
   if(skipIndent<0&&!t.startsWith("old ")&&!SKIP.contains(t.split("\\s+",2)[0])){
    RenpyLocalization.Entry e=RenpyLocalization.statement(lines,i,lines.length,null,localization&&t.startsWith("new ")?"new":null,true);
    if(e!=null){String value=useful(e.text)?m.map(e.text,path+":"+(i+1)):e.text;
     if(!e.text.equals(value)&&valid(e.text,value))out.append(e.replace(lines,value));
     else for(int j=i;j<=e.lastLine;j++){if(j>i)out.append(newline);out.append(lines[j]);}
     i=e.lastLine;if(i+1<lines.length)out.append(newline);continue;
    }
   }
   out.append(body);if(i+1<lines.length)out.append(newline);
  }return out.toString();
 }

 /** Recognize localized MV/MZ database copies only by a supported language
  * suffix and a canonical RPG Maker database/map filename. Unknown data_*
  * directories (backups, mod scratch, plugins) are never guessed as languages. */
 static String mvDataLanguage(String folder){
  String n=folder.toLowerCase(Locale.ROOT).replace('_','-');
  if(!n.startsWith("data-"))return "";
  String tag=n.substring(5);
  switch(tag){
   case "english":return "en";
   case "japanese":case "jp":return "ja";
   case "chinese":case "simplified-chinese":case "cn":case "sc":case "chs":case "zh":return "zh-CN";
   case "traditional-chinese":case "tc":case "cht":return "zh-TW";
   case "korean":case "kr":return "ko";
   case "vietnamese":case "vn":return "vi";
   case "thai":return "th";case "indonesian":return "id";case "french":return "fr";
   case "german":return "de";case "spanish":return "es";case "portuguese":return "pt";
   case "russian":return "ru";case "italian":return "it";case "arabic":return "ar";
   case "hindi":return "hi";case "malay":return "ms";case "dutch":return "nl";
   case "polish":return "pl";case "turkish":return "tr";case "ukrainian":case "ua":return "uk";
  }
  if(!tag.matches("[a-z]{2}(?:-[a-z]{4})?(?:-[a-z]{2}|-[0-9]{3})?"))return "";
  if(tag.equals("zh")||tag.startsWith("zh-")){
   for(String part:tag.split("-"))if(Arrays.asList("hant","tw","hk","mo").contains(part))return "zh-TW";
   return "zh-CN";
  }
  String base=tag.split("-",2)[0];
  if(base.equals("jp"))base="ja";if(base.equals("kr"))base="ko";if(base.equals("vn"))base="vi";
  for(String code:TranslationLanguage.CODES)if(code.equals(base))return code;
  return "";
 }
 static String localizedContextLanguage(String context){
  if(context==null)return "";
  String[] parts=context.split("/",4);
  if(parts.length<2)return "";
  if(parts[0].startsWith("data_")&&parts[1].endsWith(".json"))return mvDataLanguage(parts[0]);
  if(parts[0].equals("lang")){
   if(parts.length>=3&&parts[2].endsWith(".json"))return mvDataLanguage("data_"+parts[1]);
   java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?:save_titles|characters)_([a-zA-Z0-9_-]+)\\.json").matcher(parts[1]);
   if(m.matches())return mvDataLanguage("data_"+m.group(1));
  }
  return "";
 }
 static boolean mvDataFile(String name){
  return name.endsWith(".json")&&(DATABASE.contains(name.substring(0,name.length()-5))||name.matches("Map[0-9]+\\.json"));
 }
 static List<File> mvFolderFiles(File folder){
  ArrayList<File> out=new ArrayList<>();File custom=null;
  try{
   if(!folder.isDirectory()||java.nio.file.Files.isSymbolicLink(folder.toPath()))return out;
   File[] files=folder.listFiles();if(files==null)return out;
   for(File f:files){checkInterrupted();if(!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath())||!f.getCanonicalFile().getParentFile().equals(folder.getCanonicalFile()))continue;
    if(mvDataFile(f.getName()))out.add(f);else if("N_Localize.json".equals(f.getName()))custom=f;
   }
  }catch(IOException ignored){}
  // Known language-table schema, only beside real RPG Maker database files.
  if(!out.isEmpty()&&custom!=null)out.add(custom);
  out.sort(Comparator.comparing(File::getName));return out;
 }
 static List<File> mvFiles(Game g,String source){
  ArrayList<File> root=new ArrayList<>(),localized=new ArrayList<>(),baseDirs=new ArrayList<>();
  try{
   File web=g.webRoot().getCanonicalFile();File[] dirs=web.listFiles();if(dirs==null)return root;
   Arrays.sort(dirs,Comparator.comparing(File::getName));
   for(File dir:dirs){checkInterrupted();if(!dir.isDirectory()||java.nio.file.Files.isSymbolicLink(dir.toPath()))continue;
    if(dir.getName().equalsIgnoreCase("data")){baseDirs.add(dir);continue;}
    String language=mvDataLanguage(dir.getName());if(language.isEmpty()||!"auto".equals(source)&&!language.equals(source))continue;
    localized.addAll(mvFolderFiles(dir));
   }
   localized.addAll(MvL10nPack.files(web,source,null));
   if("auto".equals(source)||localized.isEmpty())for(File dir:baseDirs)root.addAll(mvFolderFiles(dir));
  }catch(IOException ignored){}
  if("auto".equals(source)){root.addAll(localized);return root;}
  return localized.isEmpty()?root:localized;
 }
 static boolean hasMvLocalization(Game g,String source){
  if(!g.engine.startsWith("RPG Maker M")||"auto".equals(source))return false;
  // Called while persisting incremental translations: do not enumerate
  // and canonicalize thousands of other-language file paths just to
  // decide which output tree the selected pair uses.
  File[] dirs=g.webRoot().listFiles();if(dirs==null)return false;
  for(File dir:dirs){checkInterrupted();if(!source.equals(mvDataLanguage(dir.getName()))||!dir.isDirectory()||java.nio.file.Files.isSymbolicLink(dir.toPath()))continue;
   File[] files=dir.listFiles();if(files==null)continue;
   for(File f:files){checkInterrupted();if(mvDataFile(f.getName())&&f.isFile()&&!java.nio.file.Files.isSymbolicLink(f.toPath()))return true;}
  }
  return MvL10nPack.hasLanguage(g.webRoot(),source);
 }
 // Keep the stock JSON schema walker rooted at the table name; only the
 // emitted context is qualified with its actual data directory.
 static void visitMv(File f,Object data,Mapper m)throws Exception{visitMv(f,data,"auto",m);}
 static void visitMv(File f,Object data,String source,Mapper m)throws Exception{
  source=TranslationLanguage.normalize(source,true);
  String directory=f.getParentFile().getName();
  if(MvL10nPack.visit(f,data,m))return;
  if("N_Localize.json".equals(f.getName())){
   // This specific schema maps an ORIGINAL KEY to language-tagged display
   // text. Never mutate the jp lookup key, language names or other metadata.
   if(!(data instanceof JSONArray))throw new IOException("N_Localize.json: sai cấu trúc bảng ngôn ngữ");
   JSONArray rows=(JSONArray)data;
   for(int i=0;i<rows.length();i++){
    checkInterrupted();JSONObject row=rows.optJSONObject(i);
    if(row==null||!(row.opt("jp") instanceof String)||!(row.opt("trnDatas") instanceof JSONArray))throw new IOException("N_Localize.json: sai cấu trúc hàng");
    JSONArray values=row.optJSONArray("trnDatas");
    for(int j=0;j<values.length();j++){
     JSONObject value=values.optJSONObject(j);
     if(value==null||!(value.opt("name") instanceof String)||!(value.opt("str") instanceof String))throw new IOException("N_Localize.json: sai cấu trúc bản dịch");
    }
   }
   for(int i=0;i<rows.length();i++){
    checkInterrupted();JSONArray values=rows.getJSONObject(i).getJSONArray("trnDatas");
    for(int j=0;j<values.length();j++){
     JSONObject value=values.getJSONObject(j);String lang=mvDataLanguage("data_"+value.getString("name"));
     // Unknown language tags are never guessed; a selected source sees only
     // the matching str fields, and Auto sees each recognized slot.
     if(lang.isEmpty()||!"auto".equals(source)&&!lang.equals(source))continue;
     String t=value.getString("str"),context=directory+"/"+f.getName()+"/"+i+"/trnDatas/"+j+"/str";
     if(safeSource(t,context))value.put("str",m.map(t,context));
    }
   }
   return;
  }
  visit(data,f.getName(),(t,p)->m.map(t,directory+"/"+p),false);
 }
 static List<File> files(Game g){return files(g,"auto");}
 static List<File> files(Game g,String source){ArrayList<File> out=new ArrayList<>();if(g.engine.startsWith("RPG Maker M")){return mvFiles(g,TranslationLanguage.normalize(source,true));}else if(Game.rgss(g.engine)){File[] fs=new File(g.root(),"Data").listFiles();if(fs!=null)for(File f:fs){String n=f.getName();String ext=g.engine.equals("RPG Maker XP")?".rxdata":g.engine.equals("RPG Maker VX")?".rvdata":".rvdata2";if(n.endsWith(ext)&&(DATABASE.contains(n.substring(0,n.length()-ext.length()))||n.matches("Map[0-9]+"+java.util.regex.Pattern.quote(ext))))out.add(f);}}else if(g.engine.startsWith("Ren'Py"))walkRpy(new File(g.root(),"game"),out,0);else if(g.engine.equals("TyranoScript")){File dir=new Game.Probe(g.webRoot()).find("data/scenario");if(dir!=null)walkExt(dir,out,".ks",0);}else if(g.engine.equals("RPG Maker 2000/2003"))out.addAll(EasyRpgTranslation.files(g));else if(g.engine.equals("NScripter"))out.addAll(OnsScript.files(g));out.sort(Comparator.comparing(File::getName));return out;}
 static void walkRpy(File f,List<File> out,int d){checkInterrupted();if(d>20||f.getName().equalsIgnoreCase("cache")||f.getName().equalsIgnoreCase("saves")||f.getName().equalsIgnoreCase("tl"))return;File[] all=f.listFiles();if(all==null)return;for(File a:all)if(a.isDirectory())walkRpy(a,out,d+1);else if(a.getName().endsWith(".rpy")&&!a.getName().equalsIgnoreCase("zz_vietnamese_lang.rpy")&&!a.getName().startsWith("zz_lx"))out.add(a);}
 static void walkExt(File f,List<File> out,String ext,int depth){checkInterrupted();if(depth>20||out.size()>10000)return;File[] a=f.listFiles();if(a==null)return;for(File x:a)if(x.isDirectory())walkExt(x,out,ext,depth+1);else if(x.getName().toLowerCase(Locale.ROOT).endsWith(ext))out.add(x);}
 static String tyrano(File f,Mapper m)throws Exception {return tyranoText(read(f),f.getName(),m);}
 static String tyranoText(String raw,String name,Mapper m)throws Exception {StringBuilder all=new StringBuilder();boolean script=false,comment=false;String[] lines=raw.split("(?<=\\n)",-1);for(int line=0;line<lines.length;line++){checkInterrupted();String u=lines[line],t=u.trim();if(t.startsWith("/*"))comment=true;if(comment){all.append(u);if(t.contains("*/"))comment=false;continue;}if(t.startsWith("[iscript")||t.startsWith("@iscript")||t.startsWith("[html")||t.startsWith("@html"))script=true;if(script){all.append(u);if(t.contains("[endscript]")||t.startsWith("@endscript")||t.contains("[endhtml]")||t.startsWith("@endhtml"))script=false;continue;}if(t.startsWith(";")||t.startsWith("*")){all.append(u);continue;}String context=name+":"+(line+1);if(t.startsWith("#")){tyranoSpeakerCandidate(t.substring(1).split(":",2)[0].trim(),context,m);all.append(u);continue;}if(t.startsWith("@")){all.append(tyranoTag(u,context,m));continue;}StringBuilder buffer=new StringBuilder(),tag=new StringBuilder();char quote=0;boolean intag=false;for(int i=0;i<u.length();i++){char c=u.charAt(i);if(intag){tag.append(c);if(quote!=0){if(c==quote)quote=0;}else if(c=='"'||c=='\'')quote=c;else if(c==']'){all.append(tyranoTag(tag.toString(),context,m));tag.setLength(0);intag=false;}}else if(c=='['){all.append(segment(buffer.toString(),context,m));buffer.setLength(0);intag=true;tag.append(c);}else buffer.append(c);}if(intag)all.append(tag);else all.append(segment(buffer.toString(),context,m));}return all.toString();}
 static String segment(String x,String p,Mapper m){String t=x.trim();if(!useful(t))return x;String v=m.map(t,p);if(!valid(t,v))return x;int i=x.indexOf(t);return x.substring(0,i)+v+x.substring(i+t.length());}
 // Parse attributes as units so text= inside an executable expression or
 // quoted path cannot be accidentally matched. Never rewrite character IDs.
 static final Pattern TYRANO_HEAD=Pattern.compile("^\\s*(?:\\[|@)([A-Za-z_]+)\\b");
 static final Pattern TYRANO_PARAM=Pattern.compile("\\s+([A-Za-z_][A-Za-z_0-9-]*)\\s*=\\s*(?:\"((?:\\\\.|[^\"\\\\])*)\"|'((?:\\\\.|[^'\\\\])*)'|([^\\s\\]]+))");
 static boolean tyranoLiteral(String text){return useful(text)&&!text.trim().matches("(?s)^[&%].*")&&!text.matches("(?s).*\\b(?:f|sf|tf)\\.[A-Za-z_][A-Za-z_0-9]*.*");}
 static void tyranoSpeakerCandidate(String name,String context,Mapper m){
  // CJK shorthand may be a visible fallback or a character ID. Add the
  // plausible fallback to the dictionary, but never modify the token itself.
  if(name.length()<=128&&name.codePoints().anyMatch(c->{Character.UnicodeScript sc=Character.UnicodeScript.of(c);return sc==Character.UnicodeScript.HAN||sc==Character.UnicodeScript.HIRAGANA||sc==Character.UnicodeScript.KATAKANA||sc==Character.UnicodeScript.HANGUL;})&&tyranoLiteral(name))m.map(name,context);
 }
 static String tyranoTag(String tag,String context,Mapper m){
  Matcher head=TYRANO_HEAD.matcher(tag);if(!head.find())return tag;String kind=head.group(1).toLowerCase(Locale.ROOT);
  boolean displayText=Arrays.asList("glink","ptext","button","link").contains(kind),speaker=Arrays.asList("chara_new","chara_mod","chara_name","chara_ptext").contains(kind);
  if(!displayText&&!speaker)return tag;
  Matcher a=TYRANO_PARAM.matcher(tag);StringBuilder out=new StringBuilder();int pos=0;
  while(a.find()){
   String key=a.group(1).toLowerCase(Locale.ROOT);int group=a.group(2)!=null?2:a.group(3)!=null?3:4;
   String text=a.group(group);
   if(kind.equals("chara_ptext")&&key.equals("name")){tyranoSpeakerCandidate(text,context,m);continue;}
   if(!(displayText&&key.equals("text")||speaker&&key.equals("jname"))||!tyranoLiteral(text))continue;
   String tr=m.map(text,context);
   if(!valid(text,tr)||tr.contains("\n")||tr.contains("\r")||tr.startsWith("&")||tr.startsWith("%")||tr.contains("<")||tr.contains(">"))continue;
   // jname is visible but some Tyrano versions use it as a lookup alias.
   // Keep original registry metadata in exported scenario; use runtime
   // dictionary for speaker rendering instead of potentially changing logic.
   if(speaker)continue;
   char quote=group==2?'"':group==3?'\'':0;
   if(quote!=0&&tr.indexOf(quote)>=0)continue;
   if(group==4&&(tr.matches("(?s).*\\s.*")||tr.contains("]"))){if(tr.contains("\""))continue;tr="\""+tr+"\"";}
   out.append(tag,pos,a.start(group)).append(tr);pos=a.end(group);
  }
  return out.append(tag,pos,tag.length()).toString();
 }
 static byte[] ns(File f,Mapper m)throws Exception{return OnsScript.transform(f,m::map,null).bytes;}
 static Object json(File f)throws Exception{
  String raw=read(f);
  // Some localized MV/MZ databases are UTF-8 with BOM. JSONTokener on
  // some implementations interprets the BOM as a scalar and silently
  // drops every field; strip only the actual initial BOM and require a
  // complete JSON database/container (never write a scalar as a patch).
  if(!raw.isEmpty()&&raw.charAt(0)=='\uFEFF')raw=raw.substring(1);
  JSONTokener tokener=new JSONTokener(raw);Object value=tokener.nextValue();
  if(!(value instanceof JSONObject)&&!(value instanceof JSONArray)||tokener.nextClean()!=0)
   throw new IOException("JSON game không phải object/array hợp lệ: "+f.getName());
  return value;
 }
 static final class Catalog{LinkedHashMap<String,String> context=new LinkedHashMap<>();ArrayList<String> errors=new ArrayList<>();final Set<String> rejected=new HashSet<>();final Map<String,Set<String>> packedOldKeys=new HashMap<>();final Map<String,List<RenpyPackedScripts.DialogueRef>> packedDialogue=new LinkedHashMap<>();final Map<String,List<RenpyPackedScripts.StringRef>> packedStrings=new LinkedHashMap<>();int packedRefCount;boolean migrated;}
 static void appendEnglishLocalization(Game g,Catalog c)throws Exception{if(!g.engine.startsWith("Ren'Py"))return;File root=new Game.Probe(g.root()).find("game/tl");if(root==null||!root.isDirectory())return;File[] langs=root.listFiles();if(langs==null)return;for(File lang:langs)if(lang.isDirectory()&&(lang.getName().equalsIgnoreCase("english")||lang.getName().equalsIgnoreCase("en"))){ArrayList<File> fs=new ArrayList<>();walkRpy(lang,fs,0);for(File f:fs){checkInterrupted();ren(f,(t,ctx)->{if(RenpySourceFilter.englishScript(t))c.context.putIfAbsent(t,"English localization • "+ctx);return t;},true);}}}
 static Catalog extract(Game g){return extract(g,"auto");}
 static Catalog extract(Game g,String source){
  checkInterrupted();Catalog c=new Catalog();
  if(g.engine.startsWith("RPG Maker M"))MvL10nPack.files(g.webRoot(),TranslationLanguage.normalize(source,true),c.errors);
  if(Game.rgss(g.engine)){
   // Games often mix a few loose database files with the remaining maps in
   // Game.rgssad/rgss2a/rgss3a. Resolve the complete edition-specific Data set
   // once, with case-insensitive loose-file priority exactly like native export.
   try{for(RgssPatchWriter.Source f:RgssPatchWriter.sources(g))try{
    checkInterrupted();String name=f.entry==null?f.name:f.entry.name;
    byte[] data=f.read();for(MarshalScanner.Field field:EssentialsMessages.name(f.name)?EssentialsMessages.fields(data):new MarshalScanner(data,true).fields()){
     checkInterrupted();String context=name+field.context;if(safeSource(field.text,context))c.context.putIfAbsent(field.text,context);
    }
   }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){c.errors.add(f.name+": "+e.getMessage());}}
   catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){c.errors.add("RGSS Data: "+e.getMessage());}
  }else if(g.engine.equals("RPG Maker 2000/2003")){
   EasyRpgTranslation.extractGame(g,(t,p)->{if(safeSource(t,p))c.context.putIfAbsent(t,p);return t;},c.errors);
  }else if(g.engine.equals("TyranoScript")){
   TyranoPatchWriter.scan(g,(t,p)->{checkInterrupted();if(safeSource(t,p))c.context.putIfAbsent(t,p);return t;},c.errors);
  }else{
   for(File f:files(g,source))try{checkInterrupted();Mapper add=(t,p)->{checkInterrupted();if(safeSource(t,p))c.context.putIfAbsent(t,p);return t;};
    if(f.getName().endsWith(".json"))visitMv(f,json(f),source,add);else if(f.getName().endsWith(".rpy"))ren(f,add);else if(f.getName().endsWith(".ks"))tyrano(f,add);else if(g.engine.equals("NScripter"))ns(f,add);
   }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){c.errors.add(f.getName()+": "+e.getMessage());}
  }
  if(g.engine.startsWith("Ren'Py"))try{RenpyPackedScripts.append(g,c,false,Collections.emptySet());if("auto".equals(source))RenpyLocalization.appendBaseMarkedStrings(g,c);}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){c.errors.add("Ren’Py: "+e.getMessage());}
  if(Game.rgss(g.engine))try{if(TesEnglish.append(g,c))c.context.entrySet().removeIf(e->!RenpySourceFilter.englishScript(e.getKey()));}catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){c.errors.add("TES English: "+e.getMessage());}
  c.context.entrySet().removeIf(e->!safeSource(e.getKey(),e.getValue()));checkInterrupted();return c;
 }
 static com.hatkid.mkxpz.analyzer.RgssArchive rgssArchive(Game g)throws Exception{
  String name=g.engine.equals("RPG Maker XP")?"Game.rgssad":g.engine.equals("RPG Maker VX")?"Game.rgss2a":"Game.rgss3a";
  File f=new Game.Probe(g.root()).find(name);if(f==null||!f.isFile()||java.nio.file.Files.isSymbolicLink(f.toPath()))return null;
  return com.hatkid.mkxpz.analyzer.RgssArchive.open(RenpyLocalization.safe(g.root(),f));
 }
 static boolean rgssText(String n){String s=n.toLowerCase(Locale.ROOT);if(!s.startsWith("data/")||!(s.endsWith(".rvdata2")||s.endsWith(".rvdata")||s.endsWith(".rxdata")))return false;String name=new File(n).getName();name=name.substring(0,name.lastIndexOf('.'));return DATABASE.contains(name)||name.matches("Map[0-9]+");}
 static File exportMvFiles(Game g,Map<String,String> dict,File backupDirectory)throws Exception{return exportMvFiles(g,dict,backupDirectory,"auto");}
 static File exportMvFiles(Game g,Map<String,String> dict,File backupDirectory,String source)throws Exception{
  if(!g.engine.startsWith("RPG Maker M"))throw new IOException("Chỉ hỗ trợ MV/MZ");if(!backupDirectory.mkdirs()&&!backupDirectory.isDirectory())throw new IOException("Không tạo được thư mục bản dịch");File root=ImportNames.reserve(backupDirectory,g.title);File original=g.root().getCanonicalFile();int count=0;for(File f:files(g,source)){checkInterrupted();File canonical=RenpyLocalization.safe(original,f);String rel=original.toURI().relativize(canonical.toURI()).getPath();File dest=RenpyLocalization.safe(root,new File(root,rel));Object data=json(f);visitMv(f,data,source,(t,ctx)->valid(t,dict.get(t))?dict.get(t):t);yuri.vnsvault.shared.TranslationStorage.write(dest,data.toString());count++;}if(count==0)throw new IOException("Không tìm thấy data JSON");return root;
 }
 static void exportPatch(Game g,Map<String,String> dict,File dest)throws Exception{exportPatch(g,dict,dest,"auto");}
 static void exportPatch(Game g,Map<String,String> dict,File dest,String source)throws Exception{exportPatch(g,dict,dest,source,(d,t)->{});}
 static void exportPatch(Game g,Map<String,String> dict,File dest,String source,java.util.function.BiConsumer<Integer,Integer> progress)throws Exception{
 if(g.engine.equals("TyranoScript")){TyranoPatchWriter.writeZip(g,dict,dest);return;}
 if(g.engine.equals("NScripter")){OnsPatchWriter.writeZip(g,dict,dest);return;}
 if(Game.rgss(g.engine)){List<RgssPatchWriter.Source> sources=RgssPatchWriter.sources(g);if(sources.isEmpty())throw new IOException("Không tìm thấy Data RGSS chuẩn. Với TES, dùng từ điển khi chơi.");int done=0;progress.accept(done,sources.size());try(java.util.zip.ZipOutputStream zip=new java.util.zip.ZipOutputStream(new FileOutputStream(dest))){for(RgssPatchWriter.Source f:sources){checkInterrupted();byte[] original=f.read(),data=EssentialsMessages.name(f.name)?EssentialsMessages.patch(original,dict,f.name,"en".equals(source)):new MarshalScanner(original).patch(dict,f.name,"en".equals(source));new MarshalScanner(data,true).parse();zip.putNextEntry(new java.util.zip.ZipEntry("Data/"+f.name));zip.write(data);zip.closeEntry();progress.accept(++done,sources.size());}}return;}if(g.engine.equals("RPG Maker 2000/2003")){EasyRpgPatchWriter.writeZip(g,dict,dest);return;}List<File> sources=files(g,source);if(sources.isEmpty())throw new IOException("Không tìm thấy file game có thể xuất");int done=0;progress.accept(done,sources.size());try(java.util.zip.ZipOutputStream z=new java.util.zip.ZipOutputStream(new FileOutputStream(dest))){for(File f:sources){checkInterrupted();byte[] data;Mapper map=(t,p)->valid(t,dict.get(t))?dict.get(t):t;if(f.getName().endsWith(".json")){Object j=json(f);visitMv(f,j,source,map);data=j.toString().getBytes(StandardCharsets.UTF_8);}else if(f.getName().endsWith(".rpy"))data=ren(f,map).getBytes(StandardCharsets.UTF_8);else if(f.getName().endsWith(".ks"))data=tyrano(f,map).getBytes(StandardCharsets.UTF_8);else if(g.engine.equals("NScripter"))data=ns(f,map);else data=new MarshalScanner(bytes(f)).patch(dict);z.putNextEntry(new java.util.zip.ZipEntry(g.root().toURI().relativize(f.toURI()).getPath()));z.write(data);z.closeEntry();progress.accept(++done,sources.size());}}}
}
