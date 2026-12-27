package yuri.vnsvault.vn;

import java.io.File;
import java.util.*;
import org.json.JSONArray;

/** Bounds polling I/O and speculative work; cached captures are only hints, never save data. */
final class RgssLivePoll {
 static final long CAPTURE_RECHECK_MS=750, MIRROR_INTERVAL_MS=6000;
 interface Reader {List<String> read(File f,int max)throws Exception;}
 private static final class Entry {
  final long stamp,length,checked;final List<String> rows;
  Entry(long stamp,long length,long checked,List<String> rows){this.stamp=stamp;this.length=length;this.checked=checked;this.rows=rows;}
 }
 static final class Captures {
  private final LinkedHashMap<String,Entry> entries=new LinkedHashMap<>(16,0.75f,true);
  synchronized List<String> read(File f,int max,long now,Reader reader)throws Exception{
   String k=f.getPath()+"#"+max;
   if(!f.isFile()){entries.remove(k);return Collections.emptyList();}
   long stamp=f.lastModified(),length=f.length();
   Entry e=entries.get(k);
   if(e!=null&&e.stamp==stamp&&e.length==length&&now>=e.checked&&now-e.checked<CAPTURE_RECHECK_MS)return e.rows;
   List<String> rows=Collections.unmodifiableList(new ArrayList<>(reader.read(f,max)));
   entries.put(k,new Entry(stamp,length,now,rows));
   while(entries.size()>24)entries.remove(entries.keySet().iterator().next());
   return rows;
  }
  synchronized void forget(File directory){
   String prefix=directory.getPath()+File.separator;
   entries.keySet().removeIf(k->k.startsWith(prefix));
  }
 }
 /** Current visible rows may be batched. Guesses must remain small so a newly
  * visible message is not stuck behind a speculative multi-sentence request. */
 static int cap(String provider,boolean visible){
  if("index".equals(provider)||"ai".equals(provider))return visible?4:1;
  if("mlkit".equals(provider))return visible?4:1;
  return 1;
 }
 /** Do not mix a visible batch with speculation, even if it has spare slots. */
 static boolean addCandidate(JSONArray lines,String candidate,Set<String> current,String provider){
  boolean visible=current.contains(candidate);
  if(lines.length()>0&&visible!=current.contains(lines.optString(0)))return false;
  if(lines.length()>=cap(provider,visible))return false;
  lines.put(candidate);return true;
 }
 static long idleDelay(boolean current,boolean work){return work?0:current?100:250;}
 static long checkpointInterval(boolean rgss){return rgss?3000:1000;}
}
