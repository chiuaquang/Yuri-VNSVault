package yuri.vnsvault.vn;
import android.content.Context;import java.io.*;import java.net.*;import java.nio.charset.StandardCharsets;import java.util.*;import java.util.concurrent.*;import java.util.zip.*;import org.json.*;
final class LocalServer implements Closeable {
 /** Immutable encoded dictionary shared by HTTP reads and a cheap UI count.
  * Never parse/validate dictionary under the Activity main/UI thread. */
 static final class DictionarySnapshot{
  final String revision;final byte[] body;final int count;
  DictionarySnapshot(String revision,JSONObject object){this.revision=revision;count=object.length();body=object.toString().getBytes(StandardCharsets.UTF_8);}
 }
 private final Object dictionaryLock=new Object(),liveLock=new Object();private volatile DictionarySnapshot snapshot;
 private final CaseIndex tyranoAssetIndex=new CaseIndex();
 private MvNodeCompat mvNode;
 private boolean mvNodeChecked;
 private synchronized MvNodeCompat mvNodeCompat()throws IOException{
  if(!mvNodeChecked){
   if(packed==null&&g.engine.equals("RPG Maker MV")&&MvNodeCompat.supported(content))
    mvNode=new MvNodeCompat(content,c.getFilesDir(),g.id);
   mvNodeChecked=true;
  }
  return mvNode;
 }

 private long liveGeneration;
 int cachedDictionaryCount(){DictionarySnapshot s=snapshot;return s==null?-1:s.count;}
 DictionarySnapshot dictionarySnapshot()throws Exception{
  DictionarySnapshot prior=snapshot;String rev=dictionaryRevision();if(prior!=null&&prior.revision.equals(rev))return prior;
  synchronized(dictionaryLock){
   prior=snapshot;rev=dictionaryRevision();if(prior!=null&&prior.revision.equals(rev))return prior;
   for(int n=0;n<2;n++){rev=dictionaryRevision();DictionarySnapshot built=new DictionarySnapshot(rev,AssistConfig.dictionary(c,g,launchSource,launchTarget));
    if(rev.equals(dictionaryRevision())){snapshot=built;return built;}
   }
   // A writer raced the refresh: return the last consistent version. The
   // next asynchronous revision check will retry using the new file.
   if(prior!=null)return prior;throw new IOException("Từ điển đang được cập nhật, hãy thử lại.");
  }
 }
 final Game g;final Context c;final Asar.Reader packed;final File selectedFont;private volatile TyranoStyle tyranoStyle,mvStyle;final File root,content,saves,dictionary;final boolean mvOptionalLocaleProbes;final String launchSource,launchTarget;final String token=UUID.randomUUID().toString();ServerSocket ss;ExecutorService pool=Executors.newFixedThreadPool(8);volatile boolean running=true;volatile LiveTranslationSession live;volatile String liveStartupError="";File renzip;byte[] index; String start; EasyRpgTranslation.Plan easyTranslation; EasyRpgFileIndex.Result easyFileIndex;
 LocalServer(Context c,Game g)throws Exception{this(c,g,false);}
 LocalServer(Context c,Game g,boolean skipLive)throws Exception{this.c=c;this.g=g;YuriFonts.Entry chosenFont=YuriFonts.selected(c,g);File prepared=null;try{if(chosenFont!=null&&liveWebEngine(g))prepared=YuriFonts.prepare(c,chosenFont);}catch(Exception fontFailure){if(!g.engine.equals("TyranoScript"))throw fontFailure;}selectedFont=prepared;if(g.engine.equals("TyranoScript")){android.content.SharedPreferences p=c.getSharedPreferences("translation",0);tyranoStyle=new TyranoStyle(prepared==null?"":chosenFont.id,prepared,Math.round(p.getFloat(g.id+"-font",.92f)*100),p.getBoolean(g.id+"-wrap",true),p.getInt(g.id+"-wrap-width",100),p.getBoolean(g.id+"-tyrano-appearance",false));}if(g.engine.startsWith("RPG Maker M")){android.content.SharedPreferences p=c.getSharedPreferences("translation",0);mvStyle=new TyranoStyle(prepared==null?"":chosenFont.id,prepared,Math.round(p.getFloat(g.id+"-font",.92f)*100),p.getBoolean(g.id+"-wrap",true),p.getInt(g.id+"-wrap-width",100),p.contains(g.id+"-font"));}launchSource=AssistConfig.source(c,g);launchTarget=AssistConfig.target(c,g);dictionary=TranslationLanguage.dictionary(c.getFilesDir(),g.id,launchSource,launchTarget);if(liveWebEngine(g))AssistConfig.restoreForLaunch(c,g,launchSource,launchTarget);if(g.engine.equals("Ren'Py"))throw new IOException("Game Ren’Py desktop cần plugin native, không dùng WebAssembly.");root=g.root().getCanonicalFile();
 if(!root.isDirectory()||!root.canRead())throw new IOException("Không đọc được thư mục game. Hãy kiểm tra quyền hoặc liên kết lại.");
 packed=g.packedAsar()?Asar.open(g):null;
 if(packed!=null){g.entry=packed.layout.webPrefix+"index.html";}else if(g.entry.isEmpty()&&!g.engine.equals("Ren'Py")&&!g.engine.equals("RPG Maker 2000/2003")){Game detected=Game.detect(root);if(detected!=null&&detected.engine.equals(g.engine))g.entry=detected.entry;else throw new FileNotFoundException("Không tìm thấy tệp khởi chạy game");}
 if(packed==null&&!g.entry.isEmpty()){
  File entry=new Game.Probe(root).find(g.entry);
  if(entry==null||!entry.isFile()){Game detected=Game.detect(root);if(detected!=null&&detected.engine.equals(g.engine))g.entry=detected.entry;else throw new FileNotFoundException("Không tìm thấy tệp khởi chạy: "+g.entry);}
  else g.entry=new Game.Probe(root).relative(entry);
 }
 if(g.engine.startsWith("RPG Maker M")||g.engine.equals("TyranoScript"))try{dictionarySnapshot();}catch(Exception ignored){}content=g.webRoot().getCanonicalFile();mvOptionalLocaleProbes=MvL10nPack.optionalProbes(g);saves=new File(c.getFilesDir(),"saves/"+g.id);seedMvSaves();saves.mkdirs();if(g.engine.equals("RPG Maker 2000/2003")){EasyRpgFileIndex.checkProject(root);File sharedRtp=null;try{File downloads=android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);File managed=new File(downloads,"Yuri VNSVault");File candidate=new File(managed,"RTP/EasyRPG");if(candidate.isDirectory()&&candidate.getCanonicalPath().startsWith(managed.getCanonicalPath()+File.separator)&&!java.nio.file.Files.isSymbolicLink(managed.toPath())&&!java.nio.file.Files.isSymbolicLink(new File(managed,"RTP").toPath())&&!java.nio.file.Files.isSymbolicLink(candidate.toPath()))sharedRtp=candidate;}catch(Exception ignored){}easyFileIndex=EasyRpgFileIndex.build(root,sharedRtp);JSONObject tree=easyFileIndex.tree;
  AssistConfig.restoreForLaunch(c,g,launchSource,launchTarget);if(AssistConfig.translationEnabled(c,g,launchSource,launchTarget)){
   Map<String,String> rows=WorkshopCache.readDictionary(dictionary);if(!rows.isEmpty()){
    File font=null;try{font=YuriFonts.prepare(c,YuriFonts.BUILTIN[0]);}catch(Exception ignored){}
    easyTranslation=new EasyRpgTranslation.Plan(root,rows,launchTarget,font);tree=easyTranslation.addIndex(tree);
   }
  }
  index=new JSONObject().put("cache",tree).put("metadata",new JSONObject().put("version",2)).toString().getBytes(StandardCharsets.UTF_8);start="/__tsumigeya__/easyrpg/index.html";}else if(g.engine.equals("Ren'Py")){renzip=new File(c.getCacheDir(),"renpy-"+g.id+".zip");File tmp=new File(renzip.getPath()+".tmp");prepareRenZip(tmp);if(renzip.exists())renzip.delete();if(!tmp.renameTo(renzip))throw new IOException("Không tạo được game.zip");start="/__tsumigeya__/renpy/index.html";}else start="/"+URLEncoder.encode(new File(g.entry).getName(),"UTF-8").replace("+","%20");if(!skipLive&&liveWebEngine(g)&&AssistConfig.translationEnabled(c,g)&&!c.getSharedPreferences("translation",0).getBoolean(g.id+"-dictionary-only",false)&&c.getSharedPreferences("translation",0).getBoolean(g.id+"-live",false))try{String selected=ModelSettings.gameChoice(c,g);startLive(yuri.vnsvault.shared.LiveChoices.provider(selected),yuri.vnsvault.shared.LiveChoices.model(selected));}catch(Exception failure){liveStartupError=ProviderFailure.reason(failure);}ss=new ServerSocket();ss.setReuseAddress(true);ss.bind(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),g.port));new Thread(()->{while(running)try{Socket s=ss.accept();pool.execute(()->handle(s));}catch(Exception e){if(!running)return;}},"game-server").start();}
 // Copy only original save files once, on the player worker, not during library scan.
 static boolean liveWebEngine(Game g){return g.engine.startsWith("RPG Maker M")||g.engine.equals("TyranoScript");}
 boolean startLive(String provider,String model)throws Exception{
  if(!pairCurrent())throw new IOException("Cặp ngôn ngữ đã thay đổi; hãy mở lại game.");
  if(!liveWebEngine(g))throw new IOException("Dịch trực tiếp web hiện hỗ trợ RPG Maker MV/MZ và TyranoScript");
  if(!Arrays.asList("index","mlkit","google","ai","cloud","deepl","deeplx","zhiyi","lingva","bing").contains(provider))throw new IOException("Dịch vụ không hợp lệ");
  if(!Arrays.asList(IndexTranslate.MODELS).contains(model))model=IndexTranslate.MODELS[1];
  final long ticket;LiveTranslationSession old;
  synchronized(liveLock){ticket=++liveGeneration;old=live;live=null;}if(old!=null)old.close();
  android.content.SharedPreferences p=c.getSharedPreferences("translate_settings",0);
  // Constructor already restores existing games; do not repeat storage
  // migration or rewrite all public dictionary files on each menu action.
  if(!dictionary.isFile())AssistConfig.restoreForLaunch(c,g,launchSource,launchTarget);
  LiveTranslationSession next=new LiveTranslationSession(dictionary,launchSource,launchTarget,provider,model,TranslationPrompt.combine(c,p.getString(g.id+"-prompt","Xưng hô tự nhiên, giữ mã game.")),p.getString(g.id+"-glossary",""));
  boolean installed=false;
  try{
   next.configureOffline(c);if(yuri.vnsvault.shared.LiveChoices.configuredService(provider))next.configurePaid(ModelSettings.get(c,provider));
   if("mlkit".equals(provider)&&TranslationLanguage.AUTO.equals(launchSource)){
    File catalog=WorkshopCache.catalogFile(c.getFilesDir(),g.id,g.engine,launchSource);
    if(catalog.isFile())new Thread(()->{try{TranslationCore.Catalog rows=WorkshopCache.readCatalog(catalog);if(rows!=null&&next.enabled)next.offerCatalogSource(rows.context.keySet());}catch(Exception ignored){}},"live-language-context").start();
   }
   try{if(AssistConfig.nativeScenario(g))next.configureNativePatch(g,AssistConfig.downloads());else {next.backupFile=AssistConfig.backupFile(c,g);if(g.engine.startsWith("RPG Maker M")){next.patchDirectory=AssistConfig.mvPatchDirectory(c,g);next.patchGame=g;if(next.file.isFile())MvPatchWriter.request(g,next.patchDirectory,next.cache,next.source);}}}catch(Exception ignored){}
   synchronized(liveLock){if(!running||liveGeneration!=ticket||!pairCurrent())return false;live=next;liveStartupError="";installed=true;}
   return true;
  }finally{if(!installed)next.close();}
 }
 void editTranslation(String original,String translated,String source,String target)throws Exception{
  if(!liveWebEngine(g)||!pairCurrent()||!source.equals(launchSource)||!target.equals(launchTarget))throw new IOException("Cặp ngôn ngữ đã thay đổi; hãy mở lại game.");
  if(!dictionary.isFile())AssistConfig.restoreForLaunch(c,g,launchSource,launchTarget);LiveTranslationSession current=live;
  if(current!=null&&(!source.equals(current.source)||!target.equals(current.target)))throw new IOException("Cặp ngôn ngữ dịch trực tiếp không khớp.");
  LinkedHashMap<String,String> dict=(current!=null)?current.edit(original,translated):ManualDictionary.update(dictionary,original,translated);
  try{AssistConfig.mirrorDictionary(c,g);}catch(Exception ignored){}AssistConfig.scheduleMv(c,g,dict);
  c.getSharedPreferences("translation",0).edit().putBoolean(g.id,true).putString(g.id+"-display","translated").apply();
 }
 void stopLive(){LiveTranslationSession old;synchronized(liveLock){++liveGeneration;old=live;live=null;liveStartupError="";}if(old!=null)old.close();}
 static final class TyranoStyle{
  final String fontId,revision=UUID.randomUUID().toString();final File font;final int scale,width;final boolean wrap,explicit;
  TyranoStyle(String id,File f,int scale,boolean wrap,int width,boolean explicit){fontId=id;font=f;this.scale=Math.max(50,Math.min(100,scale));this.wrap=wrap;this.width=Math.max(50,Math.min(100,width));this.explicit=explicit;}
  JSONObject appendMv(JSONObject o)throws JSONException{return o.put("selectedFont",font!=null).put("selectedFontId",fontId).put("fontFamily",font!=null?"YuriSelectedFont":"").put("mvFontUrl",font==null?"":"/__yuri_assist__/mv-font/"+revision).put("fontScale",scale/100.0).put("wordWrap",wrap).put("wrapWidth",width/100.0).put("fontSizeExplicit",explicit);}
  JSONObject append(JSONObject o)throws JSONException{return o.put("selectedFont",font!=null).put("selectedFontId",fontId).put("fontFamily",font!=null?"YuriTyranoFont":"").put("tyranoFontUrl",font==null?"":"/__yuri_assist__/tyrano-font/"+revision).put("fontScale",scale/100.0).put("wordWrap",wrap).put("wrapWidth",width/100.0).put("tyranoAppearanceExplicit",explicit);}
 }
 JSONObject setTyranoAppearance(String fontId,int scale,boolean wrap,int width)throws Exception{
  if(!running||!g.engine.equals("TyranoScript"))throw new IOException("Trò chơi TyranoScript đã đóng");
  if(scale<50||scale>100||width<50||width>100||fontId==null)throw new IllegalArgumentException("Cấu hình hiển thị không hợp lệ");
  YuriFonts.Entry entry=fontId.isEmpty()?null:YuriFonts.byId(c,fontId);
  if(!fontId.isEmpty()&&entry==null)throw new IOException("Font không còn trong thư viện");
  File font=entry==null?null:YuriFonts.prepare(c,entry);
  TyranoStyle next=new TyranoStyle(fontId,font,scale,wrap,width,true);
  android.content.SharedPreferences.Editor p=c.getSharedPreferences("translation",0).edit();
  if(entry==null)p.remove(g.id+YuriFonts.KEY).remove(g.id+"-family");else p.putString(g.id+YuriFonts.KEY,entry.id);
  if(!p.putFloat(g.id+"-font",scale/100f).putBoolean(g.id+"-wrap",wrap).putInt(g.id+"-wrap-width",width).putBoolean(g.id+"-tyrano-appearance",true).commit())throw new IOException("Không lưu được cấu hình hiển thị");
  tyranoStyle=next;return assistConfig();
 }
 JSONObject setMvAppearance(String fontId,int scale,boolean wrap,int width)throws Exception{
  if(!running||!g.engine.startsWith("RPG Maker M"))throw new IOException("Trò chơi RPG Maker MV/MZ đã đóng");
  if(scale<50||scale>100||width<50||width>100||fontId==null)throw new IllegalArgumentException("Cấu hình hiển thị không hợp lệ");
  YuriFonts.Entry entry=fontId.isEmpty()?null:YuriFonts.byId(c,fontId);
  if(!fontId.isEmpty()&&entry==null)throw new IOException("Font không còn trong thư viện");
  File font=entry==null?null:YuriFonts.prepare(c,entry);
  TyranoStyle next=new TyranoStyle(fontId,font,scale,wrap,width,true);
  android.content.SharedPreferences.Editor p=c.getSharedPreferences("translation",0).edit();
  if(entry==null)p.remove(g.id+YuriFonts.KEY).remove(g.id+"-family");else p.putString(g.id+YuriFonts.KEY,entry.id);
  if(!p.putFloat(g.id+"-font",scale/100f).putBoolean(g.id+"-wrap",wrap).putInt(g.id+"-wrap-width",width).commit())throw new IOException("Không lưu được cấu hình hiển thị");
  mvStyle=next;return assistConfig();
 }
 boolean pairCurrent(){return launchSource.equals(AssistConfig.source(c,g))&&launchTarget.equals(AssistConfig.target(c,g));}
 JSONObject assistConfig()throws Exception{JSONObject opts=AssistConfig.config(c,g,launchSource,launchTarget);if(g.engine.equals("TyranoScript")&&tyranoStyle!=null)tyranoStyle.append(opts);else if(g.engine.startsWith("RPG Maker M")&&mvStyle!=null)mvStyle.appendMv(opts);else if(liveWebEngine(g))opts.put("selectedFont",selectedFont!=null).put("fontFamily",selectedFont!=null?"YuriSelectedFont":c.getSharedPreferences("translation",0).getString(g.id+"-family","sans-serif"));LiveTranslationSession x=live;return opts.put("liveTranslation",x!=null&&x.enabled&&pairCurrent()).put("liveError",x==null?liveStartupError:x.error);}
 String dictionaryRevision(){
  try{java.nio.file.attribute.BasicFileAttributes a=java.nio.file.Files.readAttributes(dictionary.toPath(),java.nio.file.attribute.BasicFileAttributes.class);return a.lastModifiedTime()+":"+a.size()+":"+a.fileKey();}catch(Exception ignored){return dictionary.lastModified()+":"+dictionary.length();}
 }
 void seedMvSaves(){if(!g.engine.startsWith("RPG Maker M")||saves.exists())return;for(File dir:new File[]{new File(content,"save"),new File(root,"save")}){File[] a=dir.listFiles();if(a==null)continue;saves.mkdirs();long total=0;int n=0;for(File f:a){String name=f.getName().toLowerCase(Locale.ROOT);if(!f.isFile()||!(name.endsWith(".rpgsave")||name.endsWith(".rmmzsave")||name.endsWith(".bak")))continue;if(++n>300||f.length()>32L*1024*1024||total+f.length()>128L*1024*1024)break;total+=f.length();File dest=new File(saves,f.getName());if(dest.exists())continue;try(InputStream in=new FileInputStream(f);OutputStream out=new FileOutputStream(dest)){FilesUtil.copy(in,out);}catch(Exception ignored){}}if(n>0)return;}}
 void prepareRenZip(File dest)throws Exception{File game=new Game.Probe(root).find("game");if(game==null||!game.isDirectory())throw new IOException("Không tìm thấy thư mục game Ren’Py");JSONObject conf=AssistConfig.config(c,g);boolean enabled=conf.getBoolean("translation")||conf.getBoolean("cheats");try(ZipOutputStream z=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(dest)))){z.setLevel(0);FilesUtil.zipVisit(game,game,z,"game/");if(enabled){zipData(z,"game/.tsumigeya-assist/config.json",conf.toString().getBytes(StandardCharsets.UTF_8));zipData(z,"game/.tsumigeya-assist/translations.json",AssistConfig.dictionary(c,g).toString().getBytes(StandardCharsets.UTF_8));zipData(z,"game/.tsumigeya-assist/renpy.py",asset("tsumigeya-assist/renpy.py"));zipData(z,"game/zz_yuri_assist.rpy",asset("tsumigeya-assist/yuri-renpy-launch.rpy"));}}}
 void zipData(ZipOutputStream z,String path,byte[] b)throws IOException{z.putNextEntry(new ZipEntry(path));z.write(b);z.closeEntry();}
 String url(){return host()+start+"?session="+token;}
 String host(){return "http://127.0.0.1:"+g.port;}
 String cookie(){return "LXSESSION="+token;}
 boolean validCookie(String value){for(String part:value.split(";"))if(part.trim().equals(cookie()))return true;return false;}
 /** Direct local GET/HEAD; never route private game files through a VPN HTTP proxy. */
 HttpURLConnection openLocal(String address,String method,Map<String,String> requestHeaders)throws IOException{
  URL u=new URL(address);
  if(!"http".equals(u.getProtocol())||!"127.0.0.1".equals(u.getHost())||u.getPort()!=g.port||u.getUserInfo()!=null||!("GET".equals(method)||"HEAD".equals(method)))throw new IOException("Yêu cầu game không hợp lệ");
  HttpURLConnection con=(HttpURLConnection)u.openConnection(Proxy.NO_PROXY);con.setInstanceFollowRedirects(false);con.setConnectTimeout(5000);con.setReadTimeout(30000);con.setRequestMethod(method);con.setRequestProperty("Cookie",cookie());con.setRequestProperty("Accept-Encoding","identity");
  for(Map.Entry<String,String> h:requestHeaders.entrySet()){String k=h.getKey().toLowerCase(Locale.ROOT);if(Arrays.asList("range","if-range","if-none-match","if-modified-since","accept","x-tsumigeya-token").contains(k))con.setRequestProperty(h.getKey(),h.getValue());}
  return con;
 }
 void checkLaunch()throws IOException{
  HttpURLConnection c=openLocal(url(),"GET",Collections.emptyMap());
  try{int code=c.getResponseCode();if(code!=200){InputStream e=c.getErrorStream();String reason="";if(e!=null)try(InputStream in=e){byte[] b=new byte[512];int n=in.read(b);if(n>0)reason=new String(b,0,n,StandardCharsets.UTF_8);}throw new IOException("HTTP "+code+(reason.isEmpty()?"":" — "+reason));}try(InputStream in=c.getInputStream()){if(in.read()<0)throw new IOException("Tệp khởi chạy rỗng");}}
  finally{c.disconnect();}
 }
 static final class ResponseOutput extends FilterOutputStream {
  boolean started;
  ResponseOutput(OutputStream out){super(out);}
  @Override public void write(int v)throws IOException{started=true;out.write(v);}
  @Override public void write(byte[] b,int offset,int length)throws IOException{if(length>0)started=true;out.write(b,offset,length);}
 }
 static final class UnsafePath extends IOException {UnsafePath(){super("Đường dẫn không an toàn");}}
 static File safePath(File root,String relative)throws IOException{try{return FilesUtil.safe(root,relative);}catch(IOException e){if("Đường dẫn không an toàn".equals(e.getMessage()))throw new UnsafePath();throw e;}}

 // One authenticated save bridge for MV/MZ, Tyrano, and Wasm. A
 // truncated request never replaces the last complete save or leaves a
 // temporary file. Deletes report genuine failure rather than fake success.
 void serveSave(String path,String method,Map<String,String> headers,InputStream in,OutputStream out,boolean head)throws Exception{
  if(!token.equals(headers.get("x-tsumigeya-token"))){reply(out,403,"text/plain",new byte[0],head);return;}
  String simple="/__tsumigeya__/save/",packed="/__tsumigeya__/wasm-save/file/";
  if(path.equals("/__tsumigeya__/wasm-save/list")){
   if(!method.equals("GET")&&!head){reply(out,405,"text/plain",new byte[0],false);return;}
   JSONArray rows=new JSONArray();saveList(saves,saves,rows);reply(out,200,"application/json",rows.toString().getBytes(StandardCharsets.UTF_8),head);return;
  }
  if(!path.startsWith(simple)&&!path.startsWith(packed)){reply(out,404,"text/plain",new byte[0],head);return;}
  String relative=path.substring(path.startsWith(simple)?simple.length():packed.length());
  if(relative.isEmpty()){reply(out,400,"text/plain",new byte[0],head);return;}
  File f=safePath(saves,relative);
  if(f.equals(saves.getCanonicalFile()))throw new UnsafePath();
  if(method.equals("PUT")){
   long size;try{size=Long.parseLong(headers.getOrDefault("content-length","-1"));}catch(NumberFormatException bad){reply(out,400,"text/plain",new byte[0],false);return;}
   if(size<0||size>64L*1024*1024){reply(out,413,"text/plain",new byte[0],false);return;}
   if(f.exists()&&!f.isFile()){reply(out,409,"text/plain",new byte[0],false);return;}
   File parent=f.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Save directory error");
   File temp=File.createTempFile("save-",".tmp",parent);
   try {
    try(FileOutputStream stream=new FileOutputStream(temp)){byte[] bytes=new byte[65536];while(size>0){int n=in.read(bytes,0,(int)Math.min(bytes.length,size));if(n<0)throw new EOFException();stream.write(bytes,0,n);size-=n;}stream.getFD().sync();}
    // Same-directory rename is atomic on Android; do not delete old slot first.
    if(!temp.renameTo(f))throw new IOException("Save replacement failed");
   }finally{if(temp.exists())temp.delete();}
   reply(out,200,"text/plain",new byte[0],false);return;
  }
  if(method.equals("DELETE")){
   if(f.exists()&&(!f.isFile()||!f.delete())){reply(out,409,"text/plain",new byte[0],false);return;}
   reply(out,200,"text/plain",new byte[0],false);return;
  }
  if(!method.equals("GET")&&!head){reply(out,405,"text/plain",new byte[0],head);return;}
  file(out,f,headers,head);
 }
 static String line(InputStream i)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();int x;while((x=i.read())!=-1&&x!='\n'){if(x!='\r')b.write(x);if(b.size()>16384)throw new IOException();}return x==-1&&b.size()==0?null:b.toString("UTF-8");}
 void handle(Socket s){try(Socket sock=s){s.setSoTimeout(15000);InputStream in=new BufferedInputStream(s.getInputStream());ResponseOutput out=new ResponseOutput(new BufferedOutputStream(s.getOutputStream()));boolean head=false;try{String line=line(in);if(line==null)return;String[] req=line.split(" ");if(req.length<2){reply(out,400,"text/plain; charset=utf-8","Yêu cầu HTTP không hợp lệ".getBytes(StandardCharsets.UTF_8),false);return;}Map<String,String> h=new HashMap<>();for(int n=0;n<100;n++){String l=line(in);if(l==null||l.isEmpty())break;int p=l.indexOf(':');if(p>0)h.put(l.substring(0,p).toLowerCase(Locale.ROOT),l.substring(p+1).trim());}String method=req[0];head=method.equals("HEAD");if(!("127.0.0.1:"+g.port).equals(h.get("host"))||(!req[1].endsWith("?session="+token)&&!validCookie(h.getOrDefault("cookie","")))){reply(out,403,"text/plain",new byte[0],head);return;}String raw=req[1].split("\\?",2)[0];String p=URLDecoder.decode(raw.replace("+","%2B"),"UTF-8");if(p.contains("\u0000")||p.contains("\\")){reply(out,403,"text/plain",new byte[0],head);return;}
 if(p.equals("/__yuri_assist__/mv-node")){
  if(!method.equals("POST")||!token.equals(h.get("x-tsumigeya-token"))){reply(out,403,"text/plain",new byte[0],false);return;}
  MvNodeCompat compat=mvNodeCompat();
  if(compat==null){reply(out,404,"text/plain",new byte[0],false);return;}
  int size=Integer.parseInt(h.getOrDefault("content-length","-1"));
  if(size<1||size>MvNodeCompat.MAX_REQUEST){reply(out,413,"text/plain",new byte[0],false);return;}
  byte[] payload=new byte[size];int offset=0;
  while(offset<size){int n=in.read(payload,offset,size-offset);if(n<0)throw new EOFException();offset+=n;}
  JSONObject result=compat.request(new JSONObject(new String(payload,StandardCharsets.UTF_8)));
  reply(out,200,"application/json; charset=utf-8",result.toString().getBytes(StandardCharsets.UTF_8),false);return;
 }
 if(p.startsWith("/__yuri_assist__/tyrano-font/")){
  TyranoStyle st=tyranoStyle;
  if(!g.engine.equals("TyranoScript")||!method.equals("GET")&&!head){reply(out,403,"text/plain",new byte[0],head);return;}
  if(st==null||st.font==null||!p.equals("/__yuri_assist__/tyrano-font/"+st.revision)){reply(out,404,"text/plain",new byte[0],head);return;}
  file(out,st.font,h,head);return;
 }
 if(p.startsWith("/__yuri_assist__/mv-font/")){TyranoStyle style=mvStyle;if(!g.engine.startsWith("RPG Maker M")||style==null||style.font==null||!p.equals("/__yuri_assist__/mv-font/"+style.revision)||!method.equals("GET")&&!head){reply(out,404,"text/plain",new byte[0],head);return;}file(out,style.font,h,head);return;}
 if(p.equals("/__yuri_assist__/selected-font")&&(method.equals("GET")||head)){if(selectedFont==null||g.engine.equals("TyranoScript")){reply(out,404,"text/plain",new byte[0],head);return;}file(out,selectedFont,h,head);return;}
 if(p.startsWith("/__yuri_assist__/runtime/")){if(!token.equals(h.get("x-tsumigeya-token"))){reply(out,403,"text/plain",new byte[0],false);return;}String n=p.substring("/__yuri_assist__/runtime/".length());File dir=AssistConfig.directory(c,g);dir.mkdirs();if(method.equals("GET")&&n.equals("command.json")){file(out,new File(dir,n),h,head);return;}if(method.equals("PUT")&&Arrays.asList("missing.json","extracted.json","state.json").contains(n)){int size=Integer.parseInt(h.getOrDefault("content-length","-1"));if(size<1||size>16*1024*1024){reply(out,413,"text/plain",new byte[0],false);return;}byte[] b=new byte[size];int o=0;while(o<size){int r=in.read(b,o,size-o);if(r<0)throw new EOFException();o+=r;}String data=new String(b,StandardCharsets.UTF_8);if(n.equals("state.json"))new JSONObject(data);else new JSONArray(data);synchronized(this){File temp=new File(dir,n+".tmp");AssistConfig.write(temp,data);if(!temp.renameTo(new File(dir,n)))throw new IOException("Runtime bridge write failed");}reply(out,200,"text/plain",new byte[0],false);return;}reply(out,404,"text/plain",new byte[0],false);return;}
 if(p.equals("/__yuri_assist__/live")&&method.equals("POST")){if(!token.equals(h.get("x-tsumigeya-token"))){reply(out,403,"text/plain",new byte[0],false);return;}int size=Integer.parseInt(h.getOrDefault("content-length","-1"));if(size<1||size>128*1024){reply(out,413,"text/plain",new byte[0],false);return;}byte[] b=new byte[size];int offset=0;while(offset<size){int n=in.read(b,offset,size-offset);if(n<0)throw new EOFException();offset+=n;}JSONArray lines=new JSONObject(new String(b,StandardCharsets.UTF_8)).getJSONArray("texts");LiveTranslationSession current=live;JSONObject result=current==null||!pairCurrent()?new JSONObject().put("translations",new JSONObject()).put("enabled",false).put("error","Dịch trực tiếp đang tắt"):current.translate(lines);if(current!=null&&!current.enabled)c.getSharedPreferences("translation",0).edit().putBoolean(g.id+"-live",false).apply();reply(out,200,"application/json",result.toString().getBytes(StandardCharsets.UTF_8),false);return;}
 if(p.startsWith("/__yuri_assist__/tyrano-legacy-save/")){
  if(!g.engine.equals("TyranoScript")||!token.equals(h.get("x-tsumigeya-token"))||!method.equals("GET")&&!head){reply(out,403,"text/plain",new byte[0],head);return;}
  File legacy=packed==null?tyranoLegacySave(content,p.substring("/__yuri_assist__/tyrano-legacy-save/".length())):packedLegacySave(p.substring("/__yuri_assist__/tyrano-legacy-save/".length()));
  if(legacy==null){reply(out,404,"text/plain",new byte[0],head);return;}file(out,legacy,h,head);return;
 }
 if(p.startsWith("/__yuri_assist__/")){String rel=p.substring("/__yuri_assist__/".length());if(rel.equals("config.json")){reply(out,200,"application/json",assistConfig().toString().getBytes(StandardCharsets.UTF_8),head);return;}if(rel.equals("dictionary-state.json")){JSONObject opts=assistConfig();JSONObject st=new JSONObject().put("revision",dictionarySnapshot().revision).put("auto",AutoTranslationRegistry.translating(g,launchSource,launchTarget)).put("enabled",opts.optBoolean("translation")||opts.optBoolean("liveTranslation")).put("liveTranslation",opts.optBoolean("liveTranslation")).put("liveError",opts.optString("liveError","")).put("displayMode",opts.optString("displayMode","translated")).put("sourceLanguage",launchSource).put("targetLanguage",launchTarget);reply(out,200,"application/json",st.toString().getBytes(StandardCharsets.UTF_8),head);return;}if(rel.equals("translations.json")){reply(out,200,"application/json",dictionarySnapshot().body,head);return;}if(!rel.matches("[a-z-]+\\.js")){reply(out,404,"text/plain",new byte[0],head);return;}reply(out,200,"application/javascript",asset("tsumigeya-assist/"+rel),head);return;}
 if(p.equals("/__lx__/capture")&&method.equals("POST")){if(!token.equals(h.get("x-tsumigeya-token"))){reply(out,403,"text/plain",new byte[0],false);return;}int size=Integer.parseInt(h.getOrDefault("content-length","-1"));if(size<1||size>4*1024*1024){reply(out,413,"text/plain",new byte[0],false);return;}byte[] buf=new byte[size];int offset=0;while(offset<size){int n=in.read(buf,offset,size-offset);if(n<0)throw new EOFException();offset+=n;}JSONObject batch=new JSONObject(new String(buf,StandardCharsets.UTF_8));JSONArray items=batch.optJSONArray("texts");if(items==null)items=new JSONArray().put(batch.optString("text"));File save=new File(c.getFilesDir(),"capture/"+g.id+".jsonl");save.getParentFile().mkdirs();synchronized(this){if(save.length()<16L*1024*1024)try(OutputStream file=new FileOutputStream(save,true)){for(int j=0;j<Math.min(items.length(),100);j++){String t=items.optString(j);if(t.length()<=4096&&TranslationCore.useful(t))file.write((new JSONObject().put("text",t).toString()+"\n").getBytes(StandardCharsets.UTF_8));}}}reply(out,200,"text/plain",new byte[0],false);return;}
 if(p.startsWith("/__tsumigeya__/save/")||p.startsWith("/__tsumigeya__/wasm-save/")){
  serveSave(p,method,h,in,out,head);return;
 }
 if(!method.equals("GET")&&!head){reply(out,405,"text/plain",new byte[0],false);return;}
 if(p.startsWith("/__tsumigeya__/easyrpg/")){String rel=p.substring("/__tsumigeya__/easyrpg/".length());if(rel.equals("index.html")){String html=new String(asset("easyrpg-shell.html"),StandardCharsets.UTF_8);String lang="window.__YURI_EASY_LANGUAGE__="+JSONObject.quote(easyTranslation==null?"":easyTranslation.lang)+";";html=html.replace("<head>","<head><script>window.__TSUMIGEYA_TOKEN__='"+token+"';"+lang+"</script><script>"+new String(asset("wasm-save-bridge.js"),StandardCharsets.UTF_8)+"</script><script>"+new String(asset("yuri-audio-bridge.js"),StandardCharsets.UTF_8)+"</script>");reply(out,200,"text/html",html.getBytes(StandardCharsets.UTF_8),head);return;}if(rel.equals("index.json")||rel.equals("games/default/index.json")){reply(out,200,"application/json",index,head);return;}if(rel.startsWith("games/default/")){String gamePath=rel.substring("games/default/".length());if(easyTranslation!=null){
 File font=easyTranslation.font(gamePath);if(font!=null&&font.isFile()){file(out,font,h,head);return;}byte[] translated=easyTranslation.resource(gamePath);if(translated!=null){reply(out,200,"text/plain; charset=utf-8",translated,head);return;}}
 File original=safePath(root,gamePath);File fallback=easyFileIndex==null||original.isFile()?null:easyFileIndex.resource(gamePath);
 file(out,fallback!=null?fallback:original,h,head);return;}file(out,safePath(RuntimeManager.easy(c),rel),h,head);return;}
 if(p.startsWith("/__tsumigeya__/renpy/")){String rel=p.substring("/__tsumigeya__/renpy/".length());if(rel.equals("game.zip")||rel.equals("game.data")){file(out,renzip,h,head);return;}if(rel.startsWith("game/")){file(out,safePath(root,rel),h,head);return;}file(out,safePath(RuntimeManager.ren(c),rel),h,head);return;}
 if(packed!=null){
  String rel=p.equals("/")?"index.html":p.substring(1);Asar.Entry e;
  try{e=packed.find(rel);}catch(IOException unsafe){throw new UnsafePath();}
  if(e==null){reply(out,404,"text/plain",new byte[0],head);return;}
  serveResource(out,e.name,e.size,(offset,count)->packed.open(e,offset,count),h,head);return;
 }
 File f=gameResource(content,p.equals("/")?"index.html":p.substring(1),g.engine.startsWith("RPG Maker M"),g.engine.equals("TyranoScript")?tyranoAssetIndex:null);file(out,f,h,head);
 }catch(Exception e){android.util.Log.w("LXServer","request failed",e);if(!out.started){
  int status=e instanceof UnsafePath||e instanceof SecurityException?403:e instanceof FileNotFoundException?404:e instanceof IllegalArgumentException?400:500;
  String msg=status==403?"Không được phép đọc đường dẫn":status==404?"Không tìm thấy tệp game":status==400?"Yêu cầu không hợp lệ":"Không đọc được dữ liệu game. Kiểm tra thư mục, quyền đọc hoặc thẻ SD.";
  try{reply(out,status,"text/plain; charset=utf-8",msg.getBytes(StandardCharsets.UTF_8),head);}catch(IOException ignored){}
 }} }catch(IOException e){android.util.Log.w("LXServer","connection failed",e);}}
 // Windows RPG projects can have mixed-case asset names and only one audio format.
 static File gameResource(File base,String rel,boolean rpg)throws IOException{return gameResource(base,rel,rpg,null);}
 static File gameResource(File base,String rel,boolean rpg,CaseIndex cache)throws IOException{
  File f=safePath(base,rel);if(f.isFile())return f;
  File match=cache==null?caseMatch(base,rel):cache.resolve(base,rel);if(match!=null&&match.isFile())return match;if(!rpg)return f;
  String lo=rel.toLowerCase(Locale.ROOT);
  String[][] alternatives={{".m4a",".ogg"},{".rpgmvm",".rpgmvo"}};
  for(String[] pair:alternatives)for(int i=0;i<2;i++)if(lo.endsWith(pair[i])){
   String name=rel.substring(0,rel.length()-pair[i].length())+pair[1-i];
   File alt=caseMatch(base,name);if(alt!=null&&alt.isFile())return alt;
  }return f;
 }
 /** Bounded directory index for Windows-style Tyrano imports. Exact file
  * paths still win; case aliases with ambiguous names never resolve. */
 static final class CaseIndex{
  static final int MAX_DIRS=24,MAX_ENTRIES=8192;
  static final long MAX_AGE_MS=10000;
  private final LinkedHashMap<File,Directory> dirs=new LinkedHashMap<>(16,.75f,true);
  private int entries, scans;
  static final class Directory{
   final long modified,at;final int count;final Map<String,File> names;
   Directory(long modified,long at,int count,Map<String,File> names){this.modified=modified;this.at=at;this.count=count;this.names=names;}
  }
  static String fold(String value){StringBuilder out=new StringBuilder(value.length());value.codePoints().forEach(c->out.appendCodePoint(Character.toLowerCase(Character.toUpperCase(c))));return out.toString();}
  synchronized int scanCount(){return scans;}
  synchronized File find(File dir,String name)throws IOException{
   long now=System.nanoTime()/1000000L,modified=dir.lastModified();Directory cached=dirs.get(dir);String key=fold(name);
   if(cached!=null&&cached.modified==modified&&now-cached.at<MAX_AGE_MS){
    File match=cached.names.get(key);if(match==null||match.exists())return match;
    // An externally deleted/renamed file invalidates even if mtime granularity
    // is coarse. Never serve a stale cached path.
   }
   if(cached!=null){dirs.remove(dir);entries-=cached.count;}
   File[] children=dir.listFiles();scans++;if(children==null)return null;
   // Oversized folders retain the original constant-retention linear scan.
   if(children.length>MAX_ENTRIES){File match=null;for(File file:children)if(file.getName().equalsIgnoreCase(name)){if(match!=null)return null;match=file;}return match;}
   HashMap<String,File> map=new HashMap<>();
   for(File file:children){String lowered=fold(file.getName());if(map.containsKey(lowered))map.put(lowered,null);else map.put(lowered,file);}
   while(!dirs.isEmpty()&&(dirs.size()>=MAX_DIRS||entries+children.length>MAX_ENTRIES)){
    Iterator<Map.Entry<File,Directory>> it=dirs.entrySet().iterator();Map.Entry<File,Directory> old=it.next();entries-=old.getValue().count;it.remove();
   }
   dirs.put(dir,new Directory(modified,now,children.length,map));entries+=children.length;return map.get(key);
  }
  File resolve(File base,String rel)throws IOException{
   File current=base.getCanonicalFile();
   for(String part:rel.split("/")){
    if(part.isEmpty()||part.equals("."))continue;if(part.equals(".."))return null;
    File exact=new File(current,part);if(exact.exists()){current=within(base,exact);continue;}
    File match=find(current,part);if(match==null)return null;current=within(base,match);
   }
   return FilesUtil.safe(base,base.getCanonicalFile().toURI().relativize(current.toURI()).getPath());
  }
 }
 static File caseMatch(File base,String rel)throws IOException{
  File current=base.getCanonicalFile();for(String part:rel.split("/")){
   if(part.isEmpty()||part.equals("."))continue;if(part.equals(".."))return null;
   File exact=new File(current,part);
   if(exact.exists()){current=within(base,exact);continue;}
   File[] list=current.listFiles();if(list==null)return null;File found=null;
   for(File candidate:list)if(candidate.getName().equalsIgnoreCase(part)){if(found!=null)return null;found=candidate;}
   if(found==null)return null;current=within(base,found);
  }return FilesUtil.safe(base,base.getCanonicalFile().toURI().relativize(current.toURI()).getPath());
 }
 /** Read only conventional PC save files; Electron packages commonly keep
  * these beside the EXE rather than resources/app/index.html. */
 static File tyranoLegacySave(File content,String filename)throws IOException{
  if(filename.isEmpty()||filename.length()>220||!filename.endsWith(".sav")||filename.startsWith(".")||filename.matches("(?s).*[\\/\\\\:\\p{Cntrl}].*"))throw new UnsafePath();
  File base=content.getCanonicalFile(),direct=tyranoSaveCandidate(base,filename);if(direct!=null)return direct;
  File resources=base.getParentFile();
  if(!base.getName().equalsIgnoreCase("app")||resources==null||!resources.getName().equalsIgnoreCase("resources")||resources.getParentFile()==null)return null;
  // Only the declared project's standard save names may reach the desktop
  // outer directory. No arbitrary parent paths or sibling game save names.
  File config=new File(base,"data/system/Config.tjs");
  if(!config.isFile()||config.length()>65536||!config.getCanonicalFile().equals(config.getAbsoluteFile()))return null;
  String project=null;for(String line:java.nio.file.Files.readAllLines(config.toPath(),StandardCharsets.UTF_8)){
   java.util.regex.Matcher m=java.util.regex.Pattern.compile("^\\s*;\\s*projectID\\s*=\\s*(.*?)\\s*$",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(line);
   if(m.matches()){project=m.group(1);break;}
  }
  if(project==null||project.isEmpty())return null;
  boolean standard=false;for(String suffix:new String[]{"_sf.sav","_tyrano_data.sav","_tyrano_auto_save.sav","_tyrano_quick_save.sav","_tyrano_data.bk.sav"})if(filename.equals(project+suffix)){standard=true;break;}
  return standard?tyranoSaveCandidate(resources.getParentFile(),filename):null;
 }
 File packedLegacySave(String name)throws Exception{
  if(name.isEmpty()||name.length()>220||!name.endsWith(".sav")||name.startsWith(".")||name.contains("/")||name.contains("\\")||name.contains(":"))throw new UnsafePath();
  Asar.Entry config=packed.find("data/system/Config.tjs");if(config==null||config.size>65536)return null;
  String project=null;for(String line:packed.text(config).split("\r?\n")){
   java.util.regex.Matcher m=java.util.regex.Pattern.compile("^\\s*;\\s*projectID\\s*=\\s*(.*?)\\s*$",java.util.regex.Pattern.CASE_INSENSITIVE).matcher(line);
   if(m.matches()){project=m.group(1);break;}
  }
  if(project==null||project.isEmpty())return null;
  for(String suffix:new String[]{"_sf.sav","_tyrano_data.sav","_tyrano_auto_save.sav","_tyrano_quick_save.sav","_tyrano_data.bk.sav"})if(name.equals(project+suffix))return tyranoSaveCandidate(root,name);
  return null;
 }
 static File tyranoSaveCandidate(File parent,String name)throws IOException{
  File dir=parent.getCanonicalFile(),f=new File(dir,name);
  if(java.nio.file.Files.isSymbolicLink(f.toPath())||!f.getCanonicalFile().equals(f.getAbsoluteFile()))throw new UnsafePath();
  if(!f.isFile())return null;if(f.length()>64L*1024*1024)throw new IOException("Save Tyrano quá lớn");
  return f;
 }
 static File within(File base,File file)throws IOException{File r=base.getCanonicalFile(),f=file.getCanonicalFile();if(!f.equals(r)&&!f.getPath().startsWith(r.getPath()+File.separator))throw new UnsafePath();return f;}
 void saveList(File r,File f,JSONArray a)throws JSONException{File[] all=f.listFiles();if(all==null)return;for(File x:all)if(x.isDirectory())saveList(r,x,a);else a.put(new JSONObject().put("path",r.toURI().relativize(x.toURI()).getPath()).put("mtime",x.lastModified()/1000));}
 byte[] asset(String n)throws IOException{try(InputStream in=c.getAssets().open(n);ByteArrayOutputStream b=new ByteArrayOutputStream()){FilesUtil.copy(in,b);return b.toByteArray();}}
 String mime(String n){String x=n.toLowerCase(Locale.ROOT);if(x.endsWith(".ttf"))return "font/ttf";if(x.endsWith(".otf"))return "font/otf";if(x.endsWith(".wasm"))return "application/wasm";if(x.endsWith(".js")||x.endsWith(".mjs"))return "application/javascript";if(x.endsWith(".json"))return "application/json";if(x.endsWith(".html"))return "text/html; charset=utf-8";if(x.endsWith(".css"))return "text/css";if(x.endsWith(".ogg"))return "audio/ogg";if(x.endsWith(".m4a")||x.endsWith(".aac"))return x.endsWith(".aac")?"audio/aac":"audio/mp4";if(x.endsWith(".mp3"))return "audio/mpeg";if(x.endsWith(".wav"))return "audio/wav";if(x.endsWith(".opus"))return "audio/ogg";if(x.endsWith(".flac"))return "audio/flac";if(x.endsWith(".rpgmvo")||x.endsWith(".rpgmvm"))return "application/octet-stream";String m=URLConnection.guessContentTypeFromName(n);return m==null?"application/octet-stream":m;}
 interface ResourceReader{InputStream open(long offset,long count)throws IOException;}
 void file(OutputStream out,File f,Map<String,String> h,boolean head)throws Exception{
  if(f==null||!f.isFile()){reply(out,404,"text/plain; charset=utf-8","Không tìm thấy tệp game".getBytes(StandardCharsets.UTF_8),head);return;}
  serveResource(out,f.getAbsolutePath().replace(File.separatorChar,'/'),f.length(),(offset,count)->{
   FileInputStream in=new FileInputStream(f);
   try{in.getChannel().position(offset);return in;}catch(IOException e){in.close();throw e;}
  },h,head);
 }
 void serveResource(OutputStream out,String resourcePath,long len,ResourceReader reader,Map<String,String> h,boolean head)throws Exception{
  String name=new File(resourcePath).getName(),typ=mime(name);
  // Narrow compatibility for MV projects whose language setting is read from
  // a plain lng.txt through NW.js. The original file and other APIs stay intact.
  if(g.engine.startsWith("RPG Maker M")&&name.equalsIgnoreCase("rpg_managers.js")&&("/"+resourcePath.toLowerCase(Locale.ROOT)).endsWith("/js/rpg_managers.js")&&len<=4L*1024*1024){
   ByteArrayOutputStream manager=new ByteArrayOutputStream();
   try(InputStream in=reader.open(0,len)){FilesUtil.copy(in,manager);}
   String original=manager.toString("UTF-8"),adapted=MvLocaleBoot.adapt(g,launchSource,original);
   reply(out,200,"application/javascript; charset=utf-8",adapted.equals(original)?manager.toByteArray():adapted.getBytes(StandardCharsets.UTF_8),head);return;
  }

 if(g.engine.startsWith("RPG Maker M")&&name.equalsIgnoreCase("L10nMV.js")&&("/"+resourcePath.toLowerCase(Locale.ROOT)).endsWith("/js/plugins/l10nmv.js")&&len<=512L*1024){
   ByteArrayOutputStream plugin=new ByteArrayOutputStream();
   try(InputStream in=reader.open(0,len)){FilesUtil.copy(in,plugin);}
   String original=plugin.toString("UTF-8"),adapted=MvL10nPack.adapt(g,launchSource,original);
   reply(out,200,"application/javascript; charset=utf-8",adapted.equals(original)?plugin.toByteArray():adapted.getBytes(StandardCharsets.UTF_8),head);return;
 }
 if(g.engine.equals("TyranoScript")&&name.equalsIgnoreCase("libs.js")&&("/"+resourcePath.toLowerCase(Locale.ROOT)).endsWith("/tyrano/libs.js")&&len<=8L*1024*1024){ByteArrayOutputStream js=new ByteArrayOutputStream();try(InputStream in=reader.open(0,len)){FilesUtil.copy(in,js);}js.write('\n');js.write(asset("tyrano-save-bridge.js"));reply(out,200,"application/javascript; charset=utf-8",js.toByteArray(),head);return;}if(name.toLowerCase(Locale.ROOT).endsWith(".html")){String html;if(len>32L*1024*1024)throw new IOException("Tệp HTML quá lớn");try(InputStream in=reader.open(0,len);ByteArrayOutputStream b=new ByteArrayOutputStream()){FilesUtil.copy(in,b);html=b.toString("UTF-8");}if(g.engine.startsWith("Ren'Py"))html=html.replace("navigator.serviceWorker.register(","void(");String injection="<script>window.__TSUMIGEYA_TOKEN__='"+token+"';</script>";injection+="<script>"+new String(asset("yuri-audio-bridge.js"),StandardCharsets.UTF_8)+"</script>";if(g.engine.startsWith("RPG Maker M")&&selectedFont!=null)injection+="<style>@font-face{font-family:YuriSelectedFont;src:url('/__yuri_assist__/selected-font');font-display:swap}</style><link rel=\"preload\" href=\"/__yuri_assist__/selected-font\" as=\"font\" crossorigin>";if(g.engine.startsWith("RPG Maker M")){injection+="<script>"+new String(asset("mv-plugin-boot.js"),StandardCharsets.UTF_8)+"</script>";if(mvNodeCompat()!=null)injection+="<script>"+new String(asset("mv-node-compat.js"),StandardCharsets.UTF_8)+"</script>";injection+="<script>"+new String(asset("rm-save-bridge.js"),StandardCharsets.UTF_8)+"</script>";injection+="<script>"+new String(asset("mv-error-log.js"),StandardCharsets.UTF_8)+"</script>"; }if(g.engine.startsWith("RPG Maker M")||g.engine.equals("TyranoScript")||g.engine.equals("HTML5")){JSONObject ac=assistConfig();if(g.engine.startsWith("RPG Maker M")||g.engine.equals("TyranoScript")||ac.getBoolean("cheats")){int tail=html.toLowerCase(Locale.ROOT).lastIndexOf("</body>");String script=(g.engine.equals("TyranoScript")?"<script>"+new String(asset("tyrano-save-bridge.js"),StandardCharsets.UTF_8)+"</script>":"")+"<script src=\"/__yuri_assist__/android-loader.js\"></script>"+(g.engine.startsWith("RPG Maker M")?"<script src=\"/__yuri_assist__/live.js\"></script>":"");html=tail>=0?html.substring(0,tail)+script+html.substring(tail):html+script;}}if(g.engine.startsWith("Ren'Py"))injection+="<script>"+new String(asset("wasm-save-bridge.js"),StandardCharsets.UTF_8)+"</script><script>"+new String(asset("tsumigeya-assist/renpy-wasm-bridge.js"),StandardCharsets.UTF_8)+"</script>";int i=html.toLowerCase(Locale.ROOT).indexOf("<head");int end=i<0?-1:html.indexOf('>',i);html=end>=0?html.substring(0,end+1)+injection+html.substring(end+1):injection+html;reply(out,200,typ,html.getBytes(StandardCharsets.UTF_8),head);return;}
 long start=0,end=Math.max(0,len-1);boolean partial=false;String range=h.get("range");if(range!=null&&range.startsWith("bytes=")&&!range.contains(",")){try{String[] q=range.substring(6).split("-",-1);if(q[0].isEmpty()){long suffix=Long.parseLong(q[1]);start=Math.max(0,len-suffix);}else {start=Long.parseLong(q[0]);if(!q[1].isEmpty())end=Math.min(end,Long.parseLong(q[1]));}if(start<0||start>=len||end<start){headers(out,416,typ,0,"Content-Range: bytes */"+len+"\r\n");out.flush();return;}partial=true;}catch(Exception ignored){start=0;end=Math.max(0,len-1);}}
 long count=len==0?0:end-start+1;String extra=partial?"Content-Range: bytes "+start+"-"+end+"/"+len+"\r\n":"";
 if(head){headers(out,partial?206:200,typ,count,extra);out.flush();return;}
 try(InputStream in=reader.open(start,count)){headers(out,partial?206:200,typ,count,extra);byte[] b=new byte[131072];while(count>0){int n=in.read(b,0,(int)Math.min(b.length,count));if(n<0)throw new EOFException();out.write(b,0,n);count-=n;}}out.flush();}
 void reply(OutputStream o,int status,String type,byte[] body,boolean head)throws IOException{headers(o,status,type,body.length,"");if(!head)o.write(body);o.flush();}
 void headers(OutputStream o,int status,String mime,long len,String extra)throws IOException{String msg=status==200?"OK":status==206?"Partial Content":status==404?"Not Found":status==403?"Forbidden":"Error";String h="HTTP/1.1 "+status+" "+msg+"\r\nContent-Type: "+mime+"\r\nContent-Length: "+len+"\r\nAccept-Ranges: bytes\r\nCache-Control: no-cache\r\nCross-Origin-Opener-Policy: same-origin\r\nCross-Origin-Embedder-Policy: require-corp\r\nX-Content-Type-Options: nosniff\r\nSet-Cookie: LXSESSION="+token+"; Path=/; HttpOnly; SameSite=Strict\r\nConnection: close\r\n"+extra+"\r\n";o.write(h.getBytes(StandardCharsets.US_ASCII));}
 public void close(){running=false;stopLive();try{ss.close();}catch(Exception e){}pool.shutdownNow();if(renzip!=null)renzip.delete();}
}
