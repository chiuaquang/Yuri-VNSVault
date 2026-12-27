package yuri.vnsvault.vn;

import com.hatkid.mkxpz.analyzer.RgssArchive;
import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

/**
 * Native RPG Maker XP/VX/Ace export. Reads only known database/map files.
 * Output is a separate, pair-specific Data directory, never mounted over
 * the running game. Runtime dictionary remains useful for custom scripts.
 */
final class RgssPatchWriter {
 private static final long LIMIT=32L*1024*1024;
 private static final ScheduledExecutorService WORK=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"yuri-rgss-data-export");t.setDaemon(true);t.setPriority(Thread.MIN_PRIORITY);return t;});
 private static final Map<String,State> STATES=new LinkedHashMap<>();
 static String extension(Game g){return "RPG Maker XP".equals(g.engine)?".rxdata":"RPG Maker VX".equals(g.engine)?".rvdata":".rvdata2";}
 static boolean nativeName(String name,String ext){if(".rxdata".equals(ext)&&EssentialsMessages.name(name))return true;if(!name.toLowerCase(Locale.ROOT).endsWith(ext))return false;String base=name.substring(0,name.length()-ext.length());if(base.matches("(?i)Map[0-9]+"))return true;for(String allowed:TranslationCore.DATABASE)if(allowed.equalsIgnoreCase(base))return true;return false;}
 /** Custom database names appear in plugins and localized RGSS editions.
  * Do not trust the suffix alone: inspect only bounded Marshal Data files
  * and accept them if an existing visible RPG field or event is present. */
 static boolean customName(String name,String ext){
  String lower=name.toLowerCase(Locale.ROOT);if(nativeName(name,ext)||!(lower.endsWith(ext)||lower.endsWith(".rbdata")))return false;
  String stem=lower.substring(0,lower.lastIndexOf('.'));
  return stem.length()>0&&stem.length()<=160&&!stem.startsWith(".")&&stem.indexOf('\\')<0&&stem.indexOf('/')<0&&stem.indexOf(':')<0&&!stem.matches(".*[\\p{Cntrl}*?<>|].*")&&!stem.matches("(?i)^(?:script|plugin|save|autosave|quicksave|config|setting|cache|persistent|global|debug|log|backup).*" );
 }
 private static final class ProbeBudget {int count;long bytes;}
 private static boolean customVisible(Source source,ProbeBudget budget){
  long length=source.file!=null?source.file.length():source.entry.size;
  if(length<=2||length>8L*1024*1024||budget.count>=128||length>128L*1024*1024-budget.bytes)return false;
  budget.count++;budget.bytes+=length;
  try{TranslationCore.checkInterrupted();byte[] bytes=source.read();if(bytes[0]!=4||bytes[1]!=8)return false;
   for(MarshalScanner.Field field:new MarshalScanner(bytes,true).fields())if(TranslationCore.safeSource(field.text,source.name+field.context))return true;
  }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception ignored){}return false;
 }
 static final class Source {
  final String name;final File file;final RgssArchive archive;final RgssArchive.Entry entry;
  Source(String name,File file,RgssArchive archive,RgssArchive.Entry entry){this.name=name;this.file=file;this.archive=archive;this.entry=entry;}
  byte[] read()throws IOException{if(file!=null)return TranslationCore.bytes(file);if(entry.size<=0||entry.size>LIMIT||entry.offset<0||entry.offset>archive.file.length()-entry.size)throw new IOException("Kích thước archive không hợp lệ");return archive.read(entry);}
 }
 static List<Source> sources(Game g)throws Exception{
  if(!Game.rgss(g.engine))throw new IOException("Không phải RPG Maker XP/VX/VX Ace");
  String ext=extension(g);Map<String,Source> out=new TreeMap<>();Set<String> loose=new HashSet<>();ProbeBudget budget=new ProbeBudget();
  // An unpacked loose Data file takes priority over its archived counterpart,
  // including an unrecognized custom file the game may intentionally replace.
  File data=new Game.Probe(g.root()).find("Data");File[] files=data==null?null:data.listFiles();
  if(files!=null){Arrays.sort(files,Comparator.comparing(File::getName,String.CASE_INSENSITIVE_ORDER));for(File f:files){
   TranslationCore.checkInterrupted();String name=f.getName();boolean standard=nativeName(name,ext);
   if(!f.isFile()||(!standard&&!customName(name,ext))||Files.isSymbolicLink(f.toPath()))continue;
   File canonical=RenpyLocalization.safe(g.root(),f);String key=name.toLowerCase(Locale.ROOT);if(!loose.add(key))continue;
   Source src=new Source(name,canonical,null,null);if(standard||customVisible(src,budget))out.put(key,src);
  }}
  RgssArchive archive=null;
  try{archive=TranslationCore.rgssArchive(g);}catch(IOException e){if(out.isEmpty())throw e;}
  if(archive!=null){
   RenpyLocalization.safe(g.root(),archive.file);
   for(RgssArchive.Entry e:archive.entries){
    TranslationCore.checkInterrupted();String[] parts=e.name.replace('\\','/').split("/",-1);
    if(parts.length!=2||!parts[0].equalsIgnoreCase("Data"))continue;
    String name=parts[1],key=name.toLowerCase(Locale.ROOT);boolean standard=nativeName(name,ext);
    if(loose.contains(key)||out.containsKey(key)||(!standard&&!customName(name,ext)))continue;
    Source src=new Source(name,null,archive,e);if(standard||customVisible(src,budget))out.put(key,src);
   }
  }
  return new ArrayList<>(out.values());
 }
 static void atomic(File dest,byte[] bytes)throws IOException{
  File parent=dest.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs()&&!parent.isDirectory())throw new IOException("Không tạo được Data");
  File temp=File.createTempFile(".yuri-data-",".tmp",parent);
  try{try(FileOutputStream out=new FileOutputStream(temp)){out.write(bytes);out.getFD().sync();}TranslationCore.checkInterrupted();if(!temp.renameTo(dest))throw new IOException("Không lưu được "+dest.getName());}finally{temp.delete();}
 }
 static final class Result{
  int files,changed,skipped;boolean tes;final List<String> errors=new ArrayList<>();
  String summary(){return files+" file Data ("+changed+" file có bản dịch)"+(skipped>0?" • "+skipped+" file chưa xuất được":"")+(tes?" • TES/custom script vẫn dùng từ điển khi chơi.":"");}
 }
 static final class State{
  final Game game;final File root;final boolean english;final Object writeLock=new Object();List<Source> files;
  final Map<String,Set<Source>> index=new HashMap<>();final Map<Source,Boolean> changedFiles=new HashMap<>();
  Map<String,String> last=Collections.emptyMap(),pending;Runnable pendingSuccess;boolean queued,initialized;volatile String status="";
  State(Game g,File root,boolean english){game=g;this.root=root;this.english=english;}
  Result write(Map<String,String> dict,boolean full)throws Exception{synchronized(writeLock){
   Result result=new Result();result.tes=TesEnglish.has(game);
   if(full||files==null){files=sources(game);index.clear();changedFiles.clear();initialized=false;}
   if(files.isEmpty())throw new IOException("Không tìm thấy Data "+extension(game)+(result.tes?". TES dùng từ điển trực tiếp.":""));
   Set<Source> dirty=new LinkedHashSet<>();
   if(!initialized)dirty.addAll(files);else {
    Set<String> keys=new HashSet<>(last.keySet());keys.addAll(dict.keySet());
    for(String key:keys)if(!Objects.equals(last.get(key),dict.get(key))){Set<Source> members=index.get(key);if(members!=null)dirty.addAll(members);}
    // Retry only a file whose export previously failed, or was removed.
    for(Source f:files)if(!changedFiles.containsKey(f)||!new File(root,"Data/"+f.name).isFile())dirty.add(f);
   }
   for(Source f:dirty){
    TranslationCore.checkInterrupted();
    try{
     byte[] original=f.read();MarshalScanner scanner=new MarshalScanner(original,true);
     for(MarshalScanner.Field field:EssentialsMessages.name(f.name)?EssentialsMessages.fields(original):scanner.fields())if(TranslationCore.safeSource(field.text,f.name+field.context)&&(!english||RenpySourceFilter.englishScript(field.text)))index.computeIfAbsent(field.text,k->new LinkedHashSet<>()).add(f);
     byte[] patched=EssentialsMessages.name(f.name)?EssentialsMessages.patch(original,dict,f.name,english):new MarshalScanner(original).patch(dict,f.name,english);
     // Ensure the generated stream has a valid Marshal object graph before publication.
     new MarshalScanner(patched,true).parse();
     File dest=RenpyLocalization.safe(root,new File(root,"Data/"+f.name));if(!dest.isFile()||dest.length()!=patched.length||dest.length()>LIMIT||!Arrays.equals(TranslationCore.bytes(dest),patched))atomic(dest,patched);
     changedFiles.put(f,!Arrays.equals(original,patched));
    }catch(java.util.concurrent.CancellationException e){throw e;}catch(Exception e){changedFiles.remove(f);result.errors.add(f.name+": "+ProviderFailure.reason(e));}
   }
   result.files=changedFiles.size();for(boolean changed:changedFiles.values())if(changed)result.changed++;
   result.skipped=files.size()-result.files;
   last=new LinkedHashMap<>(dict);initialized=true;status=result.summary();
   if(result.files==0)throw new IOException("Không xuất được Data: "+String.join("; ",result.errors.subList(0,Math.min(3,result.errors.size()))));
   return result;
  }}
 }
 private static synchronized State state(Game g,File root,boolean english)throws IOException{
  String key=root.getCanonicalPath()+"|"+g.root().getCanonicalPath()+"|"+english;State s=STATES.get(key);if(s!=null)return s;
  if(STATES.size()>=2){Iterator<Map.Entry<String,State>> it=STATES.entrySet().iterator();while(it.hasNext()){Map.Entry<String,State> e=it.next();synchronized(e.getValue()){if(!e.getValue().queued){it.remove();break;}}}}
  s=new State(g,root,english);STATES.put(key,s);return s;
 }
 static void request(Game g,File root,Map<String,String> dict,boolean english){request(g,root,dict,english,null);}
 static void request(Game g,File root,Map<String,String> dict,boolean english,Runnable success){
  if(!Game.rgss(g.engine)||dict.isEmpty()&&!new File(root,"Data").isDirectory())return;
  try{State s=state(g,root,english);synchronized(s){s.pending=new LinkedHashMap<>(dict);s.pendingSuccess=success;if(s.queued)return;s.queued=true;}WORK.schedule(()->drain(s),2000,TimeUnit.MILLISECONDS);}catch(Exception ignored){}
 }
 private static void drain(State s){
  try{synchronized(s.writeLock){Map<String,String> dict;Runnable success;synchronized(s){dict=s.pending;success=s.pendingSuccess;s.pending=null;s.pendingSuccess=null;}if(dict!=null){Result result=s.write(dict,false);if(result.skipped==0&&success!=null)success.run();}}}catch(Exception e){s.status="Chưa xuất Data: "+ProviderFailure.reason(e);}finally{synchronized(s){if(s.pending!=null)WORK.schedule(()->drain(s),2000,TimeUnit.MILLISECONDS);else s.queued=false;}}
 }
 static Result writeNow(Game g,File root,Map<String,String> dict,boolean english)throws Exception{State s=state(g,root,english);synchronized(s.writeLock){synchronized(s){s.pending=null;s.pendingSuccess=null;}return s.write(dict,true);}}
 static String status(Game g,File root,boolean english){try{return state(g,root,english).status;}catch(Exception e){return "";}}
}
