package yuri.vnsvault.vn;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import yuri.vnsvault.shared.TranslationStorage;

/** Persistent native MV/MZ patch tree. Snapshot writes are coalesced off the game/UI thread. */
final class MvPatchWriter {
 private static final ScheduledExecutorService WORK=Executors.newSingleThreadScheduledExecutor(r->{Thread t=new Thread(r,"yuri-mv-patch");t.setDaemon(true);return t;});
 private static final Map<String,State> states=new LinkedHashMap<>();
 static final class State{
  final Game game;final File root;final String source;List<File> files;final Map<String,Set<File>> index=new HashMap<>();Map<String,String> last=Collections.emptyMap(),pending;volatile boolean queued;boolean initialized;volatile String status="";final Object writeLock=new Object();
  State(Game g,File r,String source){game=g;root=r;this.source=source;}
  void write(Map<String,String> dict)throws Exception{write(dict,(a,b)->{});}
  void write(Map<String,String> dict,java.util.function.BiConsumer<Integer,Integer> progress)throws Exception{synchronized(writeLock){
   if(dict.isEmpty())return;
   if(files==null){List<File> discovered=TranslationCore.files(game,source);if(discovered.isEmpty())throw new IOException("Không tìm thấy data JSON");index.clear();for(File f:discovered){TranslationCore.checkInterrupted();Object j=TranslationCore.json(f);TranslationCore.visitMv(f,j,source,(original,ctx)->{index.computeIfAbsent(original,k->new LinkedHashSet<>()).add(f);return original;});}files=discovered;}
   Set<File> changed=new LinkedHashSet<>();
   if(!initialized)changed.addAll(files);else {Set<String> all=new HashSet<>(last.keySet());all.addAll(dict.keySet());for(String key:all)if(!Objects.equals(last.get(key),dict.get(key))){Set<File> members=index.get(key);if(members!=null)changed.addAll(members);}}
   File original=game.root().getCanonicalFile();
   int done=0;progress.accept(done,changed.size());
   for(File f:changed){TranslationCore.checkInterrupted();File canonical=RenpyLocalization.safe(original,f);String rel=original.toURI().relativize(canonical.toURI()).getPath();File dest=RenpyLocalization.safe(root,new File(root,rel));Object data=TranslationCore.json(canonical);TranslationCore.visitMv(f,data,source,(t,ctx)->TranslationCore.valid(t,dict.get(t))?dict.get(t):t);TranslationStorage.write(dest,data.toString());progress.accept(++done,changed.size());}
   last=new LinkedHashMap<>(dict);initialized=true;status=files.size()+" file JSON • "+root.getAbsolutePath();
  }}
 }
 private static synchronized State state(Game g,File root,String source)throws IOException{String key=root.getCanonicalPath()+"|"+g.root().getCanonicalPath()+"|"+source;State s=states.get(key);if(s!=null)return s;if(states.size()>=4){Iterator<Map.Entry<String,State>> it=states.entrySet().iterator();while(it.hasNext()){Map.Entry<String,State> e=it.next();if(!e.getValue().queued){it.remove();break;}}}s=new State(g,root,source);states.put(key,s);return s;}
 static void request(Game g,File root,Map<String,String> dict){request(g,root,dict,"auto");}
 static void request(Game g,File root,Map<String,String> dict,String source){if(dict.isEmpty()||!g.engine.startsWith("RPG Maker M"))return;try{State s=state(g,root,source);synchronized(s){s.pending=new LinkedHashMap<>(dict);if(s.queued)return;s.queued=true;}WORK.schedule(()->drain(s),500,TimeUnit.MILLISECONDS);}catch(Exception ignored){}}
 private static void drain(State s){Map<String,String> values;synchronized(s){values=s.pending;s.pending=null;}try{if(values!=null)s.write(values);}catch(Exception e){synchronized(s){s.status="Chưa xuất JSON: "+ProviderFailure.reason(e);}}finally{synchronized(s){if(s.pending!=null){WORK.schedule(()->drain(s),500,TimeUnit.MILLISECONDS);}else s.queued=false;}}}
 static File writeNow(Game g,File root,Map<String,String> dict)throws Exception{return writeNow(g,root,dict,"auto");}
 static File writeNow(Game g,File root,Map<String,String> dict,String source)throws Exception{return writeNow(g,root,dict,source,(a,b)->{});}
 static File writeNow(Game g,File root,Map<String,String> dict,String source,java.util.function.BiConsumer<Integer,Integer> progress)throws Exception{State s=state(g,root,source);synchronized(s){s.pending=null;}synchronized(s.writeLock){s.initialized=false;s.files=null;s.write(dict,progress);}return root;}
 static String status(Game g,File root){return status(g,root,"auto");}
 static String status(Game g,File root,String source){try{State s=state(g,root,source);synchronized(s){return s.status;}}catch(Exception e){return "";}}
}
