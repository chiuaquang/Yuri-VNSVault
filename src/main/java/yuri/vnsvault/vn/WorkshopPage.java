package yuri.vnsvault.vn;
import java.util.*;
import java.io.File;
import org.json.JSONArray;
import java.util.function.BiPredicate;

/** Work on a background thread: scan once, keep only 20 rows plus the last
 * page for out-of-range navigation. No full filtered list or view allocation. */
final class WorkshopPage {
 static final int LIMIT=20;
 static final class Result {
  final int page,matches,done,total,excluded,unchanged;
  final List<String> rows;
  Result(int p,int m,int d,int t,int e,int u,List<String> r){page=p;matches=m;done=d;total=t;excluded=e;unchanged=u;rows=r;}
 }
 static Result build(Map<String,String> catalog,Map<String,String> dict,String query,int requested,boolean includeExtra,BiPredicate<String,String> safe){
  return build(catalog,dict,query,requested,includeExtra,safe,Collections.emptySet());
 }
 static Result build(Map<String,String> catalog,Map<String,String> dict,String query,int requested,boolean includeExtra,BiPredicate<String,String> safe,Set<String> sourceSkips){
  return build(catalog,dict,query,requested,includeExtra,safe,sourceSkips,false);
 }
 static Result build(Map<String,String> catalog,Map<String,String> dict,String query,int requested,boolean includeExtra,BiPredicate<String,String> safe,Set<String> sourceSkips,boolean missingOnly){
  int page=Math.max(0,requested),count=0,done=0,total=0,excluded=0,unchanged=0;
  long start=(long)page*LIMIT;
  ArrayList<String> rows=new ArrayList<>(LIMIT);ArrayDeque<String> tail=new ArrayDeque<>(LIMIT);
  String q=query.toLowerCase(Locale.ROOT);
  for(Map.Entry<String,String> entry:catalog.entrySet()){
   TranslationCore.checkInterrupted();String key=entry.getKey(),translated=dict.get(key);
   if(!safe.test(key,entry.getValue()))continue;
   if(translated!=null){done++;total++;if(key.equals(translated))unchanged++;}
   else if(sourceSkips.contains(key))excluded++;
   else total++;
   if(missingOnly&&(translated!=null||sourceSkips.contains(key)))continue;
   if(!matches(key,translated,q))continue;
   if(count>=start&&count<start+LIMIT)rows.add(key);
   if(tail.size()==LIMIT)tail.removeFirst();tail.addLast(key);count++;
  }
  if(includeExtra&&!missingOnly)for(Map.Entry<String,String> entry:dict.entrySet()){
   TranslationCore.checkInterrupted();String key=entry.getKey();
   if(catalog.containsKey(key)||!safe.test(key,"")||!matches(key,entry.getValue(),q))continue;
   if(count>=start&&count<start+LIMIT)rows.add(key);
   if(tail.size()==LIMIT)tail.removeFirst();tail.addLast(key);count++;
  }
  int last=count==0?0:(count-1)/LIMIT;
  if(page>last){page=last;rows.clear();int skip=tail.size()-(count-page*LIMIT);for(String key:tail)if(skip--<=0)rows.add(key);}
  return new Result(page,count,done,total,excluded,unchanged,rows);
 }
 // Exact language-skip keys are private metadata, never written into the
 // game or translation dictionary. An explicit rerun rechecks these keys.
 static File skippedFile(File dictionary){return new File(new File(dictionary.getParentFile().getParentFile(),"source-skips-v1"),dictionary.getName());}
 static Set<String> readSourceSkips(File dictionary){
  File file=skippedFile(dictionary);if(!file.isFile())return Collections.emptySet();
  try{JSONArray rows=new JSONArray(TranslationCore.read(file));if(rows.length()>100000)return Collections.emptySet();Set<String> result=new HashSet<>();for(int i=0;i<rows.length();i++){String row=rows.optString(i,"");if(!row.isEmpty())result.add(row);}return Collections.unmodifiableSet(result);}
  catch(Exception e){return Collections.emptySet();}
 }
 static void saveSourceSkips(File dictionary,Set<String> skipped)throws Exception{
  if(skipped.size()>100000)throw new java.io.IOException("Danh sách bỏ qua quá lớn");
  yuri.vnsvault.shared.TranslationStorage.write(skippedFile(dictionary),new JSONArray(skipped).toString());
 }
 // The UI and notification show one decimal. Never round a pending job
 // up to 100.0% (or to a visually full progress bar).
 static double percent(int done,int total,int excluded){return total<=0?(excluded>0?100:0):done>=total?100:Math.min(99.9,100.0*Math.max(0,done)/total);}
 private static boolean matches(String key,String value,String q){return q.isEmpty()||key.toLowerCase(Locale.ROOT).contains(q)||(value!=null&&value.toLowerCase(Locale.ROOT).contains(q));}
}
