package yuri.vnsvault.vn;
import java.io.*;import java.util.*;import org.json.*;
final class Game {
 static final String WOLF="WOLF RPG Editor";
 static final String GODOT=yuri.vnsvault.shared.GodotPck.ENGINE,GODOT3=yuri.vnsvault.shared.GodotPck.ENGINE3,GODOT47=yuri.vnsvault.shared.GodotPck.ENGINE47;
 static String engineDisplay(String engine){return WOLF.equals(engine)||GODOT.equals(engine)||GODOT3.equals(engine)||GODOT47.equals(engine)?engine+" · Beta":engine;}
 static final long WOLF_ARCHIVE_MAX=512L*1024*1024;
 String id,title,engine,path,entry,cover="",category="",notes="",creator="",workId="",releaseDate="",description="",source="",remoteCover="",tags="",previewUrls="[]",asar=""; boolean favorite,linked; long last,minutes; int port;
 Game(String t,String e,File p,String ent){id=UUID.randomUUID().toString();title=t;engine=e;path=p.getAbsolutePath();entry=ent;port=20000+new Random().nextInt(35000);}
 Game(JSONObject j){id=j.optString("id");title=j.optString("title");engine=j.optString("engine");path=j.optString("path");entry=j.optString("entry");asar=j.optString("asar","");cover=j.optString("cover");category=j.optString("category");notes=j.optString("notes");creator=j.optString("creator");workId=j.optString("workId");releaseDate=j.optString("releaseDate");description=j.optString("description");source=j.optString("source");remoteCover=j.optString("remoteCover");tags=j.optString("tags");previewUrls=j.optString("previewUrls","[]");favorite=j.optBoolean("favorite");linked=j.optBoolean("linked",false);last=j.optLong("last");minutes=j.optLong("minutes");port=j.optInt("port",24567);}
 JSONObject json() throws JSONException {return new JSONObject().put("id",id).put("title",title).put("engine",engine).put("path",path).put("entry",entry).put("asar",asar).put("cover",cover).put("category",category).put("notes",notes).put("creator",creator).put("workId",workId).put("releaseDate",releaseDate).put("description",description).put("source",source).put("remoteCover",remoteCover).put("tags",tags).put("previewUrls",previewUrls).put("favorite",favorite).put("linked",linked).put("last",last).put("minutes",minutes).put("port",port);}
 File root(){return new File(path);}
 boolean packedAsar(){return engine.equals("TyranoScript")&&!asar.isEmpty();}
 boolean embeddedExe(){return (GODOT.equals(engine)||GODOT47.equals(engine))&&yuri.vnsvault.shared.GodotEmbeddedPck.validName(entry);}
 File embeddedFile(){return new File(root(),entry);}
 boolean singleFile(){return packedAsar()||embeddedExe();}
 String storageKey(){return packedAsar()?GameFolders.key(new File(root(),asar)):embeddedExe()?GameFolders.key(embeddedFile()):GameFolders.key(root());}
 static Game detectEmbedded(File file)throws IOException{
  if(file==null||!yuri.vnsvault.shared.GodotEmbeddedPck.validName(file.getName())||!file.isFile()||!file.canRead()||!file.getCanonicalFile().equals(file.getAbsoluteFile()))throw new IOException("Chọn đúng tệp EXE Godot gốc trong bộ nhớ thiết bị");
  yuri.vnsvault.shared.GodotEmbeddedPck.Pack pack=yuri.vnsvault.shared.GodotEmbeddedPck.inspect(file);
  Game game=new Game(ImportNames.base(file.getName(),true),pack.engine,file.getParentFile(),file.getName());game.linked=true;return game;
 }
 /** Relink an existing library UUID to the explicitly chosen original EXE only. */
 static boolean canRelinkEmbedded(Game target,Game candidate,Collection<Game> entries){
  if(target==null||candidate==null||!candidate.embeddedExe()||!target.engine.equals(candidate.engine))return false;
  for(Game other:entries)if(!target.id.equals(other.id)&&candidate.storageKey().equals(other.storageKey()))return false;
  return true;
 }
 static void scanEmbedded(File dir,List<Game> out,int limit)throws IOException{
  File[] files=dir.listFiles(f->f.isFile()&&yuri.vnsvault.shared.GodotEmbeddedPck.validName(f.getName()));
  if(files==null||files.length>128)return;
  for(File f:files){ImportProgress.check();if(out.size()>=limit)return;try{out.add(detectEmbedded(f));}catch(IOException|SecurityException unsupported){}}
 }
 File webRoot(){if(packedAsar())return root();File ent=new File(root(),entry);return entry.contains("/")?ent.getParentFile():root();}
 static boolean has(File f,String name){File x=new Probe(f).find(name);return x!=null&&x.isFile();}
 // Match Windows-style case-insensitive filenames without walking asset files.
 static final class Probe {
  final File root; final Map<File,Map<String,File>> cache=new HashMap<>();
  Probe(File root){this.root=root;}
  File find(String name){
   File current=root;
   for(String part:name.split("/")){
    if(part.isEmpty())continue;
    File exact=new File(current,part);
    if(exact.exists()){current=exact;continue;}
    if(!current.isDirectory())return null;
    Map<String,File> names=cache.get(current);
    if(names==null){names=new HashMap<>();File[] children=current.listFiles();if(children!=null)for(File child:children){String k=child.getName().toLowerCase(Locale.ROOT);if(names.containsKey(k))names.put(k,null);else names.put(k,child);}cache.put(current,names);}
    current=names.get(part.toLowerCase(Locale.ROOT));if(current==null)return null;
   }
   try{File r=root.getCanonicalFile(),f=current.getCanonicalFile();if(!f.equals(r)&&!f.getPath().startsWith(r.getPath()+File.separator))return null;}catch(IOException|SecurityException e){return null;}
   return current;
  }
  boolean file(String name){File f=find(name);return f!=null&&f.isFile();}
  boolean dir(String name){File f=find(name);return f!=null&&f.isDirectory();}
  String relative(File f){return f.getPath().substring(root.getPath().length()+1).replace(File.separatorChar,'/');}
 }
 static Game detect(File f){try{return detectReadable(f);}catch(SecurityException e){return null;}}
 static Game detectReadable(File f){
  if(!f.isDirectory()||!f.canRead())return null;Probe p=new Probe(f);File html=null;
  for(String sub:new String[]{"","www/"}){
   File index=p.find(sub+"index.html");if(index==null||!index.isFile())continue;if(html==null)html=index;
   String entry=p.relative(index);
   if(p.file(sub+"js/rmmz_core.js")||p.file(sub+"js/rmmz_managers.js"))return new Game(f.getName(),"RPG Maker MZ",f,entry);
   if(p.file(sub+"js/rpg_core.js")||p.file(sub+"js/rpg_managers.js"))return new Game(f.getName(),"RPG Maker MV",f,entry);
   if(p.dir(sub+"tyrano")||p.file(sub+"data/system/Config.tjs"))return new Game(f.getName(),"TyranoScript",f,entry);
   if(p.file(sub+"renpy.js")||p.file(sub+"renpy.wasm")||p.file(sub+"game.zip"))return new Game(f.getName(),"Ren'Py Web",f,entry);
  }
  if(p.file("RPG_RT.ldb")||p.file("RPG_RT.lmt"))return new Game(f.getName(),"RPG Maker 2000/2003",f,"");
  if(p.file("Data/Scripts.rvdata2")||p.file("Game.rgss3a"))return new Game(f.getName(),"RPG Maker VX Ace",f,"");
  if(p.file("Data/Scripts.rvdata")||p.file("Game.rgss2a"))return new Game(f.getName(),"RPG Maker VX",f,"");
  if(p.file("Data/Scripts.rxdata")||p.file("Game.rgssad"))return new Game(f.getName(),"RPG Maker XP",f,"");
  File ren=p.find("game");if(ren!=null&&ren.isDirectory()&&(renpyScripts(ren)||yuri.vnsvault.shared.RenpyGameLoader.inspect(f)!=null))return new Game(f.getName(),"Ren'Py",f,"");
  for(String name:new String[]{"0.txt","00.txt","nscript.dat","nscr_sec.dat","nscript.___"}){File marker=p.find(name);if(marker!=null&&marker.isFile())return new Game(f.getName(),"NScripter",f,p.relative(marker));}
  if(wolfProject(f))return new Game(f.getName(),WOLF,f,"");
  try{yuri.vnsvault.shared.GodotPck.GamePack pack=yuri.vnsvault.shared.GodotPck.discover(f);if(pack!=null)return new Game(f.getName(),GODOT,pack.root,pack.main.getName());}catch(IOException|SecurityException unsupported){}
  try{yuri.vnsvault.shared.GodotPck.GamePack legacy=yuri.vnsvault.shared.GodotPck.discover3(f);if(legacy!=null)return new Game(f.getName(),GODOT3,legacy.root,legacy.main.getName());}catch(IOException|SecurityException unsupported){}
  try{yuri.vnsvault.shared.GodotPck.GamePack pack=yuri.vnsvault.shared.GodotPck.discover47(f);if(pack!=null)return new Game(f.getName(),GODOT47,pack.root,pack.main.getName());}catch(IOException|SecurityException unsupported){}
  return html==null?null:new Game(f.getName(),"HTML5",f,p.relative(html));
 }
 // WOLF's legacy binary project format is distinct from RPG Maker. The
 // embedded native host consumes Data or Data.wolf, never Game.exe.
 static boolean wolfProject(File f){
  try {
   File root=f.getCanonicalFile(),data=new File(root,"Data"),basic=new File(data,"BasicData"),maps=new File(data,"MapData"),config=new File(basic,"Game.dat");
   if(data.isDirectory()&&data.getCanonicalFile().equals(data)&&basic.isDirectory()&&basic.getCanonicalFile().equals(basic)&&maps.isDirectory()&&maps.getCanonicalFile().equals(maps)&&config.isFile()&&config.getCanonicalFile().equals(config)){
    File[] children=maps.listFiles();if(children!=null)for(File child:children)if(child.isFile()&&child.getName().toLowerCase(Locale.ROOT).endsWith(".mps")&&child.getCanonicalFile().equals(child))return true;
   }
   File packed=new File(root,"Data.wolf");return packed.isFile()&&packed.getCanonicalFile().equals(packed)&&packed.length()>=24;
  }catch(IOException|SecurityException e){return false;}
 }
 // Loose, plain WOLF Game.dat starts with a fixed header, a short config
 // block, then a length-prefixed string table. Read only its first entry
 // (title); do not read unrelated fields, encrypted data, or the EXE.
 static String wolfTitle(File f){
  try {
   File config=new File(f.getCanonicalFile(),"Data/BasicData/Game.dat");
   if(!config.isFile()||!config.getCanonicalFile().equals(config.getAbsoluteFile()))return "";
   try(DataInputStream in=new DataInputStream(new BufferedInputStream(new FileInputStream(config)))){
    byte[] signature=new byte[9];in.readFully(signature);
    if(!Arrays.equals(signature,new byte[]{0,'W',0,0,'O','L',0,'F','M'}))return "";
    int encoding=in.readUnsignedByte();if(encoding!=0&&encoding!=0x55)return "";
    int block=Integer.reverseBytes(in.readInt());if(block<8||block>200)return "";
    byte[] header=new byte[block];in.readFully(header);
    int count=Integer.reverseBytes(in.readInt());if(count<1||count>10000)return "";
    int size=Integer.reverseBytes(in.readInt());if(size<2||size>1024)return "";
    byte[] raw=new byte[size];in.readFully(raw);if(raw[size-1]!=0)return "";
    java.nio.charset.Charset charset=encoding==0x55?java.nio.charset.StandardCharsets.UTF_8:java.nio.charset.Charset.forName("windows-31j");
    String title=charset.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT).onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT).decode(java.nio.ByteBuffer.wrap(raw,0,size-1)).toString().trim();
    if(title.isEmpty()||title.length()>200)return "";for(int i=0;i<title.length();i++)if(Character.isISOControl(title.charAt(i)))return "";
    return title;
   }
  }catch(IOException|RuntimeException e){return "";}
 }
 // Some Android Ren'Py projects keep all scripts below game/chapters or game/scripts.
 static boolean renpyScripts(File gameDir){
  ArrayDeque<File> queue=new ArrayDeque<>();ArrayDeque<Integer> depths=new ArrayDeque<>();
  queue.add(gameDir);depths.add(0);int visited=0;
  try{String prefix=gameDir.getCanonicalPath()+File.separator;
   while(!queue.isEmpty()&&visited++<2500){File dir=queue.remove();int depth=depths.remove();File[] files=dir.listFiles();if(files==null)continue;
    for(File f:files){if(!f.getCanonicalPath().startsWith(prefix))continue;String n=f.getName().toLowerCase(Locale.ROOT);
     if(f.isFile()&&(n.endsWith(".rpa")||n.endsWith(".rpy")||n.endsWith(".rpyc")))return true;
     if(f.isDirectory()&&depth<5&&!f.isHidden()&&!Arrays.asList("tl","cache","saves","images","audio","movies","music","gui","fonts").contains(n)&&queue.size()<2500){queue.add(f);depths.add(depth+1);}
    }
   }
  }catch(IOException|SecurityException ignored){}
  return false;
 }
 static boolean rgss(String e){return e.equals("RPG Maker XP")||e.equals("RPG Maker VX")||e.equals("RPG Maker VX Ace");}
 static void inferMetadata(Game g){if(g.embeddedExe())return;try{java.util.regex.Matcher m=java.util.regex.Pattern.compile("(?i)\\b(?:RJ|VJ)\\d{6,10}\\b").matcher(g.title+" "+g.path);if(g.workId.isEmpty()&&m.find())g.workId=m.group().toUpperCase(Locale.ROOT);File steam=new File(g.root(),"steam_appid.txt");if(g.workId.isEmpty()&&steam.isFile()){String id=TranslationCore.read(steam).trim();if(id.matches("[0-9]+"))g.workId="steam:"+id;}if(!GameCover.valid(g.cover)){File cover=GameCover.findLoose(g);if(cover!=null)g.cover=cover.getAbsolutePath();}if(g.engine.startsWith("RPG Maker M")){File system=new Probe(g.webRoot()).find("data/System.json");if(system!=null&&system.isFile()){String title=new JSONObject(TranslationCore.read(system)).optString("gameTitle");if(!title.trim().isEmpty())g.title=title;}}else if(WOLF.equals(g.engine)){String title=wolfTitle(g.root());if(!title.isEmpty())g.title=title;}else if(rgss(g.engine)){File ini=new File(g.root(),"Game.ini");if(ini.isFile())for(String l:TranslationCore.read(ini).split("\\r?\\n"))if(l.startsWith("Title=")&&!l.substring(6).trim().isEmpty())g.title=l.substring(6).trim();}if(g.category.isEmpty()){if(g.engine.startsWith("RPG Maker")||WOLF.equals(g.engine))g.category="RPG";else if(g.engine.startsWith("Ren'Py")||g.engine.equals("TyranoScript")||g.engine.equals("NScripter"))g.category="Visual Novel";}}catch(Exception ignored){}}
 static boolean refreshCover(Game g,File coversDir){return !g.embeddedExe()&&GameCover.refresh(g,coversDir);}
 /** Read-only bounded scan. Test the selected root before listing game assets. */
 static final Set<String> SKIP_SCAN=new HashSet<>(Arrays.asList("img","audio","movies","graphics","sound","music","fonts","assets","node_modules","save","saves","cache","renpy","lib","tyrano","js"));
 static final int MAX_DEPTH=10,MAX_GAMES=1000,MAX_DIRS=10000;
 static void scanFast(File root,List<Game> out)throws IOException{
  File canonical=root.getCanonicalFile();if(!canonical.isDirectory()||!canonical.canRead())throw new IOException("Không đọc được thư mục game");
  scanFast(canonical,canonical,out,0,new HashSet<>(),null,new ArrayList<>());
 }
 static void scanFast(File root,List<Game> out,File managed)throws IOException{
  File canonical=root.getCanonicalFile();if(!canonical.isDirectory()||!canonical.canRead())throw new IOException("Không đọc được thư mục game");
  List<IOException> errors=new ArrayList<>();scanFast(canonical,canonical,out,0,new HashSet<>(),managed,errors);if(out.isEmpty()&&!errors.isEmpty())throw errors.get(0);
 }
 private static void scanFast(File allowed,File dir,List<Game> out,int depth,Set<String> visited,File managed,List<IOException> errors)throws IOException{
  ImportProgress.check();if(depth>MAX_DEPTH||out.size()>=MAX_GAMES||visited.size()>=MAX_DIRS)return;
  File f;try{f=dir.getCanonicalFile();}catch(IOException|SecurityException e){return;}
  String base=allowed.getPath(),path=f.getPath();if(!(path.equals(base)||path.startsWith(base+File.separator))||!visited.add(GameFolders.key(f))||GameFolders.skip(f)||new File(f,".yuri-import-incomplete").exists())return;
  Game g=detect(f);
  if(g!=null&&!"HTML5".equals(g.engine)){g.linked=true;out.add(g);return;}
  if(Asar.locate(f)!=null)try{
   Game packed=Asar.discover(f,managed);if(packed!=null){out.add(packed);return;}
  }catch(InterruptedIOException e){throw e;}catch(Exception e){errors.add(new IOException("Không thể nhập ASAR "+f.getName()+": "+e.getMessage(),e));return;}
  if(g!=null){g.linked=true;out.add(g);return;}
  scanEmbedded(f,out,MAX_GAMES);
  if(depth==MAX_DEPTH)return;
  File[] dirs;try{dirs=f.listFiles(File::isDirectory);}catch(SecurityException e){return;}if(dirs==null)return;
  Arrays.sort(dirs,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));
  for(File child:dirs){ImportProgress.check();if(child.isHidden()||GameFolders.skip(child)||child.getName().toLowerCase(Locale.ROOT).endsWith(".asar.unpacked"))continue;String childPath;try{childPath=child.getCanonicalPath();}catch(IOException|SecurityException e){continue;}if(!childPath.startsWith(base+File.separator))continue;if(SKIP_SCAN.contains(child.getName().toLowerCase(Locale.ROOT))&&detect(child)==null)continue;scanFast(allowed,child,out,depth+1,visited,managed,errors);}
 }
 static void scan(File f,List<Game> out,int depth)throws IOException{ImportProgress.check();if(depth>4||out.size()>=500||new File(f,".yuri-import-incomplete").exists())return;Game g=detect(f);if(g!=null&&!"HTML5".equals(g.engine)){out.add(g);return;}try{Game packed=Asar.discover(f,null);if(packed!=null){out.add(packed);return;}}catch(InterruptedIOException e){throw e;}catch(Exception e){throw new IOException("Không thể nhập ASAR "+f.getName()+": "+e.getMessage(),e);}if(g!=null){out.add(g);return;}scanEmbedded(f,out,500);ImportProgress.check();File[] files=f.listFiles();if(files!=null)for(File d:files)if(d.isDirectory()&&!d.isHidden()&&!d.getName().toLowerCase(Locale.ROOT).endsWith(".asar.unpacked"))scan(d,out,depth+1);}
}
