package yuri.vnsvault.vn;
import android.content.*;import java.io.*;import java.nio.charset.StandardCharsets;import java.util.Map;import org.json.*;
final class AssistConfig {
 static File directory(Context c,Game g){return new File(c.getFilesDir(),"assist/"+g.id);}
 static JSONObject config(Context c,Game g)throws Exception{return config(c,g,source(c,g),target(c,g));}
 static JSONObject config(Context c,Game g,String source,String target)throws Exception{SharedPreferences p=c.getSharedPreferences("translation",0);YuriFonts.Entry chosen=YuriFonts.selected(c,g);return new JSONObject().put("identity",g.id).put("edition",g.engine.equals("RPG Maker XP")?"XP":g.engine.equals("RPG Maker VX")?"VX":"VX Ace").put("engine",g.engine).put("sourceLanguage",source).put("targetLanguage",target).put("translation",translationEnabled(c,g,source,target)).put("live",!yuri.vnsvault.shared.SessionLiveOverride.skipped(g.id)&&yuri.vnsvault.shared.RpgAssistSettings.live(p,g.id,true)).put("liveProvider",yuri.vnsvault.shared.LiveChoices.provider(ModelSettings.gameChoice(c,g))).put("auto",AutoTranslationRegistry.translating(g,source,target)).put("cheats",p.getBoolean(g.id+"-trainer",false)).put("fontScale",p.getFloat(g.id+"-font",.92f)).put("fontSizeExplicit",p.contains(g.id+"-font")).put("fontFamily",chosen==null?p.getString(g.id+"-family","sans-serif"):(Game.rgss(g.engine)?chosen.family:"YuriSelectedFont")).put("selectedFont",chosen!=null).put("selectedFontId",chosen==null?"":chosen.id).put("selectedFontVietnamese",chosen==null||chosen.vietnamese).put("fontVietnameseFallback",Game.rgss(g.engine)&&"vi".equals(target)&&(chosen==null||!chosen.vietnamese)?"Noto Sans":"").put("wordWrap",p.getBoolean(g.id+"-wrap",true)).put("wrapWidth",Math.max(50,Math.min(100,p.getInt(g.id+"-wrap-width",100)))/100.0).put("displayMode",p.getString(g.id+"-display","translated"));}
 static boolean translationEnabled(Context c,Game g){return translationEnabled(c,g,source(c,g),target(c,g));}
 static boolean translationEnabled(Context c,Game g,String source,String target){
  SharedPreferences p=c.getSharedPreferences("translation",0);
  if(p.contains(g.id))return p.getBoolean(g.id,false); // respect intentional disable
  if(!(Game.rgss(g.engine)||g.engine.startsWith("RPG Maker M")||g.engine.equals("Ren'Py")||g.engine.equals("NScripter")||nativeScenario(g)))return false;
  File file=TranslationLanguage.dictionary(c.getFilesDir(),g.id,source,target);return file.isFile()&&file.length()>2; // lightweight default even in UI; runtime filters unsafe rows
 }
 /** Pair draft used by the game-detail help panel. Choosing a value is not a
  * preference write; only the parent dialog's Save commits both keys together.
  * Never touch dictionaries when switching pairs. */
 static final class LanguagePair {
  String from,to;
  LanguagePair(Context c,Game g){from=source(c,g);to=target(c,g);}
  boolean changed(Context c,Game g){return !from.equals(source(c,g))||!to.equals(target(c,g));}
  String validationError(boolean changing,boolean running){
   if(!TranslationLanguage.normalize(from,true).equals(from)||!TranslationLanguage.normalize(to,false).equals(to)||from.equals(to))
    return "Ngôn ngữ nguồn và đích phải khác nhau";
   if(changing&&running)return "Hãy dừng tác vụ đang chạy trước khi đổi ngôn ngữ";
   return "";
  }
  SharedPreferences.Editor stage(SharedPreferences.Editor editor,Game g){
   if(!validationError(false,false).isEmpty())throw new IllegalArgumentException("Cặp ngôn ngữ không hợp lệ");
   return editor.putString(g.id+"-source-lang",from).putString(g.id+"-target-lang",to);
  }
 }
 static String source(Context c,Game g){
  String saved=c.getSharedPreferences("translation",0).getString(g.id+"-source-lang",null);
  if(saved!=null)return TranslationLanguage.normalize(saved,true);
  if(TesEnglish.has(g))return "en";
  // Fresh Ren'Py games start with the base language. Preserve legacy English
  // selection for users who already accumulated translations without an explicit setting.
  if(g.engine.startsWith("Ren'Py")){
   String to=target(c,g);File legacy=TranslationLanguage.dictionary(c.getFilesDir(),g.id,"en",to);
   if(legacy.isFile()&&legacy.length()>2)return "en";
   try{File local=adjacentFile(g,"en",to);if(local.isFile()&&local.length()>2)return "en";}catch(IOException ignored){}
  }
  return TranslationLanguage.AUTO;
 }
 static String target(Context c,Game g){return TranslationLanguage.normalize(c.getSharedPreferences("translation",0).getString(g.id+"-target-lang",TranslationLanguage.DEFAULT_TARGET),false);}
 static File dictionaryFile(Context c,Game g){return TranslationLanguage.dictionary(c.getFilesDir(),g.id,source(c,g),target(c,g));}
 static boolean adjacentGame(Game g){return g.engine.startsWith("RPG Maker")||g.engine.equals("Ren'Py");}
 static File adjacentFile(Game g,String source,String target)throws IOException{
  if(g.engine.equals("Ren'Py"))return yuri.vnsvault.shared.TranslationStorage.renpy(g.root(),source,target);
  return yuri.vnsvault.shared.TranslationStorage.rpg(g.root(),source,target);
 }
 static File backupFile(Context c,Game g)throws IOException{
  if(adjacentGame(g))return adjacentFile(g,source(c,g),target(c,g));
  return yuri.vnsvault.shared.TranslationStorage.download(android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS),g.title,g.id,source(c,g),target(c,g));
 }
 static File existingBackupFile(Context c,Game g)throws IOException{return existingBackupFile(g,source(c,g),target(c,g),android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS));}
 static File existingBackupFile(Game g,String source,String target,File downloads)throws IOException{
  if(adjacentGame(g))try{File local=adjacentFile(g,source,target);if(local.isFile())return local;}catch(IOException ignored){}
  if(downloads==null)throw new IOException("Không đọc được Downloads");
  return yuri.vnsvault.shared.TranslationStorage.downloadExisting(downloads,g.title,g.id,source,target);
 }
 static void relocateOldExport(Game g,String source,String target,File downloads){
  if(downloads==null||nativeScenario(g)||!adjacentGame(g))return;
  try{File local=adjacentFile(g,source,target);if(local.isFile())return;
   if(g.engine.equals("Ren'Py"))yuri.vnsvault.shared.TranslationStorage.relocateRenpyPair(downloads,g.root(),g.title,g.id,source,target);
   else yuri.vnsvault.shared.TranslationStorage.relocateRpgPublic(downloads,g.root(),g.title,g.id);
  }catch(Exception ignored){}
 }
 static void ensureAdjacent(Game g,String source,String target,File dictionary){
  if(Game.rgss(g.engine)||nativeScenario(g)||!adjacentGame(g)||!dictionary.isFile())return;
  try{
   File local=adjacentFile(g,source,target);
   if(local.exists()||!g.root().canWrite())return;
   java.util.Map<String,String> rows=WorkshopCache.readDictionary(dictionary);
   if(!rows.isEmpty()&&!local.exists())yuri.vnsvault.shared.TranslationStorage.write(local,new JSONObject(rows).toString());
  }catch(Exception ignored){}
 }
 static File mvPatchDirectory(Context c,Game g)throws IOException{return mvPatchDirectory(c,g,source(c,g),target(c,g));}
 static File mvPatchDirectory(Context c,Game g,String from,String to)throws IOException{File dir=(adjacentGame(g)?adjacentFile(g,from,to):yuri.vnsvault.shared.TranslationStorage.download(downloads(),g.title,g.id,from,to)).getParentFile();return RenpyLocalization.safe(dir,new File(dir,"patch-"+from+"-"+to+(TranslationCore.hasMvLocalization(g,from)?"-localized":"")));}
 static void scheduleRgss(Context c,Game g,java.util.Map<String,String> dict){if(!Game.rgss(g.engine))return;try{String from=source(c,g),to=target(c,g);File legacy=adjacentFile(g,from,to),working=TranslationLanguage.dictionary(c.getFilesDir(),g.id,from,to);RgssPatchWriter.request(g,mvPatchDirectory(c,g),dict,"en".equals(from),()->removeMigratedRgssJson(working,legacy));}catch(Exception ignored){}}
 // Old public dictionaries are retired only after native export succeeded
 // and every original entry is verified in the private working dictionary.
 // Ambiguous/edited/invalid JSON stays available for explicit import.
 static boolean removeMigratedRgssJson(File working,File legacy){
  synchronized(ManualDictionary.class){try{
   if(!working.isFile()||!legacy.isFile()||java.nio.file.Files.isSymbolicLink(legacy.toPath())||working.getCanonicalFile().equals(legacy.getCanonicalFile()))return false;
   long stamp=legacy.lastModified(),length=legacy.length();String old=TranslationCore.read(legacy);JSONObject previous=new JSONObject(old),saved=new JSONObject(TranslationCore.read(working));
   for(java.util.Iterator<String> keys=previous.keys();keys.hasNext();){String key=keys.next();Object value=previous.opt(key);if(!(value instanceof String)||!value.equals(saved.opt(key)))return false;}
   return stamp==legacy.lastModified()&&length==legacy.length()&&old.equals(TranslationCore.read(legacy))&&legacy.delete();
  }catch(Exception ignored){return false;}}
 }
 static boolean nativeScenario(Game g){return "TyranoScript".equals(g.engine)||"RPG Maker 2000/2003".equals(g.engine)||"NScripter".equals(g.engine);}
 static File downloads(){try{return android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);}catch(RuntimeException e){return null;}}
 static void requestNativePatch(Game g,File dictionary,String from,String to,File downloads){
  if("TyranoScript".equals(g.engine))TyranoPatchWriter.request(g,dictionary,from,to,downloads);
  else if("RPG Maker 2000/2003".equals(g.engine))EasyRpgPatchWriter.request(g,dictionary,from,to,downloads);
  else if("NScripter".equals(g.engine))OnsPatchWriter.request(g,dictionary,from,to,downloads);
 }
 static File writeNativePatch(Game g,File dictionary,String from,String to,File downloads)throws Exception{
  if("TyranoScript".equals(g.engine))return TyranoPatchWriter.writeNow(g,dictionary,from,to,downloads);
  if("RPG Maker 2000/2003".equals(g.engine))return EasyRpgPatchWriter.writeNow(g,dictionary,from,to,downloads);
  if("NScripter".equals(g.engine))return OnsPatchWriter.writeNow(g,dictionary,from,to,downloads);
  throw new IOException("Engine không hỗ trợ xuất file bản dịch này");
 }
 static void scheduleMv(Context c,Game g,java.util.Map<String,String> dict){
  if(nativeScenario(g)){String from=source(c,g),to=target(c,g);requestNativePatch(g,TranslationLanguage.dictionary(c.getFilesDir(),g.id,from,to),from,to,downloads());return;}
  if(Game.rgss(g.engine)){scheduleRgss(c,g,dict);return;}if(!g.engine.startsWith("RPG Maker M"))return;try{MvPatchWriter.request(g,mvPatchDirectory(c,g),dict,source(c,g));}catch(Exception ignored){}
 }
 static void restoreVisible(Context c,Game g){restoreForLaunch(c,g,source(c,g),target(c,g));}
 static void restoreForLaunch(Context c,Game g,String source,String target){
  File downloads=null;
  try{downloads=android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS);}catch(RuntimeException ignored){}
  restoreForLaunch(c.getFilesDir(),g,source,target,downloads);
 }
 static void restoreForLaunch(File files,Game g,String source,String target,File downloads){
  File dest=TranslationLanguage.dictionary(files,g.id,source,target);
  synchronized(ManualDictionary.class){
   try{
   // Move old public output once when safe, without scanning game data.
   relocateOldExport(g,source,target,downloads);
   // An existing dictionary, including an intentionally emptied one, wins.
   // Do not resurrect entries removed by the user from a stale backup.
   if(dest.isFile())return;
   try{
    File src=existingBackupFile(g,source,target,downloads);
    Map<String,String> rows=ManualDictionary.read(src);
    if(!rows.isEmpty()){ManualDictionary.mergeMissing(dest,rows);return;}
    if(downloads!=null&&adjacentGame(g)){File previous=yuri.vnsvault.shared.TranslationStorage.downloadExisting(downloads,g.title,g.id,source,target);rows=ManualDictionary.read(previous);if(!rows.isEmpty()){ManualDictionary.mergeMissing(dest,rows);return;}}
   }catch(Exception ignored){}
   // Old default Auto -> Vietnamese can be migrated only when matching
   // approved English keys exist in a saved extraction catalog. Never change
   // the selected language pair or invent a provider request.
   if((Game.rgss(g.engine)||g.engine.startsWith("RPG Maker M"))&&"en".equals(source)&&"vi".equals(target)){
    try{
     TranslationCore.Catalog catalog=WorkshopCache.readCompatible(files,g.id,g.engine,source);
     if(catalog!=null)WorkshopCache.migrateEnglishProgress(files,g.id,catalog,dest);
    }catch(Exception ignored){}
   }
   }finally{ensureAdjacent(g,source,target,dest);if(nativeScenario(g)&&dest.isFile()&&dest.length()>2)requestNativePatch(g,dest,source,target,downloads);}
  }
 }
 static File mirrorDictionary(Context c,Game g)throws IOException{
  if(Game.rgss(g.engine))try{syncRgss(c,g);}catch(Exception ignored){}
  File f=dictionaryFile(c,g);if(!f.isFile())throw new IOException("Chưa có bản dịch");
  if(Game.rgss(g.engine)||nativeScenario(g))return f; // Native files export separately; no new public JSON.
  String json;try{json=dictionary(c,g).toString();}catch(Exception e){throw new IOException("Không đọc được bản dịch an toàn",e);}
  // The authoritative private working dictionary is retained, but do not
  // create another public backup directory for RPG Maker or Ren'Py.
  File dest=backupFile(c,g);yuri.vnsvault.shared.TranslationStorage.write(dest,json);
  return dest;
 }
 static JSONObject dictionary(Context c,Game g)throws Exception{return dictionary(c,g,source(c,g),target(c,g));}
 static JSONObject dictionary(Context c,Game g,String source,String target)throws Exception{File f=TranslationLanguage.dictionary(c.getFilesDir(),g.id,source,target);java.util.Map<String,String> rows=WorkshopCache.readDictionary(f);JSONObject safe=new JSONObject();boolean english=Game.rgss(g.engine)&&"en".equals(source);for(java.util.Map.Entry<String,String> e:rows.entrySet())if(!english||RenpySourceFilter.englishScript(e.getKey()))safe.put(e.getKey(),e.getValue());return safe;}
 static void write(File f,String s)throws Exception{f.getParentFile().mkdirs();try(OutputStream o=new FileOutputStream(f)){o.write(s.getBytes(StandardCharsets.UTF_8));}}
 /** The active engine knows only the launch-time font mounts. A workshop
  * selection of a new imported face remains a next-launch preference; live
  * dictionary/config sync must not silently select an unmounted face. */
 static java.util.List<String> rgssMountedFontIds(JSONObject active){
  java.util.List<String> result=new java.util.ArrayList<>();JSONArray mounted=active.optJSONArray("mountedFontIds");if(mounted==null)return result;
  for(int i=0;i<mounted.length()&&result.size()<YuriFonts.RGSS_MAX_MOUNTS;i++){String id=mounted.optString(i);if(id.matches("noto-sans|noto-serif|[a-f0-9]{64}")&&!result.contains(id))result.add(id);}
  return result;
 }
 static JSONObject retainRgssMounts(JSONObject conf,JSONObject active)throws JSONException{
  if(!active.has("mountedFontIds"))return conf;
  java.util.List<String> mounted=rgssMountedFontIds(active);conf.put("mountedFontIds",new JSONArray(mounted));
  String requested=conf.optString("selectedFontId","");
  if(!requested.isEmpty()&&!mounted.contains(requested)){
   conf.put("selectedFontId",active.optString("selectedFontId","")).put("selectedFont",active.optBoolean("selectedFont",false)).put("fontFamily",active.optString("fontFamily","sans-serif")).put("selectedFontVietnamese",active.optBoolean("selectedFontVietnamese",true)).put("fontVietnameseFallback",active.optString("fontVietnameseFallback",""));
  }
  if(!mounted.contains(YuriFonts.SANS))conf.put("fontVietnameseFallback","");
  return conf;
 }
 static boolean activeRgssPair(Context c,Game g,JSONObject active){return g.id.equals(active.optString("identity"))&&source(c,g).equals(active.optString("sourceLanguage"))&&target(c,g).equals(active.optString("targetLanguage"));}
 /** Save all four layout preferences as a single, validated active-game update.
  * No dictionary reload/export, no translation-mode/provider change. */
 static JSONObject saveRgssLayout(Context c,Game g,String fontId,int percent,boolean wrap,int width)throws Exception{
  synchronized(ManualDictionary.class){
   if(!Game.rgss(g.engine)||fontId==null||percent<50||percent>100||width<50||width>100)throw new IOException("Cấu hình chữ không hợp lệ");
   File file=new File(directory(c,g),"config.json");if(!file.isFile())throw new IOException("Game chưa nạp cấu hình");
   JSONObject active=new JSONObject(TranslationCore.read(file));
   if(!activeRgssPair(c,g,active))throw new IOException("Cặp ngôn ngữ đã đổi; mở lại trò chơi.");
   if(!fontId.isEmpty()&&(!rgssMountedFontIds(active).contains(fontId)||YuriFonts.byId(c,fontId)==null))throw new IOException("Font chưa nạp vào game; hãy mở lại trò chơi.");
   SharedPreferences prefs=c.getSharedPreferences("translation",0);String prefix=g.id;
   String[] keys={prefix+YuriFonts.KEY,prefix+"-family",prefix+"-font",prefix+"-wrap",prefix+"-wrap-width"};Map<String,?> previous=prefs.getAll();
   SharedPreferences.Editor edit=prefs.edit().putFloat(prefix+"-font",percent/100f).putBoolean(prefix+"-wrap",wrap).putInt(prefix+"-wrap-width",width);
   if(fontId.isEmpty())edit.remove(prefix+YuriFonts.KEY).remove(prefix+"-family");else edit.putString(prefix+YuriFonts.KEY,fontId);
   try{
    if(!edit.commit())throw new IOException("Không lưu được tùy chỉnh chữ");
    JSONObject next=retainRgssMounts(config(c,g),active);
    // These are the exact settings written for the running engine.
    if(!fontId.equals(next.optString("selectedFontId","")))throw new IOException("Font không còn sẵn sàng");
    yuri.vnsvault.shared.TranslationStorage.write(file,next.toString());return next;
   }catch(Exception e){
    SharedPreferences.Editor restore=prefs.edit();for(String key:keys){if(!previous.containsKey(key)){restore.remove(key);continue;}Object value=previous.get(key);if(value instanceof String)restore.putString(key,(String)value);else if(value instanceof Float)restore.putFloat(key,(Float)value);else if(value instanceof Boolean)restore.putBoolean(key,(Boolean)value);else if(value instanceof Integer)restore.putInt(key,(Integer)value);}restore.commit();throw e;
   }
  }
 }
 static void syncRgssConfig(Context c,Game g)throws Exception{synchronized(ManualDictionary.class){if(!Game.rgss(g.engine))return;File dir=directory(c,g),file=new File(dir,"config.json");if(!file.isFile())return;JSONObject conf=config(c,g),old=new JSONObject(TranslationCore.read(file));if(conf.optString("sourceLanguage").equals(old.optString("sourceLanguage"))&&conf.optString("targetLanguage").equals(old.optString("targetLanguage")))yuri.vnsvault.shared.TranslationStorage.write(file,retainRgssMounts(conf,old).toString());}}
 static void syncRgss(Context c,Game g)throws Exception{synchronized(ManualDictionary.class){if(!Game.rgss(g.engine))return;File dir=directory(c,g);if(!dir.isDirectory()||!new File(dir,"config.json").isFile())return;JSONObject conf=config(c,g);JSONObject old=new JSONObject(TranslationCore.read(new File(dir,"config.json")));if(!conf.optString("sourceLanguage").equals(old.optString("sourceLanguage"))||!conf.optString("targetLanguage").equals(old.optString("targetLanguage")))return;yuri.vnsvault.shared.TranslationStorage.write(new File(dir,"translations.json"),dictionary(c,g).toString());yuri.vnsvault.shared.TranslationStorage.write(new File(dir,"config.json"),retainRgssMounts(conf,old).toString());}}
 static File prepareRgss(Context c,Game g)throws Exception{return prepareRgss(c,g,java.util.Collections.emptyList());}
 static File prepareRgss(Context c,Game g,java.util.List<String> mountedFontIds)throws Exception{String source=source(c,g),target=target(c,g);restoreForLaunch(c,g,source,target);JSONObject conf=config(c,g,source,target);JSONObject mounts=new JSONObject().put("mountedFontIds",new JSONArray(mountedFontIds));conf.put("mountedFontIds",new JSONArray(rgssMountedFontIds(mounts)));if(!rgssMountedFontIds(conf).contains(YuriFonts.SANS))conf.put("fontVietnameseFallback","");File dir=directory(c,g);dir.mkdirs();yuri.vnsvault.shared.TranslationStorage.write(new File(dir,"config.json"),conf.toString());yuri.vnsvault.shared.TranslationStorage.write(new File(dir,"translations.json"),dictionary(c,g,source,target).toString());File script=new File(dir,"rgss.rb");try(InputStream in=c.getAssets().open("tsumigeya-assist/rgss.rb");OutputStream out=new FileOutputStream(script)){FilesUtil.copy(in,out);}File wrapper=new File(dir,"yuri-preload.rb");yuri.vnsvault.shared.TranslationStorage.write(new File(dir,"health.json"),new JSONObject().put("state","preparing").put("stage","preload").put("updated",System.currentTimeMillis()/1000.0).toString());new File(dir,"fps.json").delete();new File(dir,"current.json").delete();new File(dir,"prefetch.json").delete();new File(dir,"caption.json").delete();new File(dir,"dialogue-response.json").delete();new File(dir,"dialogue-state.json").delete();new File(dir,"trainer-active").delete();new File(dir,"state.json").delete();write(wrapper,"begin\n  load File.join(File.dirname(__FILE__), 'rgss.rb')\nrescue Exception => e\n  # No JSON dependency is assumed here. Report only the bounded error class.\n  klass = e.class.name.to_s.gsub(/[^A-Za-z0-9_:]/,'')[0,80]\n  begin\n    File.binwrite(File.join(File.dirname(__FILE__), 'health.tmp'), '{\"state\":\"failed\",\"stage\":\"preload\",\"errorClass\":\"' + klass + '\",\"updated\":' + Time.now.to_f.to_s + '}')\n    File.rename(File.join(File.dirname(__FILE__), 'health.tmp'), File.join(File.dirname(__FILE__), 'health.json'))\n  rescue Exception\n  end\n  YuriRgssBoot.note('Yuri assistance failed: '+klass) if defined?(YuriRgssBoot) && YuriRgssBoot.respond_to?(:note)\n  print 'Yuri assistance failed: '+klass\nend\n");return wrapper;}
}
