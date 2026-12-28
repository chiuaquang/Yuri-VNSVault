package yuri.vnsvault.vn;

import java.io.*;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
import yuri.vnsvault.shared.TranslationStorage;

/** Real translated Tyrano scenario tree. The live engine still uses the
 * private dictionary and reads the untouched original loose/packed script. */
final class TyranoPatchWriter {
 private static final ScheduledExecutorService WORK=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"yuri-tyrano-patch");t.setDaemon(true);return t;});
 private static final Map<String,State> STATES=new LinkedHashMap<>();
 private interface Input {String read()throws Exception;}
 private static final class Source{
  final String rel,context;final Input input;
  Source(String rel,String context,Input input){this.rel=rel;this.context=context;this.input=input;}
 }
 private static List<Source> sources(Game g)throws Exception{
  ArrayList<Source> result=new ArrayList<>();
  if(g.packedAsar()){
   Asar.Reader reader=Asar.open(g);
   for(Asar.Entry e:reader.scenarios()){
    TranslationCore.checkInterrupted();
    String path=ArchivePath.checked(e.name.substring(reader.layout.webPrefix.length()),false);String rel="data/scenario/"+path.substring("data/scenario/".length());
    result.add(new Source(rel,e.name,()->reader.text(e)));
   }
  }else{
   File web=g.webRoot().getCanonicalFile(),scenario=new Game.Probe(web).find("data/scenario");
   if(scenario!=null&&scenario.isDirectory()&&!Files.isSymbolicLink(scenario.toPath()))
    walk(web,scenario,scenario,result,0);
  }
  result.sort(Comparator.comparing(s->s.rel));
  if(result.isEmpty())throw new IOException("Không tìm thấy data/scenario/*.ks");
  return result;
 }
 private static void walk(File web,File base,File dir,List<Source> result,int depth)throws Exception{
  TranslationCore.checkInterrupted();
  if(depth>20||result.size()>=10000)throw new IOException("Quá nhiều/thư mục kịch bản Tyrano quá sâu");
  File[] files=dir.listFiles();if(files==null)throw new IOException("Không đọc được kịch bản Tyrano");
  for(File f:files){
   TranslationCore.checkInterrupted();
   if(Files.isSymbolicLink(f.toPath()))continue;
   File c=f.getCanonicalFile();if(!c.getPath().startsWith(web.getPath()+File.separator))throw new IOException("Kịch bản ngoài thư mục game");
   if(f.isDirectory())walk(web,base,f,result,depth+1);
   else if(f.isFile()&&f.getName().toLowerCase(Locale.ROOT).endsWith(".ks")){
    String rel="data/scenario/"+base.toPath().relativize(c.toPath()).toString().replace(File.separatorChar,'/');
    ArchivePath.checked(rel,false);
    result.add(new Source(rel,f.getName(),()->TranslationCore.read(c)));
   }
  }
 }
 private static final class State{
  final Game game;final File dict,downloads;final String from,to;
  final Object writeLock=new Object();List<Source> files;Map<String,Set<Source>> index;
  Map<String,String> last=Collections.emptyMap();File output;boolean initialized,queued,pending;
  volatile String status="";
  State(Game g,File d,String f,String t,File downloads){game=g;dict=d;from=f;to=t;this.downloads=downloads;}
  void discover()throws Exception{
   List<Source> found=sources(game);Map<String,Set<Source>> byText=new HashMap<>();
   for(Source s:found){TranslationCore.checkInterrupted();TranslationCore.tyranoText(s.input.read(),s.context,(original,ctx)->{byText.computeIfAbsent(original,k->new LinkedHashSet<>()).add(s);return original;});}
   files=found;index=byText;
  }
  File write(boolean force)throws Exception{synchronized(writeLock){
   Map<String,String> rows=ManualDictionary.read(dict);
   if(force){files=null;initialized=false;}
   if(files==null)discover();
   // Prefer existing successful destination on this session, except an
   // explicit export retries the game folder if permissions were granted.
   File root=force||output==null?null:output;
   if(root==null)try{root=NativePatchOutput.local(game,from,to);}catch(IOException|SecurityException ignored){}
   if(root==null)root=NativePatchOutput.fallback(game,from,to,downloads);
   Set<Source> changed=new LinkedHashSet<>();
   if(!initialized||!root.equals(output))changed.addAll(files);
   else {Set<String> keys=new HashSet<>(last.keySet());keys.addAll(rows.keySet());for(String k:keys)if(!Objects.equals(last.get(k),rows.get(k))){Set<Source> members=index.get(k);if(members!=null)changed.addAll(members);}}
   // Do not hide an unreadable/changed source behind a fallback message.
   // Only destination failures trigger retry at the public Downloads path.
   try{writeFiles(root,changed,rows);}
   catch(OutputException e){
    File fallback=NativePatchOutput.fallback(game,from,to,downloads);
    if(fallback.equals(root))throw e;
    root=fallback;writeFiles(root,files,rows);
   }
   output=root;last=new LinkedHashMap<>(rows);initialized=true;status=files.size()+" file .ks • "+new File(root,"data/scenario").getAbsolutePath();return root;
  }}
  private void writeFiles(File root,Collection<Source> files,Map<String,String> rows)throws Exception{
   for(Source s:files){
    TranslationCore.checkInterrupted();
    String translated=TranslationCore.tyranoText(s.input.read(),s.context,(original,ctx)->TranslationCore.valid(original,rows.get(original))?rows.get(original):original);
    try{File dest=NativePatchOutput.destination(root,s.rel);writeGenerated(dest,translated);}
    catch(IOException|SecurityException e){throw new OutputException(e);}
   }
  }
 }
 // Never replace an independently authored/edited .ks. Keep a tiny
 // non-JSON digest marker alongside generated files, permitting only the
 // current/next digest during an interrupted atomic update.
 private static String digest(String text)throws Exception{
  java.security.MessageDigest hash=java.security.MessageDigest.getInstance("SHA-256");byte[] data=hash.digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8));
  StringBuilder b=new StringBuilder(64);for(byte n:data)b.append(String.format(Locale.ROOT,"%02x",n&255));return b.toString();
 }
 private static void writeGenerated(File dest,String translated)throws Exception{
  File mark=NativePatchOutput.destination(dest.getParentFile(),".yuri-ks-"+dest.getName());
  String next=digest(translated),old="";
  if(dest.exists()){
   if(!dest.isFile())throw new IOException("Đường dẫn .ks không phải tệp: "+dest.getName());
   old=digest(TranslationCore.read(dest));
   if(old.equals(next))return;
   if(!mark.isFile()||mark.length()>150||!Arrays.asList(TranslationCore.read(mark).split("\\n")).contains(old))throw new IOException("Tệp .ks đã được chỉnh bên ngoài; không ghi đè: "+dest.getName());
  }
  TranslationStorage.write(mark,old+"\n"+next+"\n");TranslationStorage.write(dest,translated);TranslationStorage.write(mark,next+"\n");
 }
 private static final class OutputException extends IOException{OutputException(Exception cause){super(cause.getMessage(),cause);}}
 private static synchronized State state(Game g,File dict,String from,String to,File downloads)throws IOException{
  String key=g.storageKey()+"|"+dict.getCanonicalPath()+"|"+from+"|"+to;
  State s=STATES.get(key);if(s!=null)return s;
  if(STATES.size()>=4){Iterator<Map.Entry<String,State>> it=STATES.entrySet().iterator();while(it.hasNext()){State old=it.next().getValue();synchronized(old){if(!old.queued){it.remove();break;}}}}
  s=new State(g,dict,from,to,downloads);STATES.put(key,s);return s;
 }
 static void request(Game g,File dictionary,String from,String to,File downloads){
  if(!"TyranoScript".equals(g.engine)||!dictionary.isFile())return;
  try{State s=state(g,dictionary,from,to,downloads);synchronized(s){s.pending=true;if(s.queued)return;s.queued=true;}WORK.schedule(()->drain(s),800,TimeUnit.MILLISECONDS);}catch(Exception ignored){}
 }
 private static void drain(State s){
  synchronized(s){s.pending=false;}
  try{s.write(false);}catch(Exception e){s.status="Chưa xuất .ks: "+ProviderFailure.reason(e);}
  finally{synchronized(s){if(s.pending)WORK.schedule(()->drain(s),800,TimeUnit.MILLISECONDS);else s.queued=false;}}
 }
 static File writeNow(Game g,File dictionary,String from,String to,File downloads)throws Exception{
  State s=state(g,dictionary,from,to,downloads);synchronized(s){s.pending=false;}return s.write(true);
 }
 static String status(Game g,File dictionary,String from,String to,File downloads){try{return state(g,dictionary,from,to,downloads).status;}catch(Exception ignored){return "";}}
}
